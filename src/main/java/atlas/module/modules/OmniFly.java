package atlas.module.modules;

import atlas.Atlas;
import atlas.event.types.EventType;
import atlas.events.PacketEvent;
import atlas.events.StrafeEvent;
import atlas.util.ChatUtil;
import atlas.util.MoveUtil;
import atlas.util.PacketUtil;
import atlas.util.Ping;
import atlas.util.PutBack;
import net.minecraft.client.Minecraft;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.util.AxisAlignedBB;

/**
 * Omni leaves somebody alone for a second whom the server has just put somewhere. The server does that by itself to a player who
 * steps a little into the ground, and in the air to one who steps too far; so the second never ends.
 */
final class OmniFly {
    private static final Minecraft mc = Minecraft.getMinecraft();
    /** How far into the ground, one try after the other. */
    private static final double[] INTO = {0.0784, 0.2, 0.31};
    private static final int LONGEST_WAIT = 40;
    /** Ticks after the end in which answers to the last steps can still come. */
    private static final int LATE = 60;
    private static final double WALKING = 0.25;

    private enum Stage { OFF, LAND, ASK, FLY }

    private final Fly fly;
    private final PutBack back = new PutBack();
    private volatile Stage stage = Stage.OFF;
    private int ticks;
    private int tries;
    private boolean into;
    private int late;
    /** Steps into the ground whose answers are still to come: on a line that stalls the second one is asked for before the first one is there. */
    private volatile int asked;
    /** Asked about it twice in a row, by whoever comes first. */
    private Object seen;
    private volatile double askedX;
    private volatile double askedY;
    private volatile double askedZ;
    private double x;
    private double y;
    private double z;
    private double fromX;
    private double fromZ;

    OmniFly(Fly fly) {
        this.fly = fly;
    }

    void start() {
        this.next(Stage.LAND);
        this.asked = 0;
        this.tries = 0;
    }

    private void next(Stage stage) {
        this.stage = stage;
        this.ticks = 0;
    }

    void stop() {
        if (this.stage == Stage.FLY && mc.thePlayer != null) {
            double fast = Math.hypot(mc.thePlayer.motionX, mc.thePlayer.motionZ);
            if (fast > WALKING) {
                mc.thePlayer.motionX *= WALKING / fast;
                mc.thePlayer.motionZ *= WALKING / fast;
            }
            mc.thePlayer.motionY = Math.min(0.0, Math.max(mc.thePlayer.motionY, -WALKING));
        }
        this.stage = Stage.OFF;
        this.late = LATE;
    }

    void newWorld() {
        this.stage = Stage.OFF;
        this.back.forget();
    }

    boolean running() {
        return this.stage != Stage.OFF;
    }

    private void over(String why) {
        this.stop();
        ChatUtil.sendFormatted(String.format("%s%s: &e%s&r", Atlas.clientName, this.fly.getName(), why));
        this.fly.setEnabled(false);
    }

    /** The server has put him somewhere, on its own account. */
    private void put(boolean asked) {
        if (asked && this.stage != Stage.LAND && this.stage != Stage.OFF) {
            this.back.begin();
            this.fromX = mc.thePlayer.posX;
            this.fromZ = mc.thePlayer.posZ;
            this.next(Stage.FLY);
        } else if (this.stage == Stage.FLY) {
            this.over("the server put you back");
        }
    }

    /** Off the thread of the game. */
    void packet(PacketEvent event) {
        if (event.getType() != EventType.RECEIVE || !(event.getPacket() instanceof S08PacketPlayerPosLook) || event.isCancelled() || event.getPacket() == this.seen) {
            return;
        }
        this.seen = event.getPacket();
        S08PacketPlayerPosLook place = (S08PacketPlayerPosLook) event.getPacket();
        if (place.func_179834_f().isEmpty() && this.back.expected(place.getX(), place.getY(), place.getZ())) {
            // answered when it was asked for; answering again would take him back there
            event.setCancelled(true);
        } else if (this.stage != Stage.OFF) {
            boolean asked = this.asked > 0 && Math.abs(place.getX() - this.askedX) < 0.1 && Math.abs(place.getY() - this.askedY) < 0.1
                    && Math.abs(place.getZ() - this.askedZ) < 0.1;
            if (asked) {
                this.asked--;
            }
            // after the client has taken the place and answered
            mc.addScheduledTask(() -> this.put(asked));
        }
    }

    /** Every movement packet of the client while he flies. */
    void send(PacketEvent event) {
        if (this.stage == Stage.OFF || event.getType() != EventType.SEND || event.isCancelled() || !(event.getPacket() instanceof C03PacketPlayer)) {
            return;
        }
        C03PacketPlayer move = (C03PacketPlayer) event.getPacket();
        if (this.stage == Stage.ASK && this.into) {
            this.into = false;
            event.setCancelled(true);
            this.askedX = mc.thePlayer.posX;
            this.askedY = mc.thePlayer.getEntityBoundingBox().minY;
            this.askedZ = mc.thePlayer.posZ;
            this.asked++;
            PacketUtil.sendPacketNoEvent(new C03PacketPlayer.C04PacketPlayerPosition(this.askedX, this.askedY - INTO[this.tries], this.askedZ, true));
        } else if (this.stage == Stage.FLY && !(move instanceof C03PacketPlayer.C06PacketPlayerPosLook && this.ticks == 0)) {
            event.setCancelled(true);
            this.step();
        }
    }

