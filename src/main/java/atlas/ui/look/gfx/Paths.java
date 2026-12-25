package atlas.ui.look.gfx;

import java.awt.geom.AffineTransform;
import java.awt.geom.Arc2D;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.List;

public final class Paths {
    private Paths() {
    }

    public static Path2D parse(String d) {
        Path2D.Float p = new Path2D.Float(Path2D.WIND_EVEN_ODD);
        List<String> t = tokens(d);
        char cmd = 'M';
        float x = 0.0F, y = 0.0F, sx = 0.0F, sy = 0.0F, cx = 0.0F, cy = 0.0F;
        boolean curved = false;
        int i = 0;
        while (i < t.size()) {
            char c = t.get(i).charAt(0);
            if (Character.isLetter(c)) {
                cmd = c;
                i++;
            }
            boolean rel = Character.isLowerCase(cmd);
            float ox = rel ? x : 0.0F, oy = rel ? y : 0.0F;
            switch (Character.toUpperCase(cmd)) {
                case 'M':
                    x = ox + num(t, i++);
                    y = oy + num(t, i++);
                    p.moveTo(x, y);
                    sx = x;
                    sy = y;
                    cmd = rel ? 'l' : 'L';
                    break;
                case 'L':
                    x = ox + num(t, i++);
                    y = oy + num(t, i++);
                    p.lineTo(x, y);
                    break;
                case 'H':
                    x = ox + num(t, i++);
                    p.lineTo(x, y);
                    break;
                case 'V':
                    y = oy + num(t, i++);
                    p.lineTo(x, y);
                    break;
                case 'C': {
                    float x1 = ox + num(t, i++), y1 = oy + num(t, i++), x2 = ox + num(t, i++), y2 = oy + num(t, i++);
                    x = ox + num(t, i++);
                    y = oy + num(t, i++);
                    p.curveTo(x1, y1, x2, y2, x, y);
                    cx = x2;
                    cy = y2;
                    curved = true;
                    continue;
                }
                case 'S': {
                    float x1 = curved ? 2.0F * x - cx : x, y1 = curved ? 2.0F * y - cy : y, x2 = ox + num(t, i++), y2 = oy + num(t, i++);
                    x = ox + num(t, i++);
                    y = oy + num(t, i++);
                    p.curveTo(x1, y1, x2, y2, x, y);
                    cx = x2;
                    cy = y2;
                    curved = true;
                    continue;
                }
                case 'A': {
                    float rx = num(t, i++), ry = num(t, i++), rot = num(t, i++);
                    boolean large = num(t, i++) != 0.0F, sweep = num(t, i++) != 0.0F;
                    float ex = ox + num(t, i++), ey = oy + num(t, i++);
                    arc(p, x, y, rx, ry, rot, large, sweep, ex, ey);
                    x = ex;
                    y = ey;
                    break;
                }
                case 'Z':
                    p.closePath();
                    x = sx;
                    y = sy;
                    break;
                default:
                    throw new IllegalArgumentException("path: " + cmd);
            }
            curved = false;
        }
        return p;
    }

    private static float num(List<String> t, int i) {
        return Float.parseFloat(t.get(i));
    }

    private static List<String> tokens(String d) {
        List<String> out = new ArrayList<String>();
        int n = d.length(), i = 0;
        while (i < n) {
            char c = d.charAt(i);
            if (Character.isLetter(c)) {
                out.add(String.valueOf(c));
                i++;
            } else if (c == '-' || c == '.' || Character.isDigit(c)) {
                int s = i++;
                boolean dot = c == '.';
                while (i < n && (Character.isDigit(d.charAt(i)) || d.charAt(i) == '.' && !dot)) {
                    dot |= d.charAt(i) == '.';
                    i++;
                }
                if (i < n && (d.charAt(i) == 'e') && i + 1 < n && (d.charAt(i + 1) == '-' || Character.isDigit(d.charAt(i + 1)))) {
                    i += 2;
                    while (i < n && Character.isDigit(d.charAt(i))) {
                        i++;
                    }
                }
                out.add(d.substring(s, i));
            } else {
                i++;
            }
        }
        return out;
    }

    private static void arc(Path2D.Float p, double x0, double y0, double rx, double ry, double deg, boolean large, boolean sweep, double x, double y) {
        if (rx == 0.0 || ry == 0.0 || x0 == x && y0 == y) {
            p.lineTo(x, y);
            return;
        }
        double phi = Math.toRadians(deg), cos = Math.cos(phi), sin = Math.sin(phi), dx = (x0 - x) / 2.0, dy = (y0 - y) / 2.0;
        double x1 = cos * dx + sin * dy, y1 = -sin * dx + cos * dy, k = x1 * x1 / (rx * rx) + y1 * y1 / (ry * ry);
        if (k > 1.0) {
            rx *= Math.sqrt(k);
            ry *= Math.sqrt(k);
        }
        double q = (rx * rx * ry * ry - rx * rx * y1 * y1 - ry * ry * x1 * x1) / (rx * rx * y1 * y1 + ry * ry * x1 * x1);
        double f = (large == sweep ? -1.0 : 1.0) * Math.sqrt(Math.max(0.0, q)), cx1 = f * rx * y1 / ry, cy1 = -f * ry * x1 / rx;
        double cx = cos * cx1 - sin * cy1 + (x0 + x) / 2.0, cy = sin * cx1 + cos * cy1 + (y0 + y) / 2.0;
        double a = Math.toDegrees(Math.atan2((y1 - cy1) / ry, (x1 - cx1) / rx)), b = Math.toDegrees(Math.atan2((-y1 - cy1) / ry, (-x1 - cx1) / rx)), e = b - a;
        if (sweep && e < 0.0) {
            e += 360.0;
        } else if (!sweep && e > 0.0) {
            e -= 360.0;
        }
        Arc2D.Double arc = new Arc2D.Double(cx - rx, cy - ry, rx * 2.0, ry * 2.0, -a, -e, Arc2D.OPEN);
        p.append(deg == 0.0 ? arc : AffineTransform.getRotateInstance(phi, cx, cy).createTransformedShape(arc), true);
    }
}
