package atlas.ui.look.glass;

import atlas.ui.look.App;
import atlas.ui.look.Dialog;
import atlas.ui.look.LookSettings;
import atlas.ui.look.data.Options;
import atlas.ui.look.data.Row;
import atlas.ui.look.gfx.Col;
import atlas.ui.look.gfx.Faces;
import atlas.ui.look.gfx.Fonts;
import atlas.ui.look.gfx.Glass;
import atlas.ui.look.gfx.Icons;
import atlas.ui.look.gfx.Pics;
import atlas.ui.look.gfx.Ui;

import java.util.ArrayList;
import java.util.List;

class GlassKit {
    static final Fonts.Face M = Fonts.face("Inter-Medium.ttf"), S = Fonts.face("Inter-SemiBold.ttf");
    static final Icons THIN = new Icons("glass-icons.txt", 1.9F, 1.9F), BOLD = new Icons("glass-icons.txt", 2.3F, 2.3F);

    static final class Pal {
        int ink, sec, ter, fill, fill2, fill3, sep, card, base, acc, red, pick, tip;
        boolean dark;
        Glass.Kind regular, thick, clear, lens, drop, main;

        int sel() {
            return this.dark ? 0xFFFFFFFF : this.acc;
        }
    }

    static final Pal LIGHT = new Pal(), DARK = new Pal();

    static {
        LIGHT.ink = 0xEB0E111A;
        LIGHT.sec = 0x9E0E111A;
        LIGHT.ter = 0x610E111A;
        LIGHT.fill = 0x0F0E111A;
        LIGHT.fill2 = 0x1C0E111A;
        LIGHT.fill3 = 0x2E0E111A;
        LIGHT.sep = 0x1C0E111A;
        LIGHT.card = 0x99F9FAFC;
        LIGHT.base = 0x80DCE3EB;
        LIGHT.acc = 0xFF2A69E2;
        LIGHT.red = 0xFFD92D35;
        LIGHT.pick = 0x8CFBFCFD;
        LIGHT.tip = 0xF2F4F6F9;
        LIGHT.regular = new Glass.Kind(20, 22, 0.08F, 1, 0.35F, 1.45F, 1.0F, 0x85F0F3F7, 0.85F, 0.06F);
        LIGHT.thick = new Glass.Kind(22, 24, 0.10F, 1, 0.5F, 1.5F, 0.98F, 0xC4ECEFF4, 0.8F, 0.05F);
        LIGHT.lens = new Glass.Kind(9, 8, 0.12F, 0, 1, 1.1F, 1.04F, 0x1AFFFFFF, 1.0F, 0.06F);
        LIGHT.drop = new Glass.Kind(10, 8, 0.12F, 0, 1, 1.15F, 1.04F, 0x80FFFFFF, 1.0F, 0.05F);
        LIGHT.main = new Glass.Kind(16, 18, 0.08F, 1, 0.3F, 1.4F, 1.0F, 0xD62A69E2, 0.7F, 0.08F);
        DARK.dark = true;
        DARK.ink = 0xF0EBEEF5;
        DARK.sec = 0xA8D8DEEA;
        DARK.ter = 0x66FFFFFF;
        DARK.fill = 0x14FFFFFF;
        DARK.fill2 = 0x26FFFFFF;
        DARK.fill3 = 0x3DFFFFFF;
        DARK.sep = 0x1FFFFFFF;
        DARK.card = 0x8C1C1F2A;
        DARK.base = 0x800E101A;
        DARK.acc = 0xFF5890F2;
        DARK.red = 0xFFFF6961;
        DARK.pick = 0x1FFFFFFF;
        DARK.tip = 0xF01A1E2A;
        DARK.regular = new Glass.Kind(20, 22, 0.10F, 1, 0.6F, 1.6F, 0.66F, 0x7012141F, 0.62F, 0.18F);
        DARK.thick = new Glass.Kind(22, 24, 0.10F, 1, 0.55F, 1.5F, 0.58F, 0xAD131520, 0.6F, 0.16F);
        DARK.lens = new Glass.Kind(9, 8, 0.12F, 0, 1, 1.15F, 1.12F, 0x14FFFFFF, 0.8F, 0.06F);
        DARK.drop = new Glass.Kind(10, 8, 0.12F, 0, 1, 1.2F, 1.1F, 0x30FFFFFF, 0.8F, 0.05F);
        DARK.main = new Glass.Kind(16, 18, 0.08F, 1, 0.3F, 1.4F, 1.0F, 0xD64C82E4, 0.6F, 0.08F);
        LIGHT.clear = DARK.clear = new Glass.Kind(16, 20, 0.12F, 0.7F, 0.9F, 1.4F, 0.76F, 0x47080A14, 0.75F, 0.14F);
    }

    App app;
    Ui u;
    Pal p = LIGHT;
    boolean night;

    static boolean dark() {
        return LookSettings.get().night();
    }

    void on(App app, Ui u) {
        this.app = app;
        this.u = u;
        this.night = dark();
        this.p = this.night ? DARK : LIGHT;
        u.glow = 1;
        u.elastic = true;
    }

