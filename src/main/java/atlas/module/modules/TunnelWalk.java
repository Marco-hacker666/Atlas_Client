package atlas.module.modules;

import atlas.Atlas;
import atlas.events.PacketEvent;
import atlas.management.RotationHelper;
import atlas.mixin.IAccessorEntityPlayerSP;
import atlas.mixin.IAccessorPlayerControllerMP;
import atlas.module.extra.HeldArrivals;
import atlas.module.extra.LockedInventory;
import atlas.util.ChatUtil;
import atlas.util.ItemUtil;
import atlas.util.MoveUtil;
import atlas.util.PacketUtil;
import atlas.util.Ping;
import atlas.util.TunnelFlight;
import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.client.C0APacketAnimation;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MathHelper;

import java.util.HashSet;
import java.util.Set;

final class TunnelWalk implements TunnelFlight.Blocks {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final int PRIORITY = 5;

    private static final int FIRST_LIFE = 1200;
    private static final int LIFE = 500;
    private static final int LOCK_WAIT = 60;
    private static final int STILL_WAIT = 30;
    private static final double EDGE_AHEAD = 1.2;

    private static final float FULL_TURN = 360.0F;

    private static final int COUNTED_WARN = 70;

    private static final double FAR_ENOUGH = 3.5;
    private static final double NEAR = 1.0;

    private enum Stage { OFF, LOCK, STILL, SAVE, POST, FLY }

    /** With saved time nothing at all comes in until it is used up; then the longest wait there may be. */
    private static final long LONGEST = 8000L;
    private boolean held;
    private boolean laidNow;
    private volatile boolean ending;

    private final Fly fly;
    private final HeldArrivals hold = new HeldArrivals("FlyTunnel", "Fly", LONGEST, "everything comes in later, so that the tunnel stands");
    private Stage stage = Stage.OFF;
    private TunnelFlight flight;
    private int ticks;
    private int other;
    private int blocks;
    private int side;
    private int postX;
    private int postZ;
    private int roofX;
    private int roofZ;
    private boolean alongX;
    private int floor;
    private int placed;
    private int delay;
    private int counted;
    private boolean swapBack;
    private boolean justBack;

    private final Set<BlockPos> ghosts = new HashSet<BlockPos>();
    private boolean warned;
    private boolean jump;
    private boolean sprint;
    private int forward;
    private double dir;
    private double lastY;
    private double fromX;
    private double fromZ;
    private volatile boolean pulled;

    TunnelWalk(Fly fly) {
        this.fly = fly;
    }

    private void say(String what) {
        ChatUtil.sendFormatted(String.format("%s%s: &e%s&r", Atlas.clientName, this.fly.getName(), what));
    }

    private void giveUp(String why) {
        this.say("GRIM_TUNNEL: " + why);
        this.fly.setEnabled(false);
    }

    void start() {
        this.finish();
        this.pulled = false;
        this.blocks = blocks();
        this.other = GhostWalk.other();
        if (this.blocks < 0 || this.other < 0) {
            this.giveUp(this.blocks < 0 ? "needs a stack of full blocks in the hotbar" : "needs a free hotbar slot, a sword or a tool");
            return;
        }
        this.stage = Stage.LOCK;
        this.ticks = 0;
        LockedInventory.want(this, true);
    }

    void stop() {
        if (this.stage == Stage.OFF) {
            return;
        }
        this.stage = Stage.OFF;
        this.flight = null;
        this.fly.bank.close();
        // a block of this tick is compared with the look and the blocks around it in the step that follows: nothing may come in between
        this.ending = true;
        if (!this.laidNow) {
            this.finish();
        } else {
            this.hold.closing();
        }
    }

    /** Until {@link #finish()} whatever comes in stays behind what waits already. */
    void arrives(PacketEvent event) {
        if (this.ending && event.getType() == atlas.event.types.EventType.RECEIVE) {
            this.hold.offer(event);
        }
    }

