package atlas.events;

import atlas.event.events.callables.EventCancellable;
import atlas.event.types.EventType;
import net.minecraft.network.Packet;

public class PacketEvent extends EventCancellable {
    private final EventType type;
    private final Packet<?> packet;
    private final Object connection;

    public PacketEvent(EventType type, Packet<?> packet) {
        this(type, packet, null);
    }

    public PacketEvent(EventType type, Packet<?> packet, Object connection) {
        this.type = type;
        this.packet = packet;
        this.connection = connection;
    }

    public EventType getType() {
        return this.type;
    }

    public Packet<?> getPacket() {
        return this.packet;
    }

    public Object getConnection() {
        return this.connection;
    }
}
