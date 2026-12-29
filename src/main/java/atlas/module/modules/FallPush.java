package atlas.module.modules;

import atlas.util.PacketUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C00PacketKeepAlive;
import net.minecraft.network.play.client.C0FPacketConfirmTransaction;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * A fall that hurts makes the server tell the player his speed, as every damage does, and the speed is the one the
 * server has worked out itself. When the landing and the next jump reach it in the same tick, that is a whole jump:
 * a push to keep and to use in the air. The landing therefore waits one tick for the jump.
 */
final class FallPush {
    private static final Minecraft mc = Minecraft.getMinecraft();
    /** What a plain server lets a player fall before it hurts. */
    private static final double HARMLESS = 3.0;
    /** Landing and jump go out together; what follows waits a little, or it might come in the same server tick and take from the jump. */
    private static final int JUMPED = 2;
    private static final int ROOM = 3;

    private final Deque<Packet<?>> held = new ArrayDeque<Packet<?>>();
    private Thread sending;
    private boolean holding;
    private int since;
    private double fallen;
    private boolean groundBefore = true;
    int landings;

    /** The server does not count the last step, the one that ends on the ground. */
    static boolean hurts(double fallen, double lastStep) {
        return fallen - lastStep > HARMLESS;
    }

    /**
     * After this tick's move, before it is sent.
     *
     * @param collect false while kept pushes are being used: that landing is the end of the flight
     */
    synchronized void moved(boolean collect) {
        double down = mc.thePlayer.lastTickPosY - mc.thePlayer.posY;
        boolean ground = mc.thePlayer.onGround;
        this.fallen = this.groundBefore ? Math.max(0.0, down) : down > 0.0 ? this.fallen + down : this.fallen;
        if (collect && ground && !this.groundBefore && hurts(this.fallen, Math.max(0.0, down)) && !this.holding) {
            this.holding = true;
            this.since = 0;
            this.landings++;
        }
        if (ground) {
            this.fallen = 0.0;
        }
        this.groundBefore = ground;
    }

    boolean busy() {
        return this.holding;
    }

    boolean jumpNow() {
        return this.holding && this.since < JUMPED && mc.thePlayer.onGround;
    }

    /** @return true = kept for a tick */
    synchronized boolean offer(Packet<?> packet) {
        if (!this.holding || this.sending == Thread.currentThread()) {
            return false;
        }
        this.held.addLast(packet);
        return true;
    }

    /** End of every tick. */
    synchronized void tickEnd() {
        if (!this.holding) {
            return;
        }
        this.since++;
        if (this.since == JUMPED) {
            this.letOut();
        } else if (this.since >= JUMPED + ROOM) {
            this.flush();
        }
    }

    /** Switched on: a fall from before then is none of ours. */
    synchronized void begin() {
        this.flush();
        this.fallen = 0.0;
        this.groundBefore = true;
        this.landings = 0;
    }

    /**
     * Steps of the old world mean nothing in a new one.
     *
     * @param sameServer whether the answers it still waits for go out
     */
    synchronized void newWorld(boolean sameServer) {
        this.held.removeIf(packet -> !sameServer || !(packet instanceof C0FPacketConfirmTransaction || packet instanceof C00PacketKeepAlive));
        this.begin();
    }

    synchronized void flush() {
        this.holding = false;
        this.letOut();
    }

    private void letOut() {
        this.sending = Thread.currentThread();
        try {
            for (Packet<?> packet; (packet = this.held.pollFirst()) != null; ) {
                if (mc.getNetHandler() != null) {
                    PacketUtil.sendPacketNoEvent(packet);
                }
            }
        } finally {
            this.sending = null;
        }
    }
}
