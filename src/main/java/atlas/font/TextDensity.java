package atlas.font;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;

/**
 * How many screen pixels one unit of text really covers.
 *
 * <p>Atlas' fonts are pictures of their letters, made once. A picture that is drawn larger than it was made is
 * stretched, and stretched letters are blurry. Whoever draws text inside a scale says so here, so that the font can
 * take a picture that was made for that size. This is told and not read back from OpenGL, because a read-back for
 * every string makes the driver wait.
 */
public final class TextDensity {
    private static final float[] STEPS = {1.25F, 1.5F, 2.0F, 2.5F, 3.0F, 4.0F, 5.0F, 6.0F, 8.0F};

    private static float scale = 1.0F;
    private static int width = -1;
    private static int height = -1;
    private static int setting = -1;
    private static boolean unicode;
    private static int factor = 2;

    private TextDensity() {
    }

    /** Text from here on is drawn {@code by} times larger. Hand the answer to {@link #leave}. */
    public static float enter(float by) {
        float before = scale;
        if (by > 0.0F && by < 100.0F) {
            scale = before * by;
        }
        return before;
    }

    public static void leave(float before) {
        scale = before;
    }

    public static float scale() {
        return scale;
    }

    /** The interface scale Minecraft uses now, with Auto worked out. */
    public static int guiFactor() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.displayWidth != width || mc.displayHeight != height || mc.gameSettings.guiScale != setting
                || mc.isUnicode() != unicode) {
            width = mc.displayWidth;
            height = mc.displayHeight;
            setting = mc.gameSettings.guiScale;
            unicode = mc.isUnicode();
            factor = new ScaledResolution(mc).getScaleFactor();
        }
        return factor;
    }

    /**
     * The size to make letters at, as a multiple of the first picture: 1 when that one is enough. Goes up in steps, so
     * that dragging a scale slider doesn't make a new picture for every stop.
     */
    static float step(float needed, float largest) {
        if (!(needed > 1.02F)) {
            return 1.0F;
        }
        float chosen = 1.0F;
        for (float step : STEPS) {
            if (step > largest) {
                break;
            }
            chosen = step;
            if (step >= needed * 0.98F) {
                break;
            }
        }
        return chosen;
    }
}
