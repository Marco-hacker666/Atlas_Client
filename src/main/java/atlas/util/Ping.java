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
        HitTimer timer = HitTimer.get();
        return without(known(), timer == null ? -1L : timer.measured());
    }

    private static final PingFigure FIGURE = new PingFigure();
    private static java.lang.ref.WeakReference<Object> world = new java.lang.ref.WeakReference<Object>(null);

    public static void watch() {
        if (mc.theWorld == null) {
            return;
        }
        long now = System.currentTimeMillis();
        if (world.get() != mc.theWorld) {
            world = new java.lang.ref.WeakReference<Object>(mc.theWorld);
            net.minecraft.client.multiplayer.ServerData data = mc.getCurrentServerData();
            FIGURE.joined(data == null ? null : data.serverIP, now);
        }
        FIGURE.see(tab(), TAB_FLOOR, now);
    }

    public static int known() {
        return FIGURE.settled();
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
