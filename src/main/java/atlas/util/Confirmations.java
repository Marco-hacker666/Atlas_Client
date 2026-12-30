package atlas.util;

import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import de.florianmichael.vialoadingbase.ViaLoadingBase;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C0FPacketConfirmTransaction;
import net.minecraft.network.play.server.S32PacketConfirmTransaction;

public final class Confirmations {
    private Confirmations() {
    }

    public static Integer question(Packet<?> packet) {
        if (packet instanceof S32PacketConfirmTransaction) {
            S32PacketConfirmTransaction asked = (S32PacketConfirmTransaction) packet;
            boolean pings = pings();
            return !pings && asked.func_148888_e() ? null : question(asked.getWindowId(), asked.getActionNumber(), pings);
        }
        if (packet instanceof C0FPacketConfirmTransaction) {
            C0FPacketConfirmTransaction answer = (C0FPacketConfirmTransaction) packet;
            return question(answer.getWindowId(), answer.getUid(), pings());
        }
        return null;
    }

    static Integer question(int window, int number, boolean pings) {
        return pings ? Integer.valueOf(window) : window == 0 ? Integer.valueOf(number) : null;
    }

    private static boolean pings() {
        ViaLoadingBase via = ViaLoadingBase.getInstance();
        return via != null && via.getTargetVersion().newerThanOrEqualTo(ProtocolVersion.v1_17);
    }
}
