package atlas.ui.look.chart;

import atlas.ui.look.App;
import atlas.ui.look.LookSettings;
import atlas.ui.look.Dialog;
import atlas.ui.look.data.Options;
import atlas.ui.look.data.Row;
import atlas.ui.look.gfx.Col;
import atlas.ui.look.gfx.Fonts;
import atlas.ui.look.gfx.Icons;
import atlas.ui.look.gfx.Ui;

import java.util.List;

class ChartKit {
    static final Fonts.Face R = Fonts.face(ChartArt.REGULAR), I = Fonts.face(ChartArt.ITALIC);
    static final Icons ICONS = new Icons("chart-icons.txt", 1.45F, 1.8F);

    static final class Pal {
        int deep, dry, ink, soft, faint, mark, line, grid, paper, red, green;
        int[] sea, land;
        String key;
    }

    static final Pal DAY = new Pal(), NIGHT = new Pal();

    static {
        DAY.key = "d";
        DAY.deep = 0xFFE8EEED;
        DAY.sea = new int[]{0xFFD5E4E9, 0xFFBCD5DF, 0xFFA2C4D3};
        DAY.dry = 0xFFC1CBA3;
        DAY.land = new int[]{0xFFE9DDB6, 0xFFDFCD9C, 0xFFD3BD86};
        DAY.ink = 0xFF17303D;
        DAY.soft = 0xFF516B77;
        DAY.faint = 0xFF8AA2AC;
        DAY.mark = 0xFFB4136F;
        DAY.line = 0xFF7FA9BC;
        DAY.grid = 0x1C17303D;
        DAY.paper = 0xFFF5F6F1;
        DAY.red = 0xFFC22B2B;
        DAY.green = 0xFF2A7D52;
        NIGHT.key = "n";
        NIGHT.deep = 0xFF0A151C;
        NIGHT.sea = new int[]{0xFF0E212B, 0xFF132E3A, 0xFF193C4A};
        NIGHT.dry = 0xFF2A3A2B;
        NIGHT.land = new int[]{0xFF38341F, 0xFF454024, 0xFF524B2A};
        NIGHT.ink = 0xFFD9E5E2;
        NIGHT.soft = 0xFF91A8AB;
        NIGHT.faint = 0xFF5D7579;
        NIGHT.mark = 0xFFE56AA6;
        NIGHT.line = 0xFF2C5364;
        NIGHT.grid = 0x14D9E5E2;
        NIGHT.paper = 0xFF10222B;
        NIGHT.red = 0xFFF0705F;
        NIGHT.green = 0xFF69C795;
    }

    App app;
    Ui u;
    Pal p = DAY;

    static float w(String t, Fonts.Face f, float z) {
        return Ui.width(f, t, z);
    }

    void icon(String n, float x, float y, float z, int c, int accent) {
        this.u.icon(ICONS, n, x, y, z, c, accent);
    }

    void icon(String n, float x, float y, float z, int c) {
        this.icon(n, x, y, z, c, this.p.mark);
    }

    private static final String[] TONES = {"clock", "sun", "moon"}, TONE_NAMES = {"by the clock", "light", "dark"};

    static float tonesW(boolean look) {
        return look ? 98 : 72;
    }

    void tones(String key, float x, float mid, boolean look) {
        final Ui u = this.u;
        int now = LookSettings.get().tone;
        u.plate(x - 3, mid - 12.5F, tonesW(look) + 6, 25, 5, Col.fade(this.p.paper, 0.86F), Col.fade(this.p.ink, 0.35F), 0.6F);
        for (int i = 0; i < (look ? 4 : 3); i++) {
            final int to = i;
            float cx = x + 12 + i * 24 + (i == 3 ? 5 : 0);
            Ui.Touch t = u.hit((i == 3 ? "look" : "tone" + i) + key, cx - 12, mid - 12, 24, 24, Ui.Act.click(() -> {
                if (to == 3) {
                    this.app.menu(App.PICK);
                } else {
                    this.app.tone(to);
                }
            }));
            float k = u.ease("tn" + key + i, i == now ? 1 : 0, 16, i == now ? 1 : 0);
            if (k > 0.02F) {
                u.ring(cx, mid, 10.5F + 3 * (1 - k), Col.fade(this.p.mark, k), 0.9F);
            }
            this.icon(i == 3 ? "look" : TONES[i], cx, mid, 14 + t.t, Col.mix(i == now ? this.p.ink : this.p.soft, this.p.mark, t.t));
            if (i == 3) {
                u.rect(cx - 15, mid - 7, 0.6F, 14, Col.fade(this.p.soft, 0.6F));
            }
            if (t.t > 0.5F && !u.touch) {
                this.told = i == 3 ? "interface" : TONE_NAMES[i];
                this.toldX = cx;
                this.toldY = mid;
                this.toldK = t.t * 2 - 1;
            }
        }
    }

