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

/**
 * Whether a keep-alive may go ahead of what is being held back. A slow connection delays keep-alives and confirmations alike, so an answered keep-alive between unanswered confirmations gives the hold away.
 * Only a server that asks for no confirmations leaves nothing to compare with; there keep-alives go on, because some anticheats count them (NoCheatPlus).
 * It is decided once for each server: were it to change in the middle of a hold, a later keep-alive would overtake one that is held.
 */
public final class ConfirmOrder {
    /** So many within this time are an anticheat's; a refused click in the inventory asks for one now and then, too. */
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