    static float w(String t, Fonts.Face f, float z) {
        return Ui.width(f, t, z);
    }

    void pane(float x, float y, float w, float h, float r, Glass.Kind kind, boolean fresh, float shadow) {
        this.pane(x, y, w, h, r, kind, fresh, shadow, this.p.dark ? 0.42F : 0.22F);
    }

    void pane(float x, float y, float w, float h, float r, Glass.Kind kind, boolean fresh, float shadow, float deep) {
        r = Math.min(r, Math.min(w, h) / 2.0F);
        if (!this.u.glass(x, y, w, h, r, kind, fresh, shadow, Col.argb(deep * 0.7F, 4, 8, 20))) {
            if (this.wall != null && this.wall.ready() && !kind.sharp && kind != this.p.clear) {
                this.plainGlass(x, y, w, h, r, kind);
                return;
            }
            boolean own = kind == this.p.main;
            this.u.rr(x, y, w, h, r, own ? this.p.acc : kind == this.p.clear ? 0x9E0E121E : kind == this.p.lens ? 0x1FFFFFFF : this.p.dark ? 0xE6181B26 : 0xE6EEF1F5);
            this.u.rrs(x, y, w, h, r, this.p.dark ? 0x33FFFFFF : 0x8CFFFFFF, 0.7F);
        }
    }

    Pics.Pic wall;

    private void plainGlass(float x, float y, float w, float h, float r, Glass.Kind kind) {
        Ui u = this.u;
        float[] b = u.box(x, y, w, h);
        float k = Math.max(u.w / 480.0F, u.h / 202.0F) * 1.06F, iw = 480 * k, ih = 202 * k, ox = (u.w - iw) / 2, oy = (u.h - ih) / 2;
        u.texRound(this.wall.id(), x, y, w, h, r, (b[0] - ox) / iw, (b[1] - oy) / ih, (b[0] + b[2] - ox) / iw, (b[1] + b[3] - oy) / ih);
        u.rr(x, y, w, h, r, kind == this.p.main ? this.p.acc : this.p.dark ? 0x9E161A28 : 0xA6F0F3F7);
        u.rr(x, y, w, Math.min(h, 26), Math.min(r, 13), this.p.dark ? 0x12FFFFFF : 0x38FFFFFF, 0x00FFFFFF);
        u.rrs(x, y, w, h, r, this.p.dark ? 0x40FFFFFF : 0xB3FFFFFF, 0.8F);
    }

    void icon(String n, float x, float y, float z, int c) {
        this.u.icon(THIN, n, x, y, z, c, c);
    }

    void bold(String n, float x, float y, float z, int c) {
        this.u.icon(BOLD, n, x, y, z, c, c);
    }

    static int[] hue(String id) {
        switch (id) {
            case "worlds":
            case "packs":
            case "world":
                return new int[]{0xFF4CC46A, 0xFF1E8E4A};
            case "servers":
            case "video":
            case "language":
                return new int[]{0xFF4C9BFF, 0xFF1F5BE0};
            case "accounts":
            case "perf":
                return new int[]{0xFFFFAE45, 0xFFF07A1A};
            case "mods":
            case "interface":
            case "quality":
                return new int[]{0xFFA98BFF, 0xFF6A48E0};
            case "setup":
            case "skin":
                return new int[]{0xFF3CCAC2, 0xFF148F92};
            case "pick":
                return new int[]{0xFF8E8BFF, 0xFF4F4BD0};
            case "quit":
                return new int[]{0xFFFF7D78, 0xFFDB3340};
            case "audio":
            case "animations":
                return new int[]{0xFFFF7FA8, 0xFFE0386E};
            case "chat":
                return new int[]{0xFF5BD16F, 0xFF239A43};
            default:
                return new int[]{0xFFA6ADB8, 0xFF6B7380};
        }
    }

    static int[] hueOf(String name) {
        float h = Col.pick(name, 360) / 360.0F;
        return new int[]{Col.hsb(h, 0.55F, 0.98F), Col.hsb((h + 0.06F) % 1.0F, 0.82F, 0.78F)};
    }

    void tile(float x, float y, float z, int[] c, String icon, String letter) {
        this.u.rr(x, y, z, z, z * 0.27F, c[0], c[1]);
        this.u.rrs(x, y, z, z, z * 0.27F, 0x59FFFFFF, Math.max(0.6F, z * 0.018F));
        if (icon != null) {
            this.icon(icon, x + z / 2, y + z / 2, z * 0.6F, 0xFFFFFFFF);
        }
        if (letter != null) {
            this.u.text(letter, x + z / 2, y + z / 2, S, z * 0.46F, 0xFFFFFFFF, 0.5F);
        }
    }