    private String told = "";
    private float toldX, toldY, toldK;

    void hints() {
        if (this.told.isEmpty()) {
            return;
        }
        float w = w(this.told, I, 10.5F) + 14, x = Math.max(16, Math.min(this.u.w - w - 16, this.toldX - w / 2)), y = this.toldY > this.u.h * 0.6F ? this.toldY - 34 : this.toldY + 16;
        this.u.push();
        this.u.alpha(this.toldK);
        this.u.rect(x, y, w, 18, this.p.paper);
        this.u.frame(x, y, w, 18, this.p.ink, 0.6F);
        this.u.text(this.told, x + w / 2, y + 9, I, 10.5F, this.p.ink, 0.5F);
        this.u.pop();
        this.told = "";
    }

    float caps(String t, float x, float y, float z, int c, float align, float track) {
        return this.u.text(t.toUpperCase(), x, y, R, z, c, align, track);
    }

    void plate(float x, float y, float w, float h, int fill, int edge, float r, float t, boolean inner) {
        this.u.plate(x, y, w, h, r, fill, edge, t);
        if (inner) {
            this.u.plate(x + 3, y + 3, w - 6, h - 6, r, 0, edge, t * 0.55F);
        }
    }

    void panel(float x, float y, float w, float h) {
        this.plate(x, y, w, h, Col.fade(this.p.paper, 0.93F), this.p.ink, 8, 1, true);
    }

    static final int MAIN = 1, DANGER = 2, OFF = 4;

    Ui.Touch button(String id, float x, float y, float w, float h, String label, String ic, Runnable act, int how, float fs) {
        Ui u = this.u;
        boolean off = (how & OFF) != 0, main = (how & MAIN) != 0;
        Ui.Touch r = u.hit(id, x, y, w, h, off ? Ui.Act.none() : Ui.Act.click(act));
        float k = off ? 0 : r.t, y2 = y + r.p;
        int hot = (how & DANGER) != 0 ? this.p.red : this.p.mark, c = off ? this.p.faint : main ? this.p.paper : Col.mix(this.p.ink, hot, k);
        this.plate(x, y2, w, h, main ? off ? Col.fade(this.p.ink, 0.2F) : Col.mix(this.p.ink, hot, k) : Col.mix(this.p.paper, hot, k * 0.14F), main ? 0 : off ? this.p.faint : Col.mix(this.p.ink, hot, k), 4, 0.8F, false);
        String t = u.trim(label, I, fs, w - (ic == null ? 8 : 24));
        float tw = w(t, I, fs), tx = x + (w - tw - (ic == null ? 0 : 17)) / 2;
        if (ic != null) {
            this.icon(ic, tx + 6.5F, y2 + h / 2, 13, c, main ? this.p.paper : hot);
        }
        u.text(t, tx + (ic == null ? 0 : 17), y2 + h / 2, I, fs, c);
        return r;
    }

    void scale(float x, float y, float w, float k, int n, float h) {
        Ui u = this.u;
        u.rect(x - 0.6F, y - h / 2 - 0.6F, w + 1.2F, h + 1.2F, this.p.ink);
        u.rect(x, y - h / 2, w, h, this.p.paper);
        float sw = w / n;
        for (int i = 0; i < n; i++) {
            float q = Col.clamp(k * n - i);
            if (q > 0) {
                u.rect(x + i * sw, y - h / 2, sw * q, h, i % 2 == 0 ? this.p.ink : this.p.mark);
            }
            u.rect(x + i * sw - 0.25F, y - h / 2, 0.5F, h, this.p.ink);
        }
    }

    private static final float[] FLARE = new float[36];

    static {
        curve(0, 1.6F, -2, 4, -8, 8, -11, 12.5F, -11.5F);
        curve(18, 12.5F, -11.5F, 12.8F, -7, 9, -2.5F, 2.4F, -0.8F);
    }

