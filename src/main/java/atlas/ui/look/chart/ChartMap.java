package atlas.ui.look.chart;

import atlas.module.Module;
import atlas.ui.look.App;
import atlas.ui.look.gfx.Art;
import atlas.ui.look.gfx.Col;
import atlas.ui.look.gfx.Contours;
import atlas.ui.look.gfx.Noise;

import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.List;

final class ChartMap {
    static final float COL = 92, ROW = 11.5F, PAD = 60;

    static final class Isle {
        final App.Cat cat;
        final int index, rows, cols;
        float x, y;
        final float w, h;

        Isle(App.Cat cat, int index) {
            this.cat = cat;
            this.index = index;
            int n = cat.modules.size();
            this.cols = Math.max(1, (int) Math.ceil(n / 13.0));
            this.rows = Math.max(1, (int) Math.ceil(n / (double) this.cols));
            this.w = this.cols * COL + 32;
            this.h = this.rows * ROW + 40;
        }
    }

    final List<Isle> isles = new ArrayList<Isle>();
    final float w, h;
    final String stamp;
    private volatile List<Path2D.Float> coasts;

    ChartMap(List<App.Cat> cats) {
        List<Isle> all = new ArrayList<Isle>();
        float total = 0;
        StringBuilder sizes = new StringBuilder();
        for (int i = 0; i < cats.size(); i++) {
            if (cats.get(i).modules.isEmpty()) {
                continue;
            }
            Isle q = new Isle(cats.get(i), i);
            all.add(q);
            total += q.w + 22;
            sizes.append(q.cols).append('x').append(q.rows).append(' ');
        }

        int rows = 2;
        float width = 0, y = 0;
        List<List<Isle>> lines = new ArrayList<List<Isle>>();
        List<Isle> line = new ArrayList<Isle>();
        float x = 0;
        for (Isle q : all) {
            if (x > 0 && x + q.w / 2 > total / rows && lines.size() < rows - 1) {
                lines.add(line);
                line = new ArrayList<Isle>();
                x = 0;
            }
            q.x = x;
            x += q.w + 22;
            line.add(q);
        }
        lines.add(line);
        for (List<Isle> l : lines) {
            Isle e = l.get(l.size() - 1);
            width = Math.max(width, e.x + e.w);
        }
        for (List<Isle> l : lines) {
            Isle e = l.get(l.size() - 1);
            float off = (width - e.x - e.w) / 2, tall = 0;
            for (Isle q : l) {
                q.x += off;
                q.y = y;
                tall = Math.max(tall, q.h);
            }
            y += tall + 20;
        }
        this.isles.addAll(all);
        this.w = width;
        this.h = y - 20;
        this.stamp = sizes.toString();
    }

    private List<Path2D.Float> coasts() {
        List<Path2D.Float> out = this.coasts;
        if (out == null) {
            float st = 5;
            int nx = (int) Math.ceil((this.w + PAD * 2) / st) + 1, ny = (int) Math.ceil((this.h + PAD * 2) / st) + 1;
            float[] f = new float[nx * ny];
            Noise n = new Noise("mods");
            for (int j = 0; j < ny; j++) {
                for (int i = 0; i < nx; i++) {
                    float px = i * st - PAD, py = j * st - PAD, v = -9;
                    for (Isle q : this.isles) {
                        float dx = Math.abs(px - q.x - q.w / 2) - q.w / 2 + 16, dy = Math.abs(py - q.y - q.h / 2) - q.h / 2 + 16;
                        float d = (float) Math.hypot(Math.max(dx, 0), Math.max(dy, 0)) + Math.min(0, Math.max(dx, dy)) - 16;
                        v = Math.max(v, -d / 34);
                    }
                    f[j * nx + i] = v + (n.at(px / 34, py / 34, 4) - 0.5F) * 0.62F;
                }
            }
            out = new ArrayList<Path2D.Float>();
            for (float l : new float[]{-0.55F, -0.32F, -0.12F, 0.04F, 0.1F}) {
                out.add(Contours.path(Contours.loops(f, nx, ny, st, l)));
            }
            this.coasts = out;
        }
        return out;
    }

    void paint(Art a, ChartKit.Pal p, float x, float y, float k) {
        int[] tone = {Col.fade(p.sea[0], 0.95F), p.sea[1], p.sea[2], p.dry, p.land[0]};
        AffineTransform t = new AffineTransform(k, 0, 0, k, (-PAD - x) * k, (-PAD - y) * k);
        List<Path2D.Float> l = this.coasts();
        for (int i = 0; i < l.size(); i++) {
            java.awt.Shape s = t.createTransformedShape(l.get(i));
            a.fill(s, tone[i]);
            if (i != 3) {
                a.stroke(s, i == 4 ? Col.fade(p.ink, 0.75F) : p.line, (i == 4 ? 0.9F : 0.5F) * Math.min(k, 1.6F));
            }
        }
    }

    Isle of(int cat) {
        for (Isle q : this.isles) {
            if (q.index == cat) {
                return q;
            }
        }
        return this.isles.get(0);
    }

    static Module at(Isle q, int i) {
        return q.cat.modules.get(i);
    }
}