    void server(atlas.ui.look.data.Servers.Entry e, float x, float y, float z) {
        int icon = e == null ? 0 : e.icon();
        String n = e == null || e.name().isEmpty() ? "?" : e.name();
        if (icon != 0) {
            this.u.texRound(icon, x, y, z, z, z * 0.27F, 0, 0, 1, 1);
            this.u.rrs(x, y, z, z, z * 0.27F, 0x40FFFFFF, 0.7F);
        } else {
            this.tile(x, y, z, e != null && e.dead() ? new int[]{0xFFA6ADB8, 0xFF7A828E} : hueOf(n), null, n.substring(0, 1).toUpperCase());
        }
    }

    void avatar(String name, float x, float y, float z, boolean round) {
        Pics.Pic face = this.u.pic("face" + name, "", 8, 8, 16.0F, 0, false, a -> Faces.paint(a, name));
        if (round) {
            this.u.circ(x + z / 2, y + z / 2, z / 2, Col.hsb(Col.pick(name, 360) / 360.0F, 0.28F, 0.92F));
            this.u.put(face, x + z * 0.18F, y + z * 0.18F, z * 0.64F, z * 0.64F, 0xFFFFFFFF);
        } else {
            this.u.cover(face, x, y, z, z, 1.0F, z * 0.27F);
        }
    }

    static final int PLAIN = 1, MAIN = 2, DANGER = 4, OFF = 8, GLASS = 16, FRESH = 32;

    static float wide(String t, String ic, float fs) {
        return (t == null ? 0.0F : w(t, S, fs)) + (ic == null ? 0.0F : fs * 1.4F) + (t != null && ic != null ? 4.0F : 0.0F) + (t == null ? 14.0F : 24.0F);
    }

    Ui.Touch button(String id, float x, float y, float w, float h, String label, String ic, Runnable act, int how, float fs) {
        Ui u = this.u;
        boolean off = (how & OFF) != 0, main = (how & MAIN) != 0;
        Ui.Touch r = u.hit(id, x, y, w, h, off ? Ui.Act.none() : Ui.Act.click(act));
        float z = u.spring("bs" + id, r.down ? 1.045F : 1.0F, 420, 20);
        u.push();
        if (off) {
            u.alpha(0.4F);
        }
        u.tr(x + w / 2, y + h / 2);
        u.sc(z);
        if ((how & GLASS) != 0) {
            this.pane(-w / 2, -h / 2, w, h, h / 2, main ? this.p.main : this.p.regular, (how & FRESH) != 0, 8);
            u.rr(-w / 2, -h / 2, w, h, h / 2, Col.fade(main ? 0xFFFFFFFF : this.p.ink, 0.08F * r.t));
        } else {
            u.rr(-w / 2, -h / 2, w, h, h / 2, main ? Col.mix(this.p.acc, 0xFFFFFFFF, r.t * 0.12F) : (how & PLAIN) != 0 ? Col.fade(this.p.ink, 0.08F * r.t)
                    : Col.mix(this.p.fill2, this.p.fill3, r.t));
        }
        int c = main ? 0xFFFFFFFF : (how & DANGER) != 0 ? this.p.red : this.p.ink;
        float tw = label == null ? 0 : w(label, S, fs), iw = ic == null ? 0 : fs * 1.4F, gap = label != null && ic != null ? 4 : 0, tx = -(tw + iw + gap) / 2;
        if (ic != null) {
            this.bold(ic, tx + iw / 2, 0, fs * 1.45F, c);
        }
        if (label != null) {
            u.text(label, tx + iw + gap, 0.2F, S, fs, c);
        }
        u.pop();
        return r;
    }

    static final class Item {
        final String text, icon;
        final Runnable act;
        final int how;

        Item(String text, String icon, Runnable act, int how) {
            this.text = text;
            this.icon = icon;
            this.act = act;
            this.how = how;
        }
    }

    static float barWidth(float h, Item... items) {
        float w = 6.0F;
        for (Item i : items) {
            w += i.text == null ? h : wide(i.text, i.icon, 10);
        }
        return w;
    }

    float bar(String key, float x, float y, float h, Item... items) {
        float w = barWidth(h, items), q = x + 3;
        this.pane(x, y, w, h, h / 2, this.p.regular, true, 14);
        for (int i = 0; i < items.length; i++) {
            Item t = items[i];
            float iw = t.text == null ? h : wide(t.text, t.icon, 10);
            this.button(key + i, q, y + 3, iw, h - 6, t.text, t.icon, t.act, t.how | ((t.how & MAIN) == 0 ? PLAIN : 0), 10);
            q += iw;
        }
        return w;
    }