    private static void curve(int at, float x0, float y0, float x1, float y1, float x2, float y2, float x3, float y3) {
        for (int i = 0; i < 9; i++) {
            float t = i / 8.0F, m = 1 - t;
            FLARE[at + i * 2] = m * m * m * x0 + 3 * m * m * t * x1 + 3 * m * t * t * x2 + t * t * t * x3;
            FLARE[at + i * 2 + 1] = m * m * m * y0 + 3 * m * m * t * y1 + 3 * m * t * t * y2 + t * t * t * y3;
        }
    }

    void flame(float x, float y, float z, int c) {
        this.u.push();
        this.u.tr(x, y);
        this.u.sc(z);
        this.u.poly(c, FLARE);
        this.u.pop();
    }

    void flare(float x, float y, float k, float z) {
        this.u.circ(x, y, 2.6F * z, k > 0.5F ? this.p.ink : this.p.paper);
        this.u.ring(x, y, 2.6F * z, this.p.ink, 0.8F);
        if (k > 0.02F) {
            this.flame(x, y, z * k, this.p.mark);
        }
    }

    private static final int FR = 0xFFD3272F, FB = 0xFF1F4FA3, FY = 0xFFF6C927, FW = 0xFFFFFFFF, FK = 0xFF1B1B1D;
    private float fx, fy, fz;

    private void q(double a, double b, double w, double h, int c) {
        this.u.rect(this.fx + (float) a * this.fz, this.fy + (float) b * this.fz, (float) w * this.fz, (float) h * this.fz, c);
    }

    private void t(int c, float... v) {
        float[] o = new float[v.length];
        for (int i = 0; i < v.length; i += 2) {
            o[i] = this.fx + v[i] * this.fz;
            o[i + 1] = this.fy + v[i + 1] * this.fz;
        }
        this.u.poly(c, o);
    }

    private void saltire(int c, float t) {
        this.t(c, 0, 0, t, 0, 1, 1 - t, 1, 1, 1 - t, 1, 0, t);
        this.t(c, 1, 0, 1, t, t, 1, 0, 1, 0, 1 - t, 1 - t, 0);
    }

