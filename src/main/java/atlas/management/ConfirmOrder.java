package atlas.management;

import atlas.event.EventTarget;
import atlas.event.types.EventType;
import atlas.event.types.Priority;
import atlas.events.PacketEvent;
import atlas.module.modules.PingFix;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C00PacketKeepAlive;
import net.minecraft.network.play.server.S00PacketKeepAlive;
import net.minecraft.network.play.server.S01PacketJoinGame;
import net.minecraft.network.play.server.S32PacketConfirmTransaction;

public final class ConfirmOrder {
    private static final int MANY = 10;
    private static final long WITHIN = 5000L;

    private static volatile boolean asks;
    private static int count;
    private static long since;

    public static boolean mayPass(Packet<?> packet) {
        return (packet instanceof C00PacketKeepAlive || packet instanceof S00PacketKeepAlive) && (PingFix.exempt(packet) || !asks);
    }

    @EventTarget(Priority.HIGHEST)
    public void onPacket(PacketEvent event) {
        if (event.getType() != EventType.RECEIVE) {
            return;
        }
        if (event.getPacket() instanceof S01PacketJoinGame) {
            joined();
        } else if (event.getPacket() instanceof S32PacketConfirmTransaction) {
            asked(System.currentTimeMillis());
        }
    }

    static synchronized void joined() {
        asks = false;
        count = 0;
    }

    static synchronized void asked(long now) {
        if (count == 0 || now - since > WITHIN) {
            since = now;
            count = 0;
        }
        asks |= ++count >= MANY;
    }
}
