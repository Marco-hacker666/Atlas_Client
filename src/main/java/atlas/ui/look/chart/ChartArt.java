package atlas.ui.look.chart;

import atlas.ui.look.gfx.Art;
import atlas.ui.look.gfx.Col;
import atlas.ui.look.gfx.Contours;
import atlas.ui.look.gfx.Noise;

import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;

final class ChartArt {
    static final String REGULAR = "AtlasChart-Regular.ttf", ITALIC = "AtlasChart-Italic.ttf";
    private static final Noise GROUND = new Noise("atlas-440");
    static final float STEP = 7;
    private static final float[] LEVELS = {-0.62F, -0.36F, -0.14F, 0.02F, 0.1F, 0.36F, 0.62F};

    private ChartArt() {
    }

    static int[] cell(String screen) {
        switch (screen) {
            case "servers":
                return new int[]{1, 0};
            case "worlds":
                return new int[]{1, 1};
            case "accounts":
                return new int[]{0, 1};
            case "settings":
                return new int[]{-1, 0};
            case "mods":
                return new int[]{-1, 1};
            case "setup":
                return new int[]{-1, -1};
            case "connect":
                return new int[]{2, 0};
            case "lost":
                return new int[]{2, 1};
            default:
                return new int[]{0, 0};
        }
    }

    private static float blob(float x, float y, double cx, double cy, double rx, double ry) {
        return (float) (1 - Math.hypot((x - cx) / rx, (y - cy) / ry));
    }

    private static float max(float... v) {
        float m = v[0];
        for (float q : v) {
            m = Math.max(m, q);
        }
        return m;
    }

    private static float land(String key, float x, float y) {
        switch (key) {
            case "servers":
                return max(1.05F - x / 0.1F, blob(x, y, .1, 1, .3, .12), blob(x, y, 1.05, .02, .22, .16));
            case "worlds":
                return max(blob(x, y, 0, 0, .14, .2), blob(x, y, 1, 1, .2, .16));
            case "accounts":
                return max(blob(x, y, .5, 1.1, .7, .22), blob(x, y, .02, .5, .1, .3));
            case "settings":
                return max(1 - x / 0.27F, blob(x, y, 1.05, 1.05, .24, .25));
            case "mods":
                return max(blob(x, y, 1.05, .4, .28, .7), blob(x, y, 0, 1, .25, .2));
            case "setup":
                return max(blob(x, y, .5, 1.15, .8, .3), blob(x, y, .02, .02, .2, .2));
            case "connect":
                return max(blob(x, y, .05, .6, .2, .34), blob(x, y, .95, .42, .2, .36));
            case "lost":
                return max(blob(x, y, .5, .3, .2, .17) * 0.5F - 0.42F, blob(x, y, 0, 1, .3, .3), blob(x, y, 1, .1, .2, .3));
            default:
                return max(blob(x, y, .86, .46, .42, .52), blob(x, y, .47, .93, .09, .1) * 0.8F, blob(x, y, .05, .05, .16, .2) * 0.7F);
        }
    }

    private static float[][] clear(String key) {
        switch (key) {
            case "servers":
                return new float[][]{{.12F, .1F, .7F, .97F}};
            case "worlds":
                return new float[][]{{.02F, .08F, .98F, .97F}};
            case "connect":
                return new float[][]{{.3F, .05F, .7F, .2F}, {.35F, .78F, .65F, .95F}};
            case "lost":
                return new float[][]{{.25F, .42F, .75F, .85F}};
            case "menu":
                return new float[][]{{.06F, .12F, .5F, .34F}};
            default:
                return new float[][]{{.02F, .07F, .5F, .13F}};
        }
    }

    static final class Land {
        final int nx, ny;
        final float[] f;
        final List<List<float[]>> loops = new ArrayList<List<float[]>>();
        final String size;

        Land(String key, float w, float h, String size) {
            this.size = size;
            this.nx = (int) Math.ceil(w / STEP) + 1;
            this.ny = (int) Math.ceil(h / STEP) + 1;
            this.f = new float[this.nx * this.ny];
            int[] c = cell(key);
            for (int j = 0; j < this.ny; j++) {
                for (int i = 0; i < this.nx; i++) {
                    float x = i * STEP, y = j * STEP;
                    this.f[j * this.nx + i] = Col.clamp(land(key, x / w, y / h), -1.3F, 1) + (GROUND.at((x + c[0] * w) / 150, (y + c[1] * h) / 150, 5) - 0.5F) * 1.15F;
                }
            }
            for (float l : LEVELS) {
                this.loops.add(Contours.loops(this.f, this.nx, this.ny, STEP, l));
            }
        }