    private void step() {
        double nowX = mc.thePlayer.posX;
        double nowY = mc.thePlayer.getEntityBoundingBox().minY;
        double nowZ = mc.thePlayer.posZ;
        if (this.back.silent()) {
            return;
        }
        if (this.back.due()) {
            double way = Math.toRadians(mc.thePlayer.rotationYaw);
            this.back.sent(this.x, this.y, this.z);
            PacketUtil.sendPacketNoEvent(new C03PacketPlayer.C04PacketPlayerPosition(this.x - Math.sin(way) * PutBack.FAR, this.y, this.z + Math.cos(way) * PutBack.FAR, true));
            PacketUtil.sendPacketNoEvent(new C03PacketPlayer.C04PacketPlayerPosition(this.x, this.y, this.z, true));
        }
        // on the ground as far as the server is told: so no fall adds up
        PacketUtil.sendPacketNoEvent(new C03PacketPlayer.C06PacketPlayerPosLook(nowX, nowY, nowZ, mc.thePlayer.rotationYaw, mc.thePlayer.rotationPitch, true));
        AxisAlignedBB box = mc.thePlayer.getEntityBoundingBox().expand(0.0625, 0.0625, 0.0625).addCoord(0.0, -0.55, 0.0);
        this.back.went(nowY - this.y, mc.theWorld.checkBlockCollision(box));
        this.x = nowX;
        this.y = nowY;
        this.z = nowZ;
    }

    /** Start of a tick, whether it is on or not. */
    void always() {
        if (this.stage == Stage.OFF && this.late > 0 && --this.late == 0) {
            this.back.forget();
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
                if (mc.thePlayer.onGround && Math.hypot(mc.thePlayer.motionX, mc.thePlayer.motionZ) < 0.02) {
                    this.into = true;
                    this.next(Stage.ASK);
                } else if (this.ticks > LONGEST_WAIT) {
                    this.over("stand on the ground to start");
                }
                break;
            case ASK:
                if (this.ticks > 15 + Math.min(1500, Math.max(0, Ping.own())) / 50) {
                    if (++this.tries >= INTO.length) {
                        this.over("the server did not put you back here, go one step aside");
                    } else {
                        this.into = true;
                        this.next(Stage.ASK);
                    }
                }
                break;
            default:
                if (this.ticks == 1) {
                    this.x = mc.thePlayer.posX;
                    this.y = mc.thePlayer.getEntityBoundingBox().minY;
                    this.z = mc.thePlayer.posZ;
                }
                this.back.next();
                if (this.ticks > 8 && mc.thePlayer.onGround && !this.jumps()) {
                    this.over(String.format("%.0f blocks", Math.hypot(mc.thePlayer.posX - this.fromX, mc.thePlayer.posZ - this.fromZ)));
                }
        }
    }

    private boolean jumps() {
        return mc.currentScreen == null && mc.gameSettings.keyBindJump.isKeyDown();
    }

    void input() {
        if (this.stage == Stage.OFF) {
            return;
        }
        if (this.stage != Stage.FLY) {
            mc.thePlayer.movementInput.moveForward = 0.0F;
            mc.thePlayer.movementInput.moveStrafe = 0.0F;
        }
        mc.thePlayer.movementInput.jump = false;
        mc.thePlayer.movementInput.sneak = false;
    }

    void strafe(StrafeEvent event) {
        if (this.stage != Stage.FLY) {
            return;
        }
        boolean keys = mc.currentScreen == null;
        // the keys, not whether he still moves: without one he stops
        double across = keys && (MoveUtil.getForwardValue() != 0 || MoveUtil.getLeftValue() != 0) ? this.fly.omniSpeed.getValue() : 0.0;
        float yaw = MoveUtil.adjustYaw(mc.thePlayer.rotationYaw, MoveUtil.getForwardValue(), MoveUtil.getLeftValue());
        double wanted = this.ticks <= 4 ? 0.3 : this.jumps() ? this.fly.omniUp.getValue()
                : keys && mc.gameSettings.keyBindSneak.isKeyDown() ? -this.fly.omniUp.getValue() : 0.0;
        LimitHop.go(event, Math.toRadians(yaw), across, this.fly.omniKickSafe.getValue() ? this.back.up(wanted) : wanted);
    }

    String suffix() {
        return this.stage == Stage.FLY ? "Omni" : this.stage == Stage.OFF ? "Omni" : "Omni ...";
    }
}
