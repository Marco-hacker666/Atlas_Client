package atlas.ui.look.gfx;

import java.awt.Font;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.io.InputStream;
import java.util.concurrent.ConcurrentHashMap;

public final class Fonts {
    static final FontRenderContext FRC = new FontRenderContext(null, true, true);
    private static final ConcurrentHashMap<String, Face> FACES = new ConcurrentHashMap<String, Face>();
    private static final Font SYSTEM = new Font("Dialog", Font.PLAIN, 100);

    private Fonts() {
    }

    public static final class Face {
        public final String file;
        final Font font;
        private final float[] latin = new float[0x250];
        private final ConcurrentHashMap<Character, Float> rest = new ConcurrentHashMap<Character, Float>();

        Face(String file, Font font) {
            this.file = file;
            this.font = font;
        }

        Font fontFor(char c) {
            return this.font.canDisplay(c) ? this.font : SYSTEM;
        }

        public float advance(char c) {
            if (c < this.latin.length) {
                float w = this.latin[c];
                if (w == 0.0F) {
                    this.latin[c] = w = this.measure(c) + 1.0E-6F;
                }
                return w;
            }
            Float w = this.rest.get(c);
            if (w == null) {
                this.rest.put(c, w = this.measure(c));
            }
            return w;
        }

        private float measure(char c) {
            GlyphVector v = this.fontFor(c).createGlyphVector(FRC, new char[]{c});
            return v.getGlyphMetrics(0).getAdvanceX() / 100.0F;
        }
    }

    public static Face face(String file) {
        Face face = FACES.get(file);
        if (face == null) {
            Font font = SYSTEM;
            try (InputStream in = Fonts.class.getResourceAsStream("/assets/atlas/font/" + file)) {
                if (in != null) {
                    font = Font.createFont(Font.TRUETYPE_FONT, in).deriveFont(100.0F);
                }
            } catch (Exception e) {
                System.err.println("[Atlas] font " + file + ": " + e);
            }
            Face made = new Face(file, font);
            face = FACES.putIfAbsent(file, made);
            if (face == null) {
                face = made;
            }
        }
        return face;
    }

    public static float width(Face face, CharSequence text, float size, float track) {
        float w = 0.0F;
        int n = text.length();
        for (int i = 0; i < n; i++) {
            w += face.advance(text.charAt(i));
        }
        return n == 0 ? 0.0F : (w + (n - 1) * track) * size;
    }
}
