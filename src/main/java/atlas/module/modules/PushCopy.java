package atlas.module.modules;

import atlas.Atlas;
import atlas.event.types.EventType;
import atlas.events.PacketEvent;
import atlas.management.RotationHelper;
import atlas.mixin.IAccessorPlayerControllerMP;
import atlas.module.extra.HeldArrivals;
import atlas.util.ChatUtil;
import atlas.util.MoveUtil;
import atlas.util.PacketUtil;
import atlas.util.SilentTick;
import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemFireball;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;

final class PushCopy {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final int PRIORITY = 4;

    private static final double FAR = 1152.0;

    private static final float PITCH = 62.0F;

    private static final double HIGHEST = 14.0;
    private static final int AIM_MOST = 25;
    private static final int RISE = 5;
    private static final int PUSH_WAIT = 24;
    private static final int BACK_WAIT = 30;

    private static final double FALL_FIREBALL = 0.4;
    private static final double FALL_JUMP = 0.3;

    private static final float LANDING_COSTS = 12.0F;

    private enum Stage { OFF, AIM, JUMP, RISE, THROW, PUSH, FIRST_BACK, RUN, GLIDE, BACK_ONE, BACK_TWO, LAND }

    private final LongJump module;
    private final HeldArrivals hold = new HeldArrivals("JumpCopy", "LongJump", 15000L, "the pushes to come wait for their turn");
    private Stage stage = Stage.OFF;
    private boolean fireball;
    private int left;
    private int looked;
    private int copies;
    private int slotBefore = -1;
    private float way;
    private double fall;
    private double[] speed = new double[3];
    private double fromX;
    private double fromZ;
    private double fromY;

    PushCopy(LongJump module) {
        this.module = module;
    }

    private void say(String what) {
        ChatUtil.sendFormatted(String.format("%s%s: &e%s&r", Atlas.clientName, this.module.getName(), what));
    }

