package atlas.module.modules;

import atlas.Atlas;
import atlas.events.PacketEvent;
import atlas.events.StrafeEvent;
import atlas.util.ChatUtil;
import atlas.util.MoveUtil;
import atlas.util.RoofExit;
import net.minecraft.client.Minecraft;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;

/**
 * NoCheatPlus: runs out from under a roof, and the step that leaves it is as long as the speed he sets. The server takes that speed
 * for a push that he has got, so the jump goes on with it.
 */
final class NcpLeap {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final int LONGEST_RUN = 120;
    private static final int LONGEST_WAIT = 40;
    /** From the middle of a block until his head is out from under it. */
    private static final double OUT = 0.8;
    private static final double JUMP = 0.42;

    private enum Stage { OFF, LAND, BUILD, RUN, AIR }

    private final Fly fly;
    private final LeapBuild build = new LeapBuild(false);
    private final RoofExit exit = new RoofExit();
    private Stage stage = Stage.OFF;
    private int ticks;
    private boolean jump;
    private boolean first;
    private boolean covered;
    private double lastX;
    private double lastY;
    private double lastZ;
    private double fromX;
    private double fromZ;

    NcpLeap(Fly fly) {
        this.fly = fly;
    }

    void start() {
        this.next(Stage.LAND);
        this.begin();
    }

    /** As soon as he stands on the ground. */
    private void begin() {
        if (!mc.thePlayer.onGround) {
            if (this.ticks > LONGEST_WAIT) {
                this.over("stand on the ground");
            }
            return;
        }
        this.exit.reset();
        this.next(Stage.RUN);
        this.remember();
        if (this.covered) {
            return;
        }
        if (!this.fly.roofBuild.getValue()) {
            this.over("stand under something two blocks high: a tree, a bridge, a doorway");
            return;
        }
        BlockPos stand = this.place();
        if (stand == null) {
            this.over("take one step back from the edge");
        } else if (this.build.roof(stand, EnumFacing.fromAngle(mc.thePlayer.rotationYaw))) {
            this.next(Stage.BUILD);
        } else {
            this.over(this.build.failed());
        }
    }

    /** Where he stands, or one block behind: he must still be on the ground when he comes out from under the roof. */
    private BlockPos place() {
        BlockPos feet = LeapBuild.feet();
        BlockPos behind = feet.offset(EnumFacing.fromAngle(mc.thePlayer.rotationYaw).getOpposite());
        return this.reaches(feet) ? feet : this.reaches(behind) && !mc.theWorld.isAirBlock(behind.down()) && mc.theWorld.isAirBlock(behind)
                && mc.theWorld.isAirBlock(behind.up()) ? behind : null;
    }

    private boolean reaches(BlockPos stand) {
        double way = Math.toRadians(mc.thePlayer.rotationYaw);
        double out = OUT / Math.max(Math.abs(Math.sin(way)), Math.abs(Math.cos(way))) + 0.05;
        return !mc.theWorld.isAirBlock(new BlockPos(stand.getX() + 0.5 - Math.sin(way) * out, mc.thePlayer.posY - 0.5, stand.getZ() + 0.5 + Math.cos(way) * out));
    }

    private void next(Stage stage) {
        this.stage = stage;
        this.ticks = 0;
        this.jump = false;
    }

    void stop() {
        this.stage = Stage.OFF;
        this.build.stop();
    }

    void newWorld() {
        this.stage = Stage.OFF;
        this.build.newWorld();
    }

    void packet(PacketEvent event) {
        this.build.packet(event);
    }

    boolean running() {
        return this.stage != Stage.OFF;
    }

    /** His clicks would go to the wrong place while it places blocks. */
    boolean building() {
        return this.stage == Stage.BUILD;
    }

    private void over(String why) {
        this.stop();
        ChatUtil.sendFormatted(String.format("%s%s: &e%s&r", Atlas.clientName, this.fly.getName(), why));
        this.fly.setEnabled(false);
    }

    void pulled() {
        if (this.stage != Stage.OFF) {
            this.over("the server put you back, its NoCheatPlus may be older or newer than 2022");
        }
    }

    /** What NoCheatPlus means by somebody whose head is under something. */
    static boolean under(double up) {
        AxisAlignedBB box = mc.thePlayer.getEntityBoundingBox();
        return !mc.theWorld.getCollidingBoundingBoxes(mc.thePlayer, new AxisAlignedBB(box.minX, box.maxY, box.minZ, box.maxX, box.maxY + RoofExit.margin(box.maxY, up)
                + 1.0E-3, box.maxZ)).isEmpty();
    }