    /** What is left to do after it was switched off; at the start of the next tick at the latest. */
    void finish() {
        this.laidNow = false;
        if (!this.ending) {
            return;
        }
        this.ending = false;
        if (this.swapBack && mc.thePlayer != null) {
            this.back();
        }
        this.hold.end();
        LockedInventory.want(this, false);
    }

    void newWorld() {
        if (this.ending) {
            this.ending = false;
            this.swapBack = false;
            this.hold.forget();
            LockedInventory.want(this, false);
        }
        if (this.stage != Stage.OFF) {
            this.stage = Stage.OFF;
            this.ending = false;
            this.swapBack = false;
            this.flight = null;
            this.hold.forget();
            LockedInventory.want(this, false);
            this.fly.setEnabled(false);
        }
    }

    private static int blocks() {
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = mc.thePlayer.inventory.getStackInSlot(slot);
            if (ItemUtil.isBlock(stack) && stack.stackSize > 1 && ((ItemBlock) stack.getItem()).getBlock().isFullBlock()) {
                return slot;
            }
        }
        return -1;
    }

    @Override
    public boolean solid(int x, int y, int z) {
        return mc.theWorld.getBlockState(new BlockPos(x, y, z)).getBlock().isFullBlock();
    }

    private static void hand(int slot) {
        mc.thePlayer.inventory.currentItem = slot;
        ((IAccessorPlayerControllerMP) mc.playerController).callSyncCurrentPlayItem();
    }

    private void swap() {
        hand(this.other);
        LockedInventory.swap(36 + this.blocks, this.other);
        this.swapBack = true;
    }

    private void back() {
        this.swapBack = false;
        LockedInventory.swap(36 + this.blocks, this.other);
        LockedInventory.close();
        hand(this.blocks);
        this.justBack = true;
    }

    private static double in(double value) {
        return Math.min(0.97, Math.max(0.03, value));
    }

    private void lay(int x, int y, int z, EnumFacing face, double cx, double cy, double cz) {
        ItemStack stack = mc.thePlayer.inventory.getStackInSlot(this.blocks);
        if (stack == null || !(stack.getItem() instanceof ItemBlock)) {
            this.giveUp("no blocks left");
            return;
        }
        BlockPos at = new BlockPos(x, y, z);
        PacketUtil.sendPacketNoEvent(new C0APacketAnimation());
        PacketUtil.sendPacketNoEvent(new C08PacketPlayerBlockPlacement(at, face.getIndex(), stack, (int) (cx * 16.0) / 16.0F,
                (int) (cy * 16.0) / 16.0F, (int) (cz * 16.0) / 16.0F));
        BlockPos laid = at.offset(face);
        mc.theWorld.setBlockState(laid, ((ItemBlock) stack.getItem()).getBlock().getDefaultState());
        if (this.swapBack || this.ghosts.contains(at)) {
            this.ghosts.add(laid);
        } else {
            this.ghosts.remove(laid);
        }
        this.placed++;
        this.laidNow = true;
    }

    private boolean look(double yaw, double pitch) {
        return RotationHelper.request(this, (float) yaw, (float) pitch, PRIORITY, RotationHelper.MOVE_LOOK, false, RotationHelper.NO_LIMIT,
                FULL_TURN) != null;
    }

    private void aimed(int x, int y, int z, EnumFacing face, double cx, double cy, double cz) {
        double dx = x + cx - mc.thePlayer.posX;
        double dy = y + cy - mc.thePlayer.posY - mc.thePlayer.getEyeHeight();
        double dz = z + cz - mc.thePlayer.posZ;
        if (this.look(-Math.toDegrees(Math.atan2(dx, dz)), -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz))))) {
            this.lay(x, y, z, face, cx, cy, cz);
        }
    }

    void tick() {
        if (this.stage == Stage.OFF) {
            return;
        }
        if (this.swapBack) {
            this.back();
        } else {
            this.justBack = false;
            this.hold.pump();
        }
        this.jump = false;
        this.sprint = false;
        this.forward = 0;
        if (this.pulled) {
            this.giveUp("the server put you back");
            return;
        }
        LockedInventory.tick();
        if (mc.currentScreen != null && this.stage != Stage.FLY) {
            return;
        }
        switch (this.stage) {
            case LOCK:
                if (LockedInventory.isLocked()) {
                    this.stage = Stage.STILL;
                    this.ticks = 0;
                } else if (++this.ticks > LOCK_WAIT) {
                    this.giveUp("the server does not answer inventory clicks, try again");
                }
                break;
            case STILL:
                boolean still = mc.thePlayer.onGround && Math.hypot(mc.thePlayer.motionX, mc.thePlayer.motionZ) < 0.005 && !LockedInventory.sprinting()
                        && !LockedInventory.sneaking();
                if (!MoveUtil.isForwardPressed()) {
                    this.ticks = 0;
                } else if (still) {
                    this.held = this.fly.bank.most > 0;
                    if (this.held) {
                        this.hold.begin(HeldArrivals.UNTIL_TOLD);
                        this.stage = Stage.SAVE;
                    } else {
                        this.begin();
                    }
                } else if (++this.ticks > STILL_WAIT) {
                    this.giveUp("stand on the ground to start");
                }
                break;
            case SAVE:
                if (!this.fly.bank.save()) {
                    this.begin();
                }
                break;
            case POST:
                this.post();
                break;
            case FLY:
                this.spend();
                this.go();
                break;
            default:
        }
    }

    private void begin() {
        double angle = Math.toRadians(way());
        double lookX = -Math.sin(angle);
        double lookZ = Math.cos(angle);
        this.alongX = Math.abs(lookX) > Math.abs(lookZ);
        int ahead = (this.alongX ? lookX : lookZ) > 0.0 ? 1 : -1;
        double along = this.alongX ? mc.thePlayer.posX : mc.thePlayer.posZ;
        double across = this.alongX ? mc.thePlayer.posZ : mc.thePlayer.posX;
        int lane = MathHelper.floor_double(across);
        this.floor = MathHelper.floor_double(mc.thePlayer.posY + 0.01) - 1;
        this.side = across - lane <= 0.5 ? 1 : -1;
        int cell = MathHelper.floor_double(along + 0.301 * ahead) + ahead;
        this.postX = this.alongX ? cell : lane + this.side;
        this.postZ = this.alongX ? lane + this.side : cell;
        this.roofX = this.alongX ? cell : lane;
        this.roofZ = this.alongX ? lane : cell;
        for (int y = 1; y <= 3; y++) {
            if (!mc.theWorld.isAirBlock(new BlockPos(this.postX, this.floor + y, this.postZ))
                    || !mc.theWorld.isAirBlock(new BlockPos(this.roofX, this.floor + y, this.roofZ))) {
                this.giveUp("needs two blocks of free space ahead, three high");
                return;
            }
        }
        if (!this.solid(this.postX, this.floor, this.postZ)) {
            this.giveUp("needs a full block of ground ahead of you on both sides: stand a step back from the edge");
            return;
        }
        this.placed = 0;
        this.counted = 0;
        this.warned = false;
        this.ghosts.clear();
        this.flight = null;
        this.delay = FIRST_LIFE;
        this.fromX = mc.thePlayer.posX;
        this.fromZ = mc.thePlayer.posZ;
        this.dir = this.alongX ? 90.0 * ahead : ahead > 0 ? 0.0 : 180.0;
        this.hold.begin(this.held ? HeldArrivals.UNTIL_TOLD : this.delay);
        this.stage = Stage.POST;
        this.ticks = 0;
        this.post();
    }

    private void top(int y, double across) {
        double along = in(this.alongX ? mc.thePlayer.posX - this.postX : mc.thePlayer.posZ - this.postZ);
        double beside = this.side > 0 ? across : 1.0 - across;
        this.aimed(this.postX, this.floor + y, this.postZ, EnumFacing.UP, this.alongX ? along : beside, 1.0, this.alongX ? beside : along);
    }

    private void post() {
        switch (this.ticks++) {
            case 0:
                this.swap();
                this.top(0, 0.3);
                break;
            case 1:
                this.top(1, 0.2);
                break;
            case 2:
                this.jump = true;
                break;
            case 3:
                this.top(2, 0.1);
                break;
            default:
                double along = in(this.alongX ? mc.thePlayer.posX - this.postX : mc.thePlayer.posZ - this.postZ);
                double face = this.side > 0 ? 0.0 : 1.0;
                EnumFacing toRoof = this.alongX ? this.side > 0 ? EnumFacing.NORTH : EnumFacing.SOUTH : this.side > 0 ? EnumFacing.WEST : EnumFacing.EAST;
                this.aimed(this.postX, this.floor + 3, this.postZ, toRoof, this.alongX ? along : face, 0.4, this.alongX ? face : along);
                this.stage = Stage.FLY;
        }
    }

    private static float way() {
        return MoveUtil.adjustYaw(mc.thePlayer.rotationYaw, MoveUtil.getForwardValue(), MoveUtil.getLeftValue());
    }

    private boolean landed() {
        BlockPos under = new BlockPos(mc.thePlayer.posX, this.floor, mc.thePlayer.posZ);
        return mc.thePlayer.onGround && !MoveUtil.isForwardPressed() && this.solid(under.getX(), under.getY(), under.getZ())
                && !this.ghosts.contains(under);
    }

    private boolean realEnd(int y) {
        double angle = Math.toRadians(this.dir);
        BlockPos last = null;
        for (double way = -0.9; way <= EDGE_AHEAD; way += 0.1) {
            BlockPos at = new BlockPos(mc.thePlayer.posX + Math.sin(angle) * way, y, mc.thePlayer.posZ + Math.cos(angle) * way);
            if (this.solid(at.getX(), at.getY(), at.getZ())) {
                last = at;
            } else if (last != null) {
                return !this.ghosts.contains(last);
            }
        }
        return false;
    }

    private double wall() {
        double x = Math.sin(Math.toRadians(this.dir));
        double z = Math.cos(Math.toRadians(this.dir));
        for (double far = 0.5; far <= FAR_ENOUGH; far += 0.25) {
            for (int side = -1; side <= 1; side++) {
                for (int up = 1; up <= 2; up++) {
                    BlockPos at = new BlockPos(mc.thePlayer.posX + x * far + z * 0.3 * side, this.floor + up, mc.thePlayer.posZ + z * far - x * 0.3 * side);
                    if (!this.ghosts.contains(at) && mc.theWorld.getBlockState(at).getBlock().getMaterial().blocksMovement()) {
                        return far;
                    }
                }
            }
        }
        return Double.MAX_VALUE;
    }

    private void go() {
        double x = mc.thePlayer.posX;
        double y = mc.thePlayer.posY;
        double z = mc.thePlayer.posZ;
        if (this.flight == null) {
            this.flight = new TunnelFlight(this, MathHelper.floor_double(x), this.floor, MathHelper.floor_double(z), this.roofX,
                    this.floor + 3, this.roofZ);
            this.placed = 0;
            this.lastY = y;
        }
        if (y - this.lastY >= -0.03125) {
            this.counted++;
        }
        this.lastY = y;
        if (y < this.floor + 0.7) {
            this.giveUp("fell out of the tunnel");
            return;
        }
        if (this.landed()) {
            this.giveUp(String.format("%.0f blocks", Math.hypot(x - this.fromX, z - this.fromZ)));
            return;
        }
        double wall = this.wall();
        if (wall < NEAR || wall < FAR_ENOUGH && mc.thePlayer.onGround) {
            this.giveUp("something is in the way");
            return;
        }
        if (this.counted > COUNTED_WARN && !this.warned) {
            this.warned = true;
            this.say("land now if this server throws players out for flying");
        }
        if (this.placed >= 6 && MoveUtil.isForwardPressed()) {
            double turn = MathHelper.wrapAngleTo180_double(-way() - this.dir);
            this.dir += Math.max(-this.fly.tunnelTurn.getValue(), Math.min(this.fly.tunnelTurn.getValue(), turn));
        }
        TunnelFlight.State state = new TunnelFlight.State();
        state.x = x;
        state.y = y;
        state.z = z;
        state.mx = mc.thePlayer.motionX;
        state.my = mc.thePlayer.motionY;
        state.mz = mc.thePlayer.motionZ;
        state.onGround = mc.thePlayer.onGround;
        state.sprint = mc.thePlayer.isSprinting();
        state.airSprint = mc.thePlayer.jumpMovementFactor > 0.021F;
        int t = this.ticks++;
        boolean walk = this.justBack || this.realEnd(this.floor) || this.realEnd(this.floor + 3);
        TunnelFlight.Step step = this.flight.next(state, this.dir, RotationHelper.serverYaw(), walk, 0.2 + t * 7 % 10 * 0.025);
        if (step == null) {
            this.giveUp("nothing left to stand on");
            return;
        }
        boolean ahead = Math.abs(MathHelper.wrapAngleTo180_double(step.yaw + this.dir)) < 0.01;
        double yaw = ahead ? -this.dir + (t % 5 - 2) * 0.09 : step.yaw;
        if (!this.look(yaw, step.pitch + (step.place ? 0.0 : t % 4 * 0.2))) {
            this.giveUp("another module needs the look");
            return;
        }
        this.forward = step.forward;
        this.jump = step.jump;
        this.sprint = step.sprint;
        if (step.place) {
            if (!this.ghosts.contains(new BlockPos(step.x, step.y, step.z)) && !LockedInventory.sprinting()) {
                this.jump = false;
                this.swap();
            }
            this.lay(step.x, step.y, step.z, EnumFacing.getFront(step.face), step.cx, step.cy, step.cz);
            int least = Math.max(150, LIFE - Math.max(0, Ping.own()));
// while everything waits anyway the blocks live as long as they like; afterwards the time gets shorter step by step
            if (this.placed > 4 && !this.held && this.delay > least) {
                this.delay = Math.max(least, this.delay - 45);
                this.hold.delay(this.delay);
            }
        }
    }

    private void spend() {
        this.fly.bank.spend();
        // what has waited comes in with the next tick that lets anything in, before this one sends something
        if (this.held && this.fly.bank.saved() < 1.0) {
            this.held = false;
            this.hold.delay(this.delay);
        }
    }

    boolean flying() {
        return this.stage == Stage.SAVE || this.stage == Stage.POST || this.stage == Stage.FLY;
    }

    void input() {
        // whoever runs up to the edge stands still from the first moment, not only once the server has answered
        if (this.stage == Stage.OFF || (this.stage == Stage.LOCK || this.stage == Stage.STILL) && !MoveUtil.isForwardPressed()) {
            return;
        }

        ((IAccessorEntityPlayerSP) mc.thePlayer).setSprintToggleTimer(0);
        mc.thePlayer.movementInput.moveForward = this.forward;
        mc.thePlayer.movementInput.moveStrafe = 0.0F;
        mc.thePlayer.movementInput.sneak = false;
        mc.thePlayer.movementInput.jump = this.jump;
    }

    void step() {
        if (this.stage == Stage.OFF) {
            return;
        }
        if (this.stage == Stage.STILL && !MoveUtil.isForwardPressed()) {
            return;
        }
        boolean sprint = this.stage == Stage.LOCK ? mc.thePlayer.isSprinting() && !LockedInventory.walks()
                : this.sprint && !mc.thePlayer.isCollidedHorizontally && mc.thePlayer.getFoodStats().getFoodLevel() > 6;
        if (sprint != mc.thePlayer.isSprinting()) {
            mc.thePlayer.setSprinting(sprint);
        }
    }

    void packet(PacketEvent event) {
        if (this.stage != Stage.OFF) {
            LockedInventory.packet(event);
        }
        if (event.getType() != atlas.event.types.EventType.RECEIVE) {
            return;
        }
        if (this.flying() && event.getPacket() instanceof S08PacketPlayerPosLook) {
            this.pulled = true;
        }
        this.hold.offer(event);
    }

    String suffix() {
        return this.stage == Stage.FLY ? "&cTunnel " + this.counted : this.stage == Stage.OFF ? "Tunnel" : "Tunnel ...";
    }
}
