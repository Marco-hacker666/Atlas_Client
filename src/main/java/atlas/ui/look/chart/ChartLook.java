package atlas.ui.look.chart;

import atlas.module.Module;
import atlas.script.ScriptHost;
import atlas.ui.impl.clickgui.atlas.AtlasProfiles;
import atlas.ui.look.App;
import atlas.ui.look.Look;
import atlas.ui.look.LookScreen;
import atlas.ui.look.LookSettings;
import atlas.ui.look.Looks;
import atlas.ui.look.data.Accounts;
import atlas.ui.look.data.Mods;
import atlas.ui.look.data.Options;
import atlas.ui.look.data.Row;
import atlas.ui.look.data.Servers;
import atlas.ui.look.data.Setup;
import atlas.ui.look.data.Worlds;
import atlas.ui.look.gfx.Col;
import atlas.ui.look.gfx.Fonts;
import atlas.ui.look.gfx.Pics;
import atlas.ui.look.gfx.Ui;
import me.ksyz.accountmanager.auth.Account;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;

public final class ChartLook extends Look {
    private static final Fonts.Face R = ChartKit.R, I = ChartKit.I;
    private final ChartKit k = new ChartKit();
    private App app;
    private Ui u;
    private ChartKit.Pal p = ChartKit.DAY;

    public ChartLook() {
        super(LookSettings.CHART, "Chart");
    }

    private void on(App app, Ui u, boolean night) {
        if (app == null) {
            app = Looks.app();
        }
        this.app = app;
        this.u = u;

        this.p = (night ? LookSettings.get().tone != 1 : LookSettings.get().night()) ? ChartKit.NIGHT : ChartKit.DAY;
        this.k.app = app;
        this.k.u = u;
        this.k.p = this.p;
    }

    private final ChartHud hud = new ChartHud();

    @Override
    public atlas.ui.look.HudLook hud() {
        return this.hud;
    }

    private float camX, camY, fromX, fromY;
    private double panAt = -1.0E9;
    private String panFrom = App.MENU;

    private static final String[] SHEETS = {App.MENU, App.SERVERS, App.WORLDS, App.ACCOUNTS, App.SETTINGS, App.MODS, App.SETUP, App.CONNECT, App.LOST};

