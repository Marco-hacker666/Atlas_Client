package atlas.module.modules;

import atlas.Atlas;
import atlas.event.types.EventType;
import atlas.events.PacketEvent;
import atlas.events.StrafeEvent;
import atlas.util.ChatUtil;
import atlas.util.LostMoves;
import atlas.util.MoveUtil;
import atlas.util.PacketUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.util.AxisAlignedBB;

final class NcpFly {
    private static final Minecraft mc = Minecraft.getMinecraft();

    private static final int LONGEST_WAIT = 60;
    private static final int LONGEST_GLIDE = 60;

    private static final double WHOLE = 8.5;
    private static final double LOOKS = 90.0;

    private static final double LOW = 3.5;
    private static final double GAP = 0.3;

    private enum Stage { OFF, LAND, JUMP, REST, GLIDE }

    private final Fly fly;
    private final LostMoves lost = new LostMoves();
    private volatile Stage stage = Stage.OFF;
    private int ticks;

    private double height;
    private double lastY;
    private boolean falls;

    private boolean leaves;
    private boolean climbs;
    private boolean lands;
    private double fromX;
    private double fromZ;
    private boolean went;
    private boolean side;

    private boolean places;
    private boolean turned;
    private float yaw;
    private float pitch;

    NcpFly(Fly fly) {
        this.fly = fly;
    }

    void start() {
        if (this.leaves) {
            this.leaves = false;
            return;
        }
        this.went = false;
        this.turned = false;
        this.next(Stage.LAND);
    }

    private void next(Stage stage) {
        this.stage = stage;
        this.ticks = 0;
    }

    void stop() {
        if (this.stage == Stage.REST && mc.thePlayer != null) {
            this.leaves = true;
        } else {
            this.stage = Stage.OFF;
        }
    }

    void newWorld() {
        this.stage = Stage.OFF;
        this.leaves = false;
    }

    boolean running() {
        return this.stage != Stage.OFF;
    }

    boolean leaves() {
        return this.leaves;
    }

    private void over(String why) {
        this.stage = Stage.OFF;
        this.leaves = false;
        ChatUtil.sendFormatted(String.format("%s%s: &e%s&r", Atlas.clientName, this.fly.getName(), why));
        this.fly.setEnabled(false);
    }

    void packet(PacketEvent event) {
        if (event.getType() != EventType.RECEIVE || !(event.getPacket() instanceof S08PacketPlayerPosLook)) {
            return;
        }
        this.lost.putBack();
        if (this.stage != Stage.OFF && !event.isCancelled()) {
            mc.addScheduledTask(() -> {
                if (this.stage != Stage.OFF) {
                    this.over("the server put you back");
                }
            });
        }
    }

    void send(PacketEvent event) {
        if (event.getType() != EventType.SEND || event.isCancelled() || !(event.getPacket() instanceof C03PacketPlayer)) {
            return;
        }
        C03PacketPlayer move = (C03PacketPlayer) event.getPacket();
        if (this.stage != Stage.REST) {
            if (this.turned && !move.getRotating()) {
                this.turned = false;
                event.setCancelled(true);
                C03PacketPlayer both = new C03PacketPlayer.C06PacketPlayerPosLook(mc.thePlayer.posX, mc.thePlayer.getEntityBoundingBox().minY, mc.thePlayer.posZ, this.yaw, this.pitch, move.isOnGround());
                PacketUtil.sendPacketNoEvent(both);
                this.lost.both(both.getPositionX(), both.getPositionY(), both.getPositionZ(), this.yaw, this.pitch);
                return;
            }
            this.turned = false;

            if (move.isMoving() && move.getRotating()) {
                this.lost.both(move.getPositionX(), move.getPositionY(), move.getPositionZ(), move.getYaw(), move.getPitch());
            } else if (move.isMoving()) {
                this.lost.place(move.getPositionX(), move.getPositionY(), move.getPositionZ());
            } else if (move.getRotating()) {
                this.lost.look(move.getYaw(), move.getPitch());
            } else {
                this.lost.empty();
            }
            return;
        }
        event.setCancelled(true);
        if (move.getRotating()) {
            this.turned = true;
            this.yaw = move.getYaw();
            this.pitch = move.getPitch();
        }
        double x = mc.thePlayer.posX;
        double y = mc.thePlayer.getEntityBoundingBox().minY;
        double z = mc.thePlayer.posZ;
        if (this.places) {
            this.places = false;
            PacketUtil.sendPacketNoEvent(new C03PacketPlayer.C04PacketPlayerPosition(x, y, z, false));
            this.lost.place(x, y, z);
            return;
        }
        for (int i = 0; i <= this.fly.ncpPackets.getValue(); i++) {
            PacketUtil.sendPacketNoEvent(new C03PacketPlayer(false));
            this.lost.empty();
        }
    }

