package atlas.hand;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class HandTrack {
    public static final String HEADER = "tick,id,yaw,pitch,ex,ey,ez,tx,ty,tz,half,height,clicks,t_hurt,p_hurt,flags";

    public static final int HIDDEN = 64;

    static final int SHORTEST = 25;

    private static final double SNAP = 120.0;

    final Body[] body;
    final double[] eyeX;
    final double[] eyeY;
    final double[] eyeZ;
    final float[] yaw;
    final float[] pitch;

    final double count;

    HandTrack(Body[] body, double[] eyeX, double[] eyeY, double[] eyeZ, float[] yaw, float[] pitch, double count) {
        this.body = body;
        this.eyeX = eyeX;
        this.eyeY = eyeY;
        this.eyeZ = eyeZ;
        this.yaw = yaw;
        this.pitch = pitch;
        this.count = count;
    }

    int length() {
        return this.yaw.length;
    }

    Sight sight(int i, double height) {
        return Sight.of(this.body[i], this.eyeX[i], this.eyeY[i], this.eyeZ[i], height);
    }

    HandTrack withLook(float[] yaw, float[] pitch) {
        return new HandTrack(this.body, this.eyeX, this.eyeY, this.eyeZ, yaw, pitch, this.count);
    }

    public static double count(double sensitivity) {
        double f = sensitivity * 0.6 + 0.2;
        return f * f * f * 1.2;
    }

    public static String title(double sensitivity) {
        return String.format(Locale.ROOT, "# atlas hand-recorder v1, sensitivity=%.4f", sensitivity);
    }

    public static String row(int tick, int id, float yaw, float pitch, double ex, double ey, double ez, Body body, int clicks,
                             int targetHurt, int ownHurt, int flags) {
        return String.format(Locale.ROOT, "%d,%d,%.4f,%.4f,%.4f,%.4f,%.4f,%.4f,%.4f,%.4f,%.2f,%.2f,%d,%d,%d,%d", tick, id, yaw,
                pitch, ex, ey, ez, body.x, body.y, body.z, body.half, body.height, clicks, targetHurt, ownHurt, flags);
    }

    public static List<HandTrack> read(List<String> lines) {
        List<HandTrack> out = new ArrayList<HandTrack>();
        List<double[]> run = new ArrayList<double[]>();
        Map<String, Integer> column = null;
        double count = count(0.5);
        double[] last = null;
        for (String line : lines) {
            if (line.startsWith("#")) {
                int at = line.indexOf("sensitivity=");
                if (at >= 0) {
                    try {
                        count = count(Double.parseDouble(line.substring(at + 12).trim()));
                    } catch (NumberFormatException ignored) {
                    }
                }
                continue;
            }
            String[] cells = line.split(",", -1);
            if ("tick".equals(cells[0])) {
                column = new HashMap<String, Integer>();
                for (int i = 0; i < cells.length; i++) {
                    column.put(cells[i], i);
                }
                continue;
            }
            double[] row = column == null ? null : row(cells, column);
            boolean own = row != null && row[12] == 0.0;
            boolean goesOn = own && last != null && row[0] == last[0] + 1.0 && row[1] == last[1]
                    && Math.abs(Sight.wrap(row[2] - last[2])) < SNAP;
            if (!goesOn) {
                close(run, count, out);
            }
            if (own) {
                run.add(row);
            }
            last = own ? row : null;
        }
        close(run, count, out);
        return out;
    }

    private static final String[] NEEDED = {"tick", "id", "yaw", "pitch", "ex", "ey", "ez", "tx", "ty", "tz", "half", "height",
            "flags"};

    private static double[] row(String[] cells, Map<String, Integer> column) {
        double[] out = new double[NEEDED.length];
        for (int i = 0; i < NEEDED.length; i++) {
            Integer at = column.get(NEEDED[i]);
            if (at == null || at >= cells.length) {
                return null;
            }
            try {
                out[i] = Double.parseDouble(cells[at]);
            } catch (NumberFormatException e) {
                return null;
            }
            if (Double.isNaN(out[i]) || Double.isInfinite(out[i])) {
                return null;
            }
        }
        return out;
    }

    private static void close(List<double[]> run, double count, List<HandTrack> out) {
        int n = run.size();
        if (n >= SHORTEST) {
            Body[] body = new Body[n];
            double[] ex = new double[n];
            double[] ey = new double[n];
            double[] ez = new double[n];
            float[] yaw = new float[n];
            float[] pitch = new float[n];
            for (int i = 0; i < n; i++) {
                double[] r = run.get(i);
                yaw[i] = (float) r[2];
                pitch[i] = (float) r[3];
                ex[i] = r[4];
                ey[i] = r[5];
                ez[i] = r[6];
                body[i] = new Body(r[7], r[8], r[9], r[10], r[11]);
            }
            out.add(new HandTrack(body, ex, ey, ez, yaw, pitch, count));
        }
        run.clear();
    }

    static final class Span {
        final HandTrack track;
        final int from;

        final int there;
        final int to;

        Span(HandTrack track, int from, int there, int to) {
            this.track = track;
            this.from = from;
            this.there = there;
            this.to = to;
        }

        int length() {
            return this.to - this.from;
        }
    }

    List<Span> spans() {
        List<Span> out = new ArrayList<Span>();
        int n = this.length();
        int i = 0;
        int free = 0;
        while (i < n) {
            if (!this.meets(i)) {
                i++;
                continue;
            }
            int there = i;
            int lastNear = i;
            int j = i + 1;
            for (; j < n && j - lastNear <= 15; j++) {
                Sight s = this.sight(j, 0.5);
                if (Math.abs(Sight.wrap(s.yaw - this.yaw[j])) < Math.max(45.0, 3.0 * s.halfYaw)) {
                    lastNear = j;
                }
            }
            int from = Math.max(free, there - 15);
            int to = lastNear + 1;
            if (to - from >= SHORTEST) {
                out.add(new Span(this, from, there, to));
            }
            free = to;
            i = Math.max(j, to);
        }
        return out;
    }

    boolean meets(int i) {
        Sight s = this.sight(i, 0.5);
        if (Math.abs(Sight.wrap(s.yaw - this.yaw[i])) >= s.halfYaw) {
            return false;
        }
        double height = Sight.heightAt(this.body[i], this.eyeX[i], this.eyeY[i], this.eyeZ[i], this.pitch[i]);
        return height >= 0.0 && height <= 1.0;
    }
}
