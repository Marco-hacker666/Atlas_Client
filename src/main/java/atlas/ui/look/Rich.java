package atlas.ui.look;

import atlas.ui.look.gfx.Fonts;
import atlas.ui.look.gfx.Ui;

public final class Rich {
    private static final int[] TONES = new int[16];
    private static final String CODES = "0123456789abcdef";

    static {
        for (int i = 0; i < 16; i++) {
            int b = (i >> 3 & 1) * 85, r = (i >> 2 & 1) * 170 + b, g = (i >> 1 & 1) * 170 + b, l = (i & 1) * 170 + b;
            TONES[i] = (i == 6 ? r + 85 : r) << 16 | g << 8 | l;
        }
    }

    public interface Ink {
        int of(int argb);
    }

    private Rich() {
    }

    public static float width(String s, Fonts.Face plain, Fonts.Face strong, float z) {
        float w = 0;
        Fonts.Face f = plain;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\u00a7' && i + 1 < s.length()) {
                char k = Character.toLowerCase(s.charAt(++i));
                f = k == 'l' ? strong : k == 'r' || CODES.indexOf(k) >= 0 ? plain : f;
            } else {
                w += f.advance(c) * z;
            }
        }
        return w;
    }

    public static float draw(Ui u, String s, float x, float mid, Fonts.Face plain, Fonts.Face strong, float z, int first, Ink ink, int edge) {
        int tone = first;
        float pen = x;
        boolean bold = false, under = false, strike = false;
        int from = 0;
        for (int i = 0; i <= s.length(); i++) {
            boolean code = i == s.length() || s.charAt(i) == '\u00a7';
            if (!code) {
                continue;
            }
            if (i > from) {
                String run = s.substring(from, i);
                Fonts.Face f = bold ? strong : plain;
                float w = Ui.width(f, run, z);
                if (edge != 0) {
                    u.halo(run, pen, mid, f, z, tone, edge, 1.0F, 0);
                } else {
                    u.text(run, pen, mid, f, z, tone);
                }
                if (under) {
                    u.rect(pen, mid + z * 0.5F, w, 0.5F, tone);
                }
                if (strike) {
                    u.rect(pen, mid, w, 0.5F, tone);
                }
                pen += w;
            }
            if (i + 1 >= s.length()) {
                break;
            }
            char k = Character.toLowerCase(s.charAt(++i));
            from = i + 1;
            int n = CODES.indexOf(k);
            if (n >= 0 || k == 'r') {
                tone = n < 0 ? first : ink.of(TONES[n] | first & 0xFF000000);
                bold = under = strike = false;
            } else if (k == 'l') {
                bold = true;
            } else if (k == 'n') {
                under = true;
            } else if (k == 'm') {
                strike = true;
            }
        }
        return pen;
    }
}
