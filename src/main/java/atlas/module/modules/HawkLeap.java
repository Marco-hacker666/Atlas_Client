package atlas.module.modules;

import atlas.Atlas;
import atlas.events.PacketEvent;
import atlas.util.ChatUtil;
import atlas.util.LadderArc;
import atlas.util.MoveUtil;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.init.Blocks;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.EnumFacing;

/**
 * Hawk does not look at how fast somebody goes up who stands in a ladder, and takes that speed for his own afterwards. So one step
 * throws him up, and the rest is an ordinary fall in which he steers as he likes.
 */
final class HawkLeap {
    private static final Minecraft mc = Minecraft.getMinecraft();
    /** Ticks at the end that are not used up: the server's clock and his are never quite the same. */
    private static final int KEEP = 4;
    private static final int SETTLE = 40;
    private static final int HANGS = 15;
    /** After landing: somebody who sprints on while the water slows him down seems to go another way than he looks. */
    private static final int WALKS = 12;

    private enum Stage { OFF, LAND, BUILD, SETTLE, SAVE, GO, AIR, DOWN }

    private final Fly fly;
    private final LeapBuild build = new LeapBuild(true);
    private Stage stage = Stage.OFF;
    private int ticks;
    private double fromX;
    private double fromZ;

    HawkLeap(Fly fly) {
        this.fly = fly;
    }

    void start() {
        this.next(Stage.LAND);
        this.begin();
    }

    /** As soon as he stands on the ground or in a ladder. */
    private void begin() {
        if (!mc.thePlayer.onGround && !inLadder()) {
            if (this.ticks > SETTLE) {
                this.over("stand on the ground");
            }
            return;
        }
        this.next(Stage.SETTLE);
        LadderArc arc = new LadderArc(this.fly.ladderLaunch.getValue());
        if (this.fly.ladderSafe.getValue() && !this.fly.landsInWater() && arc.damage() >= mc.thePlayer.getHealth()) {
            this.over(String.format("no water bucket in the hotbar: you would fall %.0f blocks and die", arc.height));
        } else if (!inLadder()) {
            if (!this.fly.ladderBuild.getValue()) {
                this.over("stand in a ladder or in vines");
            } else if (this.build.ladder(LeapBuild.feet(), EnumFacing.fromAngle(mc.thePlayer.rotationYaw))) {
                this.next(Stage.BUILD);
            } else {
                this.over(this.build.failed());
            }
        }
    }

    private static boolean inLadder() {
        Block block = mc.theWorld.getBlockState(LeapBuild.feet()).getBlock();
        return block == Blocks.ladder || block == Blocks.vine;
    }

    private void next(Stage stage) {
        this.stage = stage;
        this.ticks = 0;
    }