    void flag(char ch, float x, float y, float z) {
        this.fx = x;
        this.fy = y;
        this.fz = z;
        char k = Character.toUpperCase(ch);
        switch (k) {
            case 'A': this.q(0, 0, .5, 1, FW); this.t(FB, .5F, 0, 1, 0, .72F, .5F, .5F, .5F); this.t(FB, .5F, .5F, .72F, .5F, 1, 1, .5F, 1); break;
            case 'B': this.t(FR, 0, 0, 1, 0, .72F, .5F, 0, .5F); this.t(FR, 0, .5F, .72F, .5F, 1, 1, 0, 1); break;
            case 'C': this.q(0, 0, 1, 1, FB); this.q(0, .2, 1, .6, FW); this.q(0, .4, 1, .2, FR); break;
            case 'D': this.q(0, 0, 1, 1, FY); this.q(0, .25, 1, .5, FB); break;
            case 'E': this.q(0, 0, 1, .5, FB); this.q(0, .5, 1, .5, FR); break;
            case 'F': this.q(0, 0, 1, 1, FW); this.t(FR, .5F, 0, 1, .5F, .5F, 1, 0, .5F); break;
            case 'G': for (int i = 0; i < 6; i++) { this.q(i / 6.0, 0, 1 / 6.0, 1, i % 2 == 0 ? FY : FB); } break;
            case 'H': this.q(0, 0, .5, 1, FW); this.q(.5, 0, .5, 1, FR); break;
            case 'I': this.q(0, 0, 1, 1, FY); this.u.circ(x + z / 2, y + z / 2, z * 0.24F, FK); break;
            case 'J': this.q(0, 0, 1, 1, FB); this.q(0, .333, 1, .333, FW); break;
            case 'K': this.q(0, 0, .5, 1, FY); this.q(.5, 0, .5, 1, FB); break;
            case 'L': this.q(0, 0, 1, 1, FY); this.q(.5, 0, .5, .5, FK); this.q(0, .5, .5, .5, FK); break;
            case 'M': this.q(0, 0, 1, 1, FB); this.saltire(FW, 0.14F); break;
            case 'N': for (int i = 0; i < 16; i++) { this.q(i % 4 / 4.0, (i >> 2) / 4.0, .25, .25, (i + (i >> 2)) % 2 == 0 ? FB : FW); } break;
            case 'O': this.t(FR, 0, 0, 1, 0, 1, 1); this.t(FY, 0, 0, 1, 1, 0, 1); break;
            case 'P': this.q(0, 0, 1, 1, FB); this.q(.3, .3, .4, .4, FW); break;
            case 'Q': this.q(0, 0, 1, 1, FY); break;
            case 'R': this.q(0, 0, 1, 1, FR); this.q(.4, 0, .2, 1, FY); this.q(0, .4, 1, .2, FY); break;
            case 'S': this.q(0, 0, 1, 1, FW); this.q(.3, .3, .4, .4, FB); break;
            case 'T': this.q(0, 0, .34, 1, FR); this.q(.333, 0, .34, 1, FW); this.q(.666, 0, .334, 1, FB); break;
            case 'U': this.q(0, 0, 1, 1, FW); this.q(0, 0, .5, .5, FR); this.q(.5, .5, .5, .5, FR); break;
            case 'V': this.q(0, 0, 1, 1, FW); this.saltire(FR, 0.14F); break;
            case 'W': this.q(0, 0, 1, 1, FB); this.q(.2, .2, .6, .6, FW); this.q(.38, .38, .24, .24, FR); break;
            case 'X': this.q(0, 0, 1, 1, FW); this.q(.4, 0, .2, 1, FB); this.q(0, .4, 1, .2, FB); break;
            case 'Y': this.q(0, 0, 1, 1, FY); this.t(FR, 0, 0, .3F, 0, 0, .3F); this.t(FR, .6F, 0, .9F, 0, 0, .9F, 0, .6F); this.t(FR, 1, .2F, 1, .5F, .5F, 1, .2F, 1); this.t(FR, 1, .8F, 1, 1, .8F, 1); break;
            case 'Z': this.t(FY, 0, 0, 1, 0, .5F, .5F); this.t(FB, 1, 0, 1, 1, .5F, .5F); this.t(FR, 0, 1, 1, 1, .5F, .5F); this.t(FK, 0, 0, 0, 1, .5F, .5F); break;
            default: {
                int n = ch % 5;
                this.q(0, 0, 1, 1, new int[]{FW, FY, FR, FB, FW}[n]);
                this.q(0, .4, 1, .2, new int[]{FR, FB, FW, FY, FK}[n]);
            }
        }
        if (k == 'A' || k == 'B') {
            this.u.lines(this.p.ink, 0.6F, x, y, x + z, y, x + z * 0.72F, y + z / 2, x + z, y + z, x, y + z, x, y);
        } else {
            this.u.frame(x, y, z, z, this.p.ink, 0.5F);
        }
    }

    static String letters(String name, int n) {
        String l = name.replaceAll("[^A-Za-z0-9]", "");
        return l.length() > n ? l.substring(0, n) : l;
    }

    void hoist(String name, float x, float y, float z, int n, boolean across) {
        String l = letters(name, n);
        if (across) {
            this.u.line(x - 2, y - 2, x + l.length() * (z + 3), y - 2, this.p.ink, 0.8F);
        } else {
            this.u.line(x - 1.5F, y - 3, x - 1.5F, y + l.length() * (z + 2) + 2, this.p.ink, 0.8F);
        }
        for (int i = 0; i < l.length(); i++) {
            this.flag(l.charAt(i), across ? x + i * (z + 3) : x, across ? y : y + i * (z + 2), z);
        }
    }

    static float height(App app, Row s) {
        return s.kind == Row.Kind.NUMBER ? 29 : s.kind == Row.Kind.COLOUR && app.expand == s ? 74 : s.kind == Row.Kind.HEAD ? 24 : 22;
    }

    float formHeight(List<Row> rows, float gap) {
        float h = 0;
        for (Row r : rows) {
            h += height(this.app, r) + gap;
        }
        return h;
    }

    void form(String pre, List<Row> rows, float x, float y, float w, float gap, float top, float bottom) {
        for (int i = 0; i < rows.size(); i++) {
            float h = height(this.app, rows.get(i));
            if (y + h > top && y < bottom) {
                this.row(pre + i, rows.get(i), x, y, w);
            }
            y += h + gap;
        }
    }

    private static float fine;

