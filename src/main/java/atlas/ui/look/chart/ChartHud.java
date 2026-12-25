package atlas.ui.look.chart;

import atlas.ui.look.App;
import atlas.ui.look.HudLook;
import atlas.ui.look.Rich;
import atlas.ui.look.gfx.Col;
import atlas.ui.look.gfx.Pics;
import atlas.ui.look.gfx.Faces;
import atlas.ui.look.gfx.Ui;

import java.util.List;

final class ChartHud implements HudLook {
    private static final int INK = 0xFFEEF5F2, MARK = 0xFFFF6DB4, PALE = 0xFFC9D8D6, DIM = 0xFFA9C0C4, EDGE = 0xC7081218, SHADE = 0x9E081218;
    private static final float ROW = 14.5F;
    private final ChartKit k = new ChartKit();

    private Ui on(Ui u) {
        this.k.app = atlas.ui.look.Looks.app();
        this.k.u = u;
        this.k.p = ChartKit.NIGHT;
        return u;
    }

    private static float halo(Ui u, String t, float x, float y, boolean italic, float z, int c, float align) {
        return u.halo(t, x, y, italic ? ChartKit.I : ChartKit.R, z, c, EDGE, 1.1F, align);
    }

    private static void slab(Ui u, float w, float h) {
        u.rect(0, 0, w, h, SHADE);
        u.rect(0, 0, w, 0.7F, INK);
        u.rect(0, h - 0.7F, w, 0.7F, INK);
    }

    @Override
    public float rowHeight() {
        return ROW;
    }

    @Override
    public float rowWidth(Line l) {
        return ChartKit.w(l.name, ChartKit.I, 12.5F) + (l.info.isEmpty() ? 0 : ChartKit.w(l.info, ChartKit.R, 7.5F) + 6);
    }

    @Override
    public void list(Ui u, List<Line> lines, float w, float h, boolean right, boolean low) {
        this.on(u);
        for (Line l : lines) {
            float y = low ? h - 10 - l.at * ROW : 10 + l.at * ROW, slide = (1 - l.in) * 50;
            u.push();
            u.alpha(l.in);
            if (right) {
                float x = w - 16 + slide;
                if (!l.info.isEmpty()) {
                    x -= halo(u, l.info, x, y + 0.5F, false, 7.5F, DIM, 1) + 5;
                }
                halo(u, l.name, x, y, true, 12.5F, INK, 1);
                u.circ(w - 9 + slide, y + 2, 2, INK);
                this.k.flame(w - 9 + slide, y + 2, 0.72F * l.in, MARK);
            } else {
                u.circ(6 - slide, y + 2, 2, INK);
                this.k.flame(6 - slide, y + 2, 0.72F * l.in, MARK);
                float nw = halo(u, l.name, 18 - slide, y, true, 12.5F, INK, 0);
                halo(u, l.info, 18 - slide + nw + 5, y + 0.5F, false, 7.5F, DIM, 0);
            }
            u.pop();
        }
    }

    @Override
    public float[] islandSize(Facts f) {
        return new float[]{230, 24};
    }

