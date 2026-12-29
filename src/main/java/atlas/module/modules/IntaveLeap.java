package atlas.module.modules;

import atlas.Atlas;
import atlas.events.PacketEvent;
import atlas.module.extra.HeldArrivals;
import atlas.util.ChatUtil;
import atlas.util.LeapPoints;
import net.minecraft.client.Minecraft;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;

final class IntaveLeap implements PlainJump.Host {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final long LONGEST = 14000L;
    private static final int SETTLE = 25;

    private static final double AT_EDGE = 0.45;
    private static final double RUNNING = 0.27;
    private static final int LONGEST_RUN = 120;

    private static final double[] AIR_JUMP = {-0.42, 0.42, 0.52};

    private enum Stage { OFF, SETTLE, SAVE, RUN, GO }

    private final Fly fly;
    private final HeldArrivals hold = new HeldArrivals("FlyLeap", "Fly", LONGEST, "nothing is answered while the leap uses up saved time");
    private final PlainJump jump = new PlainJump(this);
    private Stage stage = Stage.OFF;
    private int ticks;

    private final LeapPoints points = new LeapPoints();
    private int jumps;
    private double lastX;
    private double lastZ;
    private double fromX;
    private double fromZ;
    private boolean away;
    private volatile boolean pulled;

    IntaveLeap(Fly fly) {
        this.fly = fly;
    }

    @Override
    public String name() {
        return this.fly.getName();
    }

    @Override
    public void over() {
        if (this.away && !this.pulled) {
            this.say(String.format("%.0f blocks", Math.hypot(mc.thePlayer.posX - this.fromX, mc.thePlayer.posZ - this.fromZ)));
        }
        this.fly.setEnabled(false);
    }

    @Override
    public int kind() {
        return 5;
    }

    @Override
    public int airJumps() {
        return this.jumps;
    }

    @Override
    public void jumpedInTheAir() {
        this.points.jumped();
    }

    @Override
    public void steppedFar() {
        this.points.stepped();
    }

    void count() {
        if (mc.thePlayer == null) {
            return;
        }
        if (!this.away && Math.hypot(mc.thePlayer.posX - this.lastX, mc.thePlayer.posZ - this.lastZ) > 0.03) {
            this.points.moved();
        }
        this.lastX = mc.thePlayer.posX;
        this.lastZ = mc.thePlayer.posZ;
    }

    @Override
    public boolean runUp() {
        return false;
    }

    @Override
    public boolean viewOnly() {
        return true;
    }

    @Override
    public double[] airJump() {
        return AIR_JUMP;
    }

    private void say(String what) {
        ChatUtil.sendFormatted(String.format("%s%s: &e%s&r", Atlas.clientName, this.fly.getName(), what));
    }

    void start() {
        this.pulled = false;
        this.away = false;
        this.ticks = 0;
        int wanted = this.fly.leapAirJumps.getValue();
        this.jumps = wanted;
        int wait = this.waitFor();
        if (wait > 0) {
            this.say(String.format("not yet, walk about for %d seconds more (fewer leap-air-jumps are ready sooner)", wait));
            this.fly.setEnabled(false);
            return;
        }
        this.stage = this.fly.bank.most > 0 ? Stage.SETTLE : Stage.RUN;
    }

    void stop() {
        if (this.stage == Stage.OFF) {
            return;
        }
        this.stage = Stage.OFF;
        this.away = false;
        this.jump.end();
        this.hold.end();
        this.fly.bank.close();
    }

    void newWorld() {
        this.stage = Stage.OFF;
        this.away = false;
        this.jump.end();
        this.hold.forget();
    }

    void joined() {
        this.jump.joined();
        this.points.forget();
    }

    boolean running() {
        return this.stage != Stage.OFF;
    }

    boolean comingDown() {
        return this.stage == Stage.GO && this.jump.comingDown();
    }

    boolean waits() {
        return this.stage == Stage.SETTLE || this.stage == Stage.SAVE;
    }

