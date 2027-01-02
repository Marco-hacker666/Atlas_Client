package atlas.ui.look;

import atlas.ui.look.gfx.Fonts;
import atlas.ui.look.gfx.Ui;

import java.util.ArrayList;
import java.util.List;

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

    static final class Run {
        final String text;
        final int tone;
        final boolean bold, under, strike;

        Run(String text, int tone, boolean bold, boolean under, boolean strike) {
            this.text = text;
            this.tone = tone;
            this.bold = bold;
            this.under = under;
            this.strike = strike;
        }
    }

    static final int FIRST = -1;

    private static final class Line {
        final String text;
        final Run[] runs;
        Fonts.Face plain, strong;
        float z, width;

        Line(String text) {
            this.text = text;
            this.runs = runs(text);
        }
    }

    private static final Line[] LINES = new Line[512];

    private static Line line(String s) {
        int h = s.hashCode(), at = (h ^ h >>> 9 ^ h >>> 18) & LINES.length - 1;
        Line l = LINES[at];
        if (l == null || !l.text.equals(s)) {
            LINES[at] = l = new Line(s);
        }
        return l;
    }

    static Run[] runs(String s) {
        List<Run> out = new ArrayList<Run>();
        int tone = FIRST;
        boolean bold = false, under = false, strike = false;
        int from = 0;
        for (int i = 0; i <= s.length(); i++) {
            boolean code = i == s.length() || s.charAt(i) == '\u00a7';
            if (!code) {
                continue;
            }
            if (i > from) {
                out.add(new Run(s.substring(from, i), tone, bold, under, strike));
            }
            if (i + 1 >= s.length()) {
                break;
            }
            char k = Character.toLowerCase(s.charAt(++i));
            from = i + 1;
            int n = CODES.indexOf(k);
            if (n >= 0 || k == 'r') {
                tone = n < 0 ? FIRST : TONES[n];
                bold = under = strike = false;
            } else if (k == 'l') {
                bold = true;
            } else if (k == 'n') {
                under = true;
            } else if (k == 'm') {
                strike = true;
            }
        }
        return out.toArray(new Run[0]);
    }

    public static float width(String s, Fonts.Face plain, Fonts.Face strong, float z) {
        Line l = line(s);
        if (l.plain != plain || l.strong != strong || l.z != z) {
            l.width = measure(s, plain, strong, z);
            l.plain = plain;
            l.strong = strong;
            l.z = z;
        }
        return l.width;
    }

    static float measure(String s, Fonts.Face plain, Fonts.Face strong, float z) {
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
        float pen = x;
        for (Run r : line(s).runs) {
            int tone = r.tone == FIRST ? first : ink.of(r.tone | first & 0xFF000000);
            Fonts.Face f = r.bold ? strong : plain;
            float w = Ui.width(f, r.text, z);
            if (edge != 0) {
                u.halo(r.text, pen, mid, f, z, tone, edge, 1.0F, 0);
            } else {
                u.text(r.text, pen, mid, f, z, tone);
            }
            if (r.under) {
                u.rect(pen, mid + z * 0.5F, w, 0.5F, tone);
            }
            if (r.strike) {
                u.rect(pen, mid, w, 0.5F, tone);
            }
            pen += w;
        }
        return pen;
    }
}
