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

public final class FastMine {
    public interface Source {
        BlockPos next();

        EnumFacing side();

        void finished(BlockPos pos, EnumFacing side);
    }

    private static final Minecraft mc = Minecraft.getMinecraft();

    private static final int UNKNOWN_PING = 250;

    private static final int SWING_EVERY = 5;

    private final MineRules rules;
    private final Source source;
    public int margin = 1;
    private int tick;
    private int from;
    private int lastFinish = -99;
    private BlockPos target;
    private EnumFacing side;
    private BlockPos done;
    private boolean paired;
    private boolean donePaired;

    public FastMine(MineRules.Kind kind, Source source) {
        this.rules = new MineRules(kind);
        this.source = source;
    }

    public MineRules.Kind kind() {
        return this.rules.kind();
    }

    public BlockPos target() {
        return this.target;
    }

    public float progress() {
        return this.target == null ? 0.0F : Math.min(1.0F, damage(this.target) * (this.tick - this.from + 1));
    }

    public int sinceFinish() {
        return this.tick - this.lastFinish;
    }

    private static float damage(BlockPos pos) {
        Block block = mc.theWorld.getBlockState(pos).getBlock();
        float share = block.getPlayerRelativeBlockHardness(mc.thePlayer, mc.theWorld, pos);
        return mc.thePlayer.onGround ? share : share * 5.0F;
    }

    private static boolean gone(BlockPos pos) {
        return mc.theWorld.getBlockState(pos).getBlock().getMaterial() == Material.air;
    }

    public void idle() {
        this.tick++;
        this.echo();
    }

    private boolean echo() {
        if (this.done == null || gone(this.done)) {
            return false;
        }

        boolean early = this.tick - this.lastFinish < (Ping.own() < 0 ? UNKNOWN_PING : Ping.own()) / 50;
        if (early) {
            mc.theWorld.setBlockToAir(this.done);
            if (this.donePaired) {
                return true;
            }
        }
        this.done = null;
        return early;
    }

    public void tick() {
        this.tick++;
        this.echo();
        if (this.target == null && !this.begin()) {
            return;
        }
        this.advance();
        if (this.rules.kind() != MineRules.Kind.INTAVE || this.target == null || (this.tick - this.from) % SWING_EVERY == 0) {
            mc.thePlayer.swingItem();
        }
    }

    public void cancel() {
        if (this.target != null && this.echo()) {
            return;
        }
        if (this.target != null && this.rules.kind() != MineRules.Kind.INTAVE && !gone(this.target)) {
            send(Action.ABORT_DESTROY_BLOCK, this.target, EnumFacing.DOWN);
        }
        this.target = null;
    }

    private boolean begin() {
        BlockPos next = this.source.next();
        if (next == null || !this.rules.mayStart(this.tick - this.lastFinish)) {
            return false;
        }
        this.target = next;
        this.side = this.source.side();
        this.from = this.tick;
        if (this.rules.kind() != MineRules.Kind.INTAVE) {
            int pairs = this.rules.pairs(this.tick - this.lastFinish);
            this.paired = pairs > 0;
            for (int i = 0; i < pairs; i++) {
                send(Action.START_DESTROY_BLOCK, next, this.side);
                mc.thePlayer.swingItem();
                send(Action.ABORT_DESTROY_BLOCK, next, EnumFacing.DOWN);
            }
            send(Action.START_DESTROY_BLOCK, next, this.side);
            return true;
        }

        int tool = mc.thePlayer.inventory.currentItem;
        int other = otherSlot(tool);
        if (other >= 0) {
            hand(other);
        }
        send(Action.START_DESTROY_BLOCK, next, this.side);
        send(Action.ABORT_DESTROY_BLOCK, next, EnumFacing.DOWN);
        if (other >= 0) {
            hand(tool);
        }
        return true;
    }

    private void advance() {
        if (gone(this.target)) {
            this.target = null;
            return;
        }
        float share = damage(this.target);
        int ticks = this.tick - this.from;
        if (share <= 0.0F || !mc.thePlayer.onGround && share < 1.0F) {
            return;
        }
        if (share >= 1.0F || this.rules.mayStop(ticks, share, this.margin)) {
            BlockPos done = this.target;
            EnumFacing face = this.side;
            this.target = null;
            this.lastFinish = this.tick;
            this.rules.stopped(ticks, share);
            send(Action.STOP_DESTROY_BLOCK, done, face);
            this.done = this.rules.kind() == MineRules.Kind.INTAVE || this.paired ? done : null;
            this.donePaired = this.paired;
            this.source.finished(done, face);
            if (this.rules.kind() == MineRules.Kind.NCP) {
                this.begin();
            }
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
