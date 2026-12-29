package atlas.module.modules;

import atlas.Atlas;
import atlas.events.StrafeEvent;
import atlas.util.ChatUtil;
import atlas.util.LeapPlan;
import atlas.util.MoveUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.util.BlockPos;

/**
 * A flight that nothing has to push. Some anticheats compare each step with the one before it and forgive a single step that does
 * not fit. So the speed is set in single steps, a few ticks apart, and everything in between is an ordinary jump.
 */
final class OmniLeap {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final double LOOK_AHEAD = 24.0;
    /** One running step is 0.28 blocks. */
    private static final double AT_EDGE = 0.45;
    private static final int LONGEST_RUN = 120;

    /** Tried: five minutes are enough after a leap without a jump in the air, nine are not after one with it. */
    private static final long REMEMBERS_MS = 5L * 60L * 1000L;
    private long lastLeap = -1L;
    private boolean lastLifted;

    private enum Stage { OFF, RUN, AIR }

    private final Fly fly;
    private final LeapPlan plan = new LeapPlan();
    private Stage stage = Stage.OFF;
    private int ticks;
    private boolean jump;
    private boolean edgeSeen;
    private double startY;
    private double fromX;
    private double fromZ;

    OmniLeap(Fly fly) {
        this.fly = fly;
    }

    void start() {
        this.stage = Stage.RUN;
        this.ticks = 0;
        this.jump = false;
        this.edgeSeen = false;
        long since = System.currentTimeMillis() - this.lastLeap;
        if (this.lastLeap >= 0L && (this.lastLifted || since < REMEMBERS_MS)) {
            ChatUtil.sendFormatted(String.format("%s%s: &elast leap %d minutes ago, Omni still remembers it and will probably put you back&r", Atlas.clientName,
                    this.fly.getName(), since / 60000L));
        }
    }

    void joined() {
        this.lastLeap = -1L;
    }

    void stop() {
        this.stage = Stage.OFF;
    }

    boolean running() {
        return this.stage != Stage.OFF;
    }

    private void over(String why) {
        this.stage = Stage.OFF;
        ChatUtil.sendFormatted(String.format("%s%s: &e%s&r", Atlas.clientName, this.fly.getName(), why));
        this.fly.setEnabled(false);
    }

    void pulled() {
        if (this.stage != Stage.OFF) {
            this.over("the server put you back");
        }
    }

    static double edge() {
        double way = Math.toRadians(mc.thePlayer.rotationYaw);
        for (double far = 0.0; far <= LOOK_AHEAD; far += 0.1) {
            double x = mc.thePlayer.posX - Math.sin(way) * far;
            double z = mc.thePlayer.posZ + Math.cos(way) * far;
            boolean ground = false;
            for (int down = 1; down <= 3 && !ground; down++) {
                ground = !mc.theWorld.isAirBlock(new BlockPos(x, mc.thePlayer.posY - down + 0.01, z));
            }
            if (!ground) {
                return far;
            }
        }
        return -1.0;
    }

    /** Start of a tick. */
    void tick() {
        this.jump = false;
        if (this.stage == Stage.OFF) {
            return;
        }
        this.ticks++;
        if (this.stage == Stage.RUN) {
            if (this.ticks > LONGEST_RUN) {
                this.over("could not get to the edge");
            } else if (mc.thePlayer.onGround) {
                double edge = edge();
                this.edgeSeen |= edge >= 0.0;
                this.jump = mc.thePlayer.isSprinting() && (edge < 0.0 && !this.edgeSeen || edge >= 0.0 && edge <= AT_EDGE);
                if (this.jump) {
                    this.stage = Stage.AIR;
                    this.lastLeap = System.currentTimeMillis();
                    this.lastLifted = this.fly.leapLifts.getValue() > 0;
                    this.ticks = 0;
                    this.startY = mc.thePlayer.posY;
                    this.fromX = mc.thePlayer.posX;
                    this.fromZ = mc.thePlayer.posZ;
                    this.plan.begin(this.fly.leapSpeed.getValue(), this.fly.leapEvery.getValue(), this.fly.leapBoosts.getValue(), this.fly.leapLift.getValue(),
                            this.fly.leapLifts.getValue());
                }
            }
        } else if (this.ticks > 2 && mc.thePlayer.onGround) {
            this.over(String.format("%.0f blocks", Math.hypot(mc.thePlayer.posX - this.fromX, mc.thePlayer.posZ - this.fromZ)));
        } else if (mc.thePlayer.isInWater() || this.ticks > 300) {
            this.stage = Stage.OFF;
            this.fly.setEnabled(false);
        }
    }

    void input() {
        if (this.stage == Stage.OFF) {
            return;
        }
        // he steers with the mouse; keys to the side and sneaking do not fit to the plan
        mc.thePlayer.movementInput.moveForward = mc.gameSettings.keyBindBack.isKeyDown() && mc.currentScreen == null ? 0.0F : 1.0F;
        mc.thePlayer.movementInput.moveStrafe = 0.0F;
        mc.thePlayer.movementInput.jump = this.jump;
        mc.thePlayer.movementInput.sneak = false;
    }

    void step() {
        if (this.stage == Stage.RUN && mc.thePlayer.movementInput.moveForward > 0.0F && !mc.thePlayer.isCollidedHorizontally
                && mc.thePlayer.getFoodStats().getFoodLevel() > 6 && !mc.thePlayer.isSprinting()) {
            mc.thePlayer.setSprinting(true);
        }
    }

    void strafe(StrafeEvent event) {
        if (this.stage != Stage.AIR || mc.thePlayer.onGround) {
            return;
        }
        double[] go = this.plan.next(mc.thePlayer.posY, mc.thePlayer.motionY, this.startY);
        if (go != null && !mc.gameSettings.keyBindBack.isKeyDown()) {
            LimitHop.go(event, Math.toRadians(mc.thePlayer.rotationYaw), go[0], go[1]);
        }
    }

    String suffix() {
        return "Leap" + (MoveUtil.isForwardPressed() || this.stage == Stage.OFF ? "" : " ...");
    }
}