    void row(final String id, final Row s, final float x, final float y, final float w) {
        final Ui u = this.u;
        final App app = this.app;
        final Pal p = this.p;
        float h = height(app, s);
        if (s.kind == Row.Kind.HEAD) {
            float tw = this.caps(u.trim(s.label, R, 7.5F, w * 0.8F), x, y + 14, 7.5F, p.soft, 0, 0.14F);
            u.line(x + tw + 8, y + 14, x + w, y + 14, Col.fade(p.ink, 0.3F), 0.5F);
            return;
        }
        Ui.Touch bg = u.hit(id + "r", x - 6, y, w + 12, h, Ui.Act.none().right(() -> app.reset(s)));
        if (bg.over) {
            String held = s.heldBy();
            app.tip = held.isEmpty() ? s.help : "Held by " + held + " for now. " + s.help;
        }
        if (s.changed()) {
            u.circ(x - 5, y + 11, 1.5F, p.mark);
        }
        switch (s.kind) {
            case NUMBER: {
                u.text(u.trim(s.label, R, 8.5F, w - 70), x, y + 9, R, 8.5F, p.ink);
                if (s.typed) {
                    boolean mine = id.equals(app.editing);
                    Ui.Field f = u.field(id + "n", x + w - 64, y + 2, 64, 14, mine ? app.edited : s.shown(), 12, true, v -> {
                        app.editing = id;
                        app.edited = v;
                    }, v -> {
                        app.editing = null;
                        try {
                            app.slide(s, Float.parseFloat(v));
                        } catch (NumberFormatException e) {
                            app.play("error");
                        }
                    }, () -> app.typedAway(s, id));
                    if (f.on && !mine) {
                        app.editing = id;
                        app.edited = u.focus.value = Row.plain(s.number(), s.whole);
                        u.focus.caret = u.focus.value.length();
                    }
                    u.typed(f, x + w, y + 9, 62, I, 10, f.on ? p.mark : Col.mix(p.ink, p.mark, f.t), p.mark, 1, false);
                } else {
                    u.text(u.trim(s.shown(), I, 10, 90), x + w, y + 9, I, 10, p.ink, 1);
                }
                Ui.Touch r = u.hit(id, x - 4, y + 15, w + 8, 13, new Ui.Act().drag((mx, my, dx, dy, start) -> {
                    if (start) {
                        app.play("click");
                    }
                    fine = !start && net.minecraft.client.gui.GuiScreen.isShiftKeyDown() ? Col.clamp(fine + dx / w * 0.15F) : Col.clamp((mx - x) / w);
                    app.slide(s, s.min + fine * (s.max - s.min));
                }).right(() -> app.reset(s)));
                float k = u.ease("sl" + id, s.part(), 26, s.part()), px = x + w * k, l = r.t;
                this.scale(x, y + 21, w, k, 10, 4);
                u.poly(p.mark, px, y + 18.5F, px - 3.5F - l, y + 13 - l, px + 3.5F + l, y + 13 - l);
                break;
            }
            case SWITCH: {
                float more = 0;
                if (s.up != null) {
                    more = 18;
                }
                Ui.Touch r = u.hit(id, x - 6, y, w + 12, h, Ui.Act.click(() -> app.flip(s)).right(() -> app.reset(s)));
                u.text(u.trim(s.label, R, 8.5F, w - 46 - more), x, y + 11, R, 8.5F, Col.mix(p.ink, p.mark, r.t));
                boolean on = s.on();
                float k = u.ease("b" + id, on ? 1 : 0, 16);
                u.text(on ? "On" : "Off", x + w - 20, y + 11, I, 10, on ? p.ink : p.faint, 1);
                this.flare(x + w - 9, y + 12.5F, k, 0.95F);
                if (s.up != null) {
                    Ui.Touch t = u.hit(id + "u", x + w - 56, y + 2, 16, 18, Ui.Act.click(() -> {
                        app.play("tab");
                        s.up.run();
                    }));
                    u.poly(Col.mix(p.soft, p.mark, t.t), x + w - 48, y + 7, x + w - 52, y + 14, x + w - 44, y + 14);
                }
                break;
            }
            case CHOICE: {
                String v = s.shown();
                final int n = s.choices().length;
                final float tw = Math.min(w * 0.56F, w(v, I, 10) + 24), pw = Math.max(tw, 110);
                Ui.Touch r = u.hit(id, x + w - tw, y + 2, tw, 17, Ui.Act.click(() -> {
                    if (n < 3) {
                        app.step(s, 1);
                    } else {
                        app.list(s, id, x + w - pw, y + 20, pw);
                    }
                }).right(() -> app.step(s, -1)));
                this.anchors.put(id, u.box(x + w - pw, y + 20, pw, 1));
                u.text(u.trim(s.label, R, 8.5F, w - tw - 8), x, y + 11, R, 8.5F, p.ink);
                this.plate(x + w - tw, y + 2.5F, tw, 16, Col.mix(p.paper, p.mark, r.t * 0.15F), Col.mix(p.soft, p.mark, r.t), 3, 0.7F, false);
                u.text(u.trim(v, I, 10, tw - 20), x + w - tw + 8, y + 11, I, 10, Col.mix(p.ink, p.mark, r.t));
                u.poly(Col.mix(p.ink, p.mark, r.t), x + w - 11, y + 9.5F, x + w - 5, y + 9.5F, x + w - 8, y + 13.5F);
                break;
            }
            case COLOUR: {
                Ui.Touch r = u.hit(id, x - 6, y, w + 12, 20, Ui.Act.click(() -> {
                    app.expand = app.expand == s ? null : s;
                    app.play("click");
                }).right(() -> app.reset(s)));
                u.text(u.trim(s.label, R, 8.5F, w - 80), x, y + 11, R, 8.5F, Col.mix(p.ink, p.mark, r.t));
                u.text(s.shown(), x + w - 24, y + 11, I, 9.5F, p.soft, 1);
                this.plate(x + w - 19, y + 3.5F, 19, 14, s.colour() | 0xFF000000, p.ink, 3, 0.8F, false);
                if (app.expand == s) {
                    this.mixer(id, s, x, y + 26, w);
                }
                break;
            }
            case TEXT: {
                float fx = x + w * 0.45F, fw = w * 0.55F;
                u.text(u.trim(s.label, R, 8.5F, w * 0.42F), x, y + 11, R, 8.5F, p.ink);
                Ui.Field f = u.field(id, fx, y + 2, fw, 17, s.text(), 400, false, v -> {
                    s.write(v);
                    app.touched();
                }, null, null);
                if (f.value.isEmpty() && !f.on) {
                    u.text("empty", fx + 2, y + 11, I, 10, p.faint);
                } else {
                    u.typed(f, fx + 2, y + 11, fw - 6, I, 10, p.ink, p.mark, 0, false);
                }
                u.line(fx, y + 18, fx + fw, y + 18, f.on ? p.mark : p.soft, f.on ? 1.2F : 0.6F);
                break;
            }
            case KEY: {
                boolean on = id.equals(app.listening), clash = s instanceof Options.Key && ((Options.Key) s).clashes();
                String t = on ? "press a key" : s.shown();
                float tw = w(t, I, 10) + 16;
                Ui.Touch r = u.hit(id, x + w - tw, y + 2, tw, 17, Ui.Act.click(() -> app.listen(id, s::bind)).right(() -> app.reset(s)));
                u.text(u.trim(s.label, R, 8.5F, w - tw - 8), x, y + 11, R, 8.5F, p.ink);
                this.plate(x + w - tw, y + 2.5F, tw, 16, on ? p.mark : p.paper, on ? p.mark : clash ? p.red : Col.mix(p.soft, p.mark, r.t), 3, 0.7F, false);
                u.text(t, x + w - tw / 2, y + 11, I, 10, on ? p.paper : clash ? p.red : p.ink, 0.5F);
                break;
            }
            default: {
                String t = s.text();
                u.text(u.trim(s.label, R, 8.5F, w - (t.isEmpty() ? 0 : 70)), x, y + 11, R, 8.5F, t.isEmpty() ? p.soft : p.ink);
                if (!t.isEmpty()) {
                    float tw = w(t, I, 10) + 20;
                    this.button(id, x + w - tw, y + 2, tw, 17, t, null, () -> app.act(s), 0, 10);
                }
            }
        }
    }

