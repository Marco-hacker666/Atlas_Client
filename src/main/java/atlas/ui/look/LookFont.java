package atlas.ui.look;

import atlas.ui.look.gfx.Fonts;
import atlas.ui.look.gfx.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.util.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

final class LookFont extends FontRenderer {
    private static final float SIZE = 9.0F;

    private final boolean hud;

    LookFont() {
        this(false);
    }

    LookFont(boolean hud) {
        super(Minecraft.getMinecraft().gameSettings, new ResourceLocation("textures/font/ascii.png"), Minecraft.getMinecraft().getTextureManager(), false);
        this.onResourceManagerReload(Minecraft.getMinecraft().getResourceManager());
        this.hud = hud;
    }

    private static Fonts.Face face(boolean strong) {
        return Looks.app().look.face(strong);
    }

    private static float size() {
        return SIZE * Looks.app().look.grow();
    }

    private static float width(String s) {
        return Rich.width(s, face(false), face(true), size());
    }

    @Override
    public int getStringWidth(String s) {
        return s == null ? 0 : (int) Math.ceil(width(s));
    }

    @Override
    public int getCharWidth(char c) {
        return c == '\u00a7' ? -1 : (int) Math.ceil(face(false).advance(c) * size());
    }

    @Override
    public int drawString(String s, float x, float y, int color, boolean shadow) {
        if (s == null || s.isEmpty()) {
            return (int) x;
        }
        if ((color & 0xFC000000) == 0) {
            color |= 0xFF000000;
        }
        if (this.hud) {
            return LookHud.write(s, x, y, color, shadow, face(false), face(true), size());
        }
        final boolean world = Minecraft.getMinecraft().theWorld != null;
        final Look look = Looks.app().look;
        Ui u = Dress.part();
        try {
            return (int) Math.ceil(Rich.draw(u, s, x, y + 4.0F, face(false), face(true), size(), look.ink(color, world), c -> look.ink(c, world), 0));
        } finally {
            u.end();
        }
    }

    @Override
    public int drawString(String s, int x, int y, int color) {
        return this.drawString(s, x, y, color, false);
    }

    @Override
    public int drawStringWithShadow(String s, float x, float y, int color) {
        return this.drawString(s, x, y, color, true);
    }

    @Override
    public String trimStringToWidth(String s, int w, boolean fromEnd) {
        if (!fromEnd) {
            int i = 0;
            while (i < s.length() && width(s.substring(0, i + 1)) <= w) {
                i++;
            }
            return s.substring(0, i);
        }
        int i = s.length();
        while (i > 0 && width(s.substring(i - 1)) <= w) {
            i--;
        }
        return s.substring(i);
    }

    @Override
    public String trimStringToWidth(String s, int w) {
        return this.trimStringToWidth(s, w, false);
    }

    @Override
    public List<String> listFormattedStringToWidth(String s, int w) {
        List<String> out = new ArrayList<String>();
        for (String part : s.split("\n", -1)) {
            String line = "";
            for (String word : part.split(" ", -1)) {
                String next = line.isEmpty() ? word : line + " " + word;
                if (!line.isEmpty() && width(next) > w) {
                    out.add(line);
                    next = getFormatFromString(line) + word;
                }

                while (width(next) > w && next.length() > 1) {
                    String cut = this.trimStringToWidth(next, w);
                    if (cut.isEmpty()) {
                        break;
                    }
                    out.add(cut);
                    next = getFormatFromString(cut) + next.substring(cut.length());
                }
                line = next;
            }
            out.add(line);
        }
        return out;
    }

    @Override
    public void drawSplitString(String s, int x, int y, int w, int color) {
        for (String line : this.listFormattedStringToWidth(s, w)) {
            this.drawString(line, x, y, color, false);
            y += this.FONT_HEIGHT;
        }
    }

    @Override
    public int splitStringWidth(String s, int w) {
        return this.FONT_HEIGHT * this.listFormattedStringToWidth(s, w).size();
    }
}
