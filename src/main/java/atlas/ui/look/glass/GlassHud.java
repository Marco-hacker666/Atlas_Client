package atlas.ui.look.glass;

import atlas.ui.look.App;
import atlas.ui.look.HudLook;
import atlas.ui.look.LookSettings;
import atlas.ui.look.Rich;
import atlas.ui.look.gfx.Col;
import atlas.ui.look.gfx.Ui;

import java.util.List;

final class GlassHud implements HudLook {
    private static final int WHITE = 0xF5FFFFFF, GREY = 0xA8FFFFFF, EDGE = 0x8C060A14;

    private static final float ROW = 17, PILL = 14.5F;
    private final GlassKit k = new GlassKit();

    private Ui on(Ui u) {
        this.k.on(atlas.ui.look.Looks.app(), u);
        this.k.p = GlassKit.DARK;
        u.glow = 0;
        return u;
    }

    private void pane(float x, float y, float w, float h, float r, float shadow, float deep) {
        this.k.pane(x, y, w, h, r, GlassKit.DARK.clear, true, shadow, deep);
    }

    private static float w(String t, float z) {
        return GlassKit.w(t, GlassKit.S, z);
    }

    private static float m(String t, float z) {
        return GlassKit.w(t, GlassKit.M, z);
    }

    @Override
    public float rowHeight() {
        return ROW;
    }

    @Override
    public float rowWidth(Line l) {
        return w(l.name, 10) + (l.info.isEmpty() ? 0 : m(l.info, 10) + 5);
    }

    @Override
    public void list(Ui u, List<Line> lines, float w, float h, boolean right, boolean low) {
        this.on(u);
        boolean rows = LookSettings.get().rows;
        if (rows) {
            u.ground(0, 0, w, h);
        }
        for (Line l : lines) {
            float in = Col.clamp(l.in), mid = low ? h - 6.5F - ROW / 2 - l.at * ROW : 6.5F + ROW / 2 + l.at * ROW, tw = this.rowWidth(l), rw = tw + 16;
            float x = right ? w - rw : 0;
            u.push();
            u.alpha(in * in);

            u.tr((1 - in) * (right ? 18 : -18), 0);
            u.sc(0.86F + 0.14F * in, right ? w : 0, mid);
            if (rows) {
                this.k.pane(x, mid - PILL / 2, rw, PILL, PILL / 2, GlassKit.DARK.clear, false, 5, 0.16F);
                float nw = u.text(l.name, x + 8, mid + 0.2F, GlassKit.S, 10, WHITE);
                u.text(l.info, x + 8 + nw + 5, mid + 0.2F, GlassKit.M, 10, GREY);
            } else {
                x = right ? w - tw : 0;
                float nw = u.halo(l.name, x, mid, GlassKit.S, 10, 0xFFFFFFFF, EDGE, 0.9F, 0);
                u.halo(l.info, x + nw + 5, mid, GlassKit.M, 10, 0xD0FFFFFF, EDGE, 0.9F, 0);
            }
            u.pop();
        }
    }

    private static String side(Facts f) {
        return f.local ? "local" : f.ping + " ms";
    }

    @Override
    public float[] islandSize(Facts f) {
        return new float[]{w("Atlas", 10.5F) + 40 + 34 + 62, 22};
    }

    @Override
    public void island(Ui u, final Facts f, List<App.Note> notes) {
        this.on(u);
        App.Note n = this.stack(notes);
        final float w = this.islandSize(f)[0];
        u.push();

        u.tr(-u.w / 2, 0);
        this.k.island(n, 0, w, (cx, cy) -> {
            float x = cx - w / 2 + 13;
            u.text("Atlas", x, cy, GlassKit.S, 10.5F, WHITE);
            u.text(f.fps + " fps", x + w("Atlas", 10.5F) + 48, cy, GlassKit.M, 9.5F, GREY, 1);
            u.text(side(f), cx + w / 2 - 13, cy, GlassKit.M, 9.5F, GREY, 1);
        });
        u.pop();
    }

    @Override
    public float[] markSize(Facts f) {
        return new float[]{w("Atlas", 12) + m(f.fps + " fps  " + side(f), 9.5F) + 34, 24};
    }