    void toggle(String id, float x, float y, boolean on, Runnable act, float z) {
        Ui u = this.u;
        float w = 32 * z, h = 18 * z;
        Ui.Touch r = u.hit(id, x - 4, y - 4, w + 8, h + 8, Ui.Act.click(act));
        float k = u.spring("tk" + id, on ? 1 : 0, 340, 24), p = r.p;
        u.rr(x, y, w, h, h / 2, Col.mix(this.p.fill2, this.p.acc, Col.clamp(k)));

        float run = Math.min(9.0F, Math.abs(u.speed("tk" + id)) * 0.75F) * z, kw = 18.5F * z + run, kh = 14 * z - run * 0.12F, kx = Col.clamp(x + 2 * z + (w - 18.5F * z - 4 * z) * k - run / 2, x + 1, x + w - kw - 1);
        if (p > 0.05F) {
            this.pane(kx - 4 * p, y + h / 2 - kh / 2 - 4 * p, kw + 8 * p, kh + 8 * p, (kh + 8 * p) / 2, this.p.lens, true, 5);
        } else {
            u.rr(kx, y + h / 2 - kh / 2 + 0.8F, kw, kh, kh / 2, 0x29000000);
            u.rr(kx, y + h / 2 - kh / 2, kw, kh, kh / 2, 0xFFFFFFFF);
        }
    }

    void slider(String id, final Row s, float x, float y, float w) {
        final Ui u = this.u;
        final float x0 = x + 8, w0 = w - 16;
        Ui.Touch r = u.hit(id, x, y - 9, w, 18, new Ui.Act().drag(this.drag(s, x0, w0)).right(() -> this.app.reset(s)));
        float k = u.ease("sl" + id, s.part(), 26, s.part()), q = x0 + w0 * k, p = u.spring("sp" + id, r.down ? 1 : 0, 300, 20), pull = Math.min(12, Math.abs(s.part() - k) * w0 * 0.6F);
        u.rr(x, y - 2, w, 4, 2, this.p.fill2);
        u.rr(x, y - 2, Math.max(4, q - x), 4, 2, this.p.acc);
        if (p > 0.04F) {
            float kw = 18 + 10 * p + pull, kh = 12 + 8 * p - pull * 0.25F;
            this.pane(q - kw / 2, y - kh / 2, kw, kh, kh / 2, this.p.lens, true, 6);
        } else {
            u.rr(q - 9, y - 5.2F, 18, 12, 6, 0x2E000000);
            u.rr(q - 9, y - 6, 18, 12, 6, 0xFFFFFFFF);
        }
    }

    Ui.Drag drag(final Row s, final float x0, final float w0) {
        return (x, y, dx, dy, start) -> {
            if (start) {
                this.app.play("click");
            }
            if (!start && net.minecraft.client.gui.GuiScreen.isShiftKeyDown()) {
                fine = Col.clamp(fine + dx / w0 * 0.15F);
            } else {
                fine = Col.clamp((x - x0) / w0);
            }
            this.app.slide(s, s.min + fine * (s.max - s.min));
        };
    }

    private static float fine;

    float height(Row s) {
        return s.kind == Row.Kind.HEAD ? 26 : s.kind == Row.Kind.COLOUR && this.app.expand == s ? 84 : 27;
    }

    void card(float x, float y, float w, float h, float r) {
        this.u.rr(x, y, w, h, r, this.p.card);
    }

    float formHeight(List<Row> rows) {
        float h = 0;
        for (Row r : rows) {
            h += this.height(r);
        }
        return h;
    }

    float form(String pre, List<Row> rows, float x, float y, float w, float top, float bottom) {
        float q = y;
        int i = 0;
        while (i < rows.size()) {
            if (rows.get(i).kind == Row.Kind.HEAD) {
                if (q + 26 > top && q < bottom) {
                    this.u.text(this.u.trim(rows.get(i).label, S, 9.5F, w - 22), x + 11, q + 16, S, 9.5F, this.p.sec);
                }
                q += 26;
                i++;
                continue;
            }
            int to = i;
            float h = 0;
            while (to < rows.size() && rows.get(to).kind != Row.Kind.HEAD) {
                h += this.height(rows.get(to++));
            }
            if (q + h > top && q < bottom) {
                this.card(x, q, w, h, 14);
            }
            for (; i < to; i++) {
                float rh = this.height(rows.get(i));
                if (q + rh > top && q < bottom) {
                    this.row(pre + i, rows.get(i), x, q, w, i == to - 1);
                }
                q += rh;
            }
        }
        return q - y;
    }

    private void label(Row s, float x, float y, float w) {
        this.u.text(this.u.trim(s.label, M, 10, w), x, y, M, 10, this.p.ink);
    }