    private final java.util.Map<String, float[]> anchors = new java.util.HashMap<String, float[]>();
    private static final String[] MIX = {"Hue", "Saturation", "Brightness"};

    private void mixer(String id, final Row s, float x, float y, float w) {
        final Ui u = this.u;
        float[] q = s.hsb();
        final float bx = x + 58, bw = w - 58;
        for (int i = 0; i < 3; i++) {
            final int part = i;
            float yy = y + i * 15;
            u.hit(id + i, bx, yy, bw, 12, new Ui.Act().drag((mx, my, dx, dy, start) -> {
                int was = (int) (s.hsb()[part] * 24);
                s.mix(part, (mx - bx) / bw);
                this.app.touched();
                if ((int) (s.hsb()[part] * 24) != was) {
                    this.app.play("tick");
                }
            }));
            u.text(MIX[i], x, yy + 6, R, 7.5F, this.p.soft);
            for (int j = 0; j < 6; j++) {
                float a = j / 6.0F, b = (j + 1) / 6.0F;
                u.grad(bx + bw * a, yy + 3, bw / 6, 6, i == 0 ? Col.hsb(a, 1, 1) : i == 1 ? Col.hsb(q[0], a, q[2]) : Col.hsb(q[0], q[1], a),
                        i == 0 ? Col.hsb(b % 1.0F, 1, 1) : i == 1 ? Col.hsb(q[0], b, q[2]) : Col.hsb(q[0], q[1], b), true);
            }
            u.frame(bx - 0.5F, yy + 2.5F, bw + 1, 7, this.p.ink, 0.5F);
            float k = bx + bw * q[i];
            u.poly(this.p.mark, k, yy + 3.5F, k - 3.5F, yy - 1, k + 3.5F, yy - 1);
        }
    }

