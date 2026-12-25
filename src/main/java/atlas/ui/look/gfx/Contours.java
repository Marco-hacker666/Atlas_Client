package atlas.ui.look.gfx;

import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class Contours {
    private Contours() {
    }

    public static List<float[]> loops(float[] f, int nx, int ny, float step, float level) {
        Map<Integer, Integer> next = new HashMap<Integer, Integer>();
        Map<Integer, float[]> at = new HashMap<Integer, float[]>();
        for (int j = -1; j < ny; j++) {
            for (int i = -1; i < nx; i++) {
                float a = get(f, nx, ny, i, j), b = get(f, nx, ny, i + 1, j), c = get(f, nx, ny, i + 1, j + 1), d = get(f, nx, ny, i, j + 1);
                int k = (a >= level ? 8 : 0) | (b >= level ? 4 : 0) | (c >= level ? 2 : 0) | (d >= level ? 1 : 0);
                if (k == 0 || k == 15) {
                    continue;
                }
                int row = (nx + 4) * 2, t = (j + 2) * row + (i + 2) * 2, m = (j + 3) * row + (i + 2) * 2, l = t + 1, r = t + 3;
                if ((a >= level) != (b >= level)) {
                    put(at, t, (i + cut(a, b, level)) * step, j * step);
                }
                if ((d >= level) != (c >= level)) {
                    put(at, m, (i + cut(d, c, level)) * step, (j + 1) * step);
                }
                if ((a >= level) != (d >= level)) {
                    put(at, l, i * step, (j + cut(a, d, level)) * step);
                }
                if ((b >= level) != (c >= level)) {
                    put(at, r, (i + 1) * step, (j + cut(b, c, level)) * step);
                }
                switch (k) {
                    case 1: next.put(l, m); break;
                    case 2: next.put(m, r); break;
                    case 3: next.put(l, r); break;
                    case 4: next.put(r, t); break;
                    case 5: next.put(l, t); next.put(r, m); break;
                    case 6: next.put(m, t); break;
                    case 7: next.put(l, t); break;
                    case 8: next.put(t, l); break;
                    case 9: next.put(t, m); break;
                    case 10: next.put(t, r); next.put(m, l); break;
                    case 11: next.put(t, r); break;
                    case 12: next.put(r, l); break;
                    case 13: next.put(r, m); break;
                    default: next.put(m, l);
                }
            }
        }
        List<float[]> out = new ArrayList<float[]>();
        while (!next.isEmpty()) {
            Integer p = next.keySet().iterator().next();
            List<float[]> l = new ArrayList<float[]>();
            while (p != null) {
                Integer q = next.remove(p);
                if (q == null) {
                    break;
                }
                l.add(at.get(p));
                p = q;
            }
            if (l.size() > 5) {
                float[] s = new float[l.size() * 4];
                for (int i = 0; i < l.size(); i++) {
                    float[] a = l.get(i), b = l.get((i + 1) % l.size());
                    s[i * 4] = a[0] * 0.75F + b[0] * 0.25F;
                    s[i * 4 + 1] = a[1] * 0.75F + b[1] * 0.25F;
                    s[i * 4 + 2] = a[0] * 0.25F + b[0] * 0.75F;
                    s[i * 4 + 3] = a[1] * 0.25F + b[1] * 0.75F;
                }
                out.add(s);
            }
        }
        return out;
    }

    private static float get(float[] f, int nx, int ny, int i, int j) {
        return i < 0 || j < 0 || i >= nx || j >= ny ? -9.0F : f[j * nx + i];
    }

    private static float cut(float a, float b, float level) {
        return Col.clamp((level - a) / (b - a), 0.02F, 0.98F);
    }

    private static void put(Map<Integer, float[]> at, int id, float x, float y) {
        if (!at.containsKey(id)) {
            at.put(id, new float[]{x, y});
        }
    }

    public static Path2D.Float path(List<float[]> loops) {
        Path2D.Float p = new Path2D.Float(Path2D.WIND_EVEN_ODD);
        for (float[] l : loops) {
            p.moveTo(l[0], l[1]);
            for (int i = 2; i < l.length; i += 2) {
                p.lineTo(l[i], l[i + 1]);
            }
            p.closePath();
        }
        return p;
    }
}