    void row(final String id, final Row s, float x, float y, float w, boolean last) {
        final Ui u = this.u;
        final App app = this.app;
        final Pal p = this.p;
        float h = this.height(s), my = y + 13.5F, lx = x + 11, rx = x + w - 11;
        Ui.Act ground = s.kind == Row.Kind.SWITCH ? Ui.Act.click(() -> app.flip(s)).quiet() : Ui.Act.none();
        Ui.Touch bg = u.hit(id + "r", x, y, w, h, ground.right(() -> app.reset(s)));
        if (bg.over) {
            app.tip = s.help;
            String held = s.heldBy();
            if (!held.isEmpty()) {
                app.tip = "Held by " + held + " for now. " + s.help;
            }
        }
        if (!last) {
            u.rect(lx, y + h - 0.4F, w - 11, 0.4F, p.sep);
        }
        if (s.changed()) {
            u.circ(x + 5, my, 1.5F, p.acc);
        }
        switch (s.kind) {
            case NUMBER: {
                float vw = 58, sw = Math.min(170, w * 0.36F);
                this.label(s, lx, my, w - vw - sw - 34);
                if (s.typed) {
                    boolean mine = id.equals(app.editing);
                    Ui.Field f = u.field(id + "n", rx - vw, y + 4, vw, 19, mine ? app.edited : s.shown(), 12, true, v -> {
                        app.editing = id;
                        app.edited = v;
                    }, v -> this.typedIn(s, v), () -> app.typedAway(s, id));
                    if (f.on && !mine) {
                        app.editing = id;
                        app.edited = u.focus.value = Row.plain(s.number(), s.whole);
                        u.focus.caret = u.focus.value.length();
                    }
                    if (f.on) {
                        u.rr(rx - vw, y + 5, vw, 17, 6, p.fill2);
                    }
                    u.typed(f, rx - (f.on ? 5 : 0), my, vw - 8, M, 9.5F, f.on ? p.ink : p.sec, p.acc, 1, false);
                } else {
                    u.text(u.trim(s.shown(), M, 9.5F, vw + 4), rx, my, M, 9.5F, p.sec, 1);
                }
                this.slider(id, s, rx - vw - 6 - sw, my, sw);
                break;
            }
            case SWITCH: {
                float more = 0;
                if (s.up != null) {
                    more = 26;
                    Ui.Touch t = u.hit(id + "u", rx - 58, y + 4, 20, 19, Ui.Act.click(() -> {
                        app.play("tab");
                        s.up.run();
                    }));
                    u.rr(rx - 58, y + 4, 20, 19, 7, Col.fade(p.ink, 0.07F * t.t));
                    this.chevron(rx - 48, my, 3.5F, -1, p.sec);
                }
                this.label(s, lx, my, w - 62 - more);
                this.toggle(id, rx - 32, my - 9, s.on(), () -> app.flip(s), 1);
                break;
            }
            case CHOICE: {
                String v = s.shown();
                final int n = s.choices().length;
                final float tw = Math.min(w * 0.55F, w(v, M, 10) + 22), pw = Math.max(tw, 130), px = rx - pw + 4, py = y + 2;
                Ui.Touch r = u.hit(id, rx - tw, y + 4, tw + 4, 19, Ui.Act.click(() -> {
                    if (n < 3) {
                        app.step(s, 1);
                    } else {
                        app.list(s, id, px, py, pw);
                    }
                }).right(() -> app.step(s, -1)));
                this.anchor(id, px, py, pw);
                this.label(s, lx, my, w - tw - 28);
                u.rr(rx - tw, y + 5, tw + 5, 17, 6, Col.fade(p.ink, 0.07F * r.t));
                u.text(u.trim(v, M, 10, tw - 18), rx - 13, my, M, 10, p.sec, 1);
                this.chevron(rx - 4.5F, my - 3, 3, -1, p.sec);
                this.chevron(rx - 4.5F, my + 3, 3, 1, p.sec);
                break;
            }
            case COLOUR: {
                u.hit(id, x, y, w, 26, Ui.Act.click(() -> {
                    app.expand = app.expand == s ? null : s;
                    app.play("click");
                }).right(() -> app.reset(s)));
                this.label(s, lx, my, w - 100);
                int c = s.colour() | 0xFF000000;
                u.text(s.shown(), rx - 30, my, M, 9.5F, p.sec, 1);
                u.rr(rx - 24, my - 7.5F, 24, 15, 7.5F, c);
                u.rrs(rx - 24, my - 7.5F, 24, 15, 7.5F, 0xB3FFFFFF, 1.2F);
                if (app.expand == s) {
                    this.mixer(id, s, lx, y + 36, rx - lx);
                }
                break;
            }
            case TEXT: {
                float fw = w * 0.5F;
                Ui.Field f = u.field(id, rx - fw, y + 4, fw, 19, s.text(), 400, false, v -> {
                    s.write(v);
                    app.touched();
                }, null, null);
                this.label(s, lx, my, w * 0.42F);
                if (f.on) {
                    u.rr(rx - fw, y + 5, fw + 3, 17, 6, p.fill2);
                }
                if (f.value.isEmpty() && !f.on) {
                    u.text("Empty", rx, my, M, 10, p.ter, 1);
                } else {
                    u.typed(f, rx - (f.on ? 3 : 0), my, fw - 6, M, 10, f.on ? p.ink : p.sec, p.acc, 1, false);
                }
                break;
            }
            case KEY: {
                boolean on = id.equals(app.listening);
                String t = on ? "Press a key" : s.shown();
                float tw = Math.max(26, w(t, S, 9) + 14);
                this.label(s, lx, my, w - tw - 26);
                Ui.Touch r = u.hit(id, rx - tw, y + 4, tw, 19, Ui.Act.click(() -> app.listen(id, s::bind)).right(() -> app.reset(s)));
                boolean clash = s instanceof Options.Key && ((Options.Key) s).clashes();
                u.rr(rx - tw, y + 5.5F, tw, 16, 5, on ? p.acc : clash ? Col.fade(p.red, 0.22F) : Col.mix(p.fill2, p.acc, r.t * 0.25F));
                u.text(t, rx - tw / 2, my, S, 9, on ? 0xFFFFFFFF : clash ? p.red : p.ink, 0.5F);
                break;
            }
            default: {
                String t = s.text();
                this.label(s, lx, my, w - (t.isEmpty() ? 22 : 90));
                if (!t.isEmpty()) {
                    float tw = wide(t, null, 9.5F) - 6;
                    this.button(id, rx - tw + 3, y + 4, tw, 19, t, null, () -> app.act(s), 0, 9.5F);
                }
            }
        }
    }

