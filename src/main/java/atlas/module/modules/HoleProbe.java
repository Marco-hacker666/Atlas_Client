package atlas.module.modules;

import atlas.Atlas;
import atlas.event.types.EventType;
import atlas.events.PacketEvent;
import atlas.events.StrafeEvent;
import atlas.module.extra.HeldArrivals;
import atlas.util.ChatUtil;
import atlas.util.PacketUtil;
import atlas.util.Ping;
import atlas.util.ProbeBook;
import atlas.util.ProbeBook.Probe;
import atlas.util.ProbeBook.Result;
import atlas.util.RoofExit;
import atlas.util.SilentTick;
import atlas.util.TimerControl;
import net.minecraft.client.Minecraft;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;

/**
 * Tries on a server with an unknown anticheat which of the small odd movements it lets pass, one after the other with a pause between
 * them, and says so. Nothing leaves the ground by more than a few blocks.
 */
final class HoleProbe {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final int ROOM = 8;
    private static final int PAUSE = 30;
    /** After a put-back: some servers hold him in place for three seconds then. */
    private static final int LONG_PAUSE = 100;
    private static final int LONGEST = 200;
    private static final double FAR = 1.2;
    private static final double HIGH = 0.7;
    private static final double SLOW_GRAVITY = 0.05;
    private static final double AIR_FALL = -0.42;
    private static final double INTO = 0.0784;
    /** After a put-back, and out from under a roof: so many wrong steps in a row that nobody forgives them by chance. */
    private static final int STEPS = 12;
    private static final double LEVEL = 0.4;
    private static final int ROOF_STEPS = 8;
    private static final double ROOF_FAR = 0.8;
    private static final int STOP_TICKS = 16;
    private static final int SAVED = 14;
    private static final int RUN = 24;
    /** How long nothing is answered, and in which tick of that the far step comes. */
    private static final long HELD = 1500L;
    private static final int LATE_AT = 14;
    private static final int LATE_OVER = 26;
    private static final float FASTER = 1.5F;
    private static final float TURN = 15.0F;

    private enum Stage { OFF, READY, BUILD, GO, WATCH, TURN }

    private final Fly fly;
    private final LeapBuild build = new LeapBuild(true);
    private final RoofExit exit = new RoofExit();
    private final HeldArrivals hold = new HeldArrivals("FlyProbe", "Fly", 2L * HELD, "nothing is answered for a moment");
    private final ProbeBook book = new ProbeBook();
    private volatile Stage stage = Stage.OFF;
    private volatile Probe probe;
    private volatile boolean back;
    /** The put-back that he asks for himself. */
    private volatile boolean asked;
    private int ticks;
    private int still;
    private int pause = PAUSE;
    private int used;
    private double up;
    private boolean jump;
    private boolean run;
    private boolean done;
    private boolean covered;
    private double lastX;
    private double lastY;
    private double lastZ;
    private float turned;

    HoleProbe(Fly fly) {
        this.fly = fly;
    }

    private void say(String what) {
        ChatUtil.sendFormatted(String.format("%s%s: &e%s&r", Atlas.clientName, this.fly.getName(), what));
    }

    void start() {
        this.book.clear();
        this.probe = Probe.JUMP;
        this.pause = PAUSE;
        this.next(Stage.READY);
        this.say("probing, keep your hands off for a minute and a half");
    }

    private void next(Stage stage) {
        this.stage = stage;
        this.ticks = 0;
        this.still = 0;
        this.jump = this.run = false;
    }

    void stop() {
        if (this.stage != Stage.OFF) {
            this.stage = Stage.OFF;
            this.build.stop();
            this.hold.end();
            TimerControl.release(this);
        }
    }

    void newWorld() {
        this.stage = Stage.OFF;
        this.hold.forget();
        this.build.newWorld();
        TimerControl.release(this);
    }

    boolean running() {
        return this.stage != Stage.OFF;
    }

    private void over() {
        this.stop();
        for (Probe each : Probe.values()) {
            if (this.book.opening(each)) {
                this.say(String.format("&a%d %s passed", each.ordinal() + 1, each.title));
            }
        }
        String doubt = this.book.doubt();
        if (doubt != null) {
            this.say(doubt);
        }
        this.say("result: &f" + this.book.line());
        this.fly.setEnabled(false);
    }

    private void result(Result result) {
        TimerControl.release(this);
        this.hold.end();
        this.book.note(this.probe, result);
        this.say(String.format("%d %s: %s", this.probe.ordinal() + 1, this.probe.title,
                result == Result.PASSED ? "&apassed" : result == Result.BACK ? "&cput back" : "&7left out"));
        this.pause = result == Result.BACK ? LONG_PAUSE : PAUSE;
        boolean moved = result == Result.PASSED && (this.probe == Probe.FAR_STEP || this.probe == Probe.LATE_STEP || this.probe == Probe.PUT_BACK || this.probe == Probe.SAVED_TIME
                || this.probe == Probe.ROOF);
        this.probe = ProbeBook.after(this.probe);
        if (this.probe == null) {
            this.over();
        } else {
            this.turned = 0.0F;
            this.next(moved ? Stage.TURN : Stage.READY);
        }
    }

