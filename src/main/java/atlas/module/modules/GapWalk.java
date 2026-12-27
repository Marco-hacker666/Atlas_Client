package atlas.module.modules;

import atlas.Atlas;
import atlas.event.types.EventType;
import atlas.events.PacketEvent;
import atlas.management.RotationHelper;
import atlas.mixin.IAccessorPlayerControllerMP;
import atlas.module.extra.HeldArrivals;
import atlas.util.ChatUtil;
import atlas.util.ItemUtil;
import atlas.util.MoveUtil;
import atlas.util.PacketUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.client.C0APacketAnimation;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MathHelper;

final class GapWalk {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final int PRIORITY = 5;
    private static final int BLOCKS = 7;
    private static final int WIDEST = 10;
    private static final int NARROWEST = 4;
    private static final long LATE = 1500L;
    private static final double OFF_AXIS = 0.7;

    private static final double PAST = 1.004;

    private static final float FULL_TURN = 360.0F;

    private final Fly fly;
    private final HeldArrivals hold = new HeldArrivals("FlyGap", "Fly", LATE, "the blocks over the gap stand until you are across");
    private final java.util.Random random = new java.util.Random();
    private boolean on;
    private boolean crossing;
    private boolean leapt;
    private int laid;
    private int ticks;
    private int slotBefore = -1;
    private int stock;
    private BlockPos last;
    private EnumFacing ahead = EnumFacing.SOUTH;
    private int forward;
    private boolean sprint;
    private boolean jump;
    private boolean steers;
    private String told = "";
    private volatile boolean pulled;

    GapWalk(Fly fly) {
        this.fly = fly;
    }

    private void say(String what) {
        if (!what.equals(this.told)) {
            this.told = what;
            ChatUtil.sendFormatted(String.format("%s%s: &e%s&r", Atlas.clientName, this.fly.getName(), what));
        }
    }

    void start() {
        this.on = true;
        this.told = "";
        this.pulled = false;
        if (single() < 0) {
            this.say("INTAVE_GAP needs one block by itself in a hotbar slot, and a stack in another");
        }
    }

    void stop() {
        this.on = false;
        this.over();
    }

    void newWorld() {
        this.hold.forget();
        this.crossing = false;
        this.steers = false;
        this.slotBefore = -1;
    }

    private void over() {
        this.steers = false;
        if (this.crossing) {
            this.crossing = false;
            this.hold.end();
        }
        if (this.slotBefore >= 0 && mc.thePlayer != null) {
            mc.thePlayer.inventory.currentItem = this.slotBefore;
        }
        this.slotBefore = -1;
    }