    @Override
    public void mark(Ui u, Facts f) {
        this.on(u);
        float w = this.markSize(f)[0];
        this.pane(0, 0, w, 24, 12, 9, 0.24F);
        float x = 12 + u.text("Atlas", 12, 12.2F, GlassKit.S, 12, WHITE) + 10;
        u.text(f.fps + " fps  " + side(f), x, 12.4F, GlassKit.M, 9.5F, GREY);
    }

    @Override
    public float[] targetSize() {
        return new float[]{176, 50};
    }

    @Override
    public void target(Ui u, Target t) {
        this.on(u);
        float w = 176, h = 50, in = t.in;
        u.push();
        u.tr(w / 2, h / 2);
        u.sc(0.78F + 0.22F * in);
        u.tr(-w / 2, -h / 2);
        u.alpha(in * 1.3F);
        this.pane(0, 0, w, h, 18, 11, 0.3F);
        float z = 34 * (1 - 0.08F * t.hurt), o = 8 + (34 - z) / 2;
        if (t.skin != 0) {
            u.texRound(t.skin, o, o, z, z, z * 0.27F, 0.125F, 0.125F, 0.25F, 0.25F);
            u.texRound(t.skin, o, o, z, z, z * 0.27F, 0.625F, 0.125F, 0.75F, 0.25F);
        } else {
            this.k.avatar(t.name, o, o, z, false);
        }
        u.rr(o, o, z, z, z * 0.27F, Col.argb(0.42F * t.hurt, 255, 60, 50));
        String far = String.format(java.util.Locale.ROOT, "%.1f m", t.distance);
        u.text(u.trim(t.name, GlassKit.S, 11.5F, w - 66 - m(far, 9)), 51, 15, GlassKit.S, 11.5F, WHITE);
        u.text(far, w - 11, 15, GlassKit.M, 9, GREY, 1);
        float k = Col.clamp(t.health / t.most), now = u.spring("tgHp", k, 190, 20, k), late = u.ease("tgHp2", k, 2.6F, k), bw = 80;
        int c = Col.mix(k > 0.5F ? 0xFFFFC24B : 0xFFFF6961, k > 0.5F ? 0xFF4CD787 : 0xFFFFC24B, k > 0.5F ? (k - 0.5F) * 2 : k * 2);
        u.rr(51, 30, bw, 7, 3.5F, 0x33FFFFFF);
        if (late > now) {
            u.rr(51, 30, Math.max(7, bw * late), 7, 3.5F, 0x66FFFFFF);
        }
        u.rr(51, 30, Math.max(7, bw * Col.clamp(now)), 7, 3.5F, Col.mix(c, 0xFF000000, 0.12F), c);
        u.text(String.format(java.util.Locale.ROOT, "%.1f", t.health), w - 11, 33.7F, GlassKit.S, 12, WHITE, 1);
        u.pop();
    }

    @Override
    public float[] keysSize(boolean space, boolean mouse) {
        return new float[]{70, 46 + (space ? 16 : 0) + (mouse ? 20 : 0)};
    }

    private void key(Ui u, String t, boolean on, float x, float y, float w, float h, float fs) {
        float k = u.spring("kk" + t + (int) x, on ? 1 : 0, 420, 22, 0), c = Col.clamp(k);
        u.push();
        u.tr(x + w / 2, y + h / 2);
        u.sc(1 - 0.07F * k);
        u.rr(-w / 2, -h / 2, w, h, Math.min(8, h / 2), Col.mix(0x700C101C, 0xEBFFFFFF, c));
        u.rrs(-w / 2, -h / 2, w, h, Math.min(8, h / 2), 0x38FFFFFF, 0.7F);
        if (t.isEmpty()) {
            u.rr(-12, -1, 24, 2, 1, Col.mix(WHITE, 0xFF10131C, c));
        } else {
            u.text(t, 0, 0.2F, GlassKit.S, fs, Col.mix(WHITE, 0xFF10131C, c), 0.5F);
        }
        u.pop();
    }

    @Override
    public void keys(Ui u, Keys s) {
        this.on(u);
        this.key(u, "W", s.w, 24, 0, 22, 22, 10);
        this.key(u, "A", s.a, 0, 24, 22, 22, 10);
        this.key(u, "S", s.s, 24, 24, 22, 22, 10);
        this.key(u, "D", s.d, 48, 24, 22, 22, 10);
        float y = 48;
        if (s.space) {
            this.key(u, "", s.jump, 0, y, 70, 14, 8);
            y += 16;
        }
        if (s.mouse) {
            this.key(u, s.cps ? s.leftCps + " cps" : "Left", s.left, 0, y, 34, 18, 8);
            this.key(u, s.cps ? s.rightCps + " cps" : "Right", s.right, 36, y, 34, 18, 8);
        }
    }

