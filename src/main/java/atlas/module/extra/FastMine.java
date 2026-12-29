package atlas.module.extra;

import atlas.mixin.IAccessorPlayerControllerMP;
import atlas.util.Ping;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.client.C07PacketPlayerDigging;
import net.minecraft.network.play.client.C07PacketPlayerDigging.Action;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Sends the start and the end of a block itself. The anticheats look at the aim only for those two, so a block that is
 * not under the crosshair needs a look for two single ticks and none in between.
 * A block that is stopped too early is finished by the server in the background, one at a time: that is the second block.
 */
public final class FastMine {
    public static final class Target {
        public final BlockPos pos;
        public final EnumFacing side;

        public Target(BlockPos pos, EnumFacing side) {
            this.pos = pos;
            this.side = side;
        }
    }

    public interface Helper {
        /** A block of this kind next to main that can be hit from here, or null. */
        Target other(BlockPos main, Block kind, Set<BlockPos> skip);

        /** Whether this block may be mined, also when the crosshair rests on it. */
        boolean wanted(BlockPos pos);

        /** A look at this block in this tick's movement packet only; null when it cannot be hit or this tick looks elsewhere already. */
        Target look(Target target);

        /** Takes the block away on the screen, at once or a little later; what the crosshair rests on now, or null. */
        Target broken(Target target);
    }

    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final int UNKNOWN_PING = 250;
    private static final int HIDDEN_TICKS = 3;
    /** A crosshair that rests on a block for this long is meant for it; before that it may only be passing. */
    private static final int MEANT_TICKS = 8;

    private final MineRules rules;
    private final Helper helper;
    /** Two blocks at a time. */
    public boolean two = true;
    /** Goes on next to the crosshair when nothing useful is under it. */
    public boolean silent = true;
    public int margin = 1;

    private int tick;
    private int from;
    private int lastFinish = -99;
    private int atOnce = -99;
    private int lookedAside = -99;
    private int backgroundFree = -99;
    private Target target;
    private Target cross;
    private BlockPos last;
    private Block kind;
    private int hidden;
    private int rested;
    /** Finished or in the background and not confirmed yet: hands off until that tick. */
    private final Map<BlockPos, Integer> waiting = new HashMap<BlockPos, Integer>();

    /** One for each connection: the anticheat's sums live as long as the connection does. */
    public FastMine(MineRules.Kind kind, Helper helper) {
        this.rules = new MineRules(kind);
        this.helper = helper;
    }

    public MineRules.Kind kind() {
        return this.rules.kind();
    }

    public BlockPos target() {
        return this.target == null ? null : this.target.pos;
    }

    public float progress() {
        return this.target == null ? 0.0F : Math.min(1.0F, damage(this.target.pos) * (this.tick - this.from + 1));
    }

    private static float damage(BlockPos pos) {
        float share = kindOf(pos).getPlayerRelativeBlockHardness(mc.thePlayer, mc.theWorld, pos);
        return mc.thePlayer.onGround ? share : share * 5.0F;
    }

    private static Block kindOf(BlockPos pos) {
        return mc.theWorld.getBlockState(pos).getBlock();
    }

    private static boolean gone(BlockPos pos) {
        return kindOf(pos).getMaterial() == Material.air;
    }

    private static int pingTicks() {
        int ping = Ping.own();
        return (int) Math.ceil(Math.max(50, Math.min(1000, ping <= 0 ? UNKNOWN_PING : ping)) / 50.0);
    }

    /**
     * Once a tick while attack is held, before the movement packet.
     *
     * @param cross the block under the crosshair or null
     * @return whether there is anything to swing at
     */
    public boolean tick(Target cross) {
        this.tick++;
        this.rested = cross != null && this.cross != null && cross.pos.equals(this.cross.pos) ? this.rested + 1 : 0;
        this.cross = cross;
        if (this.target != null && gone(this.target.pos)) {
            this.target = null;
        }
        if (this.target != null && !this.silent && (cross == null || !cross.pos.equals(this.target.pos))) {
            this.drop();
        }
        if (this.target == null && !this.next()) {
            return this.lastFinish == this.tick || this.atOnce == this.tick;
        }
        this.advance();
        return true;
    }

    /** On ticks without mining, so that pauses are counted. */
    public void idle() {
        this.tick++;
        this.last = null;
        this.drop();
    }

    /** Only at the start of a tick: digging after the movement packet is out of order. */
    public void drop() {
        if (this.target != null && !gone(this.target.pos)) {
            BlockPos pos = this.target.pos;
            this.otherHand(() -> send(Action.ABORT_DESTROY_BLOCK, pos, EnumFacing.DOWN));
        }
        this.target = null;
        this.hidden = 0;
    }

    /** As the server will see it hit in this tick: by the crosshair itself or by a look. */
    private Target facing(Target t) {
        // with a look at another block in this tick the server does not see him looking at the crosshair's one
        if (this.lookedAside != this.tick && this.cross != null && this.cross.pos.equals(t.pos)) {
            return this.cross;
        }
        Target seen = this.silent || this.two ? this.helper.look(t) : null;
        this.lookedAside = seen != null ? this.tick : this.lookedAside;
        return seen;
    }

    private boolean usable(Target t) {
        return t != null && !gone(t.pos) && damage(t.pos) > 0.0F && !this.waiting.containsKey(t.pos) && this.helper.wanted(t.pos);
    }

