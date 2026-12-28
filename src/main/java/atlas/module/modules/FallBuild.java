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
 * FALL_PUSH on flat ground: three blocks under his own feet, down beside them, and on landing a jump the way he wants to
 * fly. Each round is one push.
 * Flying along the blocks he goes one block backwards each time: the last pile stands in front of him and keeps him in
 * place, so that the jump on landing is already the first of the next pile, and the piles are the run-up in the end.
 * In any other direction he jumps down to the side.
 */
final class FallBuild {
    enum Stage { OFF, SETTLE, UP, DOWN, AGAIN, SAVE, HOP }

    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final int PRIORITY = 5;
    /** Jumping off three blocks costs a heart, walking off four only half of one, but they take longer. */
    private static final int LOW = 3;
    private static final int TALL = 4;
    private static final int CHEAP_FROM = 5;
    private static final int MOST_EXTRA = 2;
    /** What each push adds to the fall that is counted on landing. */
    private static final double FALL_EACH = 1.36;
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
    private float strafe;
    /** Piles in a row: which way the row grows, and the middle of the pile he works on. */
    private boolean row;
    private int high = LOW;
    private int extra;
    private int backX;
    private int backZ;
    private double midX;
    private double midZ;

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
        this.way = mc.thePlayer.rotationYaw;
        int wanted = rounds;
        rounds = this.affordable(rounds, true);
        this.high = rounds >= CHEAP_FROM ? TALL : LOW;
        this.row = rounds > 0 && this.rowFits(rounds);
        if (!this.row) {
            this.high = LOW;
            rounds = this.affordable(rounds, false);
        }
        int healthy = rounds;
        rounds = Math.min(rounds, this.inTime(rounds));
        if (healthy <= 0) {
            this.say("too little health");
        } else if (rounds <= 0) {
            this.say("fall-max-hold is too short");
        } else if (blocks() < rounds * this.high) {
            this.say("not enough blocks in the hotbar, " + (rounds + 1) * this.high + " are needed: jump down from three blocks yourself");
        } else if (!mc.thePlayer.onGround) {
            this.say("stand on the ground");
        } else {
            if (rounds < wanted) {
                this.say("only " + rounds + (rounds < healthy ? " rounds: with more of them the first push would get too old" : " rounds: after more of them the landing would kill you"));
            }
            this.want = rounds;
            this.done = 0;
            this.extra = 0;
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

    private long roundMs() {
        return this.row ? this.high == TALL ? 2550L : 2200L : 3100L;
    }

    /** From the last landing until the first push is used: standing still, noticing it, running along the piles. */
    private long tailMs(int rounds) {
        return (8 + this.fly.bank.most) * 50L + 1000L + (this.row ? rounds * 200L : 0L);
    }

    /** How many rounds fit into the time that the first push may be kept. */
    private int inTime(int rounds) {
        while (rounds > 0 && (rounds - 1) * this.roundMs() + this.tailMs(rounds) > this.fly.pushHoldMs()) {
            rounds--;
        }
        return rounds;
    }

    /** The server did not see one landing and the jump after it together, so that push is missing: is there room, time and health for another? */
    private boolean oneMore() {
        long oldest = this.fly.oldestPush();
        if (this.fly.keptPushes() >= this.want || this.extra >= MOST_EXTRA || blocks() < 2 * this.high || mc.thePlayer.getHealth() < 6.0F
                || oldest > 0L && System.currentTimeMillis() - oldest + this.roundMs() + this.tailMs(this.want) > this.fly.pushHoldMs()
                || !this.room(this.midX + this.backX, this.midZ + this.backZ, this.base)) {
            return false;
        }
        this.extra++;
        return true;
    }

    private boolean room(double x, double z, double y) {
        return !free(x, y - 0.6, y, z) && free(x, y + 0.1, y + this.high + 3.1, z);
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

    /** Half a heart or a heart for each round, and the server adds up every fall of the flight. What heals meanwhile is not counted: it may be switched off. */
    private int affordable(int rounds, boolean inRow) {
        if (!this.fly.fallSafe.getValue()) {
            return rounds;
        }
        for (; rounds > 0; rounds--) {
            boolean tall = inRow && rounds >= CHEAP_FROM;
            double building = rounds * (tall ? 1.0 : 2.0);
            double landing = Math.ceil(rounds * FALL_EACH + (inRow ? tall ? TALL : LOW : 0) - 3.0);
            if (mc.thePlayer.getHealth() - building - (this.fly.landsInWater() ? 0.0 : Math.max(0.0, landing)) >= 3.0) {
                break;
            }
        }
        return rounds;
    }

    /** Flying nearly along the blocks, with ground behind for all piles and nothing above it. */
    private boolean rowFits(int rounds) {
        EnumFacing ahead = EnumFacing.fromAngle(this.way);
        if (Math.abs(MathHelper.wrapAngleTo180_float(this.way - ahead.getHorizontalIndex() * 90.0F)) > 20.0F || blocks() < (rounds + 1) * this.high) {
            return false;
        }
        this.backX = -ahead.getFrontOffsetX();
        this.backZ = -ahead.getFrontOffsetZ();
        this.midX = MathHelper.floor_double(mc.thePlayer.posX) + 0.5;
        this.midZ = MathHelper.floor_double(mc.thePlayer.posZ) + 0.5;
        double y = mc.thePlayer.posY;
        for (int pile = 0; pile <= rounds; pile++) {
            if (!this.room(this.midX + this.backX * pile, this.midZ + this.backZ * pile, y)) {
                return false;
            }
        }
        return true;
    }

    /** Keys that bring him to a place in the air: towards it while it is far, against his own movement once he is near. */
    private void steer(double x, double z, float yaw) {
        double wantX = MathHelper.clamp_double((x - mc.thePlayer.posX) * 0.3, -0.2, 0.2) - mc.thePlayer.motionX;
        double wantZ = MathHelper.clamp_double((z - mc.thePlayer.posZ) * 0.3, -0.2, 0.2) - mc.thePlayer.motionZ;
        double size = Math.hypot(wantX, wantZ);
        if (size < 0.02) {
            return;
        }
        double sin = Math.sin(Math.toRadians(yaw));
        double cos = Math.cos(Math.toRadians(yaw));
        double ahead = (wantZ * cos - wantX * sin) / size;
        double left = (wantX * cos + wantZ * sin) / size;
        this.forward = Math.abs(ahead) > 0.38 ? (float) Math.signum(ahead) : 0.0F;
        this.strafe = Math.abs(left) > 0.38 ? (float) Math.signum(left) : 0.0F;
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
        this.strafe = 0.0F;
        this.jump = false;
        this.sprint = false;
        // a little movement of the view, no two looks alike
        float shake = this.ticks % 2 == 0 ? 0.4F : 0.0F;
        if (this.stage == Stage.SETTLE) {
            this.look(this.way + 7.0F + shake, 89.0F - shake);
            if (ground && Math.hypot(mc.thePlayer.motionX, mc.thePlayer.motionZ) < 0.02 && this.ticks > 2) {
                this.base = mc.thePlayer.posY;
                this.laid = 0;
                if (!free(mc.thePlayer.posX, this.base + 0.1, this.base + this.high + 3.1, mc.thePlayer.posZ)) {
                    this.stop("no room above");
                    return;
                }
                this.next(Stage.UP);
            }
        } else if (this.stage == Stage.UP) {
            this.look(this.way + 7.0F + shake, 89.0F - shake);
            if (this.laid < this.high && mc.thePlayer.posY >= this.base + this.laid + 1.0 && !ground) {
                this.lay();
            }
            this.jump = ground && this.laid < this.high;
            if (this.row && !ground) {
                this.steer(this.midX, this.midZ, this.way + 7.0F + shake);
            }
            if (this.laid == this.high && ground) {
                if (!this.row) {
                    this.chooseSide();
                } else if (this.done >= this.want && !this.oneMore()) {
                    this.next(Stage.SAVE);
                } else {
                    this.midX += this.backX;
                    this.midZ += this.backZ;
                    this.next(Stage.HOP);
                }
            }
        }
        if (this.stage == Stage.HOP) {
            if (this.aloft && ground && mc.thePlayer.posY < this.base + 0.5) {
                // this jump is the first one of the next pile
                this.done++;
                this.next(Stage.UP);
                this.laid = 0;
                this.look(this.way + shake, 12.0F + shake);
                this.forward = 1.0F;
                this.sprint = true;
                this.jump = true;
            } else {
                this.look(this.way + shake, 12.0F + shake);
                // so far from the pile that the jump on landing does not reach it in its first tick: the server works out the
                // place by itself, and a wall that is touched takes the speed the push is made of
                this.steer(this.midX + this.backX * 0.2, this.midZ + this.backZ * 0.2, this.way + shake);
                this.jump = ground && this.high == LOW;
            }
            return;
        }
        if (this.stage == Stage.SAVE) {
            // a moment of standing still is what the flight is faster by
            boolean slow = Math.hypot(mc.thePlayer.motionX, mc.thePlayer.motionZ) < 0.02;
            if (this.ticks > 8 && (!slow || !this.fly.bank.save())) {
                this.stop(this.fly.keptPushes() + (this.row ? " pushes kept: run along the blocks and jump off now" : " pushes kept: run and jump off now"));
            }
            return;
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
                    this.next(Stage.SAVE);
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
            if (this.lands(mc.thePlayer.posX, mc.thePlayer.posZ, yaw, this.high) && (turn == 180.0F || this.lands(x, z, this.way, 0.0))) {
                // a little less than half a turn, so that he turns back the way he came: a full circle would end in a jump of 360 degrees
                this.side = turn == 180.0F ? yaw - 4.0F : yaw;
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
            mc.thePlayer.movementInput.moveStrafe = this.steers ? this.strafe : 0.0F;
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