    private static int fireballSlot() {
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = mc.thePlayer.inventory.getStackInSlot(slot);
            if (stack != null && stack.getItem() instanceof ItemFireball) {
                return slot;
            }
        }
        return -1;
    }

    void start(boolean fireball) {
        this.fireball = fireball;
        this.copies = 0;
        this.looked = 0;
        this.fromY = mc.thePlayer.posY;
        this.way = MoveUtil.adjustYaw(mc.thePlayer.rotationYaw, MoveUtil.getForwardValue(), MoveUtil.getLeftValue());
        this.fall = fireball ? FALL_FIREBALL : FALL_JUMP;
        if (fireball && fireballSlot() < 0) {
            this.say("no fireball in the hotbar");
            this.module.setEnabled(false);
            return;
        }
        if (fireball && mc.thePlayer.getHealth() <= LANDING_COSTS && !mc.thePlayer.capabilities.isCreativeMode) {
            this.say("not with so little health: the landing may cost six hearts");
            this.module.setEnabled(false);
            return;
        }
        this.left = fireball ? AIM_MOST : 40;
        this.stage = fireball ? Stage.AIM : Stage.RUN;
    }

    boolean running() {
        return this.stage != Stage.OFF;
    }

    void end() {
        this.stage = Stage.OFF;
        SilentTick.clear();
        this.hold.end();
        if (this.slotBefore >= 0 && mc.thePlayer != null) {
            mc.thePlayer.inventory.currentItem = this.slotBefore;
        }
        this.slotBefore = -1;
    }

    void newWorld() {
        this.hold.forget();
        if (this.stage != Stage.OFF) {
            this.stage = Stage.OFF;
            this.module.setEnabled(false);
        }
    }

    private void over(String why) {
        if (why != null) {
            this.say(why);
        }
        this.module.setEnabled(false);
    }

    private static void far() {
        PacketUtil.sendPacketNoEvent(new C03PacketPlayer.C04PacketPlayerPosition(mc.thePlayer.posX + FAR, mc.thePlayer.posY, mc.thePlayer.posZ + FAR, false));
    }

    private static double[] now() {
        return new double[]{mc.thePlayer.motionX, mc.thePlayer.motionY, mc.thePlayer.motionZ};
    }

    private static void take(double[] speed) {
        mc.thePlayer.motionX = speed[0];
        mc.thePlayer.motionY = speed[1];
        mc.thePlayer.motionZ = speed[2];
        mc.thePlayer.onGround = false;
    }

    private static boolean nearGround() {
        double up = mc.thePlayer.motionY;
        double y = 0.0;
        for (int i = 0; i < 2; i++) {
            y += up;
            up = (up - 0.08) * 0.98;
        }
        AxisAlignedBB box = mc.thePlayer.getEntityBoundingBox();
        return y < 0.0 && !mc.theWorld.getCollidingBoundingBoxes(mc.thePlayer, box.addCoord(0.0, y, 0.0)).isEmpty();
    }

    private static double rise(double up) {
        double sum = 0.0;
        for (double v = up; v > 0.0; v = (v - 0.08) * 0.98) {
            sum += v;
        }
        return sum;
    }

    private boolean tooHigh(double up) {
        return mc.thePlayer.posY - this.fromY + 2.0 * rise(up) - 1.0 > HIGHEST;
    }

    void tick() {
        double[] push;
        switch (this.stage) {
            case AIM:
                this.look();
                boolean there = Math.abs(MathHelper.wrapAngleTo180_float(RotationHelper.serverYaw() - this.way - 180.0F)) < 2.0F
                        && Math.abs(RotationHelper.serverPitch() - PITCH) < 2.0F;
                this.looked = there ? this.looked + 1 : 0;
                if (this.looked >= 2 && mc.thePlayer.onGround) {
                    this.stage = Stage.JUMP;
                } else if (--this.left <= 0) {
                    this.over("could not turn round, or not on the ground");
                }
                break;
            case JUMP:
                this.look();
                this.stage = Stage.RISE;
                this.left = RISE;
                break;
            case RISE:
                this.look();
                if (--this.left == 0) {
                    SilentTick.ask();
                    this.stage = Stage.THROW;
                }
                break;
            case THROW:
                this.fire();
                break;
            case PUSH:
                if (this.hold.hasPush() && this.tooHigh(this.hold.pushUp())) {
                    this.letGo();
                    break;
                }
                SilentTick.ask();
                if (this.hold.hasPush()) {
                    far();
                    this.left = BACK_WAIT;
                    this.stage = Stage.FIRST_BACK;
                } else if (--this.left <= 0) {
                    this.say("no push came");
                    this.letGo();
                }
                break;
            case FIRST_BACK:
                SilentTick.ask();
                push = this.hold.throughPullBack();
                if (push != null) {
                    if (push.length == 3) {
                        this.speed = push;
                    }
                    take(this.speed);
                    this.stage = Stage.GLIDE;
                } else {
                    this.lateAnswer();
                }
                break;
            case RUN:
                this.run();
                break;
            case GLIDE:
                this.glide();
                break;
            case BACK_ONE:
                this.backOne();
                break;
            case BACK_TWO:
                SilentTick.ask();
                push = this.hold.throughPullBack();
                if (push != null) {
                    take(push.length == 3 ? push : this.speed);
                    this.stage = Stage.GLIDE;
                } else {
                    this.lateAnswer();
                }
                break;
            case LAND:
                if (this.left >= 0 && this.left-- == 0) {
                    this.handBack();
                }
                if (mc.thePlayer.onGround || mc.thePlayer.isInWater()) {
                    this.over(String.format("%.0f blocks", Math.hypot(mc.thePlayer.posX - this.fromX, mc.thePlayer.posZ - this.fromZ)));
                }
                break;
            default:
        }
    }

    private void letGo() {
        SilentTick.clear();
        this.hold.end();
        this.left = 1;
        this.stage = Stage.LAND;
    }

    private void handBack() {
        if (this.slotBefore >= 0) {
            mc.thePlayer.inventory.currentItem = this.slotBefore;
            this.slotBefore = -1;
        }
    }

    private void lateAnswer() {
        if (--this.left <= 0) {
            this.over("the server did not put you back: not Grim, or its settings are others");
        }
    }

    private void look() {
        RotationHelper.request(this, this.way + 180.0F, PITCH, PRIORITY, RotationHelper.MOVE_FIX, false, 40.0F);
    }

    private void fire() {
        int slot = fireballSlot();
        if (slot < 0) {
            this.over("no fireball in the hotbar");
            return;
        }
        this.slotBefore = mc.thePlayer.inventory.currentItem;
        mc.thePlayer.inventory.currentItem = slot;
        ((IAccessorPlayerControllerMP) mc.playerController).callSyncCurrentPlayItem();
        mc.playerController.sendUseItem(mc.thePlayer, mc.theWorld, mc.thePlayer.getHeldItem());
        this.hold.begin(HeldArrivals.UNTIL_TOLD);
        this.from();
        this.left = PUSH_WAIT;
        SilentTick.ask();
        this.stage = Stage.PUSH;
    }

    private void from() {
        this.fromX = mc.thePlayer.posX;
        this.fromZ = mc.thePlayer.posZ;
    }

    private void run() {
        if (this.looked == 1) {
            this.speed = now();
            this.hold.begin(HeldArrivals.UNTIL_TOLD);
            far();
            this.left = BACK_WAIT;
            this.looked = 0;
            SilentTick.ask();
            this.stage = Stage.BACK_ONE;
        } else if (mc.thePlayer.onGround && mc.thePlayer.isSprinting()) {
            this.from();
            this.looked = 1;
        } else if (--this.left <= 0) {
            this.over("run and switch it on");
        }
    }

    private void glide() {
        this.handBack();
        if (mc.thePlayer.onGround) {
            this.hold.end();
            this.stage = Stage.LAND;
            return;
        }
        if (mc.thePlayer.motionY > -this.fall) {
            return;
        }

        this.hold.onePush();
        this.hold.end();
        this.copies++;
        this.left = -1;
        this.stage = this.copies >= this.module.copies.getValue() ? Stage.LAND : Stage.BACK_ONE;
    }

    private void backOne() {
        if (this.left < 0) {
            if (mc.thePlayer.onGround || nearGround() || this.tooHigh(mc.thePlayer.motionY)) {
                this.stage = Stage.LAND;
                return;
            }
            this.speed = now();
            this.hold.begin(HeldArrivals.UNTIL_TOLD);
            far();
            this.left = BACK_WAIT;
            SilentTick.ask();
            return;
        }
        SilentTick.ask();
        if (this.hold.throughPullBack() != null) {
            take(this.speed);
            far();
            this.left = BACK_WAIT;
            this.stage = Stage.BACK_TWO;
        } else {
            this.lateAnswer();
        }
    }

    void input() {
        if (this.stage == Stage.OFF) {
            return;
        }
        if (this.stage.ordinal() < Stage.RUN.ordinal()) {
            mc.thePlayer.movementInput.moveForward = 0.0F;
            mc.thePlayer.movementInput.moveStrafe = 0.0F;
        }
        mc.thePlayer.movementInput.jump = this.stage == Stage.RISE && this.left == RISE || this.stage == Stage.RUN && this.looked == 1;
    }

    void packet(PacketEvent event) {
        if (event.getType() == EventType.RECEIVE) {
            this.hold.offer(event);
        }
    }
}