    private boolean next() {
        this.waiting.values().removeIf(until -> until <= this.tick);
        Target main = this.usable(this.cross) ? this.cross : null;
        if (this.silent && this.last != null && (main == null || kindOf(main.pos) != this.kind && this.rested < MEANT_TICKS)) {
            Target near = this.helper.other(this.last, this.kind, this.waiting.keySet());
            main = this.usable(near) ? near : main;
        }
        if (main == null || this.two && this.tick >= this.backgroundFree && this.launch(main.pos)) {
            return false;
        }
        return this.begin(main);
    }

    /** Hands a second block to the server's background. Takes the whole tick, so that the look goes there and back in two. */
    private boolean launch(BlockPos main) {
        Target second = this.helper.other(main, kindOf(main), this.waiting.keySet());
        if (!this.usable(second)) {
            return false;
        }
        float share = damage(second.pos);
        int gap = this.tick - this.lastFinish;
        if (!this.rules.maySecond(gap, share)) {
            return false;
        }
        second = this.facing(second);
        if (second == null) {
            return false;
        }
        this.rules.second(gap, share);
        this.start(second);
        this.stop(second);
        this.lastFinish = this.tick;
        this.backgroundFree = this.tick + MineRules.full(share) + 1 + this.margin;
        this.waiting.put(second.pos, this.backgroundFree + pingTicks() + 4);
        return true;
    }

    private boolean begin(Target next) {
        int gap = this.tick - this.lastFinish;
        if (!this.rules.canStart(gap)) {
            return false;
        }
        next = this.facing(next);
        if (next == null) {
            return false;
        }
        this.rules.mayStart(gap);
        // no ABORT between them: the server would answer each with the block as it still is
        for (int i = this.rules.pairs(gap); i > 0; i--) {
            send(Action.START_DESTROY_BLOCK, next.pos, next.side);
            mc.thePlayer.swingItem();
        }
        this.last = next.pos;
        this.kind = kindOf(next.pos);
        if (damage(next.pos) >= 1.0F) { // breaks at the START, a STOP would hit air
            send(Action.START_DESTROY_BLOCK, next.pos, next.side);
            this.atOnce = this.tick;
            // on Intave it stays on the screen for some ticks
            this.waiting.put(next.pos, this.tick + pingTicks() + 4);
            this.helper.broken(next);
            return false;
        }
        this.target = next;
        this.from = this.tick;
        this.start(next);
        return true;
    }

    /** Between a worn tool's update and our answer Intave does not know the held item and takes any START or ABORT for a finished block; it is shown another slot. */
    private void otherHand(Runnable packets) {
        int tool = mc.thePlayer.inventory.currentItem;
        int other = this.rules.kind() == MineRules.Kind.INTAVE ? otherSlot(tool) : -1;
        if (other >= 0) {
            hand(other);
        }
        packets.run();
        if (other >= 0) {
            hand(tool);
        }
    }

    private void start(Target next) {
        this.otherHand(() -> send(Action.START_DESTROY_BLOCK, next.pos, next.side));
    }

    /** Intave forgets the timing of a block at any ABORT, whatever block it names. The server answers with that block, so it names one that stays. */
    private void stop(Target done) {
        if (this.rules.kind() == MineRules.Kind.INTAVE) {
            BlockPos at = this.neutral(done.pos);
            this.otherHand(() -> send(Action.ABORT_DESTROY_BLOCK, at, EnumFacing.DOWN));
        }
        send(Action.STOP_DESTROY_BLOCK, done.pos, done.side);
        this.waiting.put(done.pos, this.tick + pingTicks() + 4);
    }

    private BlockPos neutral(BlockPos fallback) {
        BlockPos feet = new BlockPos(mc.thePlayer.posX, mc.thePlayer.posY - 0.5, mc.thePlayer.posZ);
        for (BlockPos p : new BlockPos[]{feet, feet.north(), feet.south(), feet.east(), feet.west()}) {
            if (!p.equals(fallback) && !gone(p) && !this.waiting.containsKey(p) && !kindOf(p).getMaterial().isLiquid()) {
                float share = damage(p);
                if (share > 0.0F && share < 1.0F) {
                    return p;
                }
            }
        }
        return fallback;
    }

    private void advance() {
        if (gone(this.target.pos)) {
            this.target = null;
            return;
        }
        float share = Math.min(1.0F, damage(this.target.pos));
        int ticks = this.tick - this.from;
        if (share <= 0.0F || !mc.thePlayer.onGround || !this.rules.mayStop(ticks, share, this.margin)) {
            return;
        }
        Target done = this.facing(this.target);
        if (done == null) { // walked past it, or something is in the way
            if (++this.hidden > HIDDEN_TICKS) {
                this.drop();
            }
            return;
        }
        this.hidden = 0;
        this.target = null;
        this.lastFinish = this.tick;
        this.rules.stopped(ticks, share);
        this.stop(done);
        Target now = this.helper.broken(done);
        if (this.rules.kind() == MineRules.Kind.NCP) {
            this.cross = now;
            this.next();
        }
    }

    private static int otherSlot(int tool) {
        ItemStack held = mc.thePlayer.inventory.getStackInSlot(tool);
        if (held == null || !held.isItemStackDamageable()) {
            return -1;
        }
        for (int slot = 8; slot >= 0; slot--) {
            if (slot != tool && mc.thePlayer.inventory.getStackInSlot(slot) == null) {
                return slot;
            }
        }
        return tool == 8 ? 7 : 8;
    }

    private static void hand(int slot) {
        mc.thePlayer.inventory.currentItem = slot;
        ((IAccessorPlayerControllerMP) mc.playerController).callSyncCurrentPlayItem();
    }

    private static void send(Action action, BlockPos pos, EnumFacing side) {
        mc.getNetHandler().addToSendQueue(new C07PacketPlayerDigging(action, pos, side));
    }
}