    private static boolean charted(String s) {
        for (String q : SHEETS) {
            if (q.equals(s)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void listChanged() {
        this.map = null;
    }

    @Override
    public void enter(App app, String screen, String was) {
        if (screen.equals(App.MODULES) && !was.equals(App.CONFIGS)) {
            this.note = false;
            this.zoom = 1;
            this.map = null;
        }
        if (charted(screen)) {
            this.fromX = this.camX;
            this.fromY = this.camY;
            this.panAt = app.inGame() ? -1.0E9 : app.u.now;
            this.panFrom = was;
        }
    }

    private Pics.Pic sheet(final String key) {
        final Ui u = this.u;
        final ChartKit.Pal p = this.p;
        return u.pic("sheet" + key, p.key, u.w, u.h, 0, false, a -> ChartArt.sheet(a, key, p));
    }

    private void put(String key, float x, float y) {
        Pics.Pic s = this.sheet(key);
        float a = this.u.ease("sheetA" + key + this.p.key, s.ready() ? 1 : 0, 9, s.ready() ? 1 : 0);
        this.u.push();
        this.u.alpha(a);
        this.u.put(s, x, y);
        this.u.pop();
    }

    private void seams() {
        Ui u = this.u;
        float w = u.w, h = u.h;
        for (int i = (int) Math.floor(this.camX); i <= this.camX + 2; i++) {
            float x = (i - this.camX) * w;
            if (x > 0.5F && x < w - 0.5F) {
                u.rect(x - 7, 0, 14, h, this.p.paper);
                u.rect(x - 7, 0, 0.8F, h, this.p.ink);
                u.rect(x + 6.2F, 0, 0.8F, h, this.p.ink);
            }
        }
        for (int i = (int) Math.floor(this.camY); i <= this.camY + 2; i++) {
            float y = (i - this.camY) * h;
            if (y > 0.5F && y < h - 0.5F) {
                u.rect(0, y - 7, w, 14, this.p.paper);
                u.rect(0, y - 7, w, 0.8F, this.p.ink);
                u.rect(0, y + 6.2F, w, 0.8F, this.p.ink);
            }
        }
    }

    private void border(float cx, float cy) {
        Ui u = this.u;
        float w = u.w, h = u.h, m = 11, seg = 45, ox = (cx * w % (seg * 2) + seg * 2) % (seg * 2), oy = (cy * h % (seg * 2) + seg * 2) % (seg * 2);
        u.rect(0, 0, w, m, this.p.paper);
        u.rect(0, h - m, w, m, this.p.paper);
        u.rect(0, 0, m, h, this.p.paper);
        u.rect(w - m, 0, m, h, this.p.paper);
        for (float x = -ox; x < w; x += seg * 2) {
            float a = Math.max(m, x), b = Math.min(w - m, x + seg);
            if (b > a) {
                u.rect(a, m - 4, b - a, 3, this.p.ink);
                u.rect(a, h - m + 1, b - a, 3, this.p.ink);
            }
        }
        for (float y = -oy; y < h; y += seg * 2) {
            float a = Math.max(m, y), b = Math.min(h - m, y + seg);
            if (b > a) {
                u.rect(m - 4, a, 3, b - a, this.p.ink);
                u.rect(w - m + 1, a, 3, b - a, this.p.ink);
            }
        }
        u.frame(m, m, w - 2 * m, h - 2 * m, this.p.ink, 0.8F);
        u.frame(m - 4.5F, m - 4.5F, w - 2 * m + 9, h - 2 * m + 9, this.p.ink, 0.4F);
        for (int i = (int) Math.floor(cx * w / 180); i * 180 - cx * w < w; i++) {
            float x = i * 180 - cx * w;
            if (x < 40 || x > w - 60) {
                continue;
            }
            int t = 4 * 60 + 20 + i * 5;
            u.rect(x - 17, 0, 34, 6.2F, this.p.paper);
            u.text(t / 60 + "\u00b0" + String.format("%02d", Math.abs(t % 60)) + "'E", x, 3.3F, R, 5.2F, this.p.ink, 0.5F);
        }
    }

    @Override
    public void draw(App app, String screen) {
        boolean world = app.inGame();
        this.on(app, app.u, world);
        Ui u = this.u;
        float w = u.w, h = u.h;
        if (screen.equals(App.MODULES)) {
            this.on(app, app.u, true);
            if (!world) {
                u.rect(0, 0, w, h, this.p.deep);
            }
            this.modules();
        } else if (screen.equals(App.CONFIGS)) {
            this.on(app, app.u, true);
            if (!world) {
                u.rect(0, 0, w, h, this.p.deep);
            }
            this.configs();
        } else if (screen.equals(App.PAUSE)) {
            this.pause();
        } else if (screen.equals("question")) {
            if (!world) {
                u.rect(0, 0, w, h, this.p.deep);
                this.put(App.MENU, 0, 0);
                this.border(0, 0);
            }
        } else if (world) {
            u.rect(0, 0, w, h, Col.fade(this.p.deep, 0.9F * Col.easeOut(app.age() / 0.25F)));
            this.screen(screen, w, h);
            this.border(this.camX, this.camY);
        } else {
            this.sheets(screen, w, h);
        }
        this.k.notes(app.notes, w - 14 - (screen.equals(App.MODULES) ? this.noteShift : 0), h - (screen.equals(App.MODULES) ? 28 : 66));
        this.k.dialog();
        this.k.popup();
        this.k.hints();
    }

    private void move(String screen) {
        int[] to = ChartArt.cell(screen);
        float t = this.u.still ? 1 : Col.easeInOut((float) ((this.u.now - this.panAt) / 620.0));
        this.camX = Col.lerp(this.fromX, to[0], t);
        this.camY = Col.lerp(this.fromY, to[1], t);
    }

    private void sheets(String screen, float w, float h) {
        Ui u = this.u;
        this.move(screen);
        boolean moving = Math.abs(this.camX - ChartArt.cell(screen)[0]) + Math.abs(this.camY - ChartArt.cell(screen)[1]) > 0.0005F;
        u.rect(0, 0, w, h, this.p.deep);
        for (String key : SHEETS) {
            int[] c = ChartArt.cell(key);
            if (Math.abs(c[0] - this.camX) < 1 && Math.abs(c[1] - this.camY) < 1) {
                this.put(key, (c[0] - this.camX) * w, (c[1] - this.camY) * h);
            } else if (!moving && this.app.age() > 1.2F && Math.abs(c[0] - this.camX) + Math.abs(c[1] - this.camY) < 1.01F) {
                this.sheet(key);
            }
        }
        this.seams();
        if (moving && charted(this.panFrom) && !this.panFrom.equals(screen) && !this.panFrom.equals(App.CONNECT) && !this.panFrom.equals(App.LOST)) {
            int[] c = ChartArt.cell(this.panFrom);
            u.push();
            u.tr((c[0] - this.camX) * w, (c[1] - this.camY) * h);
            u.dead = true;
            this.screen(this.panFrom, w, h);
            u.dead = false;
            u.pop();
        }
        int[] c = ChartArt.cell(screen);
        u.push();
        u.tr((c[0] - this.camX) * w, (c[1] - this.camY) * h);
        this.screen(screen, w, h);
        u.pop();
        this.border(this.camX, this.camY);
    }

    private void screen(String screen, float w, float h) {
        switch (screen) {
            case App.SERVERS:
                this.servers(w, h);
                break;
            case App.WORLDS:
                this.worlds(w, h);
                break;
            case App.ACCOUNTS:
                this.accounts(w, h);
                break;
            case App.SETTINGS:
                this.settings(w, h);
                break;
            case App.MODS:
                this.mods(w, h);
                break;
            case App.SETUP:
                this.setup(w, h);
                break;
            case App.STATS:
            case App.AWARDS:
                this.records(w, h, screen.equals(App.AWARDS));
                break;
            default:
                this.menu(w, h);
        }
    }

    private void head(String title, String sub) {
        Ui u = this.u;
        Ui.Touch r = u.hit("back", 24, 24, 70, 22, Ui.Act.click(this.app::back));
        int c = Col.mix(this.p.ink, this.p.mark, r.t);
        this.k.icon("back", 36 - r.t * 3, 35, 15, c);
        u.text("Back", 48, 35, I, 12, c);
        this.k.caps(title, 112, 34, 15, this.p.ink, 0, 0.22F);
        u.text(sub, 112 + Ui.width(R, title.toUpperCase(), 15, 0.22F) + 16, 35.5F, I, 11, this.p.soft);
        this.k.tones("h", u.w - 28 - ChartKit.tonesW(true), 35, true);
    }

    private static final String[][] MENU = {{App.WORLDS, "Singleplayer", "single"}, {App.SERVERS, "Multiplayer", "multi"}, {App.ACCOUNTS, "Accounts", "accounts"},
            {App.MODS, "Mods", "mods"}, {App.PICK, "Interface", "look"}, {App.SETTINGS, "Settings", "settings"}, {App.SETUP, "Setup", "setup"}, {"quit", "Quit", "quit"}};
    private int aim;

    private float shore(ChartArt.Land l, float y, float w) {
        for (float x = w * 0.5F; x < w * 0.72F; x += ChartArt.STEP) {
            if (l.at(x, y) > 0.02F && l.at(x + 3 * ChartArt.STEP, y) > 0.02F) {
                return x;
            }
        }
        return w * 0.6F;
    }

    private void title(float w, float h, float a) {
        float x0 = w * 0.075F, fs = Math.min(h * 0.165F, w * 0.092F);
        this.u.push();
        this.u.alpha(a);
        this.u.text("ATLAS", x0 - fs * 0.04F, h * 0.2F, R, fs, this.p.ink, 0, 0.2F);
        this.k.caps("Sheet 440   Minecraft 1.8.9   Version " + Looks.version(), x0, h * 0.2F + fs * 0.58F, 7.5F, this.p.soft, 0, 0.14F);
        this.u.pop();
    }

    private void menu(float w, float h) {
        final App app = this.app;
        final Ui u = this.u;
        final ChartKit.Pal p = this.p;
        this.title(w, h, 1);
        float x0 = w * 0.075F, fs = Math.min(h * 0.165F, w * 0.092F), cx = x0 + fs * 1.5F, cy = h * 0.64F;
        final float r = Math.min(h * 0.19F, w * 0.13F);
        ChartArt.Land land = ChartArt.ground(App.MENU, w, h);
        float[][] at = new float[MENU.length][];
        int over = -1;
        for (int i = 0; i < MENU.length; i++) {
            float y = h * (0.2F + i * 0.145F);
            at[i] = i < 4 ? new float[]{this.shore(land, y, w), y} : new float[]{w * 0.55F + (i - 4) * w * 0.108F, h * 0.82F};
            if (u.hot != null && u.hot.id.equals("menu" + i)) {
                over = i;
            }
        }
        if (over >= 0) {
            this.aim = over;
        }
        float on = u.ease("course", over >= 0 ? 1 : 0, 10, 0), tx = u.ease("ctx", at[this.aim][0], 16), ty = u.ease("cty", at[this.aim][1], 16);
        Pics.Pic rose = u.pic("rose", p.key, r * 2 + 40, r * 2 + 40, 0, false, a -> ChartArt.rose(a, r, p));
        u.put(rose, cx - r - 20, cy - r - 20);
        if (on > 0.01F) {
            double q = Math.atan2(ty - cy, tx - cx);
            float d = (float) Math.hypot(tx - cx, ty - cy), d0 = r + 12, d1 = Col.lerp(d0, d - 9, Col.easeOut(on)), c = (float) Math.cos(q), s = (float) Math.sin(q);
            u.push();
            u.alpha(on);
            u.dashes(p.mark, 1.3F, 7, 4, (float) (u.now / 60.0), cx + c * d0, cy + s * d0, cx + c * d1, cy + s * d1);
            u.push();
            u.tr(cx + c * (d0 + d) / 2, cy + s * (d0 + d) / 2);
            u.rot((float) q);
            u.text(String.format("%03d", Math.round(Math.toDegrees(q) + 450) % 360) + "\u00b0   " + Row.plain(Math.round(d / 6) / 10.0F, false) + " nm", 0, -7, I, 9.5F, p.mark, 0.5F);
            u.pop();
            u.pop();
        }
        String last = app.worlds.list.isEmpty() ? "" : ", last " + app.worlds.list.get(0).name;
        String[] sub = {app.worlds.list.size() + (app.worlds.list.size() == 1 ? " world" : " worlds") + last, app.servers.list.size() + (app.servers.list.size() == 1 ? " server" : " servers"),
                "Signed in as " + Accounts.current(), Mods.list().size() + " loaded"};
        for (int i = 0; i < MENU.length; i++) {
            final String id = MENU[i][0];
            boolean big = i < 4;
            float x = at[i][0], y = at[i][1], f = big ? 23 : 14, tw = Math.max(ChartKit.w(MENU[i][1], I, f), big ? ChartKit.w(sub[i], R, 8) : 0) + 26;
            Ui.Touch t = u.hit("menu" + i, x - 12, y - (big ? 19 : 12), tw + 22, big ? 42 : 24, Ui.Act.click(() -> app.menu(id)));
            int c = Col.mix(p.ink, p.mark, t.t);
            float z = big ? 3.4F : 2.6F;
            u.circ(x, y, z, p.paper);
            u.ring(x, y, z, c, 1);
            u.circ(x, y, 1.2F, c);
            if (t.t > 0.02F) {
                u.ring(x, y, 3.4F + 7 * t.t, Col.fade(p.mark, 0.7F * t.t), 0.8F);
            }
            u.push();
            u.tr(t.t * 4, 0);
            if (big) {
                this.k.icon(MENU[i][2], x + 22, y, 19, c);
                u.halo(sub[i], x + 39, y + 14, R, 8, Col.mix(p.soft, p.ink, 0.4F), Col.fade(p.paper, 0.55F), 1.4F, 0);
            }

            u.halo(MENU[i][1], x + (big ? 38 : 10), y - (big ? 2 : 0), I, f, c, Col.fade(p.paper, 0.6F), big ? 2.2F : 1.6F, 0);
            u.pop();
        }
        String name = Accounts.current();
        this.k.hoist(name, w - 40 - 4 * 15, 30, 11, 4, true);
        u.text(name, w - 112, 35, I, 12, p.ink, 1);
        this.k.tones("m", w - 34 - ChartKit.tonesW(false), 64, false);
        final Servers.Entry s = app.lastServer();
        if (s != null) {
            String t = "Continue to " + u.trim(s.name(), I, 10.5F, 130);
            this.k.button("cont", x0, h - 50, ChartKit.w(t, I, 10.5F) + 40, 22, t, "play", () -> app.join(s.data), 0, 10.5F);
        }
    }

    private static String many(int n) {
        return String.format(java.util.Locale.ROOT, "%,d", n);
    }

    private void servers(final float w, final float h) {
        final App app = this.app;
        final Ui u = this.u;
        final ChartKit.Pal p = this.p;
        final List<Servers.Entry> l = app.servers.list;
        this.head("Multiplayer", l.size() + (l.size() == 1 ? " server" : " servers"));
        final float lx = w * 0.135F, pw = Math.min(290, w * 0.31F), lw = w - lx - pw - 66, top = 66, rh = 48, vh = h - top - 74;
        u.scroll("servers", lx - 60, top, lw + 60, vh, l.size() * rh, (sy, sh) -> {
            for (int i = 0; i < l.size(); i++) {
                final int at = i;
                final Servers.Entry s = l.get(i);
                float y = i * rh;
                if (y + rh < sy || y > sy + sh) {
                    continue;
                }
                app.servers.ask(s);
                boolean sel = i == app.server, bad = s.dead();
                float t = u.ease("sv" + i, sel ? 1 : 0, 16, 0);
                Ui.Touch r = u.hit("srv" + i, 60, y, lw - 4, rh - 4, Ui.Act.click(() -> {
                    app.server = at;
                    if (app.twice("srv" + at)) {
                        app.join();
                    } else {
                        app.play("click");
                    }
                }).right(() -> app.favour(s)));
                if (t > 0.01F || r.t > 0.01F) {
                    this.k.plate(60, y + 1, lw - 4, rh - 6, Col.fade(p.paper, Math.min(1, 0.35F * r.t + 0.6F * t)), t > 0.01F ? Col.fade(p.ink, t) : 0, 5, 0.9F, false);
                }
                u.dashes(sel ? p.mark : p.soft, sel ? 1.2F : 0.6F, sel ? 5 : 2, sel ? 3 : 2, (float) (u.now / 70.0), 39, y + 22, 72, y + 22);
                u.circ(34, y + 22, 4.2F, p.paper);
                u.ring(34, y + 22, 4.2F, sel ? p.mark : p.ink, 1.1F);
                u.circ(34, y + 22, 1.5F, bad ? p.red : sel ? p.mark : p.ink);
                String n = u.trim(s.name(), I, 16, lw - 190);
                u.text(n, 78, y + 14, I, 16, Col.mix(p.ink, p.mark, r.t * 0.8F));
                if (app.favourite(s)) {
                    this.k.icon("star", 78 + ChartKit.w(n, I, 16) + 11, y + 14, 10, p.mark);
                }
                u.text(u.trim(s.asked() ? "Asking" : s.motd(), R, 8, lw - 170), 78, y + 30, R, 8, bad ? p.red : p.soft);
                float cx = lw + 30;
                int bars = !s.answered() ? 0 : s.ping() < 60 ? 4 : s.ping() < 110 ? 3 : s.ping() < 170 ? 2 : 1;
                for (int q = 0; q < 4; q++) {
                    u.arc(cx - 6, y + 25, 4 + q * 3.6F, -2.3, -0.85, q < bars ? p.mark : Col.fade(p.ink, 0.22F), 1.7F, false);
                }
                u.circ(cx - 6, y + 25, 1.6F, p.ink);
                u.text(bad ? "no answer" : s.answered() ? s.ping() + " ms" : "\u2026", cx - 28, y + 14, I, 12, bad ? p.red : p.ink, 1);
                if (s.online() >= 0) {
                    u.text(many(s.online()) + " of " + many(s.most()), cx - 28, y + 30, R, 8, p.soft, 1);
                }
            }
        });
        final Servers.Entry s = app.server();
        float px = w - pw - 34, py = 60, ph = h - 134;
        this.k.panel(px, py, pw, ph);
        if (s == null) {
            u.text("No servers yet", px + pw / 2, py + ph / 2, I, 13, p.soft, 0.5F);
        } else {
            int icon = s.icon();
            if (icon != 0) {
                u.tex(icon, px + 18, py + 20, 28, 28, 0, 0, 1, 1, 0xFFFFFFFF);
                u.frame(px + 17.5F, py + 19.5F, 29, 29, p.ink, 0.7F);
            } else {
                this.k.hoist(s.name(), px + 20, py + 22, 18, 4, false);
            }
            float x = px + 56, iw = pw - 78, y = py + 70;
            u.text(u.trim(s.name(), I, 20, iw), x, py + 28, I, 20, p.ink);
            u.text(u.trim(s.address(), R, 8.5F, iw), x, py + 45, R, 8.5F, p.soft);
            u.line(x, py + 57, x + iw, py + 57, p.ink, 0.5F);
            y += u.para(s.asked() ? "Asking" : s.motd().isEmpty() ? "No message" : s.motd(), x, y, I, 11, p.ink, iw, 14, 3) + 6;
            String profile = s.profile();
            String[][] facts = {{"Players", s.online() < 0 ? "\u2014" : many(s.online()) + " of " + many(s.most())}, {"Version", s.version().isEmpty() ? "\u2014" : s.version()},
                    {"Profile", profile == null ? "none set" : profile}, {"Connection", s.dead() ? "No answer" : !s.answered() ? "Asking" : s.ping() < 60 ? "Good" : s.ping() < 130 ? "Fair" : "Slow"}};
            for (String[] q : facts) {
                u.text(q[0], x, y + 4, R, 8, p.soft);
                u.text(u.trim(q[1], I, 11, iw - 60), x + iw, y + 4, I, 11, p.ink, 1);
                u.line(x, y + 13, x + iw, y + 13, Col.fade(p.ink, 0.2F), 0.5F);
                y += 18;
            }
            float by = py + ph - 58, b = (pw - 42) / 2;
            this.k.button("join", px + 18, by, pw - 36, 22, "Join " + u.trim(s.name(), I, 10.5F, pw - 110), "play", app::join, ChartKit.MAIN, 10.5F);
            this.k.button("sedit", px + 18, by + 26, b, 19, "Edit", "edit", app::editServer, s.lan ? ChartKit.OFF : 0, 10.5F);
            this.k.button("sdel", px + 24 + b, by + 26, b, 19, "Delete", "delete", app::removeServer, ChartKit.DANGER | (s.lan ? ChartKit.OFF : 0), 10.5F);
        }
        float by = h - 56, x = lx + 4;
        String[] text = {"Add server", "Direct connection", "Refresh"}, icons = {"add", "link", "refresh"};
        Runnable[] acts = {app::addServer, app::direct, app::refresh};
        for (int i = 0; i < 3; i++) {
            float bw = ChartKit.w(text[i], I, 10.5F) + 38;
            this.k.button("sb" + i, x, by, bw, 22, text[i], icons[i], acts[i], 0, 10.5F);
            x += bw + 6;
        }
        final Row version = app.version();
        final boolean auto = Servers.autoProfile();
        this.k.button("sver", w - 138, by, 104, 22, "Version " + version.shown(), null, () -> app.list(version, "via", w - 170, h - 280, 136), 0, 10.5F);
        this.k.button("sauto", w - 284, by, 140, 22, "Auto profile: " + (auto ? "on" : "off"), auto ? "on" : "off", () -> {
            Servers.autoProfile(!auto);
            app.play(auto ? "off" : "on");
        }, 0, 10.5F);
    }

    private void worlds(float w, float h) {
        final App app = this.app;
        final Ui u = this.u;
        final ChartKit.Pal p = this.p;
        final List<Worlds.Entry> l = app.worlds.list;
        this.head("Singleplayer", app.worlds.error.isEmpty() ? l.size() + (l.size() == 1 ? " world" : " worlds") : app.worlds.error);
        final float top = 62, bot = 78;
        final int cols = w > 1200 ? 6 : w > 1000 ? 4 : 3;
        final float gw = (w - 90) / cols, gh = Math.max(168, (h - top - bot) / Math.max(1, (int) Math.ceil(6.0 / cols)));
        final float ch = Math.min(gh, 260);
        u.scroll("worlds", 40, top, w - 80, h - top - bot, (float) Math.ceil(l.size() / (double) cols) * ch, (sy, sh) -> {
            for (int i = 0; i < l.size(); i++) {
                final int at = i;
                final Worlds.Entry e = l.get(i);
                float x = i % cols * gw, y = i / cols * ch, iw = gw - 26, ih = ch - 52;
                if (y + ch < sy || y > sy + sh) {
                    continue;
                }
                boolean sel = i == app.world;
                float t = u.ease("wd" + e.dir, sel ? 1 : 0, 14, 0);
                Ui.Touch r = u.hit("wld" + i, x + 4, y + 2, gw - 10, ch - 6, Ui.Act.click(() -> {
                    app.world = at;
                    if (app.twice("wld" + at)) {
                        app.playWorld();
                    } else {
                        app.play("click");
                    }
                }));
                Pics.Pic isle = u.pic("isle" + e.dir, p.key, iw, ih, 0, false, a -> ChartArt.isle(a, e.dir, p));
                float lift = r.t * 3 + t * 2;
                u.put(isle, x + 13, y + 6 - lift);
                if (t > 0.01F) {
                    u.ellipse(x + 13 + iw / 2, y + 6 + ih / 2 - lift, iw * 0.52F, ih * 0.53F, Col.fade(p.mark, t), 1.3F, 7, 4, (float) (u.now / 60.0));
                }
                u.text(u.trim(e.name, I, 15, gw - 16), x + gw / 2, y + ch - 36, I, 15, Col.mix(p.ink, p.mark, Math.max(r.t, t)), 0.5F);
                u.text(e.mode + (e.cheats ? ", cheats on" : "") + (e.size.isEmpty() ? "" : "   " + e.size), x + gw / 2, y + ch - 21, R, 7.5F, p.soft, 0.5F);
            }
        });
        if (l.isEmpty()) {
            u.text("No worlds yet", w / 2, h / 2, I, 15, p.soft, 0.5F);
        }
        final Worlds.Entry e = app.world();
        float by = h - 60, x = w - 44;
        this.k.plate(34, by - 7, w - 68, 38, Col.fade(p.paper, 0.93F), p.ink, 6, 0.9F, false);
        String[] text = {"Play", "Create world", "Copy", "Rename", "Delete"}, icons = {"play", "add", "copy", "edit", "delete"};
        Runnable[] acts = {app::playWorld, app::addWorld, app::copyWorld, app::renameWorld, app::removeWorld};
        int[] how = {ChartKit.MAIN, 0, 0, 0, ChartKit.DANGER};
        for (int i = 0; i < 5; i++) {
            float q = ChartKit.w(text[i], I, 10.5F) + 34;
            x -= q + 5;
            this.k.button("wb" + i, x + 5, by + 1, q, 22, text[i], icons[i], acts[i], how[i] | (e == null && i != 1 ? ChartKit.OFF : 0), 10.5F);
        }
        if (e != null) {
            u.text(u.trim(e.name, I, 15, x - 230), 50, by + 6, I, 15, p.ink);
            u.text((e.date.isEmpty() ? "Not played yet" : "Last played " + e.date) + (e.seed.isEmpty() ? "" : "   seed " + e.seed), 50, by + 20, R, 7.5F, p.soft);
        }
    }

    private void accounts(float w, float h) {
        final App app = this.app;
        final Ui u = this.u;
        final ChartKit.Pal p = this.p;
        final List<Account> l = app.accounts.list();
        this.head("Accounts", l.size() + (l.size() == 1 ? " account" : " accounts"));
        final float pw = 226, x0 = 40, top = 64, gh = 92;
        final int cols = w - pw > 1000 ? 3 : 2;
        final float gw = (w - pw - 84) / cols;
        u.scroll("accs", x0, top, gw * cols, h - top - 70, (float) Math.ceil(l.size() / (double) cols) * gh, (sy, sh) -> {
            for (int i = 0; i < l.size(); i++) {
                final int at = i;
                Account a = l.get(i);
                float x = i % cols * gw, y = i / cols * gh;
                if (y + gh < sy || y > sy + sh) {
                    continue;
                }
                boolean sel = i == app.account, act = Accounts.active(a);
                float t = u.ease("ac" + i, sel ? 1 : 0, 16, 0);
                Ui.Touch r = u.hit("acc" + i, x + 2, y + 2, gw - 10, gh - 10, Ui.Act.click(() -> {
                    app.account = at;
                    if (app.twice("acc" + at)) {
                        app.login();
                    } else {
                        app.play("click");
                    }
                }));
                float m = Math.max(t, r.t);
                this.k.plate(x + 2, y + 2, gw - 10, gh - 10, Col.fade(p.paper, 0.72F + 0.2F * m), Col.mix(Col.fade(p.ink, 0.35F), p.mark, Math.max(t, r.t * 0.5F)), 6, 0.8F + t * 0.6F, false);
                String name = Accounts.name(a), n = ChartKit.letters(name, 6);
                float z = Math.min(20, (gw - 60) / 6 - 3);
                u.line(x + 14, y + 14, x + 18 + n.length() * (z + 3), y + 14, p.ink, 0.8F);
                for (int j = 0; j < n.length(); j++) {
                    this.k.flag(n.charAt(j), x + 16 + j * (z + 3), y + 15 + (act ? (float) Math.sin(u.now / 260.0 - j * 0.8) * 1.6F + 1 : 0), z);
                }
                u.text(u.trim(name, I, 16, gw - 80), x + 16, y + 56, I, 16, p.ink);
                u.text(Accounts.kind(a) + (act ? "   signed in now" : ""), x + 16, y + 71, R, 7.5F, p.soft);
                if (act) {
                    this.k.flare(x + gw - 34, y + 60, 1, 1.3F);
                }
            }
        });
        if (l.isEmpty()) {
            u.text("No accounts saved. Pick a way to sign in on the right.", x0 + gw * cols / 2, h / 2, I, 14, p.soft, 0.5F);
        }
        float px = w - pw - 34, ph = h - top - 74, y = top + 38, mh = Math.min(36, (ph - 50) / 5);
        this.k.panel(px, top - 2, pw, ph);
        this.k.caps("Add an account", px + pw / 2, top + 20, 8.5F, p.ink, 0.5F, 0.16F);
        for (int i = 0; i < App.SIGN_IN.length; i++) {
            final int kind = i;
            Ui.Touch r = u.hit("login" + i, px + 14, y, pw - 28, mh - 2, Ui.Act.click(() -> app.addAccount(kind)));
            u.rect(px + 14, y, pw - 28, mh - 2, Col.fade(p.mark, 0.1F * r.t));
            u.line(px + 18, y + mh - 2, px + pw - 18, y + mh - 2, Col.fade(p.ink, 0.2F), 0.5F);
            u.text(App.SIGN_IN[i][0], px + 24, y + mh * 0.34F, I, 13, Col.mix(p.ink, p.mark, r.t));
            u.text(App.SIGN_IN[i][1], px + 24, y + mh * 0.74F, R, 7, p.soft);
            this.k.icon("add", px + pw - 28, y + mh / 2, 12, Col.mix(p.soft, p.mark, r.t));
            y += mh;
        }
        Account a = app.account();
        float by = h - 56;
        boolean busy = app.accounts.busy();
        this.k.button("alog", x0 + 2, by, 170, 22, busy ? "Signing in" : a == null ? "Sign in" : "Sign in as " + u.trim(Accounts.name(a), I, 10.5F, 80), "check", app::login,
                ChartKit.MAIN | (a == null || busy ? ChartKit.OFF : 0), 10.5F);
        this.k.button("adel", x0 + 178, by, 90, 22, "Remove", "delete", app::removeAccount, ChartKit.DANGER | (a == null ? ChartKit.OFF : 0), 10.5F);
        if (busy || System.currentTimeMillis() - app.accounts.stateAt < 9000L) {
            u.text(u.trim(app.accounts.state, I, 12, w - pw - 380), x0 + 284, by + 11, I, 12, app.accounts.failed ? p.red : p.mark);
        }
    }

    private static String groupIcon(String id) {
        return id.equals("quality") ? "eye" : id.equals("animations") ? "refresh" : id.equals("other") ? "misc" : id;
    }

    private void settings(float w, float h) {
        final App app = this.app;
        final Ui u = this.u;
        final ChartKit.Pal p = this.p;
        List<Options.Group> l = app.options().groups;
        this.head("Settings", "the game and this client");
        float lx = 40, lw = 150, top = 62, rh = Math.min(31, (h - top - 34) / l.size());
        for (int i = 0; i < l.size(); i++) {
            final int at = i;
            Options.Group g = l.get(i);
            float y = top + i * rh, t = u.ease("sg" + i, i == app.group ? 1 : 0, 16, 0), bh = rh - 3;
            Ui.Touch r = u.hit("grp" + i, lx, y, lw, bh, Ui.Act.click(() -> {
                app.group = at;
                app.expand = null;
                app.pop = null;
                app.play("tab");
            }));
            if (t > 0.01F || r.t > 0.01F) {
                this.k.plate(lx, y, lw + t * 12, bh, Col.mix(Col.fade(p.paper, 0.6F * r.t), p.ink, t), 0, 5, 0.5F, false);
            }
            this.k.icon(groupIcon(g.id), lx + 18, y + bh / 2, 16, t > 0.5F ? p.paper : p.ink, t > 0.5F ? p.paper : p.mark);
            u.text(g.name, lx + 34, y + bh / 2, I, 13, t > 0.5F ? p.paper : Col.mix(p.ink, p.mark, r.t));
        }
        final Options.Group g = l.get(Math.min(app.group, l.size() - 1));
        final List<Row> rows = new ArrayList<Row>();
        for (Row r : g.rows) {
            if (r.visible()) {
                rows.add(r);
            }
        }
        float px = lx + lw + 30, pw = Math.min(w - px - 34, 1100), ph = h - top - 34;
        this.k.panel(px, top, pw, ph);
        this.k.caps(g.name, px + 24, top + 24, 11, p.ink, 0, 0.16F);
        u.line(px + 24, top + 36, px + pw - 24, top + 36, p.ink, 0.5F);
        int heads = 0;
        for (int i = 1; i < rows.size(); i++) {
            heads += rows.get(i).kind == Row.Kind.HEAD ? 1 : 0;
        }
        final int most = pw > 820 ? 3 : pw > 520 ? 2 : 1, cols = Math.max(1, Math.min(most, Math.max(heads + 1, (int) Math.ceil(this.k.formHeight(rows, 5) / (ph - 82)))));
        final float cw = (pw - 48 - (cols - 1) * 34) / cols;

        final List<List<Row>> col = new ArrayList<List<Row>>();
        float each = this.k.formHeight(rows, 5) / cols, sum = 0, full = 0;
        List<Row> now = new ArrayList<Row>();
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            boolean near = i + 2 < rows.size() && rows.get(i + 1).kind == Row.Kind.HEAD && (sum + 60 >= each || heads < cols);
            if (!now.isEmpty() && col.size() < cols - 1 && sum >= each - 2 && heads >= cols | heads == 0) {
                col.add(now);
                now = new ArrayList<Row>();
                sum = 0;
            }
            now.add(r);
            sum += ChartKit.height(app, r) + 5;
            if (near && col.size() < cols - 1) {
                col.add(now);
                now = new ArrayList<Row>();
                sum = 0;
            }
        }
        col.add(now);
        for (List<Row> c : col) {
            full = Math.max(full, this.k.formHeight(c, 5));
        }
        u.scroll("set" + g.id, px + 14, top + 42, pw - 28, ph - 74, full + 8, (sy, sh) -> {
            for (int q = 0; q < col.size(); q++) {
                this.k.form("st" + g.id + q + "_", col.get(q), 10 + q * (cw + 34), 4, cw, 5, sy, sy + sh);
            }
        });
        u.text(u.trim(app.tip.isEmpty() ? u.touch ? "Drag a scale; tap its number to type; hold a line to put it back." : "Drag a scale; click its number to type; right-click puts it back." : app.tip, I, 9.5F, pw - 48), px + 24, top + ph - 16, I, 9.5F, p.soft);
        app.tip = "";
    }

    private static final class Line {
        String name, text, right, icon;
        Runnable click;

        int light;
        float part = -1;
    }

    private void lines(float w, float h, String title, String sub, final List<Line> l) {
        final Ui u = this.u;
        final ChartKit.Pal p = this.p;
        this.head(title, sub);
        final float pw = Math.min(620, w - 120), x = (w - pw) / 2, top = 64, rh = 38;
        this.k.panel(x - 14, top - 6, pw + 28, h - top - 72);
        u.scroll("ls" + title, x, top + 6, pw, h - top - 96, l.size() * rh, (sy, sh) -> {
            for (int i = 0; i < l.size(); i++) {
                Line m = l.get(i);
                float y = i * rh;
                if (y + rh < sy || y > sy + sh) {
                    continue;
                }
                Ui.Touch r = u.hit("li" + title + i, 0, y, pw, rh - 2, m.click == null ? Ui.Act.none() : Ui.Act.click(m.click));
                if (m.click != null) {
                    u.rect(0, y, pw, rh - 2, Col.fade(p.mark, 0.08F * r.t));
                }
                this.k.icon(m.icon, 18, y + 18, 18, p.ink);
                float right = pw - (m.light > 0 ? 34 : 10), rw = ChartKit.w(m.right, I, 11);
                u.text(u.trim(m.name, I, 14, right - rw - 48), 38, y + (m.text.isEmpty() ? 18 : 12), I, 14, p.ink);
                u.text(u.trim(m.text, R, 7.5F, right - rw - 48), 38, y + 27, R, 7.5F, p.soft);
                u.text(m.right, right, y + 18, I, 11, m.light > 0 || m.part >= 0 ? p.mark : p.soft, 1);
                if (m.light > 0) {
                    this.k.flare(pw - 20, y + 20, u.ease("lip" + title + i, m.light == 2 ? 1 : 0, 16), 1);
                }
                if (m.part >= 0) {
                    this.k.scale(38, y + 34, pw - 58, m.part, 12, 2.5F);
                }
                u.line(0, y + rh - 1, pw, y + rh - 1, Col.fade(p.ink, 0.18F), 0.5F);
            }
        });
    }

    private void mods(float w, float h) {
        List<Line> l = new ArrayList<Line>();
        for (final Mods.Entry m : Mods.list()) {
            Line q = new Line();
            q.name = m.name;
            q.text = m.by.isEmpty() ? m.text : m.text + "   " + m.by;
            q.right = m.settings() ? m.version + "   settings" : m.version;
            q.icon = m.settings() ? "settings" : "mods";
            if (m.settings()) {
                q.click = () -> {
                    net.minecraft.client.gui.GuiScreen s = m.open(new LookScreen(App.MODS));
                    if (s == null) {
                        this.app.note("Its settings do not open", App.WARN);
                    } else {
                        this.app.play("click");
                        Looks.show(s);
                    }
                };
            }
            l.add(q);
        }
        this.lines(w, h, "Mods", l.size() + " loaded", l);
    }

    private void records(float w, float h, final boolean awards) {
        List<Line> l = new ArrayList<Line>();
        int done = 0;
        for (atlas.ui.look.data.Records.Entry e : awards ? atlas.ui.look.data.Records.awards() : atlas.ui.look.data.Records.stats()) {
            Line q = new Line();
            q.name = e.name;
            q.text = e.text;
            q.right = e.value;
            q.icon = awards ? e.done ? "check" : e.open ? "star" : "lock" : "info";
            done += e.done ? 1 : 0;
            l.add(q);
        }
        this.lines(w, h, awards ? "Achievements" : "Statistics", awards ? done + " of " + l.size() + " taken" : "of this world or server", l);
        this.k.button("rec", w - 184, h - 56, 150, 22, awards ? "Statistics" : "Achievements", awards ? "info" : "star", () -> {
            this.app.play("tab");
            this.app.go(awards ? App.STATS : App.AWARDS);
        }, 0, 10.5F);
    }

    private void setup(float w, float h) {
        final App app = this.app;
        List<Line> l = new ArrayList<Line>();
        for (final Setup.Item i : app.setup.list) {
            Line q = new Line();
            q.name = i.entry.displayName();
            q.text = i.state == Setup.FAILED ? i.error : i.entry.blurb;
            q.right = i.status();
            q.icon = i.state == Setup.INSTALLED ? "check" : "load";
            if (i.state == Setup.WORKING) {
                q.part = i.part();
            } else if (i.state != Setup.INSTALLED && i.link()) {
                q.light = i.pick ? 2 : 1;
                q.click = () -> {
                    app.setup.toggle(i);
                    app.play(i.pick ? "on" : "off");
                };
            }
            l.add(q);
        }
        this.lines(w, h, "Setup", app.setup.note.isEmpty() ? "what the client can fetch for you" : app.setup.note, l);
        final boolean busy = app.setup.busy();
        int n = app.setup.picked();
        this.k.button("sdl", w - 184, h - 56, 150, 22, busy ? "Cancel" : n > 0 ? "Download " + n : "Nothing to download", busy ? "close" : "load", () -> {
            app.play(busy ? "back" : "save");
            if (busy) {
                app.setup.cancel();
            } else {
                app.setup.download();
            }
        }, busy ? 0 : ChartKit.MAIN | (n == 0 ? ChartKit.OFF : 0), 10.5F);
    }

    @Override
    public void trip(App app, final Trip t) {
        this.on(app, app.u, false);
        Ui u = this.u;
        ChartKit.Pal p = this.p;
        float w = u.w, h = u.h;
        String key = t.lost ? App.LOST : App.CONNECT;
        int[] to = ChartArt.cell(key);

        this.camX = u.ease("camX", to[0], 7, this.camX);
        this.camY = u.ease("camY", to[1], 7, this.camY);
        u.rect(0, 0, w, h, p.deep);
        for (String s : SHEETS) {
            int[] c = ChartArt.cell(s);
            if (Math.abs(c[0] - this.camX) < 1 && Math.abs(c[1] - this.camY) < 1) {
                this.put(s, (c[0] - this.camX) * w, (c[1] - this.camY) * h);
            }
        }
        this.seams();
        u.push();
        u.tr((to[0] - this.camX) * w, (to[1] - this.camY) * h);
        if (t.lost) {
            float x = w / 2, y = h * 0.3F, z = h * 0.5F;
            for (int i = 0; i < 26; i++) {
                double a = i * Math.PI * 2 / 26;
                u.circ(x + (float) Math.cos(a) * 62, y + (float) Math.sin(a) * 34, 1, p.ink);
            }
            this.k.icon("exploit", x, y, 58, p.ink);
            this.k.caps(t.step.isEmpty() ? "Connection lost" : u.trim(t.step, R, 14, w * 0.6F), x, z, 19, p.ink, 0.5F, 0.2F);
            u.text(t.name + (t.address.isEmpty() ? "" : "  (" + t.address + ")"), x, z + 26, I, 14, p.soft, 0.5F);
            List<String> l = u.wrap(t.reason.isEmpty() ? "Connection refused" : t.reason, I, 15, w * 0.5F, 7);
            for (int i = 0; i < l.size(); i++) {
                u.text(l.get(i), x, z + 54 + i * 18, I, 15, p.red, 0.5F);
            }
            float by = Math.min(h - 60, z + 70 + l.size() * 18);
            if (t.again == null) {
                this.k.button("rl", x - 75, by, 150, 24, "Back", "back", t.cancel, ChartKit.MAIN, 10.5F);
            } else {
                this.k.button("rj", x - 154, by, 150, 24, "Try again", "refresh", t.again, ChartKit.MAIN, 10.5F);
                this.k.button("rl", x + 4, by, 150, 24, "Back to the list", "back", t.cancel, 0, 10.5F);
            }
        } else {
            float ax = w * 0.17F, ay = h * 0.6F, bx = w * 0.87F, by = h * 0.4F, part = t.part < 0 ? 0.5F + 0.4F * (float) Math.sin(u.now / 900.0) : u.ease("trip", t.part, 3, 0);
            float[] all = new float[82], done = new float[82];
            for (int i = 0; i <= 40; i++) {
                float[] q = course(i / 40.0F, w, h, ax, ay, bx, by), d = course(i / 40.0F * part, w, h, ax, ay, bx, by);
                all[i * 2] = q[0];
                all[i * 2 + 1] = q[1];
                done[i * 2] = d[0];
                done[i * 2 + 1] = d[1];
            }
            u.dashes(Col.fade(p.mark, 0.45F), 1.1F, 6, 5, 0, all);
            u.lines(p.mark, 1.8F, done);
            for (int i = 1; i < 3; i++) {
                float[] q = course(i / 3.0F, w, h, ax, ay, bx, by);
                u.circ(q[0], q[1], 3, p.paper);
                u.ring(q[0], q[1], 3, p.mark, 1);
            }
            float[] s = course(part, w, h, ax, ay, bx, by);
            u.push();
            u.tr(s[0], s[1]);
            u.rot((float) Math.sin(u.now / 300.0) * 0.06F);
            this.k.icon("multi", 0, -11, 28, p.ink);
            u.pop();
            u.text(Accounts.current(), ax, ay + 18, I, 12, p.ink, 0.5F);
            u.circ(ax, ay, 3, p.ink);
            u.circ(bx, by, 3, p.ink);
            u.text(u.trim(t.name, I, 20, w * 0.24F), bx, by - 18, I, 20, p.ink, 0.5F);
            u.text(t.address, bx, by + 16, R, 8, p.soft, 0.5F);
            this.k.caps(t.world ? "Loading world" : "Connecting", w / 2, 50, 14, p.ink, 0.5F, 0.24F);
            u.text(u.trim(t.step, I, 14, w - 200), w / 2, 74, I, 14, p.mark, 0.5F);
            this.k.scale(w / 2 - 130, h - 92, 260, part, 12, 5);
            if (t.cancel != null) {
                this.k.button("cx", w / 2 - 50, h - 70, 100, 22, "Cancel", null, t.cancel, 0, 10.5F);
            }
        }
        u.pop();
        this.border(this.camX, this.camY);
    }

    private static float[] course(float t, float w, float h, float ax, float ay, float bx, float by) {
        float m = 1 - t;
        return new float[]{m * m * ax + 2 * m * t * w * 0.5F + t * t * bx, m * m * ay + 2 * m * t * h * 0.86F + t * t * by};
    }

    @Override
    public void splash(Ui u, float part, String step) {
        this.u = u;
        this.p = LookSettings.get().night() ? ChartKit.NIGHT : ChartKit.DAY;
        this.k.u = u;
        this.k.p = this.p;
        ChartKit.Pal p = this.p;
        float w = u.w, h = u.h;
        if (this.startedAt == 0) {
            this.startedAt = u.now;
        }

        final float bar = part;
        part = Math.max(part, 0.7F * (float) Math.min(1, (u.now - this.startedAt) / 5000.0));
        ChartArt.Land l = ChartArt.ground(App.MENU, w, h);
        u.rect(0, 0, w, h, p.deep);
        float full = Col.easeOut((part - 0.72F) / 0.28F);
        Pics.Pic s = this.sheet(App.MENU);
        if (full > 0 && s.ready()) {
            u.push();
            u.alpha(full);
            u.put(s, 0, 0);
            u.pop();
        }

        for (int i = 0; i < l.loops.size(); i++) {
            float a = Col.easeInOut((part - 0.04F - i * 0.05F) / 0.55F);
            if (a <= 0) {
                continue;
            }
            for (float[] q : l.loops.get(i)) {
                int n = Math.max(2, (int) (q.length / 2 * a));
                float[] some = java.util.Arrays.copyOf(q, n * 2);
                u.lines(i == 4 ? p.ink : p.line, i == 4 ? 1.2F : 0.6F, some);
            }
        }
        this.title(w, h, Col.clamp(part * 4));
        float x0 = w * 0.075F, fs = Math.min(h * 0.165F, w * 0.092F), bw = fs * 3.9F, y = h * 0.8F;
        this.k.scale(x0, y, bw, bar, 12, 6);
        u.text(u.trim(step, I, 13, bw - 50), x0, y - 16, I, 13, p.ink);
        u.text(Math.round(bar * 100) + " %", x0 + bw, y - 16, I, 13, p.mark, 1);
        this.border(0, 0);
    }

    private double startedAt;

    private static final String[][] PAUSE = {{"resume", "Back to game", "play"}, {App.MODULES, "Modules", "client"}, {App.CONFIGS, "Profiles", "folder"}, {App.SETTINGS, "Settings", "settings"},
            {"lan", "Open to LAN", "link"}, {"stats", "Statistics", "info"}, {"awards", "Achievements", "star"}, {App.PICK, "Interface", "look"}, {"leave", "Disconnect", "quit"}};

    private void pause() {
        final App app = this.app;
        final Ui u = this.u;
        final ChartKit.Pal p = this.p;
        float t = u.still ? 1 : Col.easeOut(app.age() / 0.3F);
        final float w = Math.min(330, u.w * 0.38F), h = u.h;
        u.rect(0, 0, u.w, h, Col.fade(0xFF0A151C, 0.35F * t));
        Pics.Pic coast = u.pic("coast", p.key, w + 60, h, 0, false, a -> ChartArt.coast(a, w, p));
        u.push();
        u.tr(-(1 - t) * (w + 60), 0);
        u.put(coast, 0, 0);
        u.hit("side", 0, 0, w, h, Ui.Act.none());
        Minecraft mc = Minecraft.getMinecraft();
        String where = mc.getCurrentServerData() == null ? mc.isIntegratedServerRunning() ? mc.getIntegratedServer().getWorldName() : "" : Servers.clean(mc.getCurrentServerData().serverName);
        this.k.caps("Paused", 40, h * 0.5F - 168, 17, p.ink, 0, 0.22F);
        u.text(u.trim(where + ", bearing " + String.format("%03d", Math.floorMod(Math.round(mc.thePlayer.rotationYaw) + 180, 360)) + "\u00b0", I, 12, w - 80), 40, h * 0.5F - 146, I, 12, p.soft);
        for (int i = 0; i < PAUSE.length; i++) {
            final String id = PAUSE[i][0];
            float y = h * 0.5F - 116 + i * 30;
            Ui.Touch r = u.hit("pz" + i, 34, y - 14, w - 90, 28, Ui.Act.click(() -> app.pause(id)));
            int c = Col.mix(id.equals("lan") && !app.canLan() ? p.faint : p.ink, p.mark, r.t);
            if (r.t > 0.02F) {
                u.dashes(p.mark, 1, 6, 4, (float) (u.now / 60.0), 40, y + 13, 40 + (w - 110) * Col.easeOut(r.t), y + 13);
            }
            this.k.icon(PAUSE[i][2], 50 + r.t * 3, y, 16, c);
            u.text(id.equals("leave") && mc.isIntegratedServerRunning() ? "Save and leave" : PAUSE[i][1], 68 + r.t * 3, y, I, 17, c);
        }
        this.k.tones("p", 38, h * 0.5F - 116 + PAUSE.length * 30 + 8, false);
        u.pop();
    }

    private ChartMap map;
    private float zoom = 1, viewX, viewY, noteShift;
    private boolean note;

    private float sharpX, sharpY, sharpK, wantX, wantY, wantK;
    private double wantAt;

    @Override
    public boolean back(App app) {
        if (app.screen.equals(App.MODULES)) {
            if (this.note) {
                this.note = false;
                return true;
            }
            if (this.zoom > 1.01F && app.search.isEmpty()) {
                this.zoom = 1;
                this.bound();
                return true;
            }
        }
        return false;
    }

    private void bound() {
        if (this.zoom <= 1.01F) {
            this.viewX = this.map.w / 2;
            this.viewY = this.map.h / 2;
        } else {
            this.viewX = Col.clamp(this.viewX, 40, this.map.w - 40);
            this.viewY = Col.clamp(this.viewY, 30, this.map.h - 30);
        }
    }

    private void modules() {
        final App app = this.app;
        final Ui u = this.u;
        final ChartKit.Pal p = this.p;
        final float w = u.w, h = u.h, t = u.still ? 1 : Col.easeOut(app.age() / 0.3F), top = 52;
        if (this.map == null) {
            this.map = new ChartMap(app.cats);
            this.viewX = this.map.w / 2;
            this.viewY = this.map.h / 2;
            u.forget("vz");
            u.forget("vx");
            u.forget("vy");
        }
        final ChartMap m = this.map;
        final float fit = Math.min((w - 40) / m.w, (h - top - 34) / m.h), pw = Math.min(310, w * 0.36F);
        float open = u.ease("notep", this.note ? 1 : 0, 14, 0);
        this.noteShift = pw * open;
        if (app.inGame()) {
            u.rect(0, 0, w, h, Col.fade(p.deep, 0.8F * t));
        }
        final float z = u.ease("vz", this.zoom, 12) * fit, vx = u.ease("vx", this.viewX, 12), vy = u.ease("vy", this.viewY, 12);
        ChartMap.Isle sq = m.of(app.cat);
        float aside = this.zoom > 1.05F ? pw / 2 : Math.max(0, w / 2 + (sq.x + sq.w - m.w / 2) * fit - (w - pw - 34));
        final float mx = w / 2 - u.ease("mshift", this.note ? aside : 0, 12), my = top + (h - top - 26) / 2;
        final Ui.Wheel wheel = d -> {
            float nz = Col.clamp(this.zoom * (d < 0 ? 1.25F : 0.8F), 1, 3.2F), ax = (u.mx - mx) / (this.zoom * fit) + this.viewX, ay = (u.my - my) / (this.zoom * fit) + this.viewY;
            this.viewX = ax - (u.mx - mx) / (nz * fit);
            this.viewY = ay - (u.my - my) / (nz * fit);
            this.zoom = nz;
            this.bound();
            app.play("tick");
        };
        u.hit("sea", 0, 0, w, h, new Ui.Act().quiet().wheel(wheel).drag((px, py, dx, dy, start) -> {
            if (!start && this.zoom > 1) {
                this.viewX -= dx / (this.zoom * fit);
                this.viewY -= dy / (this.zoom * fit);
                this.bound();
            }
        }));
        u.push();
        u.alpha(t);
        u.tr(mx - vx * z, my - vy * z);
        float grow = z * (1 + (1 - t) * 0.04F);
        u.sc(grow);

        final float all = fit;
        Pics.Pic base = u.pic("map", m.stamp + p.key, (m.w + ChartMap.PAD * 2) * all, (m.h + ChartMap.PAD * 2) * all, 0, false, a -> m.paint(a, p, -ChartMap.PAD, -ChartMap.PAD, all));
        u.put(base, -ChartMap.PAD, -ChartMap.PAD, m.w + ChartMap.PAD * 2, m.h + ChartMap.PAD * 2, 0xFFFFFFFF);
        if (this.zoom > 1.05F) {
            float left = this.viewX - mx / (this.zoom * fit), up = this.viewY - my / (this.zoom * fit), k = this.zoom * fit;
            if (Math.abs(left - this.wantX) + Math.abs(up - this.wantY) + Math.abs(k - this.wantK) > 0.01F) {
                this.wantX = left;
                this.wantY = up;
                this.wantK = k;
                this.wantAt = u.now;
            }
            if (u.now - this.wantAt > 140.0) {
                this.sharpX = this.wantX;
                this.sharpY = this.wantY;
                this.sharpK = this.wantK;
            }
            if (this.sharpK > 0) {
                final float sx = this.sharpX, sy = this.sharpY, sk = this.sharpK;
                Pics.Pic part = u.pic("mapPart", m.stamp + p.key + sx + ',' + sy + ',' + sk, w, h, u.s * 0.7F, 0, false, a -> m.paint(a, p, sx, sy, sk));
                if (part.ready() && part.current()) {
                    u.put(part, sx, sy, w / sk, h / sk, 0xFFFFFFFF);
                }
            }
        }
        final List<App.Found> found = app.found();
        final java.util.Set<Module> hit = new java.util.HashSet<Module>();
        if (found != null) {
            for (App.Found f : found) {
                hit.add(f.module);
            }
        }
        Module over = null;
        float x0 = vx - mx / z, x1 = vx + (w - mx) / z, y0 = vy - (my - 40) / z, y1 = vy + (h - 22 - my) / z;
        for (final ChartMap.Isle q : m.isles) {
            if (q.x + q.w < x0 || q.x > x1 || q.y + q.h < y0 || q.y > y1) {
                continue;
            }
            Ui.Touch c = u.hit("cat" + q.index, q.x + 8, q.y + 5, q.w - 16, 19, Ui.Act.click(() -> {
                boolean same = this.zoom > 1.3F && app.cat == q.index;
                app.cat = q.index;
                if (same) {
                    this.zoom = 1;
                    app.play("back");
                } else {
                    this.zoom = Col.clamp(Math.min((w - (this.note ? pw : 0) - 60) / (q.w + 30), (h - top - 50) / (q.h + 20)) / fit, 1.2F, 2.6F);
                    this.viewX = q.x + q.w / 2;
                    this.viewY = q.y + q.h / 2;
                    app.play("tab");
                }
                this.bound();
            }).wheel(wheel));
            int tone = Col.mix(p.ink, p.mark, c.t);
            this.k.icon(q.cat.icon, q.x + 19, q.y + 15, 12, tone);
            this.k.caps(q.cat.name, q.x + 29, q.y + 15, 8.5F, tone, 0, 0.14F);
            u.text(q.cat.on() + " on", q.x + q.w - 14, q.y + 15.5F, I, 8.5F, p.soft, 1);
            for (int i = 0; i < q.cat.modules.size(); i++) {
                final Module a = q.cat.modules.get(i);
                float x = q.x + 14 + i / q.rows * ChartMap.COL, y = q.y + 27 + i % q.rows * ChartMap.ROW;
                if (y + ChartMap.ROW < y0 || y > y1) {
                    continue;
                }
                String n = a.getName();
                boolean lit = a.isEnabled(), match = found == null || hit.contains(a);
                Ui.Touch r = u.hit("m:" + n, x - 3, y, ChartMap.COL - 2, ChartMap.ROW, Ui.Act.click(() -> app.toggle(a)).right(() -> {
                    app.open(a);
                    this.note = true;
                    app.play("open");
                }).wheel(wheel));
                if (r.over) {
                    over = a;
                }
                float on = u.ease("ma" + n, lit ? 1 : 0, 14);
                u.push();
                if (!match) {
                    u.alpha(0.16F);
                } else if (found != null) {
                    u.rect(x - 2, y + 0.5F, ChartKit.w(n, I, 9.2F) + 14, 10.5F, Col.fade(p.mark, 0.28F));
                }
                u.rect(x - 3, y + 0.3F, ChartMap.COL - 2, 11, Col.fade(p.ink, 0.12F * r.t));
                if (this.note && app.module == a) {
                    u.frame(x - 3, y, ChartMap.COL - 1, ChartMap.ROW, p.mark, 0.6F);
                }
                if (on > 0.02F) {
                    u.circ(x + 2.5F, y + 7, 1.5F, p.ink);
                    this.k.flame(x + 2.5F, y + 7, on * 0.5F, p.mark);
                } else {
                    u.ring(x + 2.5F, y + 7, 1.2F, p.faint, 0.6F);
                }
                u.text(u.trim(n, I, 9.2F, ChartMap.COL - 16), x + 9.5F, y + 5.8F, I, 9.2F, Col.mix(p.soft, p == ChartKit.DAY ? p.ink : 0xFFFFFFFF, Math.max(on, r.t * 0.7F)));
                u.pop();
            }
        }
        u.pop();
        if (open > 0.02F && app.module != null) {
            this.note(w - pw * open - 12, top - 6, pw, h - top - 22, open);
        }
        this.bar(w);
        String tip = app.tip.isEmpty() && over != null && over.getDescription() != null ? over.getDescription() : app.tip;
        app.tip = "";
        u.rect(0, h - 22, w, 22, Col.fade(p.deep, 0.9F));
        u.text(u.trim(tip.isEmpty() ? u.touch ? "Tap a name to switch it on, hold it for its settings. Tap a heading to come closer." : "Click a name to switch it on. Right-click for its settings. Wheel to zoom, drag to move." : tip, I, 11, w - 260), w / 2, h - 11, I, 11, p.soft, 0.5F);
        this.k.tones("b", w - 12 - ChartKit.tonesW(true), h - 11, true);
    }

    private void bar(float w) {
        final App app = this.app;
        final Ui u = this.u;
        final ChartKit.Pal p = this.p;
        u.rect(0, 0, w, 40, Col.fade(p.deep, 0.92F));
        u.line(0, 40, w, 40, p.ink, 0.6F);
        this.k.caps("Atlas", 20, 21, 15, p.ink, 0, 0.24F);
        float x = 116;
        String[][] tabs = {{App.MODULES, "Modules"}, {App.CONFIGS, "Profiles"}, {"hud", "HUD layout"}, {"scripts", "Script folder"}};
        for (int i = 0; i < tabs.length; i++) {
            final String id = tabs[i][0];
            boolean on = app.screen.equals(id);
            float tw = ChartKit.w(tabs[i][1], I, 13);
            Ui.Touch r = u.hit("tab" + id, x - 8, 8, tw + 16, 26, Ui.Act.click(() -> {
                if (id.equals("hud")) {
                    app.play("tab");
                    Looks.show(new atlas.ui.hud.HudEditorScreen(new LookScreen(App.MODULES)));
                } else if (id.equals("scripts")) {
                    app.scripts("folder");
                } else if (!app.screen.equals(id)) {
                    app.play("tab");
                    app.go(id);
                }
            }).right(() -> {
                if (id.equals("scripts")) {
                    app.scripts("reload");
                }
            }));
            if (r.over && id.equals("scripts")) {
                app.tip = "Your scripts are a place of their own on the chart once there are some. Right-click reads the folder again.";
            }
            u.text(tabs[i][1], x, 21, I, 13, on ? p.ink : Col.mix(p.soft, p.mark, r.t));
            if (on) {
                u.line(x, 32, x + tw, 32, p.mark, 1.5F);
            }
            x += tw + 24;
        }
        float sx = Math.max(x + 14, w / 2 - Math.min(260, w * 0.24F) / 2 + 20), sw = Math.min(Math.min(260, w * 0.24F), w - 120 - sx);
        Ui.Field f = u.field("search", sx, 9, sw, 22, app.search, 40, false, v -> {
            app.search = v;
            if (!app.screen.equals(App.MODULES)) {
                app.go(App.MODULES);
            }
        }, v -> {
            List<App.Found> q = app.found();
            if (q != null && !q.isEmpty()) {
                app.open(q.get(0).module);
                this.note = true;
                app.play("open");
            }
        }, null);
        u.line(sx, 31, sx + sw, 31, f.on ? p.mark : p.soft, f.on ? 1.2F : 0.7F);
        this.k.icon("search", sx + 10, 20, 16, f.on ? p.ink : p.soft);
        if (f.value.isEmpty() && !f.on) {
            u.text("Search modules and settings", sx + 24, 21, I, 12, p.faint);
        } else {
            u.typed(f, sx + 24, 21, sw - 80, I, 12, p.ink, p.mark, 0, false);
        }
        List<App.Found> q = app.found();
        if (q != null) {
            u.text(q.size() + " found", sx + sw - 2, 21, I, 10, p.soft, 1);
        }
        this.k.button("msave", w - 104, 9, 84, 22, app.dirty ? "Save" : "Saved", "save", app::saveConfig, app.dirty ? ChartKit.MAIN : 0, 10.5F);
        String now = u.trim(app.inUse(), I, 11, 90) + (app.dirty ? ", unsaved changes" : "");
        if (w - 114 - ChartKit.w(now, I, 11) > sx + sw + 8) {
            u.text(now, w - 114, 21, I, 11, app.dirty ? p.mark : p.soft, 1);
        }
    }

    private void note(final float x, final float y, final float w, final float h, float t) {
        final App app = this.app;
        final Ui u = this.u;
        final ChartKit.Pal p = this.p;
        final Module m = app.module;
        u.push();
        u.alpha(t);
        u.hit("note", x, y, w, h, Ui.Act.none().wheel(d -> {
        }));
        this.k.plate(x, y, w, h, Col.fade(p.paper, 0.97F), p.ink, 8, 1, true);
        final float ix = x + 20, iw = w - 40;
        u.text(u.trim(m.getName(), I, 20, w - 100), ix, y + 26, I, 20, p.ink);
        Ui.Touch o = u.hit("mtog", x + w - 74, y + 12, 38, 28, Ui.Act.click(() -> app.toggle(m)));
        this.k.flare(x + w - 60, y + 30, u.ease("mt" + m.getName(), m.isEnabled() ? 1 : 0, 14), 1.5F + o.t * 0.2F);
        Ui.Touch c = u.hit("mcl", x + w - 32, y + 14, 20, 20, Ui.Act.click(() -> {
            this.note = false;
            app.play("back");
        }));
        this.k.icon("close", x + w - 22, y + 25, 12, Col.mix(p.soft, p.mark, c.t));
        float yy = y + 48;
        String d = m.getDescription();
        if (d != null && !d.isEmpty()) {
            yy += u.para(d, ix, yy, I, 10.5F, p.soft, iw, 13, 4) + 4;
        }
        final String mk = "mk" + m.getName();
        boolean on = mk.equals(app.listening);
        this.k.button("mkey", ix, yy, 92, 18, on ? "press a key" : m.getKey() == 0 ? "Key: none" : "Key: " + atlas.util.KeyBindUtil.getKeyName(m.getKey()), "key", () -> app.listen(mk, m::setKey), on ? ChartKit.MAIN : 0, 9.5F);
        this.k.button("mhid", ix + 97, yy, 88, 18, m.isHidden() ? "Not in list" : "In list", "eye", () -> {
            m.setHidden(!m.isHidden());
            app.touched();
            app.play(m.isHidden() ? "off" : "on");
        }, 0, 9.5F);
        if (m instanceof ScriptHost) {
            this.k.button("mres", ix + iw - 70, yy, 70, 18, "Open file", "edit", () -> atlas.script.ScriptManager.get().openFile(((ScriptHost) m).entry()), 0, 9.5F);
        } else {
            this.k.button("mres", ix + iw - 70, yy, 70, 18, "Reset", "reset", () -> app.resetModule(m), 0, 9.5F);
        }
        yy += 26;
        u.line(ix, yy, ix + iw, yy, p.ink, 0.5F);
        final List<Row> rows = app.rows(m);
        if (rows.isEmpty()) {
            u.text("This module has no settings.", ix, yy + 20, I, 11, p.soft);
        } else {
            u.scroll("ms:" + m.getName(), x + 8, yy + 3, w - 16, y + h - yy - 12, this.k.formHeight(rows, 4) + 6, (sy, sh) -> this.k.form("p:" + m.getName(), rows, 14, 4, iw - 4, 4, sy, sy + sh));
        }
        u.pop();
    }

    private void configs() {
        final App app = this.app;
        final Ui u = this.u;
        final ChartKit.Pal p = this.p;
        final float w = u.w, h = u.h, t = u.still ? 1 : Col.easeOut(app.age() / 0.3F), top = 58, pw = Math.min(300, w * 0.34F), lx = 30, lw = w - pw - 78, gh = 154;
        if (app.inGame()) {
            u.rect(0, 0, w, h, Col.fade(p.deep, 0.84F * t));
        }
        this.bar(w);
        app.tip = "";
        u.push();
        u.alpha(t);
        final int cols = lw > 900 ? 4 : lw > 560 ? 3 : 2;
        final float gw = lw / cols;
        final List<AtlasProfiles.Info> l = app.configs;
        int now = 0;
        for (App.Cat q : app.cats) {
            now += q.on();
        }
        final int nowOn = now;
        u.scroll("cfgs", lx, top, lw, h - top - 62, (float) Math.ceil(l.size() / (double) cols) * gh, (sy, sh) -> {
            for (int i = 0; i < l.size(); i++) {
                final int at = i;
                final AtlasProfiles.Info c = l.get(i);
                float x = i % cols * gw, y = i / cols * gh, cw = gw - 12, ch = gh - 12;
                if (y + gh < sy || y > sy + sh) {
                    continue;
                }
                boolean sel = i == app.config, use = app.used(c);
                float q = u.ease("cf" + c.name, sel ? 1 : 0, 16, 0);
                Ui.Touch r = u.hit("cfg" + i, x + 2, y + 2, cw, ch, Ui.Act.click(() -> {
                    app.config = at;
                    if (app.twice("cfg" + at)) {
                        app.loadConfig();
                    } else {
                        app.play("click");
                    }
                }));
                final int on = c.enabled.size();
                Pics.Pic s = u.pic("cs" + c.name, p.key + on, cw, ch, 0, false, a -> ChartArt.folded(a, c.name, on, p));
                u.push();
                u.tr(0, -r.t * 2 - q * 2);
                u.put(s, x + 2, y + 2);
                u.rect(x + 8, y + ch - 34, cw - 12, 30, Col.fade(p.paper, 0.94F));
                u.frame(x + 2, y + 2, cw, ch, q > 0.01F ? Col.mix(p.soft, p.mark, q) : p.soft, 0.8F + q);
                u.text(u.trim(c.name, I, 14, cw - 50), x + 15, y + ch - 23, I, 14, p.ink);
                u.text((use ? nowOn : on) + " on   " + AtlasProfiles.age(c.modified), x + 15, y + ch - 11, R, 7, p.soft);
                if (use) {
                    this.k.flare(x + cw - 18, y + ch - 16, 1, 1.1F);
                }
                u.pop();
            }
        });
        final AtlasProfiles.Info c = app.config();
        final float px = w - pw - 24, ph = h - top - 34;
        this.k.plate(px, top, pw, ph, Col.fade(p.paper, 0.97F), p.ink, 8, 1, true);
        if (c != null) {
            final float ix = px + 22, iw = pw - 44;
            boolean use = app.used(c);
            u.text(u.trim(c.name, I, 22, iw), ix, top + 30, I, 22, p.ink);
            float y = top + 58;
            String[][] facts = {{"Modules on", String.valueOf(use ? nowOn : c.enabled.size())}, {"Last saved", AtlasProfiles.age(c.modified)},
                    {"State", use ? app.dirty ? "in use, unsaved changes" : "in use" : "not in use"}};
            for (String[] q : facts) {
                u.text(q[0], ix, y, R, 8, p.soft);
                u.text(q[1], ix + iw, y, I, 11, q[1].contains("unsaved") ? p.mark : p.ink, 1);
                u.line(ix, y + 10, ix + iw, y + 10, Col.fade(p.ink, 0.2F), 0.5F);
                y += 21;
            }
            final String name = c.name;
            Ui.Field f = u.field("rule" + name, ix + 56, y - 9, iw - 56, 18, app.serversOf(name), 160, false, null, v -> app.setServersOf(name, v), null);
            u.text("Loads on", ix, y, R, 8, p.soft);
            if (f.value.isEmpty() && !f.on) {
                u.text("no server by itself", ix + iw, y, I, 11, p.faint, 1);
            } else {
                u.typed(f, ix + iw, y, iw - 62, I, 11, f.on ? p.mark : p.ink, p.mark, 1, false);
            }
            u.line(ix, y + 10, ix + iw, y + 10, f.on ? p.mark : Col.fade(p.ink, 0.2F), 0.5F);
            if (f.on) {
                u.text("Part of an address. Enter keeps it.", ix + iw, y + 18, R, 7, p.soft, 1);
            }
            y += 27;
            float room = top + ph - 92 - y;
            int[] count = app.counts(c);
            for (int i = 0; i < app.cats.size() && (i + 1) * 13 < room; i++) {
                App.Cat q = app.cats.get(i);
                float cy = y + i * 13 + 4;
                u.text(q.name, ix, cy, R, 7.5F, p.soft);
                this.k.scale(ix + 62, cy, iw - 86, q.modules.isEmpty() ? 0 : count[i] / (float) q.modules.size(), 10, 3);
                u.text(String.valueOf(count[i]), ix + iw, cy, I, 9.5F, p.ink, 1);
            }
            float by = top + ph - 74;
            this.k.button("cload", ix, by, iw, 22, use ? "Load again" : "Load " + u.trim(c.name, I, 10.5F, 120), "load", () -> {
                app.play("click");
                app.loadConfig();
            }, ChartKit.MAIN, 10.5F);
            this.k.button("ccopy", ix, by + 28, iw / 2 - 3, 20, "Copy", "copy", app::copyConfig, 0, 10.5F);
            this.k.button("cdel", ix + iw / 2 + 3, by + 28, iw / 2 - 3, 20, "Delete", "delete", app::removeConfig, ChartKit.DANGER, 10.5F);
        }
        this.k.button("cnew", lx + 2, h - 52, 110, 22, "New profile", "add", app::newConfig, 0, 10.5F);
        this.k.button("csave", lx + 118, h - 52, 150, 22, "Save " + u.trim(app.inUse(), I, 10.5F, 80), "save", app::saveConfig, 0, 10.5F);
        u.pop();
    }

    @Override
    public void ground(Ui u, boolean world) {
        this.on(this.app, u, world);
        if (world) {
            u.rect(0, 0, u.w, u.h, Col.fade(this.p.deep, 0.82F));
        } else {
            u.rect(0, 0, u.w, u.h, this.p.deep);
            this.put(App.SETTINGS, 0, 0);
            u.rect(0, 0, u.w, u.h, Col.fade(this.p.deep, 0.45F));
            this.border(-1, 0);
        }
    }

    private void dress(Ui u) {
        this.on(this.app, u, Minecraft.getMinecraft().theWorld != null);
    }

    @Override
    public void button(Ui u, String key, float x, float y, float w, float h, String text, boolean on, boolean over) {
        this.dress(u);
        float t = u.ease(key, over && on ? 1 : 0, 18, 0), fs = Math.min(11, h * 0.58F);
        int hot = this.p.mark;
        this.k.plate(x, y, w, h, on ? Col.mix(this.p.paper, hot, t * 0.16F) : Col.fade(this.p.paper, 0.5F), on ? Col.mix(this.p.ink, hot, t) : this.p.faint, 4, 0.8F, false);
        u.text(u.trim(text, I, fs, w - 8), x + w / 2, y + h / 2, I, fs, on ? Col.mix(this.p.ink, hot, t) : this.p.faint, 0.5F);
    }

    @Override
    public void slider(Ui u, String key, float x, float y, float w, float h, String text, float k, boolean on, boolean over) {
        this.dress(u);
        float t = u.ease(key, over && on ? 1 : 0, 18, 0), fs = Math.min(10, h * 0.48F), px = x + 5 + (w - 10) * k;
        this.k.plate(x, y, w, h, this.p.paper, Col.mix(this.p.ink, this.p.mark, t), 4, 0.8F, false);
        this.k.scale(x + 5, y + h - 5, w - 10, k, 10, 3);
        u.poly(this.p.mark, px, y + h - 6.5F, px - 3.2F, y + h - 11, px + 3.2F, y + h - 11);
        u.text(u.trim(text, I, fs, w - 8), x + w / 2, y + h * 0.33F, I, fs, this.p.ink, 0.5F);
    }

    @Override
    public void check(Ui u, String key, float x, float y, float z, String text, boolean ticked, boolean on, boolean over) {
        this.dress(u);
        this.k.flare(x + z / 2 - 1, y + z / 2 + 2, u.ease(key, ticked ? 1 : 0, 16), z / 12);
        u.text(text, x + z + 5, y + z / 2, I, 11, !on ? this.p.faint : over ? this.p.mark : this.p.ink);
    }

    @Override
    public void field(Ui u, float x, float y, float w, float h, boolean focused, boolean on) {
        this.dress(u);
        u.rect(x, y, w, h, Col.fade(this.p.paper, 0.85F));
        u.line(x, y + h, x + w, y + h, focused ? this.p.mark : this.p.soft, focused ? 1.3F : 0.7F);
    }

    @Override
    public void list(Ui u, float x, float y, float w, float h) {
        this.dress(u);
        u.rect(x, y, w, h, Col.fade(this.p.paper, 0.6F));
        u.rect(x, y, w, 0.7F, this.p.ink);
        u.rect(x, y + h - 0.7F, w, 0.7F, this.p.ink);
    }

    @Override
    public void chosen(Ui u, float x, float y, float w, float h) {
        this.dress(u);
        this.k.plate(x, y, w, h, Col.fade(this.p.paper, 0.9F), this.p.mark, Math.min(4, h / 4), 1, false);
    }

    @Override
    public void bar(Ui u, float x, float y, float h, float from, float to) {
        this.dress(u);
        u.rect(x + 2, y, 0.7F, h, this.p.soft);
        u.rect(x + 0.6F, y + h * from, 3.5F, Math.max(8, h * (to - from)), this.p.mark);
    }

    @Override
    public void tip(Ui u, float x, float y, float w, float h) {
        this.dress(u);
        this.k.plate(x, y, w, h, this.p.paper, this.p.ink, 4, 0.8F, false);
    }

    @Override
    public int panel(boolean world) {
        return Col.fade(world || LookSettings.get().night() ? ChartKit.NIGHT.paper : ChartKit.DAY.paper, 0.85F);
    }

    @Override
    public float grow() {
        return 1.14F;
    }

    @Override
    public Fonts.Face face(boolean strong) {
        return I;
    }

    @Override
    public int ink(int c, boolean world) {
        if (world || LookSettings.get().night()) {
            return c;
        }
        float[] q = Col.toHsb(c);
        int out = q[1] < 0.15F ? Col.mix(ChartKit.DAY.ink, ChartKit.DAY.faint, 1 - q[2]) : Col.hsb(q[0], Math.min(1, q[1] * 1.1F), Math.min(q[2], 0.6F));
        return out & 0xFFFFFF | c & 0xFF000000;
    }
}