    @Override
    public float[] boardSize(String title, List<String[]> lines) {
        float w = Rich.width(title, GlassKit.S, GlassKit.S, 11);
        for (String[] l : lines) {
            w = Math.max(w, Rich.width(l[0], GlassKit.M, GlassKit.S, 9) + m(l[1], 8) + 10);
        }
        return new float[]{w + 20, lines.size() * 10.5F + 28};
    }

    @Override
    public void board(Ui u, String title, List<String[]> lines, float w, float h) {
        this.on(u);
        this.pane(0, 0, w, h, 13, 8, 0.2F);
        float tw = Rich.width(title, GlassKit.S, GlassKit.S, 11);
        Rich.draw(u, title, (w - tw) / 2, 12, GlassKit.S, GlassKit.S, 11, WHITE, c -> c, 0);
        for (int i = 0; i < lines.size(); i++) {
            float y = 26 + i * 10.5F;
            Rich.draw(u, lines.get(i)[0], 10, y, GlassKit.M, GlassKit.S, 9, 0xE6FFFFFF, c -> c, 0);
            u.text(lines.get(i)[1], w - 9, y, GlassKit.M, 8, 0x73FFFFFF, 1);
        }
    }

    @Override
    public void hotbar(Ui u, int chosen, float w, float h, boolean panel) {
        this.on(u);
        if (panel) {
            this.pane(-3, -2, w + 6, h + 4, 12, 9, 0.24F);
        }
        float x = u.spring("hotX", chosen * 20 + 1, 330, 23, chosen * 20 + 1), run = Math.min(7, Math.abs(u.speed("hotX")) * 0.02F);
        u.rr(x - run / 2, 1, 20 + run, 20, 8.5F, 0x57FFFFFF);
        u.rrs(x - run / 2, 1, 20 + run, 20, 8.5F, 0xB3FFFFFF, 0.8F);
    }

    @Override
    public boolean notesOnTop() {
        return true;
    }

    @Override
    public float[] notesSize(int count) {
        return new float[]{210, 36 + (count - 1) * 31};
    }

    private App.Note stack(List<App.Note> notes) {
        Ui u = this.k.u;
        for (int i = 0; i < notes.size() - 1; i++) {
            App.Note n = notes.get(i);
            float at = u.spring("np" + n.key, notes.size() - 1 - i, 210, 21, 0), out = Col.easeInOut((n.age() - n.life) / 380.0F), in = Col.clamp(at * 1.6F - 0.3F) * (1 - out);
            if (in < 0.02F) {
                continue;
            }
            String t = u.trim(n.text, GlassKit.S, 11, 240);
            boolean sw = n.kind <= App.OFF;
            float w = w(t, 11) + (sw ? 66 : 40), h = 26, y = 5 + at * 31;
            u.push();
            u.alpha(in);
            u.tr(0, y + h / 2);
            u.sc(0.8F + 0.2F * in);
            this.pane(-w / 2, -h / 2, w, h, h / 2, 8, 0.24F);
            if (sw) {
                u.text(t, -w / 2 + 14, 0.2F, GlassKit.S, 11, 0xFFFFFFFF);
                this.k.turned(n, w / 2 - 37, 0, 0.8F);
            } else {
                this.k.bold(n.kind == App.WARN ? "warn" : n.kind == App.GOOD ? "check" : "info", -w / 2 + 16, 0, 12.5F, n.kind == App.WARN ? 0xFFFFB340 : 0xFFFFFFFF);
                u.text(t, -w / 2 + 26, 0.2F, GlassKit.S, 11, 0xFFFFFFFF);
            }
            u.pop();
        }
        return notes.isEmpty() ? null : notes.get(notes.size() - 1);
    }

    @Override
    public void notes(Ui u, List<App.Note> notes) {
        this.on(u);
        App.Note n = this.stack(notes);
        u.push();
        u.tr(-u.w / 2, 0);
        this.k.island(n, 0, 0, null);
        u.pop();
    }

    @Override
    public void panel(Ui u, float x, float y, float w, float h, float r) {
        this.on(u);
        this.pane(x, y, w, h, Math.max(r * 1.6F, 6), 7, 0.2F);
    }
}