    private static final String[] WINDS = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};

    @Override
    public void island(Ui u, Facts f, List<App.Note> notes) {
        this.on(u);
        float w = 230;
        u.rect(-w / 2, 0, w, 17, SHADE);
        u.clip(-w / 2, 0, w, 17);
        for (int d = -60; d <= 60; d += 5) {
            int b = Math.round((f.heading + d) / 5) * 5, q = Math.floorMod(b, 360);
            float x = (b - f.heading) * w / 110;
            if (q % 45 == 0) {
                u.text(WINDS[q / 45], x, 6, ChartKit.R, 8, q == 0 ? MARK : INK, 0.5F);
            } else if (q % 15 == 0) {
                u.text(String.valueOf(q), x, 6, ChartKit.R, 6, 0x99EEF5F2, 0.5F);
            }
            float tick = q % 15 == 0 ? 12 : 13.5F;
            u.rect(x - 0.35F, tick, 0.7F, 17 - tick, INK);
        }
        u.unclip();
        u.poly(MARK, 0, 18, -4, 24, 4, 24);
    }

    @Override
    public float[] markSize(Facts f) {
        return new float[]{ChartKit.w("Atlas", ChartKit.I, 19) + 90, 22};
    }

    @Override
    public void mark(Ui u, Facts f) {
        this.on(u);
        float w = halo(u, "Atlas", 4, 12, true, 19, INK, 0);
        halo(u, f.fps + " fps   " + (f.local ? "local" : f.ping + " ms"), w + 12, 13, true, 10, PALE, 0);
    }

    @Override
    public float[] targetSize() {
        return new float[]{158, 44};
    }

    @Override
    public void target(Ui u, final Target t) {
        this.on(u);
        float w = 158, h = 44, in = Col.clamp(t.in);
        u.push();
        u.alpha(in);
        u.tr(0, (1 - in) * 8);

        u.clip(w / 2 - w / 2 * in, -2, w * in, h + 4);
        u.rect(0, 0, w, h, 0xB8081218);
        u.rect(0, 0, w, 0.8F, INK);
        u.rect(0, h - 0.8F, w, 0.8F, INK);
        if (t.skin != 0) {
            u.tex(t.skin, 6, 6, 32, 32, 0.125F, 0.125F, 0.25F, 0.25F, 0xFFFFFFFF);
            u.tex(t.skin, 6, 6, 32, 32, 0.625F, 0.125F, 0.75F, 0.25F, 0xFFFFFFFF);
        } else {
            Pics.Pic face = u.pic("face" + t.name, "", 8, 8, 16, 0, false, a -> Faces.paint(a, t.name));
            u.put(face, 6, 6, 32, 32, 0xFFFFFFFF);
        }
        u.rect(6, 6, 32, 32, Col.argb(0.4F * t.hurt, 238, 95, 168));
        u.frame(5.5F, 5.5F, 33, 33, INK, 0.6F);
        u.text(u.trim(t.name, ChartKit.I, 13, w - 54), 46, 11, ChartKit.I, 13, INK);
        u.text(String.format(java.util.Locale.ROOT, "range %.1f   bearing %03d\u00b0", t.distance, Math.round(t.bearing) % 360), 46, 23, ChartKit.R, 6.8F, DIM);
        float k = Col.clamp(t.health / t.most), now = u.ease("tgHp", k, 9, k), late = u.ease("tgHp2", k, 2.2F, k);
        u.rect(45.5F, 30.5F, 77, 6, INK);
        u.rect(46, 31, 76, 5, 0xFF0A151C);
        u.rect(46, 31, 76 * late, 5, 0x73FF6DB4);
        int c = k > 0.6F ? 0xFF8FD9A8 : k > 0.3F ? 0xFFF2CF63 : 0xFFFF7A6B;
        for (int i = 0; i < 10; i++) {
            float q = Col.clamp(now * 10 - i);
            if (q > 0) {
                u.rect(46 + i * 7.6F, 31, 7.6F * q, 5, i % 2 == 0 ? INK : c);
            }
        }
        u.text(String.format(java.util.Locale.ROOT, "%.1f", t.health), 152, 33.5F, ChartKit.I, 13, c, 1);
        u.unclip();
        u.pop();
    }

    @Override
    public float[] keysSize(boolean space, boolean mouse) {
        return new float[]{70, mouse ? 86 : 72};
    }

    private void point(Ui u, String l, double a, boolean on) {
        float k = u.ease("k" + l, on ? 1 : 0, 24, 0), c = (float) Math.cos(a), s = (float) Math.sin(a);
        float[] p = new float[10];
        float[][] q = {{6, -0.8F}, {16.5F, -0.36F}, {28 + 2 * k, 0}, {16.5F, 0.36F}, {6, 0.8F}};
        for (int i = 0; i < 5; i++) {
            p[i * 2] = (float) Math.cos(a + q[i][1]) * q[i][0];
            p[i * 2 + 1] = (float) Math.sin(a + q[i][1]) * q[i][0];
        }
        u.poly(Col.mix(0xA8081218, MARK, k), p);
        u.text(l, c * 16.5F, s * 16.5F, ChartKit.R, 7.5F, INK, 0.5F);
    }

    @Override
    public void keys(Ui u, Keys s) {
        this.on(u);
        u.push();
        u.tr(35, 36);
        u.ring(0, 0, 31, 0x8CEEF5F2, 0.7F);
        this.point(u, "W", -Math.PI / 2, s.w);
        this.point(u, "D", 0, s.d);
        this.point(u, "S", Math.PI / 2, s.s);
        this.point(u, "A", Math.PI, s.a);
        if (s.space) {
            float j = u.ease("kj", s.jump ? 1 : 0, 24, 0);
            u.circ(0, 0, 3.5F + j, Col.mix(0xC7081218, MARK, j));
            u.ring(0, 0, 3.5F + j, INK, 0.6F);
        }
        if (s.mouse) {
            u.arc(0, 0, 34.5F, Math.PI * 1.1, Math.PI * 1.44, s.left ? MARK : 0x80EEF5F2, 2.4F, false);
            u.arc(0, 0, 34.5F, Math.PI * 1.56, Math.PI * 1.9, s.right ? MARK : 0x80EEF5F2, 2.4F, false);
            if (s.cps) {
                halo(u, s.leftCps + "  |  " + s.rightCps + " cps", 0, 42, true, 9, INK, 0.5F);
            }
        }
        u.pop();
    }

    @Override
    public float[] boardSize(String title, List<String[]> lines) {
        float w = Rich.width(title, ChartKit.I, ChartKit.I, 14);
        for (String[] l : lines) {
            w = Math.max(w, Rich.width(l[0], ChartKit.R, ChartKit.R, 8) + ChartKit.w(l[1], ChartKit.R, 6.5F) + 10);
        }
        return new float[]{w + 14, lines.size() * 10.5F + 25};
    }

    @Override
    public void board(Ui u, String title, List<String[]> lines, float w, float h) {
        this.on(u);
        slab(u, w, h);
        float tw = Rich.width(title, ChartKit.I, ChartKit.I, 14);
        Rich.draw(u, title, (w - tw) / 2, 11, ChartKit.I, ChartKit.I, 14, INK, c -> c, 0);
        for (int i = 0; i < lines.size(); i++) {
            float y = 25 + i * 10.5F;
            Rich.draw(u, lines.get(i)[0], 7, y, ChartKit.R, ChartKit.R, 8, PALE, c -> c, 0);
            u.text(lines.get(i)[1], w - 6, y, ChartKit.R, 6.5F, MARK, 1);
        }
    }

    @Override
    public void hotbar(Ui u, int chosen, float w, float h, boolean panel) {
        this.on(u);
        for (int i = 0; i < 9; i++) {
            float x = 1 + i * 20;
            if (panel) {
                u.rect(x, 0, 20, 20, SHADE);
                u.rect(x, 20, 20, 2.5F, i % 2 == 0 ? INK : 0xFF0A151C);
            }
        }
        float x = u.ease("hotX", 1 + chosen * 20, 22, 1 + chosen * 20);
        u.rect(x, 0, 20, 20, 0x3DEEF5F2);
        u.frame(x, 0, 20, 20, INK, 0.7F);
        u.poly(MARK, x + 10, -1, x + 6, -7, x + 14, -7);
    }

    @Override
    public boolean notesOnTop() {
        return false;
    }

    @Override
    public float[] notesSize(int count) {
        return new float[]{170, count * 24};
    }

    @Override
    public void notes(Ui u, List<App.Note> notes) {
        this.on(u);
        this.k.notes(notes, 0, 2);
    }

    @Override
    public void panel(Ui u, float x, float y, float w, float h, float r) {
        this.on(u);
        u.plate(x, y, w, h, Math.min(3, h / 4), SHADE, 0xB3EEF5F2, 0.6F);
    }
}
