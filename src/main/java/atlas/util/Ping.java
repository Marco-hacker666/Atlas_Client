package atlas.util;

import atlas.management.HitTimer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.NetworkPlayerInfo;

public final class Ping {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final int TAB_FLOOR = 2;

    private Ping() {
    }

    public static int own() {
        int tab = tab();
        if (tab >= TAB_FLOOR) {
            last = tab;
            lastServer = server();
            return tab;
        }
        HitTimer timer = HitTimer.get();
        return without(remembered(), timer == null ? -1L : timer.measured());
    }

    private static volatile int last = -1;
    private static volatile String lastServer;

    private static String server() {
        net.minecraft.client.multiplayer.ServerData data = mc.getCurrentServerData();
        return data == null ? null : data.serverIP;
    }

    private static int remembered() {
        return last >= TAB_FLOOR && lastServer != null && lastServer.equals(server()) ? last : -1;
    }

    public static int known() {
        int tab = tab();
        return tab >= TAB_FLOOR ? tab : remembered();
    }

    static int without(int remembered, long measured) {
        return remembered > 0 ? remembered : measured > 0L ? (int) measured : -1;
    }

    public static int tab() {
        try {
            NetworkPlayerInfo info = mc.getNetHandler().getPlayerInfo(mc.thePlayer.getUniqueID());
            return info != null ? info.getResponseTime() : -1;
        } catch (Exception ignored) {
            return -1;
        }
    }
}