    private final java.util.Map<String, float[]> anchors = new java.util.HashMap<String, float[]>();

    private void anchor(String id, float x, float y, float w) {
        this.anchors.put(id, this.u.box(x, y, w, 1));
    }

    void chevron(float x, float y, float z, int down, int c) {
        this.u.lines(c, 1.2F, x - z, y - z * 0.5F * down, x, y + z * 0.5F * down, x + z, y - z * 0.5F * down);
    }

    private void typedIn(Row s, String v) {
        this.app.editing = null;
        try {
            this.app.slide(s, Float.parseFloat(v));
        } catch (NumberFormatException e) {
            this.app.play("error");
        }
    }

    private static final String[] MIX = {"Hue", "Saturation", "Brightness"};

    private void mixer(String id, final Row s, float x, float y, float w) {
        final Ui u = this.u;
        float[] q = s.hsb();
        for (int i = 0; i < 3; i++) {
            final int part = i;
            float yy = y + i * 17, gx = x + 62, gw = w - 62;
            final float x0 = gx + 6, w0 = gw - 12;
            u.hit(id + i, gx, yy - 7, gw, 14, new Ui.Act().drag((mx, my, dx, dy, start) -> {
                int was = (int) (s.hsb()[part] * 24);
                s.mix(part, (mx - x0) / w0);
                this.app.touched();
                if ((int) (s.hsb()[part] * 24) != was) {
                    this.app.play("tick");
                }
            }));
            u.text(MIX[i], x, yy, M, 8.5F, this.p.sec);
            u.rr(gx, yy - 4, 8, 8, 4, i == 0 ? Col.hsb(0, 1, 1) : i == 1 ? Col.hsb(q[0], 0, q[2]) : 0xFF000000);
            u.rr(gx + gw - 8, yy - 4, 8, 8, 4, i == 0 ? Col.hsb(0, 1, 1) : i == 1 ? Col.hsb(q[0], 1, q[2]) : Col.hsb(q[0], q[1], 1));
            for (int j = 0; j < 6; j++) {
                float a = j / 6.0F, b = (j + 1) / 6.0F, bx = gx + 4 + (gw - 8) * a;
                int c1 = i == 0 ? Col.hsb(a, 1, 1) : i == 1 ? Col.hsb(q[0], a, q[2]) : Col.hsb(q[0], q[1], a);
                int c2 = i == 0 ? Col.hsb(b % 1.0F, 1, 1) : i == 1 ? Col.hsb(q[0], b, q[2]) : Col.hsb(q[0], q[1], b);
                u.grad(bx, yy - 4, (gw - 8) / 6.0F, 8, c1, c2, true);
            }
            float kx = x0 + w0 * q[i];
            u.circ(kx, yy + 0.8F, 7, 0x33000000);
            u.circ(kx, yy, 7, 0xFFFFFFFF);
            u.circ(kx, yy, 4.8F, i == 0 ? Col.hsb(q[0], 1, 1) : s.colour() | 0xFF000000);
        }
    }

