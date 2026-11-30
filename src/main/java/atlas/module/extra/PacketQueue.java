package atlas.module.extra;

import atlas.events.PacketEvent;
import atlas.mixin.IAccessorMinecraft;
import atlas.util.PacketUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.network.INetHandler;
import net.minecraft.network.Packet;
import net.minecraft.network.ThreadQuickExitException;
import net.minecraft.network.play.server.S01PacketJoinGame;
import net.minecraft.network.play.server.S07PacketRespawn;
import net.minecraft.network.play.server.S40PacketDisconnect;
import net.minecraft.util.Util;

import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.FutureTask;
import java.util.function.Consumer;
import java.util.function.Supplier;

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

    public void release() {
        if (this.incoming) {
            // no lock of this queue: see OrderedRelease (the order is kept by the task queue's lock)
            releaseInOrder(this.queue::poll);
            return;
        }
        synchronized (this) {
            if (Minecraft.getMinecraft().getNetHandler() == null) {
                this.queue.clear();
                return;
            }
            Packet<?> p;
            while ((p = this.queue.poll()) != null) {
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

    private static final Supplier<NetHandlerPlayClient> CONNECTION = new Supplier<NetHandlerPlayClient>() {
        @Override
        public NetHandlerPlayClient get() {
            return Minecraft.getMinecraft().getNetHandler();
        }
    };

    private static final Consumer<Packet<?>> APPLY = new Consumer<Packet<?>>() {
        @Override
        public void accept(Packet<?> packet) {
            apply(packet, Minecraft.getMinecraft().getNetHandler());
        }
    };

    private static final Consumer<FutureTask<?>> RUN = new Consumer<FutureTask<?>>() {
        @Override
        public void accept(FutureTask<?> task) {
            Util.runTask(task, ((IAccessorMinecraft) Minecraft.getMinecraft()).getLogger());
        }
    };

    /**
     * Lets go the incoming packets {@code source} gives, in the order they were held, from any thread
     * (see {@link OrderedRelease}): queued behind the client thread's tasks, applied there, and only on the
     * connection they were let go on.
     */
    public static int releaseInOrder(Supplier<Packet<?>> source) {
        Minecraft mc = Minecraft.getMinecraft();
        return OrderedRelease.release(((IAccessorMinecraft) mc).getScheduledTasks(), source, APPLY, CONNECTION,
                mc.isCallingFromMinecraftThread(), RUN);
    }

    @SuppressWarnings("unchecked")
    private static <T extends INetHandler> void apply(Packet<T> packet, NetHandlerPlayClient handler) {
        if (handler == null) {
            return;
        }
        try {
            packet.processPacket((T) handler);
        } catch (ThreadQuickExitException ignored) {
        }
    }
}