    void stop() {
        if (this.stage != Stage.OFF) {
            this.stage = Stage.OFF;
            this.build.stop();
            this.fly.bank.close();
        }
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

    /** Nor may he click while nothing is sent: the server would take all of it for one tick. */
    boolean building() {
        return this.stage == Stage.BUILD || this.stage == Stage.SETTLE || this.stage == Stage.SAVE;
    }

    boolean comingDown() {
        return this.stage == Stage.AIR && mc.thePlayer.motionY < 0.0;
    }

    private void say(String what) {
        ChatUtil.sendFormatted(String.format("%s%s: &e%s&r", Atlas.clientName, this.fly.getName(), what));
    }

    private void over(String why) {
        this.stop();
        this.say(why);
        this.fly.setEnabled(false);
    }

    void pulled() {
        if (this.stage != Stage.OFF) {
            this.over("the server put you back");
        }
    }

    /** Start of a tick. */
    void tick() {
        if (this.stage == Stage.OFF) {
            return;
        }
        this.ticks++;
        switch (this.stage) {
            case LAND:
                this.begin();
                break;
            case BUILD:
                this.build.tick();
                if (this.build.failed() != null) {
                    this.over(this.build.failed());
                } else if (this.build.done()) {
                    this.next(Stage.SETTLE);
                }
                break;
            case SETTLE:
                if (!inLadder()) {
                    this.over("the ladder is gone");
                } else if (Math.hypot(mc.thePlayer.motionX, mc.thePlayer.motionZ) < 0.005 && (mc.thePlayer.onGround || this.ticks > HANGS)) {
                    this.next(Stage.SAVE);
                } else if (this.ticks > SETTLE) {
                    this.over("stand still in the ladder");
                }
                break;
            case SAVE:
                if (!this.fly.bank.save()) {
                    int free = this.blocked();
                    if (free >= 0) {
                        this.over(String.format("something is in the way, %d to %d blocks above you: go somewhere open or lower ladder-launch", free,
                                free + (int) Math.ceil(this.fly.ladderLaunch.getValue()) + 2));
                    } else {
                        this.next(Stage.GO);
                    }
                }
                break;
            case AIR:
                if (this.ticks > 2 && mc.thePlayer.onGround || mc.thePlayer.isInWater() || this.ticks > 600) {
                    this.fly.bank.close();
                    this.say(String.format("%.0f blocks", Math.hypot(mc.thePlayer.posX - this.fromX, mc.thePlayer.posZ - this.fromZ)));
                    this.next(Stage.DOWN);
                    return;
                }
                this.fly.bank.spend(KEEP);
                break;
            case DOWN:
                if (this.ticks > WALKS) {
                    this.stop();
                    this.fly.setEnabled(false);
                }
                break;
            default:
        }
    }

    /** Nothing may be in the way while he goes up. @return blocks above his head that are free, or -1 if it is all of them */
    private int blocked() {
        double way = Math.toRadians(mc.thePlayer.rotationYaw);
        AxisAlignedBB box = mc.thePlayer.getEntityBoundingBox().contract(0.05, 0.05, 0.05);
        double up = this.fly.ladderLaunch.getValue();
        double y = 0.0;
        for (LadderArc.Step step = new LadderArc.Step(up); step.speed > 0.0; step.next()) {
            AxisAlignedBB there = box.offset(-Math.sin(way) * step.ahead, y, Math.cos(way) * step.ahead).addCoord(0.0, step.speed, 0.0);
            if (!mc.theWorld.getCollidingBoundingBoxes(mc.thePlayer, there).isEmpty()) {
                return (int) y;
            }
            y += step.speed;
        }
        return -1;
    }

    void input() {
        if (this.stage == Stage.OFF) {
            return;
        }
        if (this.stage == Stage.BUILD) {
            this.build.input();
            return;
        }
        if (this.stage == Stage.DOWN) {
            mc.thePlayer.movementInput.moveForward = Math.min(mc.thePlayer.movementInput.moveForward, 0.7F);
            // swimming up in his own water is taken for flying
            mc.thePlayer.movementInput.jump = false;
        } else if (this.stage != Stage.AIR) {
            mc.thePlayer.movementInput.moveForward = 0.0F;
            mc.thePlayer.movementInput.moveStrafe = 0.0F;
            mc.thePlayer.movementInput.jump = false;
            mc.thePlayer.movementInput.sneak = false;
        } else if (this.fly.pouring()) {
            // the look goes down to the ground then, and nobody runs on sideways to his look
            mc.thePlayer.movementInput.moveForward = 0.0F;
            mc.thePlayer.movementInput.moveStrafe = 0.0F;
        } else if (mc.currentScreen != null || MoveUtil.getForwardValue() == 0 && MoveUtil.getLeftValue() == 0) {
            // without a key he flies on where he looks
            mc.thePlayer.movementInput.moveForward = 1.0F;
        }
    }

    void step() {
        if (this.stage == Stage.DOWN || this.stage == Stage.AIR && this.fly.pouring()) {
            mc.thePlayer.setSprinting(false);
        } else if (this.stage == Stage.AIR && mc.thePlayer.movementInput.moveForward > 0.8F && !mc.thePlayer.isUsingItem() && !mc.thePlayer.isCollidedHorizontally
                && mc.thePlayer.getFoodStats().getFoodLevel() > 6 && !mc.thePlayer.isSprinting()) {
            mc.thePlayer.setSprinting(true);
        }
    }

    void strafe() {
        if (this.stage == Stage.GO) {
            mc.thePlayer.motionY = this.fly.ladderLaunch.getValue();
            this.fromX = mc.thePlayer.posX;
            this.fromZ = mc.thePlayer.posZ;
            this.next(Stage.AIR);
        }
    }

    String suffix() {
        return this.stage == Stage.BUILD ? "building" : this.stage == Stage.SAVE ? "Leap ..." : "Leap";
    }
}
