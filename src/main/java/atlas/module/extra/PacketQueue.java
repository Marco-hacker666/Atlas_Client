package atlas.module.extra;

import atlas.events.PacketEvent;
import atlas.util.PacketUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.network.Packet;
import net.minecraft.network.ThreadQuickExitException;

import java.util.concurrent.ConcurrentLinkedQueue;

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

    @SuppressWarnings("unchecked")
    private static <T extends net.minecraft.network.INetHandler> void process(Packet<T> packet) {
        try {
            packet.processPacket((T) Minecraft.getMinecraft().getNetHandler());
        } catch (ThreadQuickExitException ignored) {
        }
    }
}
