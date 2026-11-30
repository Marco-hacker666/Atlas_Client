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

    /** @param connection the net handler of the connection a received packet arrived on */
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

    /**
     * The net handler of the connection a received play packet arrived on, taken from that connection itself,
     * so a holder can tell an old connection's packet from the current one's. Null where it is not known.
     */
    public Object getConnection() {
        return this.connection;
    }
}