    private void remember() {
        this.lastX = mc.thePlayer.posX;
        this.lastY = mc.thePlayer.posY;
        this.lastZ = mc.thePlayer.posZ;
        this.covered = under(0.0);
    }

    /** Start of a tick. */
    void tick() {
        this.jump = false;
        if (this.stage == Stage.OFF) {
            return;
        }
        this.ticks++;
        if (this.stage == Stage.LAND) {
            this.begin();
            return;
        }
        if (this.stage != Stage.AIR) {
            this.exit.moved(this.covered, mc.thePlayer.posX - this.lastX, mc.thePlayer.posY - this.lastY, mc.thePlayer.posZ - this.lastZ);
            this.remember();
        } else {
            if (this.ticks > 1) {
                this.exit.went(Math.hypot(mc.thePlayer.posX - this.lastX, mc.thePlayer.posZ - this.lastZ));
            }
            this.lastX = mc.thePlayer.posX;
            this.lastZ = mc.thePlayer.posZ;
        }
        switch (this.stage) {
            case BUILD:
                this.build.tick();
                if (this.build.failed() != null) {
                    this.over(this.build.failed());
                } else if (this.build.done()) {
                    this.next(Stage.RUN);
                }
                break;
            case RUN:
                if (this.exit.ready() && !under(JUMP)) {
                    if (!mc.thePlayer.onGround) {
                        this.over("the ground has to go on for one block behind the roof");
                        return;
                    }
                    this.next(Stage.AIR);
                    this.jump = this.first = true;
                    this.fromX = mc.thePlayer.posX;
                    this.fromZ = mc.thePlayer.posZ;
                } else if (this.ticks > LONGEST_RUN) {
                    this.over("no way out from under the roof in this direction");
                }
                break;
            default:
                if (this.ticks > 2 && mc.thePlayer.onGround) {
                    if (mc.gameSettings.keyBindJump.isKeyDown() && mc.currentScreen == null && !mc.gameSettings.keyBindBack.isKeyDown()) {
                        // what is left of the speed is good for another jump
                        this.jump = true;
                        return;
                    }
                    mc.thePlayer.motionX = 0.0;
                    mc.thePlayer.motionZ = 0.0;
                    this.over(String.format("%.0f blocks", Math.hypot(mc.thePlayer.posX - this.fromX, mc.thePlayer.posZ - this.fromZ)));
                } else if (mc.thePlayer.isInWater() || mc.thePlayer.isInLava() || this.ticks > 300) {
                    this.stop();
                    this.fly.setEnabled(false);
                }
        }
    }

    void input() {
        if (this.stage == Stage.OFF) {
            return;
        }
        if (this.stage == Stage.BUILD) {
            this.build.input();
            return;
        }
        if (this.stage == Stage.LAND) {
            mc.thePlayer.movementInput.moveForward = 0.0F;
            mc.thePlayer.movementInput.moveStrafe = 0.0F;
        } else if (this.stage == Stage.RUN) {
            mc.thePlayer.movementInput.moveForward = 1.0F;
            mc.thePlayer.movementInput.moveStrafe = 0.0F;
        }
        mc.thePlayer.movementInput.sneak = false;
        mc.thePlayer.movementInput.jump = this.jump;
    }

    void step() {
        if (this.stage == Stage.RUN && !mc.thePlayer.isCollidedHorizontally && mc.thePlayer.getFoodStats().getFoodLevel() > 6 && !mc.thePlayer.isSprinting()) {
            mc.thePlayer.setSprinting(true);
        }
    }

    void strafe(StrafeEvent event) {
        if (this.stage != Stage.AIR) {
            return;
        }
        double far = this.first ? this.exit.first(this.fly.roofSpeed.getValue()) : this.exit.next();
        this.first = false;
        if (far <= 0.0) {
            return;
        }
        boolean keys = mc.currentScreen == null;
        boolean brake = keys && mc.gameSettings.keyBindBack.isKeyDown();
        // he flies where he looks; the keys to the side turn it
        float yaw = keys ? MoveUtil.adjustYaw(mc.thePlayer.rotationYaw, MoveUtil.isForwardPressed() ? 1.0F : 0.0F, MoveUtil.getLeftValue()) : mc.thePlayer.rotationYaw;
        LimitHop.go(event, Math.toRadians(yaw), brake ? 0.0 : far, mc.thePlayer.motionY);
    }

    String suffix() {
        return this.stage == Stage.BUILD ? "building" : this.stage == Stage.OFF ? String.format("Leap %.0f", RoofExit.distance(this.fly.roofSpeed.getValue())) : "Leap";
    }
}