        float at(float x, float y) {
            int i = Math.max(0, Math.min(this.nx - 1, Math.round(x / STEP))), j = Math.max(0, Math.min(this.ny - 1, Math.round(y / STEP)));
            return this.f[j * this.nx + i];
        }
    }

    private static final Map<String, Land> LANDS = new ConcurrentHashMap<String, Land>();

    static Land ground(String key, float w, float h) {
        String size = Math.round(w) + "x" + Math.round(h);
        Land l = LANDS.get(key);
        if (l == null || !l.size.equals(size)) {
            LANDS.put(key, l = new Land(key, w, h, size));
        }
        return l;
    }

    private static int[] tones(ChartKit.Pal p) {
        return new int[]{p.sea[0], p.sea[1], p.sea[2], p.dry, p.land[0], p.land[1], p.land[2]};
    }

    private static void relief(Art a, ChartKit.Pal p, List<List<float[]>> loops) {
        int[] tone = tones(p);
        for (int i = 0; i < loops.size(); i++) {
            Path2D s = Contours.path(loops.get(i));
            a.fill(s, tone[i]);
            if (i != 3) {
                a.stroke(s, i == 4 ? p.ink : i < 4 ? p.line : Col.fade(p.ink, 0.35F), i == 4 ? 1.1F : 0.5F);
            }
        }
    }

    static void sheet(Art a, String key, ChartKit.Pal p) {
        float w = a.w, h = a.h;
        Land l = ground(key, w, h);
        a.rect(0, 0, w, h, p.deep);
        relief(a, p, l.loops);
        int[] c = cell(key);
        float q = 90;
        for (float x = q - (c[0] * w % q + q) % q; x < w; x += q) {
            a.line(x, 0, x, h, p.grid, 0.8F);
        }
        for (float y = q - (c[1] * h % q + q) % q; y < h; y += q) {
            a.line(0, y, w, y, p.grid, 0.8F);
        }

        Random r = new Random(Col.hash("snd" + key));
        float[][] no = clear(key);
        int figure = Col.fade(p.ink, 0.42F);
        for (int j = 0; j < h / 34; j++) {
            next:
            for (int i = 0; i < w / 52; i++) {
                float x = (i + 0.2F + r.nextFloat() * 0.6F) * 52, y = (j + 0.2F + r.nextFloat() * 0.6F) * 34, v = l.at(x, y), dice = r.nextFloat();
                int small = 1 + r.nextInt(9);
                for (float[] z : no) {
                    if (x > z[0] * w && x < z[2] * w && y > z[1] * h && y < z[3] * h) {
                        continue next;
                    }
                }
                if (v < -0.08F) {
                    int d = Math.max(1, Math.round(-v * 34 + dice * 4));
                    float tw = a.text(String.valueOf(d), x, y, ITALIC, 6.5F, figure, 0, 0);
                    if (d < 12) {
                        a.text(String.valueOf(small), x + tw + 0.3F, y + 2, ITALIC, 4.6F, figure, 0, 0);
                    }
                } else if (v > 0.14F && dice < 0.3F) {
                    a.poly(Col.fade(p.ink, 0.28F), x, y - 2, x + 2, y + 1.5F, x - 2, y + 1.5F);
                }
            }
        }
    }

    static void isle(Art a, String seed, ChartKit.Pal p) {
        float st = 5;
        int nx = (int) Math.ceil(a.w / st) + 1, ny = (int) Math.ceil(a.h / st) + 1;
        float[] f = new float[nx * ny];
        Noise n = new Noise(seed);
        for (int j = 0; j < ny; j++) {
            for (int i = 0; i < nx; i++) {
                float x = i / (nx - 1.0F) - 0.5F, y = j / (ny - 1.0F) - 0.5F;
                f[j * nx + i] = 0.62F - (float) Math.hypot(x * 2.05, y * 2.1) + (n.at(i * st / 46, j * st / 46, 5) - 0.5F) * 1.3F - (Math.max(Math.abs(x), Math.abs(y)) > 0.46F ? 0.6F : 0);
            }
        }
        List<List<float[]>> loops = new ArrayList<List<float[]>>();
        for (float l : new float[]{-0.42F, -0.22F, -0.08F, 0.02F, 0.08F, 0.3F, 0.5F}) {
            loops.add(Contours.loops(f, nx, ny, st, l));
        }
        relief(a, p, loops);
    }