    /** Off the thread of the game. */
    void packet(PacketEvent event) {
        this.build.packet(event);
        if (event.getType() == EventType.RECEIVE && event.getPacket() instanceof S08PacketPlayerPosLook && (this.stage == Stage.GO || this.stage == Stage.WATCH)) {
            if (this.asked) {
                this.asked = false;
            } else {
                this.back = true;
            }
        }
        if (event.getType() == EventType.RECEIVE) {
            this.hold.offer(event);
        }
    }

    /** The one packet that is not an ordinary one. */
    void send(PacketEvent event) {
        if (this.stage == Stage.GO && this.probe == Probe.PUT_BACK && this.used == 0 && event.getType() == EventType.SEND && !event.isCancelled()
                && event.getPacket() instanceof C03PacketPlayer) {
            this.used = 1;
            this.asked = true;
            event.setCancelled(true);
            PacketUtil.sendPacketNoEvent(new C03PacketPlayer.C04PacketPlayerPosition(mc.thePlayer.posX, mc.thePlayer.getEntityBoundingBox().minY - INTO, mc.thePlayer.posZ,
                    true));
        }
    }

    private static boolean room() {
        AxisAlignedBB box = mc.thePlayer.getEntityBoundingBox();
        double way = Math.toRadians(mc.thePlayer.rotationYaw);
        for (double far = 0.0; far <= ROOM; far += 0.5) {
            AxisAlignedBB there = box.offset(-Math.sin(way) * far, 0.0, Math.cos(way) * far);
            if (!mc.theWorld.getCollidingBoundingBoxes(mc.thePlayer, there.addCoord(0.0, 2.5, 0.0).offset(0.0, 0.01, 0.0)).isEmpty()
                    || mc.theWorld.getCollidingBoundingBoxes(mc.thePlayer, there.offset(0.0, -0.5, 0.0)).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private static int answer() {
        return 12 + Math.min(1500, Math.max(0, Ping.own())) / 50;
    }

    /** Start of a tick. */
    void tick() {
        if (this.stage == Stage.OFF) {
            return;
        }
        this.ticks++;
        this.jump = false;
        if (mc.currentScreen != null) {
            this.stop();
            this.say("stopped");
            this.fly.setEnabled(false);
            return;
        }
        switch (this.stage) {
            case TURN:
                this.run = false;
                if (this.turned >= 180.0F) {
                    this.next(Stage.READY);
                } else {
                    // in small steps, as a hand would
                    this.turned += TURN;
                    mc.thePlayer.rotationYaw += TURN;
                }
                break;
            case READY:
                boolean rests = mc.thePlayer.onGround && Math.hypot(mc.thePlayer.motionX, mc.thePlayer.motionZ) < 0.01;
                this.still = rests ? this.still + 1 : 0;
                if (this.still >= this.pause) {
                    this.prepare();
                } else if (this.ticks > LONGEST) {
                    this.stop();
                    this.say("stand on flat ground");
                    this.fly.setEnabled(false);
                }
                break;
            case BUILD:
                this.build.tick();
                if (this.build.failed() != null) {
                    this.result(Result.SKIPPED);
                } else if (this.build.done()) {
                    this.go();
                }
                break;
            case GO:
                this.act();
                if (this.back) {
                    this.result(Result.BACK);
                } else if (this.done) {
                    this.next(Stage.WATCH);
                } else if (this.ticks > LONGEST) {
                    this.result(Result.SKIPPED);
                }
                break;
            default:
                TimerControl.release(this);
                if (this.back) {
                    this.result(Result.BACK);
                } else if (this.ticks > answer() && mc.thePlayer.onGround) {
                    this.result(Result.PASSED);
                }
        }
    }

    private void prepare() {
        EnumFacing ahead = EnumFacing.fromAngle(mc.thePlayer.rotationYaw);
        if (this.probe == Probe.JUMP && !room()) {
            this.stop();
            this.say("needs flat open ground, " + ROOM + " blocks ahead and behind");
            this.fly.setEnabled(false);
            return;
        }
        boolean goes = this.probe == Probe.FAR_STEP || this.probe == Probe.LATE_STEP || this.probe == Probe.PUT_BACK || this.probe == Probe.SAVED_TIME || this.probe == Probe.ROOF;
        if (goes && !room()) {
            this.result(Result.SKIPPED);
            return;
        }
        if (this.probe == Probe.LADDER || this.probe == Probe.ROOF) {
            BlockPos feet = LeapBuild.feet();
            if (this.probe == Probe.LADDER ? this.build.ladder(feet, ahead) : this.build.roof(feet, ahead)) {
                this.next(Stage.BUILD);
            } else {
                this.result(Result.SKIPPED);
            }
            return;
        }
        this.go();
    }

    private void go() {
        this.next(Stage.GO);
        this.back = this.asked = this.done = false;
        this.used = 0;
        this.up = 0.0;
        this.exit.reset();
        this.remember();
    }

    private void remember() {
        this.lastX = mc.thePlayer.posX;
        this.lastY = mc.thePlayer.posY;
        this.lastZ = mc.thePlayer.posZ;
        this.covered = NcpLeap.under(0.0);
    }

    private boolean landed() {
        return this.ticks > 4 && mc.thePlayer.onGround;
    }

    private void act() {
        switch (this.probe) {
            case JUMP:
            case SLOW_FALL:
            case AIR_JUMP:
                this.jump = this.ticks == 1;
                this.done = this.landed();
                break;
            case HOVER:
                this.jump = this.ticks == 1;
                if (!mc.thePlayer.onGround && mc.thePlayer.motionY <= 0.0 && this.used < STOP_TICKS) {
                    this.used++;
                    SilentTick.ask();
                }
                this.done = this.landed();
                break;
            case FAR_STEP:
                this.done = this.ticks > 2;
                break;
            case LATE_STEP:
                if (this.ticks == 1) {
                    this.hold.begin(HeldArrivals.UNTIL_TOLD);
                }
                this.done = this.ticks > LATE_OVER;
                if (this.done) {
                    this.hold.end();
                }
                break;
            case HIGH_STEP:
            case LADDER:
                this.done = this.landed();
                break;
            case PUT_BACK:
                // used: 0 not asked, 1 asked, from 2 on the steps after the answer
                if (this.used == 1 && !this.asked) {
                    this.used = 2;
                }
                this.done = this.used > 2 + STEPS && mc.thePlayer.onGround;
                break;
            case SAVED_TIME:
                if (this.used < SAVED) {
                    this.used++;
                    SilentTick.ask();
                } else {
                    this.run = true;
                    TimerControl.set(this, FASTER);
                    this.done = ++this.used > SAVED + RUN;
                }
                break;
            default:
                if (this.used == 0) {
                    this.exit.moved(this.covered, mc.thePlayer.posX - this.lastX, mc.thePlayer.posY - this.lastY, mc.thePlayer.posZ - this.lastZ);
                    this.remember();
                    this.run = true;
                    if (this.exit.ready() && !NcpLeap.under(0.42) && mc.thePlayer.onGround) {
                        this.used = 1;
                        this.run = false;
                        this.jump = true;
                    }
                } else {
                    this.used++;
                    this.done = this.used > 4 && mc.thePlayer.onGround;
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
        mc.thePlayer.movementInput.moveForward = this.run ? 1.0F : 0.0F;
        mc.thePlayer.movementInput.moveStrafe = 0.0F;
        mc.thePlayer.movementInput.sneak = false;
        mc.thePlayer.movementInput.jump = this.jump;
    }

    void step() {
        if (this.stage == Stage.GO && this.run && mc.thePlayer.getFoodStats().getFoodLevel() > 6 && !mc.thePlayer.isSprinting()) {
            mc.thePlayer.setSprinting(true);
        }
    }

    void strafe(StrafeEvent event) {
        if (this.stage != Stage.GO) {
            return;
        }
        double way = Math.toRadians(mc.thePlayer.rotationYaw);
        double falls = mc.thePlayer.motionY;
        switch (this.probe) {
            case FAR_STEP:
            case LATE_STEP:
                LimitHop.go(event, way, this.ticks == (this.probe == Probe.FAR_STEP ? 1 : LATE_AT) ? FAR : 0.0, falls);
                break;
            case HIGH_STEP:
            case LADDER:
                if (this.ticks == 1) {
                    LimitHop.go(event, way, 0.0, HIGH);
                }
                break;
            case SLOW_FALL:
                // up as usual, only down more slowly
                this.up = mc.thePlayer.onGround || falls > 0.0 ? falls : this.up * 0.98 - SLOW_GRAVITY;
                mc.thePlayer.motionY = this.up;
                break;
            case AIR_JUMP:
                if (this.used == 0 && !mc.thePlayer.onGround && falls <= AIR_FALL) {
                    this.used = 1;
                    mc.thePlayer.motionY = -AIR_FALL;
                }
                break;
            case PUT_BACK:
                if (this.used >= 2 && this.used <= 2 + STEPS) {
                    LimitHop.go(event, way, this.used == 2 + STEPS ? 0.0 : LEVEL, this.used == 2 ? LEVEL : 0.0);
                    this.used++;
                }
                break;
            case ROOF:
                if (this.used >= 1) {
                    double far = this.used == 1 ? this.exit.first(ROOF_FAR) : this.used <= ROOF_STEPS ? this.exit.next() : 0.0;
                    LimitHop.go(event, way, far, falls);
                }
                break;
            default:
        }
    }

    boolean building() {
        return this.stage != Stage.OFF;
    }

    String suffix() {
        Probe now = this.probe;
        return this.stage == Stage.OFF || now == null ? "Probe" : "Probe " + (now.ordinal() + 1) + "/" + Probe.values().length;
    }
}
