package atlas.module.extra;

import atlas.events.PacketEvent;
import atlas.mixin.IAccessorMinecraft;
import atlas.util.PacketUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.network.Packet;
import net.minecraft.network.ThreadQuickExitException;
import net.minecraft.network.play.server.S01PacketJoinGame;
import net.minecraft.network.play.server.S07PacketRespawn;
import net.minecraft.network.play.server.S40PacketDisconnect;
import net.minecraft.util.Util;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.FutureTask;

public final class PacketQueue {
    private final String holder;
    private final boolean incoming;
    private final ConcurrentLinkedQueue<Packet<?>> queue = new ConcurrentLinkedQueue<Packet<?>>();

    public PacketQueue(String holder, boolean incoming) {
        this.holder = holder;
        this.incoming = incoming;
        if (incoming) {
            atlas.management.PacketHub.registerIncoming(holder, this::size, this::release);
        } else {
            atlas.management.PacketHub.registerSide(holder, this::size);
        }
    }

    public int size() {
        return this.queue.size();
    }

    public boolean hold(PacketEvent event) {
        if (this.queue.size() >= 2000 || !atlas.management.PacketHub.take(event, this.holder)) {
            return false;
        }
        this.queue.add(event.getPacket());
        return true;
    }

    public synchronized void release() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.getNetHandler() == null) {
            this.queue.clear();
            return;
        }
        if (this.incoming && !this.queue.isEmpty()) {
            applyQueuedFirst();
        }
        Packet<?> p;
        while ((p = this.queue.poll()) != null) {
            if (this.incoming) {
                process(p);
            } else {
                PacketUtil.sendPacketNoEvent(p);
            }
        }
    }

    public void clear() {
        this.queue.clear();
    }

    /**
     * The packets that end the current world (or the connection). Everything held before one of them belongs to
     * the old world, so it is let go ahead of it, and nothing that comes after it is ever dropped for being late.
     */
    public static boolean endsWorld(Packet<?> packet) {
        return packet instanceof S01PacketJoinGame || packet instanceof S07PacketRespawn
                || packet instanceof S40PacketDisconnect;
    }

    /**
     * A held packet let go on the network thread is not applied there: vanilla queues it for the client thread.
     * One let go on the client thread is applied at once. So before applying held packets on the client thread,
     * run what the network thread already queued (those came first), or a later packet would overtake them.
     * Inside the game loop's own run of those tasks nothing is done: the loop goes on with them in order.
     */
    public static void applyQueuedFirst() {
        Minecraft mc = Minecraft.getMinecraft();
        if (!mc.isCallingFromMinecraftThread()) {
            return;
        }
        Queue<FutureTask<?>> tasks = ((IAccessorMinecraft) mc).getScheduledTasks();
        if (tasks == null || Thread.holdsLock(tasks)) {
            return;
        }
        synchronized (tasks) {
            FutureTask<?> task;
            while ((task = tasks.poll()) != null) {
                Util.runTask(task, ((IAccessorMinecraft) mc).getLogger());
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static <T extends net.minecraft.network.INetHandler> void process(Packet<T> packet) {
        try {
            packet.processPacket((T) Minecraft.getMinecraft().getNetHandler());
        } catch (ThreadQuickExitException ignored) {
        }
    }
}