    static void folded(Art a, String name, int on, ChartKit.Pal p) {
        float st = 6, w = a.w, h = a.h;
        int nx = (int) Math.ceil(w / st) + 1, ny = (int) Math.ceil(h / st) + 1;
        float[] f = new float[nx * ny];
        Noise n = new Noise("cfg" + name);
        for (int j = 0; j < ny; j++) {
            for (int i = 0; i < nx; i++) {
                f[j * nx + i] = n.at(i * st / 60, j * st / 60, 5) * 2 - 1 + Math.max(-0.35F, Math.min(0.45F, (on - 30) / 110.0F));
            }
        }
        a.rect(0, 0, w, h, p.deep);
        float[] levels = {-0.35F, -0.18F, -0.04F, 0.05F, 0.25F};
        int[] tone = {p.sea[0], p.sea[1], p.sea[2], p.land[0], p.land[1]};
        for (int i = 0; i < levels.length; i++) {
            Path2D s = Contours.path(Contours.loops(f, nx, ny, st, levels[i]));
            a.fill(s, tone[i]);
            a.stroke(s, i == 3 ? Col.fade(p.ink, 0.7F) : p.line, i == 3 ? 0.9F : 0.5F);
        }
        a.rect(w / 4, 0, w / 4, h, 0x0DFFFFFF);
        a.rect(w * 3 / 4, 0, w / 4, h, 0x0DFFFFFF);
        for (int i = 1; i < 4; i++) {
            a.line(w * i / 4, 0, w * i / 4, h, 0x1FFFFFFF, 0.6F);
        }
    }

    static void coast(Art a, float edge, ChartKit.Pal p) {
        float st = 6;
        int nx = (int) Math.ceil(a.w / st) + 1, ny = (int) Math.ceil(a.h / st) + 1;
        float[] f = new float[nx * ny];
        Noise n = new Noise("pause");
        for (int j = 0; j < ny; j++) {
            for (int i = 0; i < nx; i++) {
                f[j * nx + i] = (edge - i * st) / 60 + (n.at(i * st / 60, j * st / 60, 5) - 0.5F) * 1.5F;
            }
        }
        float[][] rim = {{-0.75F, 0.3F}, {-0.5F, 0.45F}, {-0.25F, 0.6F}};
        for (int i = 0; i < 3; i++) {
            a.fill(Contours.path(Contours.loops(f, nx, ny, st, rim[i][0])), Col.fade(p.sea[i], rim[i][1]));
        }
        Path2D land = Contours.path(Contours.loops(f, nx, ny, st, 0));
        a.fill(land, Col.fade(p.deep, 0.95F));
        a.stroke(land, p.ink, 1);
    }

    static void rose(Art a, float r, ChartKit.Pal p) {
        a.g.translate(a.w / 2, a.h / 2);
        a.ring(0, 0, r, p.ink, 0.8F);
        a.ring(0, 0, r - 7, p.ink, 0.5F);
        for (int i = 0; i < 180; i++) {
            double t = i * Math.PI / 90;
            float q = i % 5 == 0 ? r - 7 : r - 3, c = (float) Math.cos(t), s = (float) Math.sin(t);
            a.line(c * q, s * q, c * r, s * r, p.ink, i % 5 == 0 ? 0.7F : 0.35F);
        }
        java.awt.geom.AffineTransform at = a.g.getTransform();
        for (int i = 0; i < 12; i++) {
            a.g.rotate(i * Math.PI / 6);
            a.text(String.valueOf(i * 30), 0, -r - 7, REGULAR, 6, p.soft, 0.5F, 0);
            a.g.setTransform(at);
        }
        float[][] rings = {{16, .46F, .05F}, {8, .66F, .075F}, {4, .98F, .11F}};
        for (float[] z : rings) {
            int n = (int) z[0];
            float len = (r - 9) * z[1], wide = (r - 9) * z[2] * 1.5F;
            for (int i = 0; i < n; i++) {
                if (n != 4 && i % 2 == 0) {
                    continue;
                }
                double t = i * Math.PI * 2 / n - Math.PI / 2;
                float tx = (float) Math.cos(t) * len, ty = (float) Math.sin(t) * len;
                float lx = (float) Math.cos(t - Math.PI / 4) * wide, ly = (float) Math.sin(t - Math.PI / 4) * wide, rx = (float) Math.cos(t + Math.PI / 4) * wide, ry = (float) Math.sin(t + Math.PI / 4) * wide;
                a.poly(p.ink, 0, 0, lx, ly, tx, ty);
                a.poly(p.paper, 0, 0, rx, ry, tx, ty);
                a.line(0, 0, rx, ry, p.ink, 0.6F);
                a.line(rx, ry, tx, ty, p.ink, 0.6F);
                a.line(tx, ty, lx, ly, p.ink, 0.6F);
                a.line(lx, ly, 0, 0, p.ink, 0.6F);
            }
        }
        a.circ(0, 0, 2.5F, p.paper);
        a.ring(0, 0, 2.5F, p.ink, 0.8F);
        float s = r * 0.1F;
        a.poly(p.mark, 0, -r - 17, s * 0.8F, -r - 2, 0, -r - 6, -s * 0.8F, -r - 2);
    }
}