    void popup() {
        final App.Pop o = this.app.pop;
        if (o == null) {
            return;
        }
        final Ui u = this.u;
        final Pal p = this.p;
        final Row s = o.row;
        final String[] all = s.choices();
        final int n = all.length, now = s.choice();
        float[] a = this.anchors.get(o.id);
        final float rh = 15, h = Math.min(n * rh + 8, 218), pw = Math.max(o.w, 90), px = a == null ? o.x : a[0], py = a == null ? o.y : a[1];
        float k = u.ease(o.key, 1, 20, 0), y = Math.min(py, u.h - h - 16), x = Col.clamp(px, 14, u.w - pw - 14);
        u.hit("pop:away", 0, 0, u.w, u.h, Ui.Act.click(this.app::back).quiet());
        u.push();
        u.alpha(k);
        this.plate(x, y - (1 - k) * 5, pw, h, p.paper, p.ink, 4, 1, false);
        if (u.rests(o.key + "s", 0)) {
            u.ease(o.key + "s", 1, 60, 0);
            Ui.Scroll q = u.scrollOf("pop" + o.key);
            q.max = Math.max(0, n * rh - h + 8);
            q.y = q.to = Col.clamp(now * rh - h / 2, 0, q.max);
        }
        u.scroll("pop" + o.key, x + 3, y + 4, pw - 6, h - 8, n * rh, (sy, sh) -> {
            for (int i = 0; i < n; i++) {
                if ((i + 1) * rh < sy || i * rh > sy + sh) {
                    continue;
                }
                final int at = i;
                Ui.Touch r = u.hit("pop" + i, 0, i * rh, pw - 6, rh, Ui.Act.click(() -> {
                    this.app.pop = null;
                    this.app.choose(s, at);
                }));
                u.rect(2, i * rh, pw - 10, rh, Col.fade(p.mark, r.t * 0.13F));
                if (i == now) {
                    this.flare(9, i * rh + 9, 1, 0.7F);
                }
                u.text(u.trim(all[i], I, 10, pw - 30), 18, i * rh + 7.5F, I, 10, i == now ? p.ink : p.soft);
            }
        });
        u.pop();
    }

