package atlas.ui.look;

import atlas.ui.look.gfx.Ui;
import net.minecraftforge.fml.common.ProgressManager;
import org.lwjgl.opengl.Display;

import java.util.Iterator;

public final class LookSplash {
    private static Ui ui;
    private static Look look;
    private static boolean off;
    private static float shown;

    private LookSplash() {
    }

    public static void draw() {
        if (off) {
            return;
        }
        try {
            if (look == null) {
                String style = LookSettings.get().style;
                if (style.equals(LookSettings.PREVIOUS)) {
                    off = true;
                    return;
                }
                look = style.equals(LookSettings.CHART) ? new atlas.ui.look.chart.ChartLook() : new atlas.ui.look.glass.GlassLook();
                ui = new Ui(true);
            }
            String step = "Starting";
            float part = 0, size = 1;
            for (Iterator<ProgressManager.ProgressBar> it = ProgressManager.barIterator(); it.hasNext(); ) {
                ProgressManager.ProgressBar b = it.next();
                float steps = Math.max(1, b.getSteps());
                part += size * Math.max(0, b.getStep() - 1) / steps;
                size /= steps;
                String m = b.getMessage();
                step = b.getTitle() + (m == null || m.isEmpty() ? "" : ": " + m);
            }

            shown = Math.max(shown, shown + (Math.min(1, part) - shown) * 0.06F);
            int w = Display.getWidth(), h = Display.getHeight();
            ui.begin(w, h, App.scale(w, h), System.nanoTime());
            try {
                look.splash(ui, shown, step);
            } finally {
                ui.end();
            }
        } catch (Throwable t) {
            off = true;
            System.err.println("[Atlas] start-up picture off: " + t);
        }
    }

    static void free() {
        off = true;
        if (ui != null) {
            ui.delete();
            ui = null;
            look = null;
        }
    }
}