    void popup() {
        final App.Pop p = this.app.pop;
        if (p == null) {
            return;
        }
        final Ui u = this.u;
        final Row s = p.row;
        final String[] all = s.choices();
        final int n = all.length, now = s.choice();
        final float rh = 20, h = Math.min(n * rh + 10, 250);
        float[] a = this.anchors.get(p.id);
        float px = a == null ? p.x : a[0], py = a == null ? p.y : a[1];
        final float pw = Math.max(p.w, 90);
        float y = Col.clamp(py - Math.min(now, (h - 10) / rh - 1) * rh - 5, 10, u.h - h - 10), x = Col.clamp(px, 10, u.w - pw - 10);
        float k = u.spring(p.key, 1, 420, 27, 0);
        u.hit("pop:away", 0, 0, u.w, u.h, Ui.Act.click(this.app::back).quiet());
        u.push();
        u.tr(x + pw, py + 10);
        u.sc(0.35F + 0.65F * k, 0.2F + 0.8F * k);
        u.tr(-x - pw, -py - 10);
        u.alpha(k * 1.6F);
        this.pane(x, y, pw, h, 14, this.p.regular, true, 18);
        if (u.rests(p.key + "s", 0)) {
            u.ease(p.key + "s", 1, 60, 0);
            Ui.Scroll q = u.scrollOf("pop" + p.key);
            q.max = Math.max(0, n * rh - h + 10);
            q.y = q.to = Col.clamp(now * rh - h / 2, 0, q.max);
        }
        u.scroll("pop" + p.key, x + 5, y + 5, pw - 10, h - 10, n * rh, (sy, sh) -> {
            for (int i = 0; i < n; i++) {
                if ((i + 1) * rh < sy || i * rh > sy + sh) {
                    continue;
                }
                final int at = i;
                Ui.Touch r = u.hit("pop" + i, 0, i * rh, pw - 10, rh, Ui.Act.click(() -> {
                    this.app.pop = null;
                    this.app.choose(s, at);
                }));
                u.rr(0, i * rh, pw - 10, rh, 9, Col.fade(this.p.acc, r.t));
                int c = Col.mix(this.p.ink, 0xFFFFFFFF, r.t);
                if (i == now) {
                    this.bold("check", 11, i * rh + 10, 10, c);
                }
                u.text(u.trim(all[i], M, 10, pw - 38), 21, i * rh + 10, M, 10, c);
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
        float k = u.spring(d.key, 1, 330, 24, 0), a = Col.clamp(k * 1.5F);
        final float w = d.text.length() > 400 ? 400 : d.rows.isEmpty() ? 300 : 330, fs = d.text.length() > 400 ? 9.5F : 10.5F, lh = fs * 1.43F;
        List<String> text = d.text.isEmpty() ? new ArrayList<String>() : u.wrap(d.text, M, fs, w - 48, 40);
        float rows = this.formHeight(d.rows), h = 88 + d.fields.size() * 44 + text.size() * lh + (d.rows.isEmpty() ? 0 : rows + 10);
        u.hit("dlg:bg", 0, 0, u.w, u.h, Ui.Act.none());
        u.rect(0, 0, u.w, u.h, Col.argb(0.28F * a, 6, 10, 22));
        float x = (u.w - w) / 2, y = (u.h - h) / 2;
        u.push();
        u.tr(u.w / 2, u.h / 2);
        u.sc(0.86F + 0.14F * k);
        u.tr(-u.w / 2, -u.h / 2);
        u.alpha(a);
        u.hit("dlg", x, y, w, h, Ui.Act.none());
        this.pane(x, y, w, h, 26, this.p.thick, true, 26);
        u.text(u.trim(d.title, S, 14, w - 48), x + 24, y + 27, S, 14, this.p.ink);
        float yy = y + 48;
        for (String t : text) {
            u.text(t, x + 24, yy, M, fs, this.p.sec);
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
            Ui.Field q = u.field("dlg" + i, x + 18, yy + 6, w - 36, 26, f.value, 200, false, set, enter, null);
            u.text(f.label + (bad ? " is needed" : ""), x + 26, yy - 1, M, 9, bad ? this.p.red : this.p.sec);
            u.rr(x + 18, yy + 7, w - 36, 25, 9, this.p.fill2);
            if (q.on || bad) {
                u.rrs(x + 18, yy + 7, w - 36, 25, 9, bad ? this.p.red : this.p.acc, 1.5F);
            }
            u.typed(q, x + 27, yy + 19.5F, w - 54, M, 11, this.p.ink, this.p.acc, 0, f.hide);
            yy += 44;
        }
        if (!d.rows.isEmpty()) {
            this.form("dr" + d.key, d.rows, x + 18, yy, w - 36, -9999, 9999);
        }
        float b = (w - 36 - 8) / 2;
        this.button("dlg:no", x + 18, y + h - 42, b, 26, d.no, null, this.app::back, 0, 11);
        this.button("dlg:ok", x + 26 + b, y + h - 42, b, 26, d.ok, null, () -> {
            this.app.play("click");
            this.app.answer();
        }, d.danger ? DANGER : MAIN, 11);
        u.pop();
    }

    interface Inside {
        void draw(float cx, float cy);
    }

    void island(App.Note n, float y, float baseW, Inside base) {
        final Ui u = this.u;
        boolean on = n != null && n.age() < n.life, sw = n != null && n.kind <= App.OFF;
        String t = n == null ? "" : u.trim(n.text, S, 12, u.w * 0.6F);
        float w1 = on ? w(t, S, 12) + (sw ? 78 : 46) : base == null ? 0 : baseW, h1 = on ? 34 : base == null ? 0 : 22;
        float w = u.spring("isw", w1, 300, 22), h = u.spring("ish", h1, 300, 22), e = u.ease("ise", on ? 1 : 0, 18, 0);
        if (w < 14 || h < 8) {
            return;
        }
        float x = u.w / 2 - w / 2;
        this.pane(x, y, w, h, h / 2, base == null ? this.p.regular : this.p.clear, true, 10, 0.3F);
        int ink = base == null ? this.p.ink : 0xFFFFFFFF;
        u.clip(x, y, w, h);
        if (base != null && e < 0.95F) {
            u.push();
            u.alpha(1 - e);
            base.draw(u.w / 2, y + 11);
            u.pop();
        }
        if (n != null && e > 0.05F) {
            u.push();
            u.alpha(e);
            float my = y + h / 2;
            if (sw) {
                u.text(t, x + 18, my, S, 12, ink);
                this.turned(n, x + w - 48, my, 1);
            } else {
                this.bold(n.kind == App.WARN ? "warn" : n.kind == App.GOOD ? "check" : "info", x + 19, my, 15, n.kind == App.WARN ? 0xFFFFB340 : ink);
                u.text(t, x + 31, my, S, 12, ink);
            }
            u.pop();
        }
        u.unclip();
    }

    void turned(App.Note n, float x, float mid, float z) {
        float q = this.u.spring("isk" + n.key, n.kind == App.ON ? 1 : 0, 220, 20, n.kind == App.ON ? 0 : 1);
        this.u.rr(x, mid - 9 * z, 32 * z, 18 * z, 9 * z, Col.mix(0x80A0A8B8, this.p.acc, Col.clamp(q)));
        this.u.rr(x + (2 + 9.5F * q) * z, mid - 7 * z, 18.5F * z, 14 * z, 7 * z, 0xFFFFFFFF);
    }

    private static final String[] TONES = {"clock", "sun", "moon"}, TONE_NAMES = {"By the clock", "Light", "Dark"};

    static float tonesW(float z) {
        return z * 3 + 6;
    }

    void tones(String key, float x, float y, float z, boolean own, boolean look) {
        final Ui u = this.u;
        final int now = LookSettings.get().tone;
        float w = tonesW(z), h = z + 4, mid = y + h / 2;
        if (own) {
            this.pane(x, y, w, h, h / 2, this.p.regular, false, 8);
        } else {
            u.rr(x, y, w, h, h / 2, this.p.fill2);
        }
        float at = u.spring("tn" + key, now, 300, 24, now);
        u.rr(x + 3 + at * z, y + 2, z, z, z / 2, this.p.dark ? 0x47FFFFFF : 0xF2FBFCFE);
        for (int i = 0; i < 3; i++) {
            final int to = i;
            float cx = x + 3 + z * (i + 0.5F);
            Ui.Touch t = u.hit("tone" + key + i, x + 3 + z * i, y, z, h, Ui.Act.click(() -> this.app.tone(to)));
            u.push();
            u.sc(1 + 0.12F * t.t - 0.08F * t.p, cx, mid);
            this.icon(TONES[i], cx, mid, z * 0.62F, i == now ? this.p.dark ? this.p.ink : this.p.acc : this.p.sec);
            u.pop();
            this.hint(t, TONE_NAMES[i], cx, y, own);
        }
        if (look) {
            float lx = x + w + 6;
            Ui.Touch t = u.hit("look" + key, lx, y, h, h, Ui.Act.click(() -> this.app.menu(App.PICK)));
            if (own) {
                this.pane(lx, y, h, h, h / 2, this.p.regular, false, 8);
            } else {
                u.rr(lx, y, h, h, h / 2, this.p.fill2);
            }
            u.rr(lx, y, h, h, h / 2, Col.fade(this.p.ink, 0.07F * t.t));
            this.icon("look", lx + h / 2, mid, z * 0.68F, this.p.ink);
            this.hint(t, "Interface", lx + h / 2, y, own);
        }
    }

    private void hint(Ui.Touch t, String text, float cx, float y, boolean below) {
        if (t.t > 0.55F && !this.u.touch) {
            this.told = text;
            this.toldX = cx;
            this.toldY = below ? y + 34 : y - 25;
            this.toldK = (t.t - 0.55F) / 0.45F;
        }
    }

    private String told = "";
    private float toldX, toldY, toldK;

    void hints() {
        if (this.told.isEmpty()) {
            return;
        }
        float w = w(this.told, S, 9.5F) + 16, x = Math.max(6, Math.min(this.u.w - w - 6, this.toldX - w / 2)), y = this.toldY;
        this.u.push();
        this.u.alpha(this.toldK);
        this.u.shadow(x, y, w, 20, 10, 8, 0x38060A18, 2);
        this.u.rr(x, y, w, 20, 10, this.p.tip);
        this.u.text(this.told, x + w / 2, y + 10.2F, S, 9.5F, this.p.ink, 0.5F);
        this.u.pop();
        this.told = "";
    }

    App.Note newest() {
        List<App.Note> l = this.app.notes;
        return l.isEmpty() ? null : l.get(l.size() - 1);
    }

    void drop(String key, float x, float y, float w, float h, Runnable top) {
        float now = this.u.spring("dy" + key, y, 230, 21), v = Col.clamp(Math.abs(this.u.speed("dy" + key)) / 900), g = v * 9;
        this.pane(x + g * 0.35F, now - g, w - g * 0.7F, h + g * 2, h / 2 + g, this.p.drop, true, 6, 0.16F);
        float rest = 1 - Col.clamp(Math.abs(y - now) / 9);
        if (rest > 0.01F) {
            this.u.push();
            this.u.alpha(rest);
            top.run();
            this.u.pop();
        }
    }
}