    private static int single() {
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = mc.thePlayer.inventory.getStackInSlot(slot);
            if (ItemUtil.isBlock(stack) && stack.stackSize == 1) {
                return slot;
            }
        }
        return -1;
    }

    private static int stack() {
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = mc.thePlayer.inventory.getStackInSlot(slot);
            if (ItemUtil.isBlock(stack) && stack.stackSize > 1) {
                return slot;
            }
        }
        return -1;
    }

    private static boolean solid(BlockPos pos) {
        return mc.theWorld.getBlockState(pos).getBlock().isFullBlock();
    }

    private static void hand(int slot) {
        mc.thePlayer.inventory.currentItem = slot;
        ((IAccessorPlayerControllerMP) mc.playerController).callSyncCurrentPlayItem();
    }

    private static float way() {
        return MoveUtil.adjustYaw(mc.thePlayer.rotationYaw, MoveUtil.getForwardValue(), MoveUtil.getLeftValue());
    }

    private int width(BlockPos edge) {
        for (int far = 1; far <= WIDEST + 1; far++) {
            for (int down = 0; down <= 3; down++) {
                if (!mc.theWorld.isAirBlock(edge.offset(this.ahead, far).down(down))) {
                    return far - 1;
                }
            }
        }
        return -1;
    }

    void tick() {
        this.steers = false;
        this.hold.pump();
        if (this.pulled) {
            this.pulled = false;
            if (this.crossing) {
                this.say("the server put you back");
                this.over();
            }
        }
        if (!this.on || mc.currentScreen != null && !this.crossing) {
            return;
        }
        if (!this.crossing && !this.begin()) {
            return;
        }
        this.cross();
    }

    private boolean begin() {
        if (!mc.thePlayer.onGround || !mc.thePlayer.isSprinting() || !MoveUtil.isForwardPressed()) {
            return false;
        }
        float way = way();
        this.ahead = EnumFacing.getHorizontal(MathHelper.floor_double(way / 90.0 + 0.5) & 3);
        float off = MathHelper.wrapAngleTo180_float(way - this.ahead.getHorizontalIndex() * 90.0F);
        BlockPos under = new BlockPos(mc.thePlayer.posX, mc.thePlayer.posY - 0.01, mc.thePlayer.posZ);
        if (Math.abs(off) > 20.0F || !solid(under) || !mc.theWorld.isAirBlock(under.offset(this.ahead))) {
            return false;
        }
        int width = this.width(under);
        if (width >= 0 && width < NARROWEST) {
            return false;
        }
        if (width < 0) {
            this.say("no ground within " + WIDEST + " blocks");
            return false;
        }
        int one = single();
        this.stock = stack();
        if (one < 0 || this.stock < 0) {
            this.say("INTAVE_GAP needs one block by itself in a hotbar slot, and a stack in another");
            return false;
        }
        this.slotBefore = mc.thePlayer.inventory.currentItem;
        hand(one);
        this.last = under;
        this.laid = 0;
        this.ticks = 0;
        this.leapt = false;
        this.told = "";
        this.crossing = true;
        this.hold.begin(LATE);
        return true;
    }

    private double past() {
        double along = this.ahead.getAxis() == EnumFacing.Axis.X ? mc.thePlayer.posX - this.last.getX() : mc.thePlayer.posZ - this.last.getZ();
        return this.ahead.getAxisDirection() == EnumFacing.AxisDirection.POSITIVE ? along : 1.0 - along;
    }

    private void cross() {
        this.ticks++;
        if (this.leapt && mc.thePlayer.onGround || this.ticks > 160 || mc.thePlayer.posY < this.last.getY() - 4 || !MoveUtil.isForwardPressed()) {
            this.over();
            return;
        }
        double base = this.ahead.getHorizontalIndex() * 90.0 - OFF_AXIS;
        double yaw = base + (this.ticks % 2 == 0 ? 1.0 : -1.0) * (2.6 + this.random.nextDouble() * 0.6);
        double pitch = 8.0 + this.random.nextDouble() * 3.0;
        this.forward = 1;
        this.sprint = true;
        this.jump = false;
        if (!this.leapt && this.laid < BLOCKS && this.past() > PAST) {
            this.lay();
            return;
        }
        if (!this.leapt && this.laid == BLOCKS && mc.thePlayer.onGround && this.past() > 0.94) {
            this.jump = true;
            this.leapt = true;
        }
        this.look(yaw, pitch);
    }

    private boolean look(double yaw, double pitch) {
        this.steers = RotationHelper.request(this, (float) yaw, (float) pitch, PRIORITY, RotationHelper.MOVE_LOOK, false, RotationHelper.NO_LIMIT,
                FULL_TURN) != null;
        return this.steers;
    }

    private void lay() {
        double beside = this.ahead.getAxis() == EnumFacing.Axis.X ? mc.thePlayer.posZ - this.last.getZ() : mc.thePlayer.posX - this.last.getX();
        beside = Math.min(0.97, Math.max(0.03, beside));
        double front = this.ahead.getAxisDirection() == EnumFacing.AxisDirection.POSITIVE ? 1.0 : 0.0;
        double cx = this.ahead.getAxis() == EnumFacing.Axis.X ? front : beside;
        double cz = this.ahead.getAxis() == EnumFacing.Axis.X ? beside : front;
        double cy = 0.3 + this.random.nextDouble() * 0.4;
        double dx = this.last.getX() + cx - mc.thePlayer.posX;
        double dy = this.last.getY() + cy - mc.thePlayer.posY - mc.thePlayer.getEyeHeight();
        double dz = this.last.getZ() + cz - mc.thePlayer.posZ;
        if (!this.look(-Math.toDegrees(Math.atan2(dx, dz)), -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz))))) {
            return;
        }
        ItemStack stack = mc.thePlayer.inventory.getStackInSlot(this.stock);
        if (stack == null || !(stack.getItem() instanceof ItemBlock)) {
            this.over();
            return;
        }
        if (this.laid == 0) {
            mc.thePlayer.dropOneItem(false);
        } else if (mc.thePlayer.inventory.currentItem != this.stock) {
            hand(this.stock);
        }
        PacketUtil.sendPacketNoEvent(new C0APacketAnimation());
        PacketUtil.sendPacketNoEvent(new C08PacketPlayerBlockPlacement(this.last, this.ahead.getIndex(), stack, (int) (cx * 16.0) / 16.0F,
                (int) (cy * 16.0) / 16.0F, (int) (cz * 16.0) / 16.0F));
        this.last = this.last.offset(this.ahead);
        mc.theWorld.setBlockState(this.last, ((ItemBlock) stack.getItem()).getBlock().getDefaultState());
        this.laid++;
        this.forward = -1;
        this.sprint = false;
    }

    void input() {
        if (this.steers) {
            mc.thePlayer.movementInput.moveForward = this.forward;
            mc.thePlayer.movementInput.moveStrafe = 0.0F;
            mc.thePlayer.movementInput.sneak = false;
            mc.thePlayer.movementInput.jump = this.jump;
        }
    }

    void step() {
        if (this.steers) {
            boolean sprint = this.sprint && !mc.thePlayer.isCollidedHorizontally && mc.thePlayer.getFoodStats().getFoodLevel() > 6;
            if (sprint != mc.thePlayer.isSprinting()) {
                mc.thePlayer.setSprinting(sprint);
            }
        }
    }

    void packet(PacketEvent event) {
        if (event.getType() != EventType.RECEIVE) {
            return;
        }
        if (this.crossing && event.getPacket() instanceof S08PacketPlayerPosLook) {
            this.pulled = true;
        }
        this.hold.offer(event);
    }

    boolean isCrossing() {
        return this.crossing;
    }

    String suffix() {
        return this.crossing ? "&cGap " + this.laid : "Gap";
    }
}