    void tick() {
        if (this.stage == Stage.OFF) {
            return;
        }
        this.ticks++;
        if (this.pulled) {
            this.say("the server put you back");
            this.fly.setEnabled(false);
            return;
        }
        switch (this.stage) {
            case SETTLE:
                boolean still = mc.thePlayer.onGround && Math.hypot(mc.thePlayer.motionX, mc.thePlayer.motionZ) < 0.005;
                if (still) {
                    this.hold.begin(HeldArrivals.UNTIL_TOLD);
                    this.stage = Stage.SAVE;
                } else if (this.ticks > SETTLE) {
                    this.say("stand on the ground to start");
                    this.fly.setEnabled(false);
                }
                break;
            case SAVE:
                if (!this.fly.bank.save()) {
                    this.stage = Stage.RUN;
                    this.ticks = 0;
                }
                break;
            case RUN:
                double edge = OmniLeap.edge();
                boolean fast = Math.hypot(mc.thePlayer.posX - mc.thePlayer.lastTickPosX, mc.thePlayer.posZ - mc.thePlayer.lastTickPosZ) > RUNNING;
                if (mc.thePlayer.onGround && mc.thePlayer.isSprinting() && (edge < 0.0 && fast || edge >= 0.0 && edge <= AT_EDGE)) {
                    this.stage = Stage.GO;
                    this.jump.start(false);
                } else if (this.ticks > LONGEST_RUN) {
                    this.say("could not get to the edge");
                    this.fly.setEnabled(false);
                }
                break;
            default:
                if (this.jump.away()) {
                    if (!this.away) {
                        this.away = true;
                        this.fromX = mc.thePlayer.posX;
                        this.fromZ = mc.thePlayer.posZ;
                    }
                    this.fly.bank.spend();
                }
                this.jump.tick();
        }
    }

    void packet(PacketEvent event) {
        if (event.getType() != atlas.event.types.EventType.RECEIVE || this.stage == Stage.OFF) {
            return;
        }
        if (event.getPacket() instanceof S08PacketPlayerPosLook) {
            this.pulled = true;
        }
        this.hold.offer(event);
    }

    void input() {
        if (this.waits()) {
            mc.thePlayer.movementInput.moveForward = 0.0F;
            mc.thePlayer.movementInput.moveStrafe = 0.0F;
            mc.thePlayer.movementInput.jump = false;
        } else if (this.stage == Stage.RUN) {
            ahead(false);
            mc.thePlayer.movementInput.jump = false;
        } else if (this.stage == Stage.GO) {
            ahead(this.jump.sneaking());
            this.jump.input();
            if (this.jump.jumps()) {
                mc.thePlayer.movementInput.jump = true;
            }
        }
    }

    private static void ahead(boolean sneaking) {
        boolean brake = mc.gameSettings.keyBindBack.isKeyDown() && mc.currentScreen == null;
        mc.thePlayer.movementInput.moveForward = brake ? 0.0F : sneaking ? 0.3F : 1.0F;
        mc.thePlayer.movementInput.moveStrafe = 0.0F;
        mc.thePlayer.movementInput.sneak = sneaking;
        mc.thePlayer.movementInput.jump = false;
    }

    void step() {
        if (this.stage == Stage.RUN && !mc.thePlayer.isSprinting() && !mc.thePlayer.isCollidedHorizontally && mc.thePlayer.getFoodStats().getFoodLevel() > 6) {
            mc.thePlayer.setSprinting(true);
        } else if (this.stage == Stage.GO) {
            this.jump.step();
        }
    }

    void before() {
        if (this.stage == Stage.GO) {
            this.jump.before();
        }
    }

    void strafe() {
        if (this.stage == Stage.GO) {
            this.jump.strafe();
        }
    }

    private int waitFor() {
        return Math.max((this.points.ticksUntil(this.fly.leapAirJumps.getValue()) + 19) / 20, PlainJump.ready() < 0.95 ? Math.max(1, PlainJump.readyIn()) : 0);
    }

    String suffix() {
        int wait = this.stage == Stage.OFF ? this.waitFor() : 0;
        return this.waits() ? "Leap ..." : wait > 0 ? "Leap " + wait + "s" : "Leap";
    }
}
