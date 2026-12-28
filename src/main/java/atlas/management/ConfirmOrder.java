package atlas.management;

import atlas.event.EventTarget;
import atlas.event.types.EventType;
import atlas.event.types.Priority;
import atlas.events.PacketEvent;
import atlas.module.modules.PingFix;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C00PacketKeepAlive;
import net.minecraft.network.play.server.S00PacketKeepAlive;
import net.minecraft.network.play.server.S32PacketConfirmTransaction;

/**
 * Whether a keep-alive may go ahead of what is being held back. A slow connection delays keep-alives and confirmations alike, so an answered keep-alive between unanswered confirmations gives the hold away.
 * Only a server that asks for no confirmations leaves nothing to compare with; there keep-alives go on, because some anticheats count them (NoCheatPlus).
 */
public final class ConfirmOrder {
    private static final long QUIET = 5000L;
    private static volatile long asked;

    public static boolean mayPass(Packet<?> packet) {
        return (packet instanceof C00PacketKeepAlive || packet instanceof S00PacketKeepAlive) && (PingFix.exempt(packet) || System.currentTimeMillis() - asked > QUIET);
    }

    @EventTarget(Priority.HIGHEST)
    public void onPacket(PacketEvent event) {
        if (event.getType() == EventType.RECEIVE && event.getPacket() instanceof S32PacketConfirmTransaction) {
            asked = System.currentTimeMillis();
        }
    }
}
