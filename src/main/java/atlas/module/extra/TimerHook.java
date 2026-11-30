package atlas.module.extra;

import atlas.mixin.IAccessorMinecraft;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Timer;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public final class TimerHook {
    public interface Listener {
        void afterTimer(Timer timer);
    }

    private static final List<Listener> LISTENERS = new CopyOnWriteArrayList<Listener>();

    private TimerHook() {
    }

    public static void add(Listener listener) {
        LISTENERS.add(listener);
    }

    public static void afterUpdate(Timer timer) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || ((IAccessorMinecraft) mc).getTimer() != timer) {
            return;
        }
        for (Listener l : LISTENERS) {
            try {
                l.afterTimer(timer);
            } catch (RuntimeException ignored) {
            }
        }
    }
}
