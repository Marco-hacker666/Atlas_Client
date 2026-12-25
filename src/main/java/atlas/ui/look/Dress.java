package atlas.ui.look;

import atlas.mixin.IAccessorGuiFont;
import atlas.ui.look.gfx.Col;
import atlas.ui.look.gfx.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.GuiCommandBlock;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiScreenBook;
import net.minecraft.client.gui.GuiWinGame;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.gui.inventory.GuiEditSign;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import java.lang.reflect.Field;
import java.nio.FloatBuffer;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class Dress {
    private static GuiScreen now;
    private static Ui parts;
    private static LookFont font;
    private static FontRenderer kept;
    private static long frameAt;

    private static int skip;

    private static boolean mute;
    private static final FloatBuffer MATRIX = BufferUtils.createFloatBuffer(16);
    private static int factor = 2;

    private Dress() {
    }

    static boolean fits(GuiScreen g) {
        if (g == null || !Looks.active() || g instanceof LookScreen || Looks.drawnOver(g) || g instanceof GuiContainer || g instanceof GuiChat || g instanceof GuiScreenBook
                || g instanceof GuiEditSign || g instanceof GuiWinGame || g instanceof GuiCommandBlock) {
            return false;
        }
        return !g.getClass().getName().startsWith("atlas.") || g instanceof atlas.ui.hud.HudEditorScreen;
    }

    public static boolean on() {
        return now != null;
    }

    static void init(GuiScreen g) {
        if (fits(g)) {
            ((IAccessorGuiFont) g).setFontRendererObj(font());
        }
    }

    private static LookFont font() {
        if (font == null) {
            font = new LookFont();
        }
        return font;
    }

    static void begin(GuiScreen g) {
        if (!fits(g)) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.fontRendererObj != font()) {
            kept = mc.fontRendererObj;
            mc.fontRendererObj = font;
        }
        if (((IAccessorGuiFont) g).getFontRendererObj() != font) {
            ((IAccessorGuiFont) g).setFontRendererObj(font);
        }
        factor = new ScaledResolution(mc).getScaleFactor();
        if (parts == null) {
            parts = Looks.app().u.sibling();
        }
        parts.time(System.nanoTime());
        now = g;
        skip = 0;
    }

    static void end() {
        if (kept != null) {
            Minecraft.getMinecraft().fontRendererObj = kept;
            kept = null;
        }
        now = null;
    }

    static Ui part() {
        if (parts == null) {
            parts = Looks.app().u.sibling();
        }
        Minecraft mc = Minecraft.getMinecraft();
        MATRIX.clear();
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, MATRIX);
        float f = factor;
        parts.part(mc.displayWidth, mc.displayHeight, f * MATRIX.get(0), f * MATRIX.get(1), f * MATRIX.get(4), f * MATRIX.get(5), f * MATRIX.get(12), f * MATRIX.get(13));
        return parts;
    }

    public static boolean ground() {
        if (now == null) {
            return false;
        }
        Looks.guard(() -> Looks.app().frame(a -> a.look.ground(a.u, Minecraft.getMinecraft().theWorld != null)));
        return true;
    }

    private static final Map<Class<?>, Field> VALUES = new HashMap<Class<?>, Field>();
    private static final Field NONE;

    static {
        Field f = null;
        try {
            f = Dress.class.getDeclaredField("NONE");
        } catch (NoSuchFieldException ignored) {
        }
        NONE = f;
    }

    private static Field value(Class<?> c) {
        Field f = VALUES.get(c);
        if (f == null) {
            f = NONE;
            for (Class<?> k = c; k != null && k != GuiButton.class && f == NONE; k = k.getSuperclass()) {
                for (Field q : k.getDeclaredFields()) {
                    String n = q.getName();
                    if ((q.getType() == float.class || q.getType() == double.class) && (n.equals("sliderValue") || n.equals("field_146134_p") || n.equals("field_146156_o"))) {
                        q.setAccessible(true);
                        f = q;
                    }
                }
            }
            VALUES.put(c, f);
        }
        return f;
    }

    public static void muted(boolean on) {
        mute = on;
    }

    public static boolean muted() {
        return mute;
    }

    public static void button(GuiButton b, boolean over) {
        Field f = value(b.getClass());
        float k = -1;
        try {
            if (f != NONE) {
                k = Col.clamp(((Number) f.get(b)).floatValue());
            }
        } catch (IllegalAccessException ignored) {
            k = -1;
        }
        Ui u = part();
        try {
            String key = "b" + System.identityHashCode(b), text = net.minecraft.util.EnumChatFormatting.getTextWithoutFormattingCodes(b.displayString);
            if (k >= 0) {
                Looks.app().look.slider(u, key, b.xPosition, b.yPosition, b.width, b.height, text == null ? "" : text, k, b.enabled, over);
            } else {
                Looks.app().look.button(u, key, b.xPosition, b.yPosition, b.width, b.height, text == null ? "" : text, b.enabled, over);
            }
        } finally {
            u.end();
        }
    }

    public static void check(GuiButton b, boolean ticked, boolean over) {
        Ui u = part();
        try {
            Looks.app().look.check(u, "c" + System.identityHashCode(b), b.xPosition, b.yPosition, 11, b.displayString, ticked, b.enabled, over);
        } finally {
            u.end();
        }
    }

    public static void field(float x, float y, float w, float h, boolean focused, boolean enabled) {
        Ui u = part();
        try {
            Looks.app().look.field(u, x - 1, y - 1, w + 2, h + 2, focused, enabled);
        } finally {
            u.end();
        }
        skip = 2;
    }

    public static void list(float x, float y, float w, float h) {
        Ui u = part();
        try {
            Looks.app().look.list(u, x, y, w, h);
        } finally {
            u.end();
        }
    }

    public static void chosen(float x, float y, float w, float h) {
        Ui u = part();
        try {
            Looks.app().look.chosen(u, x, y, w, h);
        } finally {
            u.end();
        }
    }

    public static void bar(float x, float y, float h, float from, float to) {
        Ui u = part();
        try {
            Looks.app().look.bar(u, x, y, h, from, to);
        } finally {
            u.end();
        }
    }

    public static void cut(int top, int bottom) {
        Minecraft mc = Minecraft.getMinecraft();
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(0, mc.displayHeight - bottom * factor, mc.displayWidth, Math.max(0, (bottom - top) * factor));
    }

    public static void uncut() {
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
    }

    public static boolean rect(float x1, float y1, float x2, float y2, int color) {
        if (now == null) {
            return false;
        }
        if (skip > 0) {
            skip--;
            return true;
        }
        boolean world = Minecraft.getMinecraft().theWorld != null;
        Ui u = part();
        try {
            float x = Math.min(x1, x2), y = Math.min(y1, y2), w = Math.abs(x2 - x1), h = Math.abs(y2 - y1);
            int r = color >> 16 & 255, g = color >> 8 & 255, b = color & 255;
            if (Math.max(r, Math.max(g, b)) < 64) {
                int tone = Looks.app().look.panel(world);
                u.rect(x, y, w, h, Col.fade(tone, Math.min(1, (color >>> 24) / 160.0F)));
            } else {
                u.rect(x, y, w, h, Looks.app().look.ink(color, world));
            }
        } finally {
            u.end();
        }
        return true;
    }

    public static void tip(List<String> lines, int x, int y, int width, int height) {
        if (lines.isEmpty()) {
            return;
        }
        FontRenderer f = font();
        int w = 0;
        for (String s : lines) {
            w = Math.max(w, f.getStringWidth(s));
        }
        int h = 8 + (lines.size() - 1) * 10, px = x + 12, py = y - 12;
        if (px + w + 8 > width) {
            px = Math.max(4, x - 16 - w);
        }
        py = Math.max(6, Math.min(py, height - h - 6));
        Ui u = part();
        try {
            Looks.app().look.tip(u, px - 6, py - 6, w + 12, h + 11);
        } finally {
            u.end();
        }
        for (String s : lines) {
            f.drawString(s, px, py, 0xFFFFFFFF, false);
            py += 10;
        }
    }
}
