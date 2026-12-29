package atlas.module.modules;

import atlas.util.PacketUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C00PacketKeepAlive;
import net.minecraft.network.play.client.C0FPacketConfirmTransaction;

import java.util.ArrayDeque;
import java.util.Deque;

final class FallPush {
    private static final Minecraft mc = Minecraft.getMinecraft();

    private static final double HARMLESS = 3.0;

    private static final int JUMPED = 2;
    private static final int ROOM = 3;

    private final Deque<Packet<?>> held = new ArrayDeque<Packet<?>>();
    private Thread sending;
    private boolean holding;
    private int since;
    private double fallen;
    private boolean groundBefore = true;
    int landings;

    static boolean hurts(double fallen, double lastStep) {
        return fallen - lastStep > HARMLESS;
    }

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

    synchronized boolean offer(Packet<?> packet) {
        if (!this.holding || this.sending == Thread.currentThread()) {
            return false;
        }
        this.held.addLast(packet);
        return true;
    }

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

    synchronized void begin() {
        this.flush();
        this.fallen = 0.0;
        this.groundBefore = true;
        this.landings = 0;
    }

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