    void dialog() {
        final Dialog d = this.app.dialog;
        if (d == null) {
            return;
        }
        final Ui u = this.u;
        final Pal p = this.p;
        boolean much = d.text.length() > 400;
        float k = u.ease(d.key, 1, 16, 0), fs = much ? 9.5F : 11, lh = fs * 1.36F;
        final float w = much ? 430 : 340;
        List<String> text = d.text.isEmpty() ? new java.util.ArrayList<String>() : u.wrap(d.text, I, fs, w - 48, 40);
        float rows = this.formHeight(d.rows, 3), h = 86 + d.fields.size() * 38 + text.size() * lh + (d.rows.isEmpty() ? 0 : rows + 6);
        u.hit("dlg:bg", 0, 0, u.w, u.h, Ui.Act.none());
        u.rect(0, 0, u.w, u.h, Col.fade(p.sea[2], 0.55F * k));
        u.push();
        u.alpha(k);
        float x = (u.w - w) / 2, y = (u.h - h) / 2 + (1 - k) * 14, yy = y + 52;
        u.hit("dlg", x, y, w, h, Ui.Act.none());
        this.plate(x, y, w, h, p.paper, p.ink, 9, 1.1F, true);
        String title = d.title.toUpperCase();
        float ts = Math.min(11, 11 * (w - 60) / Math.max(1, Ui.width(R, title, 11, 0.1F)));
        this.caps(title, u.w / 2, y + 25, ts, p.ink, 0.5F, 0.1F);
        u.line(x + w / 2 - 22, y + 37, x + w / 2 + 22, y + 37, p.mark, 1);
        for (String t : text) {
            u.text(t, much ? x + 24 : u.w / 2, yy, I, fs, p.soft, much ? 0 : 0.5F);
            yy += lh;
        }
        for (int i = 0; i < d.fields.size(); i++) {
            final Dialog.Field f = d.fields.get(i);
            boolean bad = d.wrong && f.need && f.value.trim().isEmpty();
            java.util.function.Consumer<String> set = v -> {
                f.value = v;
                d.wrong = false;
            }, enter = v -> this.app.answer();
            if (d.want == i) {
                d.want = -1;
                u.focus("dlg" + i, f.value, 200, false, set, enter, null);
                u.focus.all = !f.value.isEmpty();
            }
            u.text(f.label, x + 24, yy, R, 7.5F, p.soft);
            Ui.Field q = u.field("dlg" + i, x + 24, yy + 6, w - 48, 20, f.value, 200, false, set, enter, null);
            u.typed(q, x + 26, yy + 17, w - 56, I, 13, p.ink, p.mark, 0, f.hide);
            u.line(x + 24, yy + 26, x + w - 24, yy + 26, bad ? p.red : q.on ? p.mark : p.soft, q.on ? 1.2F : 0.7F);
            if (bad) {
                u.text("needed", x + w - 24, yy, I, 8.5F, p.red, 1);
            }
            yy += 38;
        }
        this.form("dr" + d.key, d.rows, x + 26, yy, w - 52, 3, -9999, 9999);
        float bw = Math.max(100, w(d.ok, I, 10.5F) + 24), nw = Math.max(90, w(d.no, I, 10.5F) + 24);
        this.button("dlg:no", x + 24, y + h - 34, nw, 21, d.no, null, this.app::back, 0, 10.5F);
        this.button("dlg:ok", x + w - 24 - bw, y + h - 34, bw, 21, d.ok, null, () -> {
            this.app.play("click");
            this.app.answer();
        }, MAIN | (d.danger ? DANGER : 0), 10.5F);
        u.pop();
    }

    void notes(List<App.Note> l, float x, float y) {
        final Ui u = this.u;
        final Pal p = this.p;
        for (int i = l.size() - 1; i >= 0; i--) {
            App.Note n = l.get(i);
            float a = n.age() / 1000.0F, k = Col.easeOut(a / 0.28F) * (1 - Col.easeInOut((a - n.life / 1000.0F) / 0.45F));
            if (k <= 0) {
                continue;
            }
            String word = n.kind == App.ON ? "on" : n.kind == App.OFF ? "off" : "", t = u.trim(n.text, I, 12, 320);
            float w = w(t, I, 12) + (word.isEmpty() ? 0 : w(word, R, 8) + 8) + 40, nx = x - w * Col.easeOut(k);
            u.push();
            u.alpha(k);
            u.rect(nx, y - 22, w, 20, Col.fade(p.paper, 0.94F));
            u.rect(nx, y - 22, 2.5F, 20, n.kind == App.WARN ? p.red : p.mark);
            u.rect(nx, y - 22, w, 0.5F, p.ink);
            u.rect(nx, y - 2.5F, w, 0.5F, p.ink);
            if (n.kind <= App.OFF) {
                this.flare(nx + 15, y - 10.5F, n.kind == App.ON ? 1 : 0, 0.9F);
            } else {
                this.icon(n.kind == App.WARN ? "warn" : n.kind == App.GOOD ? "check" : "info", nx + 15, y - 12, 12, p.ink);
            }
            u.text(t, nx + 30, y - 12, I, 12, p.ink);
            u.text(word, nx + w - 8, y - 11.5F, R, 8, p.soft, 1);
            u.pop();
            y -= 24 * Col.clamp(k * 1.5F);
        }
    }
}
