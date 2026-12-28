package atlas.module.modules;

import atlas.Atlas;
import atlas.management.RotationHelper;
import atlas.mixin.IAccessorPlayerControllerMP;
import atlas.util.ChatUtil;
import atlas.util.ItemUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;

/**
 * FALL_PUSH on flat ground: three blocks under his own feet, off them to a side with ground, and on landing a jump the
 * way he wants to fly. Each round is one push; it stays within a few blocks of where it began.
 */
final class FallBuild {
    enum Stage { OFF, SETTLE, UP, DOWN, AGAIN }

    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final int PRIORITY = 5;
    private static final int HIGH = 3;
    private static final float FULL_TURN = 360.0F;
    /** How far a walking jump off three blocks goes. */
    private static final double LANDING = 3.2;
    private static final int LONGEST_STAGE = 60;

    private final Fly fly;
    private Stage stage = Stage.OFF;
    private int want;
    private int done;
    private int laid;
    private int ticks;
    private int slotBefore = -1;
    private double base;
    private float way;
    private float side;
    private boolean steers;
    private boolean aloft;
    private float forward;
    private boolean jump;
    private boolean sprint;

    FallBuild(Fly fly) {
        this.fly = fly;
    }

    boolean busy() {
        return this.stage != Stage.OFF;
    }

    private void say(String what) {
        ChatUtil.sendFormatted(String.format("%s%s: &e%s&r", Atlas.clientName, this.fly.getName(), what));
    }

    /** @return whether it builds; if not he collects by hand */
    void start(int rounds) {
        this.stage = Stage.OFF;
        if (rounds <= 0 || mc.thePlayer == null) {
            return;
        }
        if (blocks() < rounds * HIGH) {
            this.say("not enough blocks in the hotbar, " + rounds * HIGH + " are needed: jump down from three blocks yourself");
        } else if (!mc.thePlayer.onGround) {
            this.say("stand on the ground");
        } else if (mc.thePlayer.getHealth() <= rounds + 2) {
            this.say("too little health");
        } else {
            this.want = rounds;
            this.done = 0;
            this.way = mc.thePlayer.rotationYaw;
            this.slotBefore = mc.thePlayer.inventory.currentItem;
            this.next(Stage.SETTLE);
        }
    }

    void stop(String why) {
        if (this.stage == Stage.OFF) {
            return;
        }
        this.stage = Stage.OFF;
        this.steers = false;
        if (mc.thePlayer != null && this.slotBefore >= 0) {
            mc.thePlayer.inventory.currentItem = this.slotBefore;
        }
        this.slotBefore = -1;
        if (why != null) {
            this.say(why);
        }
    }

    private void next(Stage stage) {
        this.stage = stage;
        this.ticks = 0;
        this.aloft = false;
    }

    private static int slot() {
        for (int slot = 0; slot < 9; slot++) {
            if (ItemUtil.isBlock(mc.thePlayer.inventory.getStackInSlot(slot))) {
                return slot;
            }
        }
        return -1;
    }