    void tick() {
        if (this.stage == Stage.OFF) {
            return;
        }
        this.ticks++;
        double y = mc.thePlayer.getEntityBoundingBox().minY;
        this.falls = y < this.lastY - 1.0E-4;
        this.lastY = y;
        switch (this.stage) {
            case LAND:
                if (mc.thePlayer.onGround && mc.thePlayer.motionX == 0.0 && mc.thePlayer.motionZ == 0.0) {
                    if (!this.lost.at(mc.thePlayer.posX, y, mc.thePlayer.posZ)) {
                        PacketUtil.sendPacketNoEvent(new C03PacketPlayer.C04PacketPlayerPosition(mc.thePlayer.posX, y, mc.thePlayer.posZ, true));
                        this.lost.place(mc.thePlayer.posX, y, mc.thePlayer.posZ);
                        break;
                    }

                    this.next(Stage.JUMP);
                } else if (this.ticks > LONGEST_WAIT) {
                    this.over("stand on the ground to start");
                }
                break;
            case JUMP:
                if (this.falls && !mc.thePlayer.onGround) {
                    this.rest();
                } else if (this.ticks > LONGEST_WAIT) {
                    this.over("no room to jump here");
                }
                break;
            case REST:
                break;
            default:
                if (mc.thePlayer.onGround && this.ticks > 1) {
                    this.over(String.format("%.0f blocks", Math.hypot(mc.thePlayer.posX - this.fromX, mc.thePlayer.posZ - this.fromZ)));
                } else if (this.falls && !this.lands && (this.climbs || y <= this.height || this.ticks > LONGEST_GLIDE || hits())) {
                    this.rest();
                }
        }
    }

    private void rest() {
        if (!this.went) {
            this.fromX = mc.thePlayer.posX;
            this.fromZ = mc.thePlayer.posZ;
        }
        this.height = mc.thePlayer.getEntityBoundingBox().minY;
        this.places = false;
        this.next(Stage.REST);
    }

    private static boolean hits() {
        AxisAlignedBB way = mc.thePlayer.getEntityBoundingBox().addCoord(mc.thePlayer.motionX * 2.0, mc.thePlayer.motionY * 2.0 - GAP, mc.thePlayer.motionZ * 2.0);
        return !mc.theWorld.getCollidingBoundingBoxes(mc.thePlayer, way).isEmpty();
    }

    private static double free(double way) {
        AxisAlignedBB box = mc.thePlayer.getEntityBoundingBox().addCoord(0.0, 1.5, 0.0);
        double far = 0.0;
        while (far < LOOKS && mc.theWorld.getCollidingBoundingBoxes(mc.thePlayer, box.offset(-Math.sin(way) * far, 0.0, Math.cos(way) * far)).isEmpty()) {
            far += 0.5;
        }
        return Math.max(0.0, far - 1.0);
    }

    private static boolean low() {
        return !mc.theWorld.getCollidingBoundingBoxes(mc.thePlayer, mc.thePlayer.getEntityBoundingBox().addCoord(0.0, -LOW, 0.0)).isEmpty();
    }

    void input() {
        if (this.stage != Stage.OFF) {
            mc.thePlayer.movementInput.jump = this.stage == Stage.JUMP && mc.thePlayer.onGround;
            mc.thePlayer.movementInput.sneak = false;

            mc.thePlayer.movementInput.moveForward = 0.0F;
            mc.thePlayer.movementInput.moveStrafe = 0.0F;
        }
    }

    private static boolean held(net.minecraft.client.settings.KeyBinding key) {
        return mc.currentScreen == null && key.isKeyDown();
    }

    void strafe(StrafeEvent event) {
        if (this.stage != Stage.REST) {
            return;
        }
        double way = Math.toRadians(MoveUtil.adjustYaw(mc.thePlayer.rotationYaw, MoveUtil.getForwardValue(), MoveUtil.getLeftValue()));
        if (!this.lost.apart()) {
            LimitHop.go(event, 0.0, 0.0, this.lost.y() - LostMoves.DOWN - mc.thePlayer.getEntityBoundingBox().minY);
            mc.thePlayer.motionX = this.lost.x() - mc.thePlayer.posX;
            mc.thePlayer.motionZ = this.lost.z() - mc.thePlayer.posZ;
            this.places = true;
            return;
        }
        boolean goes = mc.currentScreen == null && (MoveUtil.getForwardValue() != 0 || MoveUtil.getLeftValue() != 0);
        boolean up = held(mc.gameSettings.keyBindJump);
        boolean down = held(mc.gameSettings.keyBindSneak);
        if (!this.lost.forgotten()) {
            LimitHop.go(event, way, 0.0, 0.0);
            return;
        }
        this.went = true;
        this.climbs = up;
        if (this.leaves) {
            LimitHop.go(event, way, 0.0, -LostMoves.DOWN);
            this.stage = Stage.OFF;
            this.leaves = false;
            return;
        }
        double across = goes ? Math.min(this.fly.ncpSpeed.getValue(), free(way) / WHOLE) : 0.0;
        this.lands = down && !up && low();
        if (this.lands) {
            LimitHop.go(event, way, 0.0, -LostMoves.DOWN);
            this.next(Stage.GLIDE);
            return;
        }
        if (across < LostMoves.SEEN && !up && !down) {
            this.side = !this.side;
            LimitHop.go(event, this.side ? 0.0 : Math.PI, LostMoves.SEEN, LostMoves.DOWN);
            this.places = true;
            this.next(Stage.REST);
            return;
        }
        LimitHop.go(event, way, across, up ? 1.0 : down ? -0.4 : 0.5);
        if (down && !up) {
            this.height -= 2.0;
        }
        this.next(Stage.GLIDE);
    }

    String suffix() {
        return this.stage == Stage.REST ? "NCP " + this.lost.percent() + "%" : "NCP";
    }
}
