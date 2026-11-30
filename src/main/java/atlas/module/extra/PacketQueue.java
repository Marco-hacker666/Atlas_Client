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
import java.util.function.Function;
import java.util.function.Supplier;

public final class PacketQueue {
    private final String holder;
    private final boolean incoming;
    private final ConcurrentLinkedQueue<Held> queue = new ConcurrentLinkedQueue<Held>();

    /** A held packet and the connection it came on (or, sent, the one it was meant for). */
    private static final class Held {
        final Packet<?> packet;
        final Object origin;

        Held(Packet<?> packet, Object origin) {
            this.packet = packet;
            this.origin = origin;
        }
    }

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
        this.queue.add(new Held(event.getPacket(), originOf(event)));
        return true;
    }

    public void release() {
        if (this.incoming) {
            // no lock of this queue: see OrderedRelease (the order is kept by the task queue's lock)
            releaseInOrder(new Supplier<Held>() {
                @Override
                public Held get() {
                    return PacketQueue.this.queue.poll();
                }
            }, HELD_PACKET, HELD_ORIGIN);
            return;
        }
        synchronized (this) {
            Object current = Minecraft.getMinecraft().getNetHandler();
            if (current == null) {
                this.queue.clear();
                return;
            }
            Held held;
            while ((held = this.queue.poll()) != null) {
                // a packet meant for a connection that is gone is not sent on the next one
                if (held.origin == current) {
                    PacketUtil.sendPacketNoEvent(held.packet);
                }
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
     * The connection a packet belongs to: the one a received packet arrived on (taken from that connection, see
     * {@link PacketEvent#getConnection()}), else the current one.
     */
    public static Object originOf(PacketEvent event) {
        Object connection = event.getConnection();
        return connection != null ? connection : Minecraft.getMinecraft().getNetHandler();
    }

    private static final Function<Held, Packet<?>> HELD_PACKET = new Function<Held, Packet<?>>() {
        @Override
        public Packet<?> apply(Held held) {
            return held.packet;
        }
    };

    private static final Function<Held, Object> HELD_ORIGIN = new Function<Held, Object>() {
        @Override
        public Object apply(Held held) {
            return held.origin;
        }
    };

    private static final Supplier<NetHandlerPlayClient> CONNECTION = new Supplier<NetHandlerPlayClient>() {
        @Override
        public NetHandlerPlayClient get() {
            return Minecraft.getMinecraft().getNetHandler();
        }
    };

    private static final Consumer<FutureTask<?>> RUN = new Consumer<FutureTask<?>>() {
        @Override
        public void accept(FutureTask<?> task) {
            Util.runTask(task, ((IAccessorMinecraft) Minecraft.getMinecraft()).getLogger());
        }
    };

    /**
     * Whether this runs inside the game loop's own run of the client-thread tasks (it holds their lock). A
     * holder must not wait for its own lock there: a network-thread release may hold that lock while it waits
     * to queue a packet behind those tasks.
     */
    public static boolean insideTaskRun() {
        Minecraft mc = Minecraft.getMinecraft();
        return mc.isCallingFromMinecraftThread() && Thread.holdsLock(((IAccessorMinecraft) mc).getScheduledTasks());
    }

    /**
     * Lets go the held incoming packets {@code source} gives, in the order they were held, from any thread
     * (see {@link OrderedRelease}): queued behind the client thread's tasks, applied there, and only on the
     * connection each one arrived on.
     */
    public static <T> int releaseInOrder(Supplier<T> source, final Function<T, Packet<?>> packetOf,
                                         Function<T, ?> originOf) {
        Minecraft mc = Minecraft.getMinecraft();
        return OrderedRelease.release(((IAccessorMinecraft) mc).getScheduledTasks(), source, originOf,
                new Consumer<T>() {
                    @Override
                    public void accept(T held) {
                        apply(packetOf.apply(held), Minecraft.getMinecraft().getNetHandler());
                    }
                }, CONNECTION, mc.isCallingFromMinecraftThread(), RUN);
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