    private static int blocks() {
        int count = 0;
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = mc.thePlayer.inventory.getStackInSlot(slot);
            count += ItemUtil.isBlock(stack) ? stack.stackSize : 0;
        }
        return count;
    }

    private static boolean free(double x, double low, double high, double z) {
        return mc.theWorld.getCollidingBoundingBoxes(mc.thePlayer, new AxisAlignedBB(x - 0.3, low, z - 0.3, x + 0.3, high, z + 0.3)).isEmpty();
    }

    /** Ground where a jump that way ends, and nothing in between. */
    private boolean lands(double x, double z, float yaw, double high) {
        double dx = -Math.sin(Math.toRadians(yaw));
        double dz = Math.cos(Math.toRadians(yaw));
        for (double far = 1.0; far <= LANDING + 0.8; far += 0.5) {
            if (!free(x + dx * far, this.base + (far < 2.0 ? high : 0.1), this.base + high + 3.0, z + dz * far)) {
                return false;
            }
        }
        for (double far = LANDING - 0.9; far <= LANDING + 0.9; far += 0.6) {
            if (free(x + dx * far, this.base - 0.6, this.base, z + dz * far)) {
                return false;
            }
        }
        return true;
    }

    private boolean look(float yaw, float pitch) {
        this.steers = RotationHelper.request(this, yaw, pitch, PRIORITY, RotationHelper.MOVE_LOOK, false, RotationHelper.NO_LIMIT, FULL_TURN) != null;
        return this.steers;
    }

    /** Start of every tick. */
    void tick() {
        this.steers = false;
        if (this.stage == Stage.OFF) {
            return;
        }
        if (mc.currentScreen != null || ++this.ticks > LONGEST_STAGE) {
            this.stop(mc.currentScreen != null ? "stopped" : "no room here");
            return;
        }
        boolean ground = mc.thePlayer.onGround;
        this.aloft |= !ground;
        this.forward = 0.0F;
        this.jump = false;
        this.sprint = false;
        // a little movement of the view, no two looks alike
        float shake = this.ticks % 2 == 0 ? 0.4F : 0.0F;
        if (this.stage == Stage.SETTLE) {
            this.look(this.way + 7.0F + shake, 89.0F - shake);
            if (ground && Math.hypot(mc.thePlayer.motionX, mc.thePlayer.motionZ) < 0.02 && this.ticks > 2) {
                this.base = mc.thePlayer.posY;
                this.laid = 0;
                if (!free(mc.thePlayer.posX, this.base + 0.1, this.base + HIGH + 3.1, mc.thePlayer.posZ)) {
                    this.stop("no room above");
                    return;
                }
                this.next(Stage.UP);
            }
        } else if (this.stage == Stage.UP) {
            this.look(this.way + 7.0F + shake, 89.0F - shake);
            if (this.laid < HIGH && mc.thePlayer.posY >= this.base + this.laid + 1.0 && !ground) {
                this.lay();
            }
            this.jump = ground && this.laid < HIGH;
            if (this.laid == HIGH && ground) {
                this.chooseSide();
            }
        }
        if (this.stage == Stage.DOWN) {
            if (this.aloft && ground) {
                this.next(Stage.AGAIN);
            } else {
                this.look(this.side + shake, 12.0F + shake);
                this.forward = 1.0F;
                this.jump = ground;
            }
        }
        if (this.stage == Stage.AGAIN) {
            if (this.aloft && ground) {
                if (++this.done >= this.want) {
                    this.stop(this.done + " pushes kept: run and jump off now");
                } else {
                    this.next(Stage.SETTLE);
                }
                return;
            }
            this.look(this.way + shake, 12.0F + shake);
            this.forward = 1.0F;
            this.sprint = true;
            this.jump = ground;
        }
    }

    /** Beside the blocks if the next jump has ground too: then they do not stand in his way in the end. Behind them the next jump only meets them again. */
    private void chooseSide() {
        for (float turn : new float[]{90.0F, -90.0F, 180.0F}) {
            float yaw = this.way + turn;
            double x = mc.thePlayer.posX - Math.sin(Math.toRadians(yaw)) * LANDING;
            double z = mc.thePlayer.posZ + Math.cos(Math.toRadians(yaw)) * LANDING;
            if (this.lands(mc.thePlayer.posX, mc.thePlayer.posZ, yaw, HIGH) && (turn == 180.0F || this.lands(x, z, this.way, 0.0))) {
                this.side = yaw;
                this.next(Stage.DOWN);
                return;
            }
        }
        this.stop("no ground around to jump down to");
    }

    private void lay() {
        int slot = slot();
        double pitch = Math.toRadians(RotationHelper.serverPitch());
        double yaw = Math.toRadians(RotationHelper.serverYaw());
        if (slot < 0) {
            this.stop("no blocks left");
            return;
        }
        if (RotationHelper.serverPitch() < 85.0F) {
            return;
        }
        Vec3 eye = mc.thePlayer.getPositionEyes(1.0F);
        double across = Math.cos(pitch) * 4.5;
        MovingObjectPosition over = mc.theWorld.rayTraceBlocks(eye, eye.addVector(-Math.sin(yaw) * across, -Math.sin(pitch) * 4.5, Math.cos(yaw) * across), false, false, true);
        if (over == null || over.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK || over.sideHit != EnumFacing.UP
                || MathHelper.floor_double(over.hitVec.yCoord + 0.01) != MathHelper.floor_double(this.base + this.laid + 0.01)) {
            return;
        }
        mc.thePlayer.inventory.currentItem = slot;
        ((IAccessorPlayerControllerMP) mc.playerController).callSyncCurrentPlayItem();
        if (mc.playerController.onPlayerRightClick(mc.thePlayer, mc.theWorld, mc.thePlayer.getHeldItem(), over.getBlockPos(), over.sideHit, over.hitVec)) {
            mc.thePlayer.swingItem();
            this.laid++;
        }
    }

    void input() {
        if (this.stage != Stage.OFF) {
            mc.thePlayer.movementInput.moveForward = this.steers ? this.forward : 0.0F;
            mc.thePlayer.movementInput.moveStrafe = 0.0F;
            mc.thePlayer.movementInput.sneak = false;
            mc.thePlayer.movementInput.jump = this.steers && this.jump;
        }
    }

    void step() {
        if (this.stage != Stage.OFF) {
            boolean run = this.sprint && !mc.thePlayer.isCollidedHorizontally && mc.thePlayer.getFoodStats().getFoodLevel() > 6;
            if (run != mc.thePlayer.isSprinting()) {
                mc.thePlayer.setSprinting(run);
            }
        }
    }

    String suffix() {
        return "building " + (this.done + 1) + "/" + this.want;
    }
}
