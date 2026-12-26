package atlas.ui.look.glass;

import atlas.module.Module;
import atlas.module.ModuleCategories;
import atlas.script.ScriptHost;
import atlas.ui.impl.clickgui.atlas.AtlasProfiles;
import atlas.ui.look.App;
import atlas.ui.look.Look;
import atlas.ui.look.LookSettings;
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

public final class GlassLook extends Look {
    private final GlassKit k = new GlassKit();
    private App app;
    private Ui u;
    private boolean adding;
    private float addX, addY;
    private double sideAt = -1.0E9;

    public GlassLook() {
        super(LookSettings.GLASS, "Liquid Glass");
    }

    private void on(App app, Ui u) {
        if (app == null) {
            app = atlas.ui.look.Looks.app();
        }
        this.app = app;
        this.u = u;
        this.k.on(app, u);
        this.k.wall = null;
    }

    private final GlassHud hud = new GlassHud();

    @Override
    public atlas.ui.look.HudLook hud() {
        return this.hud;
    }

    private Pics.Pic vista() {
        final boolean dark = this.k.night;
        return this.u.pic("vista", dark ? "n" : "d", 2400, 1012, 1.0F, 0, false, a -> GlassArt.wallpaper(a, dark));
    }

    private Pics.Pic soft() {
        final boolean dark = this.k.night;
        final int veil = this.k.p.base;
        return this.u.pic("soft", dark ? "n" : "d", 480, 202, 1.0F, 0, false, a -> GlassArt.soft(a, dark, veil));
    }

    private float driftX, driftY;

    private void wall(boolean blurred) {
        final Ui u = this.u;
        int sky = this.k.night ? 0xFF141A2E : 0xFF9CC0EA, low = this.k.night ? 0xFF0B0E1A : 0xFFDCE8F6;
        Pics.Pic sharp = this.vista(), soft = this.soft();
        this.k.wall = soft;
        float a = u.ease("vistaA", sharp.ready() ? 1 : 0, 7, 0), s = u.ease("softness", blurred ? 1 : 0, 6.5F, blurred ? 1 : 0), b = u.ease("softA", soft.ready() ? 1 : 0, 9, 0);
        boolean here = u.mx >= 0 && !u.still && !blurred;
        this.driftX = u.ease("driftX", here ? (0.5F - u.mx / u.w) * 14 : 0, 3.2F, 0);
        this.driftY = u.ease("driftY", here ? (0.5F - u.my / u.h) * 8 : 0, 3.2F, 0);
        if (a < 0.999F) {
            u.grad(0, 0, u.w, u.h, sky, low, false);
        }

        float zoom = 1.035F + 0.06F * (1 - Col.easeOut(u.still ? 1 : this.app.age() / 1.3F)) * (blurred ? 0 : 1) + 0.05F * s;
        if (a > 0 && s * b < 0.999F) {
            u.push();
            u.alpha(a);
            u.backdrop(sharp, zoom, this.driftX, this.driftY);
            u.pop();
        }
        if (s * b > 0.001F) {
            u.push();
            u.alpha(s * b);
            u.backdrop(soft, 1, 0, 0);
            u.pop();
        }
        if (!this.k.night && LookSettings.get().tone == 0) {
            java.util.Calendar c = java.util.Calendar.getInstance();
            float hour = c.get(java.util.Calendar.HOUR_OF_DAY) + c.get(java.util.Calendar.MINUTE) / 60.0F, warm = Math.max(Col.clamp((hour - 15.5F) / 2.5F), Col.clamp((9.5F - hour) / 2.5F) * 0.6F);
            if (warm > 0.01F) {
                u.grad(0, 0, u.w, u.h, Col.argb(0.10F * warm, 255, 176, 120), Col.argb(0.22F * warm, 255, 150, 96), false);
            }
        }
    }

    private float since;

    private static float over(float t) {
        float q = t - 1;
        return 1 + 2.3F * q * q * q + 1.3F * q * q;
    }

    private void arrive(int i, float cx, float cy, float rise) {
        float t = this.u.still ? 1 : Col.clamp((this.since - Math.min(i, 14) * 0.026F) / 0.44F);
        if (t < 1) {
            float q = over(t);
            this.u.alpha(t * 2.4F);
            this.u.tr(0, (1 - q) * rise);
            this.u.sc(0.93F + 0.07F * q, cx, cy);
        }
    }

    private void edge(float x, float y, float w, float h, boolean down) {
        if (this.app.inGame()) {
            if (!down) {
                this.u.clip(x, y, w, h - 8);
                this.veil();
                this.u.unclip();
            }
            return;
        }
        Pics.Pic p = this.soft();
        float half = h * 0.45F;
        if (down) {
            this.u.strip(p, x, y, w, half, 0, 0.85F);
            this.u.strip(p, x, y + half, w, h - half, 0.85F, 1);
        } else {
            this.u.strip(p, x, y, w, h - half, 1, 0.85F);
            this.u.strip(p, x, y + h - half, w, half, 0.85F, 0);
        }
    }

    private static boolean paged(String s) {
        for (String[] n : NAV) {
            if (n[0].equals(s)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void enter(App app, String screen, String was) {
        this.adding = false;
        app.u.forget("dock");
        app.u.forget("flight");
        this.flight = -1;
        for (int i = 0; i < DOCK.length; i++) {
            if (was.equals(App.MENU) && DOCK[i][0].equals(screen) && this.dock[i] != null && !app.inGame()) {
                this.flight = i;
            }
            if (screen.equals(App.MENU) && DOCK[i][0].equals(was)) {
                this.home = i;
            }
        }
        if (paged(screen) && (!paged(was) || was.equals(screen))) {
            this.sideAt = app.u.now;
        }
        boolean window = screen.equals(App.MODULES) || screen.equals(App.CONFIGS);
        if (!(window && (was.equals(App.MODULES) || was.equals(App.CONFIGS)))) {
            app.u.forget("win");
        }
        app.u.forget("pz");
        app.u.forget("tlpv");
        app.u.forget("tlpf");
        app.u.forget("act");
        for (int i = 0; i < NAV.length; i++) {
            app.u.forget("nh" + i);
        }
        app.u.forget("tripIn");
        app.u.forget("trip");
        app.u.forget("cont");
        for (int i = 0; i < DOCK.length; i++) {
            app.u.forget("dr" + i);
        }
        this.pageOf = window && (was.equals(App.MODULES) || was.equals(App.CONFIGS)) ? this.pageOf : "";
    }

    @Override
    public boolean back(App app) {
        boolean was = this.adding;
        this.adding = false;
        return was;
    }

    @Override
    public void draw(App app, String screen) {
        this.on(app, app.u);
        float w = this.u.w, h = this.u.h;
        boolean world = app.inGame();
        switch (screen) {
            case App.MODULES:
            case App.CONFIGS:
            case App.PAUSE: {
                float a = Col.easeOut(app.age() / 0.3F) * (1 - app.out);
                if (world) {
                    this.u.rect(0, 0, w, h, Col.argb((screen.equals(App.PAUSE) ? 0.16F : 0.2F) * a, 6, 10, 22));
                } else {
                    this.wall(true);
                }
                if (screen.equals(App.MODULES)) {
                    this.modules();
                } else if (screen.equals(App.CONFIGS)) {
                    this.configs();
                } else {
                    this.pause();
                }
                this.k.island(this.k.newest(), 6, 0, null);
                break;
            }
            case App.MENU:
                this.wall(false);
                this.menu(w, h);
                this.k.island(this.k.newest(), 10, 0, null);
                break;
            case App.PICK:
                this.wall(true);
                this.pick(w, h);
                break;
            case "question":
                if (!world) {
                    this.wall(true);
                }
                break;
            default:
                if (world) {
                    this.veil();
                } else {
                    this.wall(true);
                }
                this.u.ground();
                this.since = app.age();
                this.page(screen, w, h);
                this.side(h);
                this.fly();
                this.k.island(this.k.newest(), 10, 0, null);
        }

        this.k.dialog();
        this.k.popup();
        this.k.hints();
    }

    private void veil() {
        if (!this.u.glass(0, 0, this.u.w, this.u.h, 0, this.k.p.dark ? VEIL_DARK : VEIL_LIGHT, false, 0, 0)) {
            this.u.rect(0, 0, this.u.w, this.u.h, this.k.p.dark ? 0xE00E101A : 0xE0E2E7EE);
        }
    }

    private static final atlas.ui.look.gfx.Glass.Kind VEIL_LIGHT = new atlas.ui.look.gfx.Glass.Kind(0.1F, 0, 0, 1, 0, 1.3F, 0.95F, 0xA8E2E7EE, 0, 0),
            VEIL_DARK = new atlas.ui.look.gfx.Glass.Kind(0.1F, 0, 0, 1, 0, 1.35F, 0.7F, 0xA60E101A, 0, 0);

    private void page(String screen, float w, float h) {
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
            case App.STATS:
            case App.AWARDS:
                this.records(w, h, screen.equals(App.AWARDS));
                break;
            default:
                this.setup(w, h);
        }
    }

    private static final String[][] NAV = {{App.WORLDS, "Singleplayer", "single"}, {App.SERVERS, "Multiplayer", "multi"}, {App.ACCOUNTS, "Accounts", "accounts"},
            {App.MODS, "Mods", "mods"}, {App.SETTINGS, "Settings", "settings"}, {App.SETUP, "Setup", "setup"}};

    private void side(float h) {
        final App app = this.app;
        final Ui u = this.u;
        final GlassKit.Pal p = this.k.p;
        float t = this.u.still ? 1 : Col.easeOut((float) ((u.now - this.sideAt) / 380.0)), w = 150;
        u.push();
        u.tr(-(1 - t) * (w + 30), 0);
        this.k.pane(12, 12, w, h - 24, 22, p.regular, t < 1, 16);
        Ui.Touch r = u.hit("home", 20, 20, w - 16, 28, Ui.Act.click(app::back));
        this.k.bold("back", 32 - r.t * 2, 34, 13, p.sec);
        u.text(app.inGame() ? "Game" : "Atlas", 42, 34, GlassKit.S, 14, p.ink);
        float sy = -1;
        for (int i = 0; i < NAV.length; i++) {
            if (app.screen.equals(NAV[i][0])) {
                sy = 58 + i * 30;
            }
        }
        int chosen = -1;
        for (int i = 0; i < NAV.length; i++) {
            final String id = NAV[i][0];
            boolean on = app.screen.equals(id);
            float y = 58 + i * 30;
            Ui.Touch q = u.hit("nav" + i, 20, y, w - 16, 28, Ui.Act.click(() -> {
                if (!app.screen.equals(id)) {
                    app.play("tab");
                    app.go(id);
                }
            }));
            if (on) {
                chosen = i;
            } else {
                u.rr(20, y, w - 16, 28, 14, Col.fade(p.ink, 0.06F * q.t));
            }
            u.push();
            u.sc(1 + 0.1F * (on ? 0 : q.t), 34, y + 14);
            this.k.icon(NAV[i][2], 34, y + 14, 15, p.ink);
            u.pop();
            u.text(NAV[i][1], 47, y + 14.2F, GlassKit.M, 11, p.ink);
        }
        if (chosen >= 0) {
            final int i = chosen;
            final float y = 58 + i * 30;
            this.k.drop("nav", 20, sy, w - 16, 28, () -> {
                u.push();
                u.sc(u.spring("nh" + i, 1, 300, 13, 0.55F), 34, y + 14);
                if (this.flight < 0) {
                    this.k.bold(NAV[i][2], 34, y + 14, 15, p.sel());
                }
                u.pop();
                u.text(NAV[i][1], 47, y + 14.2F, GlassKit.S, 11, p.sel());
            });
        }
        this.k.tones("s", 24, h - 88, 23, false, true);
        String name = Accounts.current();
        this.k.avatar(name, 22, h - 48, 26, true);
        u.text(u.trim(name, GlassKit.S, 10.5F, w - 56), 54, h - 40, GlassKit.S, 10.5F, p.ink);
        u.text("Signed in", 54, h - 28, GlassKit.M, 8.5F, p.sec);
        u.pop();
    }

    private final float[][] dock = new float[DOCK.length][];
    private int flight = -1, home = -1;

    private void fly() {
        if (this.flight < 0) {
            return;
        }
        Ui u = this.u;
        float t = u.spring("flight", 1, 150, 20, 0), q = Col.clamp(t);
        int row = -1;
        for (int i = 0; i < NAV.length; i++) {
            if (NAV[i][0].equals(this.app.screen)) {
                row = i;
            }
        }
        if (row < 0 || u.rests("flight", 1) || this.app.age() > 0.6F) {
            this.flight = -1;
            return;
        }
        float[] a = this.dock[this.flight];
        float z = Col.lerp(a[2], 15, q), x = Col.lerp(a[0], 34, t), y = Col.lerp(a[1], 58 + row * 30 + 14, t) - (float) Math.sin(q * Math.PI) * 34;
        u.push();
        u.alpha(1 - Col.clamp((q - 0.8F) / 0.2F));
        this.k.tile(x - z / 2, y - z / 2, z, GlassKit.hue(DOCK[this.flight][0]), DOCK[this.flight][2], null);
        u.pop();
    }

    private static final float X0 = 180;

    private void title(String t, String sub) {
        float in = this.u.still ? 1 : Col.easeOut(this.app.age() / 0.4F);
        this.u.push();
        this.u.alpha(in);
        this.u.tr((1 - in) * -14, 0);
        this.u.text(t, X0, 34, GlassKit.S, 23, this.k.p.ink, 0, -0.015F);
        this.u.text(sub, X0 + Ui.width(GlassKit.S, t, 23, -0.015F) + 10, 37, GlassKit.M, 10.5F, this.k.p.sec);
        this.u.pop();
    }

    private interface Mark {
        void draw();
    }

    private void actions(float w, float h, Mark mark, String t, String sub, String main, Runnable act, GlassKit.Item... items) {
        Ui u = this.u;
        GlassKit.Pal p = this.k.p;
        float aw = w - X0 - 16, iw = items.length * 28, mw = Math.max(76, GlassKit.w(main, GlassKit.S, 11.5F) + 34);
        float bw = Math.min(aw, Math.max(400, 52 + Math.max(GlassKit.w(t, GlassKit.S, 11.5F), GlassKit.w(sub, GlassKit.M, 9)) + iw + mw + 44)), x = X0 + (aw - bw) / 2, y = h - 60 + (1 - u.spring("act", 1, 230, 21, 0)) * 70;

        bw = u.spring("actw", bw, 300, 26);
        x = X0 + (aw - bw) / 2;
        this.k.pane(x, y, bw, 44, 22, p.regular, true, 14);
        u.hit("actb", x, y, bw, 44, Ui.Act.none());
        u.push();
        u.tr(x + 10, y + 8);
        mark.draw();
        u.pop();
        float tw = bw - iw - mw - 62, q = x + bw - mw - 12 - iw;
        u.text(u.trim(t, GlassKit.S, 11.5F, tw), x + 47, y + 16, GlassKit.S, 11.5F, p.ink);
        u.text(u.trim(sub, GlassKit.M, 9, tw), x + 47, y + 30, GlassKit.M, 9, p.sec);
        for (int i = 0; i < items.length; i++) {
            this.k.button("act" + i, q, y + 8, 28, 28, null, items[i].icon, items[i].act, GlassKit.PLAIN | items[i].how, 10.5F);
            q += 28;
        }
        this.k.button("main", x + bw - mw - 8, y + 8, mw, 28, main, null, act, GlassKit.MAIN, 11.5F);
    }

    static String thousands(int n) {
        return String.format(java.util.Locale.ROOT, "%,d", n);
    }

    private void servers(float w, float h) {
        final App app = this.app;
        final Ui u = this.u;
        final GlassKit.Pal p = this.k.p;
        final List<Servers.Entry> l = app.servers.list;
        final float x = X0, lw = w - X0 - 16, top = 62, gh = 84;
        final int cols = Math.max(1, (int) (lw / 330));
        final float gw = (lw + 10) / cols;
        u.scroll("servers", x - 6, 0, lw + 12, h, top + (float) Math.ceil(l.size() / (double) cols) * gh + 74, (sy, sh) -> {
            for (int i = 0; i < l.size(); i++) {
                final int at = i;
                final Servers.Entry s = l.get(i);
                float cx = 6 + i % cols * gw, cy = top + i / cols * gh, cw = gw - 10, ch = gh - 10;
                if (cy + ch < sy || cy > sy + sh) {
                    continue;
                }
                app.servers.ask(s);
                boolean sel = i == app.server;
                Ui.Touch r = u.hit("srv" + i, cx, cy, cw, ch, Ui.Act.click(() -> {
                    app.server = at;
                    if (app.twice("srv" + at)) {
                        app.join();
                    } else {
                        app.play("click");
                    }
                }).right(() -> app.favour(s)));
                float t = u.ease("ss" + i, sel ? 1 : 0, 16, 0), lift = u.spring("sl" + i, r.down ? -0.6F : r.over ? 1 : 0, 280, 18, 0);
                u.push();
                this.arrive(i, cx + cw / 2, cy + ch / 2, 26);
                u.sc(1 + 0.014F * lift, cx + cw / 2, cy + ch / 2);
                if (lift > 0.02F) {
                    u.shadow(cx, cy, cw, ch, 18, 9 * lift, 0x24040814, 3);
                }
                this.k.card(cx, cy, cw, ch, 18);
                u.rr(cx, cy, cw, ch, 18, Col.fade(p.ink, 0.035F * r.t));
                if (t > 0.01F) {
                    u.rrs(cx, cy, cw, ch, 18, Col.fade(p.acc, t), 1.8F);
                }
                this.k.server(s, cx + 13, cy + 15, 44);
                float tx = cx + 69, tw = cw - 69 - 80;
                u.text(u.trim(s.name(), GlassKit.S, 12.5F, tw), tx, cy + 22, GlassKit.S, 12.5F, p.ink);
                if (app.favourite(s)) {
                    this.k.bold("star", tx + Math.min(tw, GlassKit.w(s.name(), GlassKit.S, 12.5F)) + 10, cy + 21, 10, 0xFFE8A317);
                }
                u.text(u.trim(s.asked() ? "Asking" : s.motd(), GlassKit.M, 9.5F, cw - 82), tx, cy + 38, GlassKit.M, 9.5F, s.dead() ? p.red : p.sec);
                u.text(s.dead() ? "Offline" : s.online() < 0 ? s.address() : thousands(s.online()) + " of " + thousands(s.most()) + " playing", tx, cy + 53, GlassKit.M, 9, p.ter);
                if (s.answered()) {
                    int n = s.ping() < 60 ? 4 : s.ping() < 110 ? 3 : s.ping() < 170 ? 2 : 1;
                    for (int q = 0; q < 4; q++) {
                        float up = u.spring("sb" + i + "_" + q, 1, 260, 15, 0), bh = (4 + q * 2.2F) * up;
                        u.rr(cx + cw - 29 + q * 4.4F, cy + 25.5F - bh, 3, Math.max(1.2F, bh), 1.2F, q < n ? p.ink : p.fill2);
                    }
                    u.text(s.ping() + " ms", cx + cw - 34, cy + 22, GlassKit.M, 9.5F, p.sec, 1);
                } else if (s.asked()) {
                    double w3 = u.now / 260.0;
                    for (int q = 0; q < 3; q++) {
                        u.circ(cx + cw - 30 + q * 6, cy + 22 - 1.6F * (float) Math.sin(w3 - q * 0.8), 1.7F, p.sec);
                    }
                }
                u.pop();
            }
        });
        this.edge(X0 - 6, 0, lw + 12, 62, false);
        this.edge(X0 - 6, h - 74, lw + 12, 74, true);
        this.title("Multiplayer", l.size() + (l.size() == 1 ? " server" : " servers"));
        GlassKit.Item[] tools = {new GlassKit.Item(null, "refresh", app::refresh, 0), new GlassKit.Item(null, "link", app::direct, 0), new GlassKit.Item(null, "add", app::addServer, 0)};
        float tw = GlassKit.barWidth(30, tools);
        this.k.bar("st", w - 16 - tw, 18, 30, tools);
        final Row version = app.version();
        final boolean auto = Servers.autoProfile();
        GlassKit.Item[] how = {new GlassKit.Item(version.shown(), null, () -> app.list(version, "via", u.w - 330, 26, 150), 0),
                new GlassKit.Item("Auto profile " + (auto ? "on" : "off"), null, () -> {
                    Servers.autoProfile(!auto);
                    app.play(auto ? "off" : "on");
                }, 0)};
        float hw = GlassKit.barWidth(30, how);
        this.k.bar("so", w - 24 - tw - hw, 18, 30, how);
        final Servers.Entry s = app.server();
        if (s != null) {
            String profile = s.profile();
            this.actions(w, h, () -> this.k.server(s, 0, 0, 28), s.name(), s.address() + (profile != null && auto ? "  \u00b7  profile " + profile : ""), "Join", app::join,
                    new GlassKit.Item(null, "edit", app::editServer, 0), new GlassKit.Item(null, "delete", app::removeServer, GlassKit.DANGER));
        } else {
            u.text("No servers yet", X0 + lw / 2, h / 2, GlassKit.M, 12, p.sec, 0.5F);
        }
    }

    private Pics.Pic land(final Worlds.Entry e) {
        return this.u.pic("land" + e.dir, "", 300, 190, 2.0F, 0, false, a -> GlassArt.land(a, e.dir));
    }

    private void worlds(float w, float h) {
        final App app = this.app;
        final Ui u = this.u;
        final GlassKit.Pal p = this.k.p;
        final List<Worlds.Entry> l = app.worlds.list;
        final float lw = w - X0 - 16, top = 62;
        final int cols = Math.max(2, (int) (lw / 250));
        final float gw = (lw + 12) / cols, gh = Math.min(200, gw * 0.72F);
        u.scroll("worlds", X0 - 6, 0, lw + 12, h, top + (float) Math.ceil(l.size() / (double) cols) * gh + 74, (sy, sh) -> {
            for (int i = 0; i < l.size(); i++) {
                final int at = i;
                Worlds.Entry e = l.get(i);
                float cx = 6 + i % cols * gw, cy = top + i / cols * gh, cw = gw - 12, ch = gh - 12;
                if (cy + ch < sy || cy > sy + sh) {
                    continue;
                }
                boolean sel = i == app.world;
                Ui.Touch r = u.hit("wld" + i, cx, cy, cw, ch, Ui.Act.click(() -> {
                    app.world = at;
                    if (app.twice("wld" + at)) {
                        app.playWorld();
                    } else {
                        app.play("click");
                    }
                }));
                float t = u.ease("ws" + e.dir, sel ? 1 : 0, 16, 0), z = u.spring("wz" + i, r.over ? 1.05F : 1, 200, 18), press = u.spring("wp" + i, r.down ? 0.97F : 1, 420, 18);
                u.push();
                this.arrive(i, cx + cw / 2, cy + ch / 2, 30);
                u.sc(press, cx + cw / 2, cy + ch / 2);
                if (r.t > 0.02F) {
                    u.shadow(cx, cy, cw, ch, 20, 11 * r.t, 0x30040814, 4);
                }
                u.cover(this.land(e), cx, cy, cw, ch, z, 20);
                u.rr(cx, cy + ch * 0.45F, cw, ch * 0.55F, 20, 0x00060A16, 0x9E060A16);
                u.rrs(cx, cy, cw, ch, 20, t > 0.01F ? Col.mix(0x47FFFFFF, p.acc, t) : 0x47FFFFFF, 0.8F + t * 2);
                u.text(u.trim(e.name, GlassKit.S, 13, cw - 26), cx + 14, cy + ch - 30, GlassKit.S, 13, 0xFFFFFFFF);
                u.text(u.trim(e.mode + (e.size.isEmpty() ? "" : "  \u00b7  " + e.size) + (e.cheats ? "  \u00b7  cheats" : ""), GlassKit.M, 9.5F, cw - 26), cx + 14, cy + ch - 15, GlassKit.M, 9.5F, 0xD1FFFFFF);
                u.pop();
            }
        });
        this.edge(X0 - 6, 0, lw + 12, 62, false);
        this.edge(X0 - 6, h - 74, lw + 12, 74, true);
        this.title("Singleplayer", l.size() + (l.size() == 1 ? " world" : " worlds"));
        GlassKit.Item[] tools = {new GlassKit.Item("Create world", "add", app::addWorld, 0)};
        this.k.bar("wt", w - 16 - GlassKit.barWidth(30, tools), 18, 30, tools);
        final Worlds.Entry e = app.world();
        if (e != null) {
            this.actions(w, h, () -> u.cover(this.land(e), 0, 0, 28, 28, 1, 8), e.name,
                    (e.date.isEmpty() ? "Not played yet" : "Last played " + e.date) + (e.seed.isEmpty() ? "" : "  \u00b7  seed " + e.seed), "Play", app::playWorld,
                    new GlassKit.Item(null, "edit", app::renameWorld, 0), new GlassKit.Item(null, "copy", app::copyWorld, 0), new GlassKit.Item(null, "delete", app::removeWorld, GlassKit.DANGER));
        } else {
            u.text(app.worlds.error.isEmpty() ? "No worlds yet" : app.worlds.error, X0 + lw / 2, h / 2, GlassKit.M, 12, p.sec, 0.5F);
        }
    }

    private void accounts(float w, float h) {
        final App app = this.app;
        final Ui u = this.u;
        final GlassKit.Pal p = this.k.p;
        final List<Account> l = app.accounts.list();
        final float lw = w - X0 - 16, z = 92, gw = Math.max(126, Math.min(170, lw / Math.min(l.size() + 1, (int) (lw / 126)))), gh = 156;
        final int cols = Math.max(1, (int) (lw / gw)), rows = (int) Math.ceil((l.size() + 1) / (double) cols);
        final float top = Math.max(76, (h - rows * gh) / 2 - 8);
        u.scroll("accs", X0, 62, lw, h - 62 - 70, top - 62 + rows * gh, (sy, sh) -> {
            for (int i = 0; i <= l.size(); i++) {
                final int at = i, row = i / cols, in = Math.min(cols, l.size() + 1 - row * cols);
                float cx = (lw - in * gw) / 2 + i % cols * gw + gw / 2, cy = top - 62 + row * gh;
                final Account a = i < l.size() ? l.get(i) : null;
                if (a == null) {
                    this.addX = cx + X0;
                    this.addY = cy + 62 - sy;
                }
                if (cy + gh < sy || cy > sy + sh) {
                    continue;
                }
                boolean sel = i == app.account, act = a != null && Accounts.active(a);
                Ui.Touch r = u.hit("acc" + i, cx - 58, cy, 116, 142, Ui.Act.click(() -> {
                    if (a == null) {
                        this.adding = !this.adding;
                        app.play("click");
                        return;
                    }
                    app.account = at;
                    if (app.twice("acc" + at)) {
                        app.login();
                    } else {
                        app.play("click");
                    }
                }));
                float t = u.spring("az" + i, r.down ? 0.95F : r.over || sel && a != null ? 1.06F : 1, 300, 18);
                u.push();
                this.arrive(i, cx, cy + 60, 24);
                u.push();
                u.tr(cx, cy + 52);
                u.sc(t);
                if (a != null) {
                    this.k.avatar(Accounts.name(a), -z / 2, -z / 2, z, true);
                    float q = u.ease("ar" + i, sel ? 1 : 0, 16, 0);
                    if (q > 0.01F) {
                        u.ring(0, 0, z / 2 + 4, Col.fade(p.acc, q), 2.4F);
                    }
                    if (act) {
                        u.circ(z * 0.34F, z * 0.34F, 12, p.acc);
                        u.ring(z * 0.34F, z * 0.34F, 12, 0xFFFFFFFF, 2);
                        this.k.bold("check", z * 0.34F, z * 0.34F, 13, 0xFFFFFFFF);
                    }
                } else {
                    u.circ(0, 0, z / 2, p.card);
                    this.k.icon("add", 0, 0, 30, p.sec);
                }
                u.pop();
                u.text(a == null ? "Add account" : u.trim(Accounts.name(a), GlassKit.S, 12, gw - 10), cx, cy + 113, GlassKit.S, 12, p.ink, 0.5F);
                if (a != null) {
                    u.text(Accounts.kind(a) + (act ? "  \u00b7  in use" : ""), cx, cy + 128, GlassKit.M, 9.5F, p.sec, 0.5F);
                }
                u.pop();
            }
        });
        this.title("Accounts", l.size() + " saved");
        final Account s = app.account();
        if (s != null) {
            boolean busy = app.accounts.busy();
            String now = System.currentTimeMillis() - app.accounts.stateAt < 9000L || busy ? app.accounts.state : "";
            this.actions(w, h, () -> this.k.avatar(Accounts.name(s), 0, 0, 28, true), Accounts.name(s), now.isEmpty() ? Accounts.kind(s) + (Accounts.active(s) ? "  \u00b7  signed in" : "") : now,
                    busy ? "Signing in" : "Sign in", app::login, new GlassKit.Item(null, "delete", app::removeAccount, GlassKit.DANGER));
        }
        float t = u.spring("addo", this.adding ? 1 : 0, 360, 25, 0);
        if (t > 0.02F) {
            float mw = 196, mh = App.SIGN_IN.length * 38 + 10, mx = Col.clamp(this.addX - mw / 2, X0, w - mw - 14), my = Col.clamp(this.addY - mh / 2 + 40, 14, h - mh - 14);
            if (this.adding) {
                u.hit("addaway", 0, 0, w, h, Ui.Act.click(app::back).quiet());
            }
            u.push();
            u.tr(this.addX, this.addY + 40);
            u.sc(0.3F + 0.7F * t);
            u.tr(-this.addX, -this.addY - 40);
            u.alpha(t * 1.4F);
            this.k.pane(mx, my, mw, mh, 20, p.regular, true, 20);
            for (int i = 0; i < App.SIGN_IN.length; i++) {
                final int kind = i;
                float y = my + 5 + i * 38;
                Ui.Touch r = u.hit("login" + i, mx + 5, y, mw - 10, 38, Ui.Act.click(() -> {
                    this.adding = false;
                    app.addAccount(kind);
                }));
                u.rr(mx + 5, y, mw - 10, 38, 15, Col.fade(p.acc, r.t));
                u.text(App.SIGN_IN[i][0], mx + 18, y + 13, GlassKit.S, 11, Col.mix(p.ink, 0xFFFFFFFF, r.t));
                u.text(App.SIGN_IN[i][1], mx + 18, y + 26, GlassKit.M, 9, Col.mix(p.sec, 0xD9FFFFFF, r.t));
            }
            u.pop();
        }
    }

    private double groupAt = -1.0E9;
    private int groupFrom = 1;

    static String groupIcon(String id) {
        return id.equals("quality") ? "eye" : id.equals("animations") ? "play" : id.equals("other") ? "misc" : id;
    }

    private void settings(float w, float h) {
        final App app = this.app;
        final Ui u = this.u;
        final GlassKit.Pal p = this.k.p;
        List<Options.Group> l = app.options().groups;
        final float gx = X0, gw = 150, rh = Math.min(32, (h - 80) / l.size());
        this.title("Settings", "");
        for (int i = 0; i < l.size(); i++) {
            final int at = i;
            Options.Group g = l.get(i);
            float y = 62 + i * rh;
            Ui.Touch r = u.hit("grp" + i, gx, y, gw, rh - 2, Ui.Act.click(() -> {
                if (app.group != at) {
                    this.groupFrom = app.group < at ? 1 : -1;
                    this.groupAt = u.now;
                }
                app.group = at;
                app.expand = null;
                app.play("tab");
            }));
            float t = u.ease("gk" + i, i == app.group ? 1 : 0, 18, 0);
            u.rr(gx, y, gw, rh - 2, 11, t > 0.01F ? Col.fade(p.acc, t) : Col.fade(p.ink, 0.05F * r.t));
            float z = Math.min(20, rh - 8);
            this.k.tile(gx + 7, y + (rh - 2 - z) / 2, z, GlassKit.hue(g.id), groupIcon(g.id), null);
            u.text(g.name, gx + 35, y + rh / 2 - 0.8F, GlassKit.M, 11, Col.mix(p.ink, 0xFFFFFFFF, t));
        }
        final Options.Group g = l.get(Math.min(app.group, l.size() - 1));
        final List<Row> rows = new ArrayList<Row>();
        for (Row r : g.rows) {
            if (r.visible()) {
                rows.add(r);
            }
        }
        final float fx = gx + gw + 16, fw = w - fx - 16;
        final boolean two = fw > 760 && rows.size() > 6;
        final float cw = two ? (fw - 16) / 2 : Math.min(fw, 560);
        int cut = rows.size();
        if (two) {
            float half = this.k.formHeight(rows) / 2, sum = 0, best = Float.MAX_VALUE;
            boolean heads = false;
            for (Row r : rows) {
                heads |= r.kind == Row.Kind.HEAD && r != rows.get(0);
            }
            for (int i = 0; i < rows.size(); i++) {
                if (i > 0 && (!heads || rows.get(i).kind == Row.Kind.HEAD) && Math.abs(sum - half) < best) {
                    best = Math.abs(sum - half);
                    cut = i;
                }
                sum += this.k.height(rows.get(i));
            }
        }
        final List<Row> a = rows.subList(0, cut), b = rows.subList(cut, rows.size());
        float full = 62 + Math.max(this.k.formHeight(a), this.k.formHeight(b)) + 40;

        final float turn = u.still ? 1 : Col.easeOut((float) ((u.now - this.groupAt) / 340.0)), first = u.still ? 1 : over(Col.clamp(app.age() / 0.46F));
        u.push();
        u.alpha(Math.min(turn * 1.4F, app.age() * 5));
        u.tr(0, (1 - turn) * 34 * this.groupFrom + (1 - first) * 30);
        u.scroll("set" + g.id, fx, 0, fw, h, full, (sy, sh) -> {
            this.k.form("st" + g.id, a, 0, 62, cw, sy, sy + sh);
            if (!b.isEmpty()) {
                this.k.form("su" + g.id, b, cw + 16, 62, cw, sy, sy + sh);
            }
        });
        u.pop();
        this.edge(fx, 0, fw, 58, false);
        u.text(g.name, fx + 11, 40, GlassKit.S, 13, p.ink);
        u.text(u.trim(app.tip, GlassKit.M, 9.5F, fw - 140), w - 16, 40, GlassKit.M, 9.5F, p.sec, 1);
        app.tip = "";
    }

    private static final class Line {
        String name, text, right, icon;
        boolean dim;
        Runnable click;

        int toggle;
        float part = -1;
    }

    private void lines(float w, float h, String t, String sub, final List<Line> l) {
        final Ui u = this.u;
        final GlassKit.Pal p = this.k.p;
        final float lw = Math.min(w - X0 - 16, 620), rh = 42;
        u.scroll("ls" + t, X0, 0, lw, h, 62 + l.size() * rh + 30, (sy, sh) -> {
            this.k.card(0, 62, lw, l.size() * rh, 18);
            for (int i = 0; i < l.size(); i++) {
                Line m = l.get(i);
                float y = 62 + i * rh;
                if (y + rh < sy || y > sy + sh) {
                    continue;
                }
                Ui.Touch r = u.hit("li" + i, 0, y, lw, rh, m.click == null ? Ui.Act.none() : Ui.Act.click(m.click));
                if (m.click != null) {
                    u.rr(4, y + 3, lw - 8, rh - 6, 14, Col.fade(p.ink, 0.045F * r.t));
                }
                u.push();
                this.arrive(i, lw / 2, y + rh / 2, 18);
                if (m.dim) {
                    u.alpha(0.5F);
                }
                this.k.tile(13, y + 8, 26, m.dim ? GlassKit.hue("") : GlassKit.hueOf(m.name), m.icon, m.icon != null ? null : m.name.substring(0, 1).toUpperCase());
                float right = lw - (m.toggle > 0 ? 56 : 14), rw = GlassKit.w(m.right, GlassKit.M, 10);
                u.text(u.trim(m.name, GlassKit.S, 11.5F, right - rw - 62), 50, y + (m.text.isEmpty() ? 21 : 15), GlassKit.S, 11.5F, p.ink);
                u.text(u.trim(m.text, GlassKit.M, 9, right - rw - 62), 50, y + 29, GlassKit.M, 9, p.sec);
                if (m.toggle > 0) {
                    this.k.toggle("tp" + i, lw - 46, y + 12, m.toggle == 2, m.click, 1);
                }
                u.text(m.right, right, y + 21, GlassKit.M, 10, p.sec, 1);
                if (m.part >= 0) {
                    u.rr(50, y + 36, lw - 64, 3, 1.5F, p.fill2);
                    u.rr(50, y + 36, Math.max(3, (lw - 64) * m.part), 3, 1.5F, p.acc);
                }
                u.pop();
                if (i < l.size() - 1) {
                    u.rect(50, y + rh - 0.4F, lw - 50, 0.4F, p.sep);
                }
            }
        });
        this.edge(X0, 0, lw, 60, false);
        this.title(t, sub);
    }

    private void mods(float w, float h) {
        List<Line> l = new ArrayList<Line>();
        for (final Mods.Entry m : Mods.list()) {
            Line q = new Line();
            q.name = m.name.isEmpty() ? "?" : m.name;
            q.text = m.by.isEmpty() ? m.text : m.text + "  \u00b7  " + m.by;
            q.right = m.settings() ? m.version + "  \u00b7  Settings" : m.version;
            if (m.settings()) {
                q.click = () -> this.openMod(m);
            }
            l.add(q);
        }
        this.lines(w, h, "Mods", l.size() + " loaded", l);
    }

    private void records(float w, float h, boolean awards) {
        List<Line> l = new ArrayList<Line>();
        int done = 0;
        for (atlas.ui.look.data.Records.Entry e : awards ? atlas.ui.look.data.Records.awards() : atlas.ui.look.data.Records.stats()) {
            Line q = new Line();
            q.name = e.name;
            q.text = e.text;
            q.right = e.value;
            q.icon = awards ? e.done ? "check" : e.open ? "star" : "lock" : "info";
            q.dim = awards && !e.done && !e.open;
            done += e.done ? 1 : 0;
            l.add(q);
        }
        this.lines(w, h, awards ? "Achievements" : "Statistics", awards ? done + " of " + l.size() + " taken" : "of this world or server", l);
        final boolean to = !awards;
        GlassKit.Item[] other = {new GlassKit.Item(awards ? "Statistics" : "Achievements", awards ? "info" : "star", () -> {
            this.app.play("tab");
            this.app.go(to ? App.AWARDS : App.STATS);
        }, 0)};
        this.k.bar("rec", w - 16 - GlassKit.barWidth(30, other), 18, 30, other);
    }

    private void openMod(Mods.Entry m) {
        net.minecraft.client.gui.GuiScreen s = m.open(new atlas.ui.look.LookScreen(App.MODS));
        if (s == null) {
            this.app.note("Its settings do not open", App.WARN);
        } else {
            this.app.play("click");
            atlas.ui.look.Looks.show(s);
        }
    }

    private void setup(float w, float h) {
        final App app = this.app;
        List<Line> l = new ArrayList<Line>();
        for (final Setup.Item i : app.setup.list) {
            Line q = new Line();
            q.name = i.entry.displayName();
            q.text = i.state == Setup.FAILED ? i.error : i.entry.blurb;
            q.right = i.status();
            if (i.state == Setup.WORKING) {
                q.part = i.part();
            } else if (i.state != Setup.INSTALLED && i.link()) {
                q.toggle = i.pick ? 2 : 1;
                q.click = () -> {
                    app.setup.toggle(i);
                    app.play(i.pick ? "on" : "off");
                };
            }
            l.add(q);
        }
        this.lines(w, h, "Setup", app.setup.note.isEmpty() ? "Mods and packs the client can fetch" : app.setup.note, l);
        int n = app.setup.picked();
        boolean busy = app.setup.busy();
        if (busy || n > 0) {
            String t = busy ? "Cancel" : "Download " + n;
            float bw = GlassKit.wide(t, busy ? "close" : "save", 11) + 14;
            this.k.button("sdl", w - 16 - bw, 18, bw, 30, t, busy ? "close" : "save", () -> {
                app.play(busy ? "back" : "save");
                if (busy) {
                    app.setup.cancel();
                } else {
                    app.setup.download();
                }
            }, GlassKit.GLASS | GlassKit.FRESH | (busy ? 0 : GlassKit.MAIN), 11);
        }
    }

    private void word(float cx, float cy, float size, float a) {
        final Ui u = this.u;
        final boolean dark = this.k.night;
        final float w = Ui.width(GlassKit.S, "Atlas", size, -0.03F), h = size * 1.3F, sw = u.w, sh = u.h, s = u.s, pad = 26;
        String stamp = (dark ? "n" : "d") + Math.round(cx) + ',' + Math.round(cy) + ',' + Math.round(size);
        Pics.Pic p = u.pic("word", stamp, w, h, pad, false, q -> GlassArt.word(q, "Atlas", "Inter-SemiBold.ttf", size, -0.03F, s, pad, cx, cy, sw, sh, dark));
        Pics.Pic mask = u.pic("wordMask", stamp, w, h, u.s * 0.5F, pad, false, q -> {
            java.awt.geom.AffineTransform at = java.awt.geom.AffineTransform.getTranslateInstance(0, h / 2);
            q.fill(at.createTransformedShape(atlas.ui.look.gfx.Art.outline("Atlas", 0, 0, "Inter-SemiBold.ttf", size, -0.03F)), 0xFFFFFFFF);
        });
        float t = p.ready() ? u.spring("wordIn", 1, 90, 15, 0) : 0;
        if (t <= 0) {
            return;
        }
        u.push();
        u.alpha(a * Col.clamp(t * 1.3F));
        u.tr(-this.driftX * 0.45F, -this.driftY * 0.45F + (1 - t) * 26);
        u.sc(0.94F + 0.06F * t, cx, cy);
        u.put(p, cx - w / 2, cy - h / 2);
        if (mask.ready()) {
            double lap = u.now % 7600.0 / 1500.0;
            this.shine(mask, cx - w / 2 - pad, cy - h / 2 - pad, w + pad * 2, h + pad * 2, lap < 1.25 ? (float) lap : -1, size * 0.34F, 0.62F);
            boolean near = Math.abs(u.my - cy) < h * 0.6F && Math.abs(u.mx - cx) < w * 0.62F;
            float glow = u.ease("wordGlow", near ? 1 : 0, 7, 0);
            if (glow > 0.01F) {
                this.shine(mask, cx - w / 2 - pad, cy - h / 2 - pad, w + pad * 2, h + pad * 2, (u.mx - cx + w / 2 + pad) / (w + pad * 2), size * 0.42F, 0.45F * glow);
            }
        }
        u.pop();
    }

    private void shine(Pics.Pic mask, float x, float y, float w, float h, float at, float wide, float strong) {
        if (at < 0) {
            return;
        }
        float c = at * w;
        for (int i = 0; i < 16; i++) {
            float a = (i / 8.0F - 1) * wide * 1.6F, b = ((i + 1) / 8.0F - 1) * wide * 1.6F, x0 = Math.max(0, c + a), x1 = Math.min(w, c + b);
            if (x1 > x0) {
                float m = (a + b) / 2 / wide;
                this.u.slice(mask, x, y, w, h, x0, x1, 0.22F * h, Col.fade(0xFFFFFFFF, strong * (float) Math.exp(-m * m * 2.2)));
            }
        }
    }

    private static final String[][] DOCK = {{App.WORLDS, "Singleplayer", "single"}, {App.SERVERS, "Multiplayer", "multi"}, {App.ACCOUNTS, "Accounts", "accounts"},
            {App.MODS, "Mods", "mods"}, {App.PICK, "Interface", "look"}, {App.SETTINGS, "Settings", "settings"}, {App.SETUP, "Setup", "setup"}, {"quit", "Quit", "quit"}};
    private final float[] big = new float[DOCK.length];

    private void menu(float w, float h) {
        final App app = this.app;
        final Ui u = this.u;
        GlassKit.Pal p = this.k.p;
        float fs = Math.min(h * 0.3F, w * 0.2F), wy = h * 0.33F, in = u.spring("dock", 1, 120, 16, 0), top = Math.min(1, in);
        this.word(w / 2, wy, fs, 1);
        int white = 0xF2FFFFFF, edge = 0x380A142C;
        u.push();
        u.alpha(top);
        u.halo("Minecraft 1.8.9   \u00b7   Atlas " + atlas.ui.look.Looks.version(), w / 2, wy + fs * 0.56F, GlassKit.S, 11, white, edge, 1.0F, 0.5F);
        u.tr(0, (1 - in) * -34);
        java.util.Calendar c = java.util.Calendar.getInstance();
        this.clock(c, w - 24, 28, white, edge);
        this.k.tones("m", w - 24 - 62 - GlassKit.tonesW(22), 15, 22, true, false);
        String name = Accounts.current();
        float cw = GlassKit.w(name, GlassKit.S, 11) + 50;
        Ui.Touch r = u.hit("chip", 18, 14, cw, 30, Ui.Act.click(() -> app.menu(App.ACCOUNTS)));
        float cz = u.spring("chipz", r.down ? 0.96F : r.over ? 1.04F : 1, 340, 18);
        u.push();
        u.sc(cz, 18 + cw / 2, 29);
        this.k.pane(18, 14, cw, 30, 15, p.regular, false, 8);
        this.k.avatar(name, 22, 18, 22, true);
        u.text(name, 51, 29.2F, GlassKit.S, 11, p.ink);
        u.pop();
        u.pop();
        final Servers.Entry s = app.lastServer();
        if (s != null) {
            String sub = "Continue  \u00b7  " + (s.answered() ? s.ping() + " ms" : s.address());
            float bw = Math.max(230, Math.max(GlassKit.w(s.name(), GlassKit.S, 12), GlassKit.w(sub, GlassKit.M, 9)) + 150), x = w / 2 - bw / 2, y = wy + fs * 0.56F + 28;
            float t = u.spring("cont", 1, 150, 16, 0);
            u.push();
            u.alpha(t * 1.4F);
            u.sc(0.8F + 0.2F * t, w / 2, y + 23);
            this.k.pane(x, y, bw, 46, 23, p.regular, false, 12);
            this.k.server(s, x + 9, y + 9, 28);
            u.text(s.name(), x + 46, y + 17, GlassKit.S, 12, p.ink);
            u.text(sub, x + 46, y + 31, GlassKit.M, 9, p.sec);
            this.k.button("cj", x + bw - 66, y + 9, 57, 28, "Join", null, () -> app.join(s.data), GlassKit.MAIN, 11);
            u.pop();
        }

        float z = Col.clamp(h * 0.092F, 42, 58), g = 24, small = z * 0.74F, dy = h - 50 - z + (1 - in) * (z + 90), base = 26 - g, tot = 26 + 14 - g;
        for (int i = 0; i < DOCK.length; i++) {
            base += (i < 4 ? z : small) + g;
        }
        float at = w / 2 - base / 2 + 13;
        for (int i = 0; i < DOCK.length; i++) {
            float iz = i < 4 ? z : small, cx = at + iz / 2, near = u.my > dy - 40 && u.my < h ? Col.clamp(1 - Math.abs(u.mx - cx + 7) / 120) : 0;
            this.big[i] = u.spring("dz" + i, 1 + 0.36F * near * near * (3 - 2 * near), 300, 21);
            if (this.home == i) {
                u.kick("dz" + i, 4.2F);
                this.home = -1;
            }
            at += iz + g + (i == 3 ? 14 : 0);
            tot += iz * this.big[i] + g;
        }
        float x = w / 2 - tot / 2;
        this.k.pane(x, dy, tot, z + 36, 26, p.regular, false, 18);
        x += 13;
        for (int i = 0; i < DOCK.length; i++) {
            final String id = DOCK[i][0];
            float iz = i < 4 ? z : small, q = iz * this.big[i], y = dy + 12 + z - (z - iz) / 2 - q;
            Ui.Touch t = u.hit("menu" + i, x - g / 2, dy, q + g, z + 36, Ui.Act.click(() -> app.menu(id)));
            float b = u.spring("db" + i, t.down ? 0.88F : 1, 420, 15), rise = u.spring("dr" + i, 1, 170 - i * 9, 15, 0);
            float cy = y + q / 2 + (1 - rise) * (30 + i * 9);
            this.dock[i] = new float[]{x + q / 2, cy, q * b};
            u.shadow(x + q * 0.06F, cy - q / 2 + q * 0.2F, q * 0.88F, q * 0.78F, q * 0.24F, 7, 0x3D0A1228, 2.5F);
            u.push();
            u.tr(x + q / 2, cy);
            u.sc(this.big[i] * b);
            this.k.tile(-iz / 2, -iz / 2, iz, GlassKit.hue(id), DOCK[i][2], null);
            u.pop();
            u.text(DOCK[i][1], x + q / 2, dy + z + 24, GlassKit.S, 9, Col.mix(p.sec, p.ink, t.t), 0.5F);
            x += q + g;
            if (i == 3) {
                u.rect(x - g / 2 + 7, dy + 18, 0.6F, z, p.sep);
                x += 14;
            }
        }
    }

    private void clock(java.util.Calendar c, float right, float y, int ink, int edge) {
        Ui u = this.u;
        String t = String.format("%02d:%02d", c.get(java.util.Calendar.HOUR_OF_DAY), c.get(java.util.Calendar.MINUTE));
        float x = right - GlassKit.w(t, GlassKit.S, 18);
        for (int i = 0; i < t.length(); i++) {
            String q = t.substring(i, i + 1);
            float cw = GlassKit.w(q, GlassKit.S, 18);
            if (!q.equals(this.figures[i])) {
                this.old[i] = this.figures[i] == null ? q : this.figures[i];
                this.figures[i] = q;
                u.forget("clk" + i);
            }
            float v = u.spring("clk" + i, 1, 170, 18, this.old[i].equals(q) ? 1 : 0);
            u.clip(x - 2, y - 11, cw + 4, 22);
            if (v < 0.98F) {
                u.halo(this.old[i], x, y - v * 20, GlassKit.S, 18, ink, edge, 1, 0);
            }
            u.halo(q, x, y + (1 - v) * 20, GlassKit.S, 18, ink, edge, 1, 0);
            u.unclip();
            x += cw;
        }
    }

    private final String[] figures = new String[5], old = new String[5];

    private float winX, winY;
    private String pageOf = "";
    private Module moduleOf;
    private double pageAt, moduleAt;

    private void window(float w, float h) {
        Ui u = this.u;
        float t = u.spring("win", 1, 260, 24, 0);
        this.winX = (u.w - w) / 2;
        this.winY = (u.h - h) / 2;
        u.tr(u.w / 2, u.h / 2);
        u.sc((0.9F + 0.1F * t) * (1 - 0.07F * Col.easeInOut(this.app.out)));
        u.tr(-u.w / 2, -u.h / 2);
        u.alpha(t * 1.5F * (1 - this.app.out) * (1 - this.app.out));
        u.hit("win", this.winX, this.winY, w, h, Ui.Act.none());
        this.k.pane(this.winX, this.winY, w, h, 26, this.k.p.thick, false, 26, 0.5F);
    }

    private float rail(final float x, float y, float h) {
        final App app = this.app;
        final Ui u = this.u;
        final GlassKit.Pal p = this.k.p;
        final float w = 150;
        u.rr(x + 8, y + 8, w, h - 16, 18, p.dark ? 0x0EFFFFFF : 0x6BFFFFFF);
        final boolean list = app.screen.equals(App.MODULES);
        Ui.Field f = u.field("search", x + 16, y + 16, w - 16, 24, app.search, 40, false, v -> {
            app.search = v;
            if (!app.screen.equals(App.MODULES)) {
                app.go(App.MODULES);
            }
        }, v -> {
            List<App.Found> q = app.found();
            if (q != null && !q.isEmpty()) {
                app.open(q.get(0).module);
            }
        }, null);
        u.rr(x + 16, y + 16, w - 16, 24, 12, p.fill2);
        if (f.on) {
            u.rrs(x + 16, y + 16, w - 16, 24, 12, p.acc, 1.5F);
        }
        this.k.bold("search", x + 28, y + 28, 12, p.sec);
        if (f.value.isEmpty() && !f.on) {
            u.text("Search", x + 38, y + 28.2F, GlassKit.M, 10.5F, p.sec);
        } else {
            u.typed(f, x + 38, y + 28.2F, w - 44, GlassKit.M, 10.5F, p.ink, p.acc, 0, false);
        }
        final int cats = app.cats.size(), n = cats + 2;
        final float rh = Math.min(27, (h - 144) / n);
        float sel = -1;
        String chosenName = "", chosenIcon = "";
        for (int i = 0; i < n; i++) {
            float iy = y + 48 + i * rh + (i >= cats ? 6 : 0);
            boolean on = i < cats ? list && app.cat == i && app.search.isEmpty() : i == cats && app.screen.equals(App.CONFIGS);
            if (on) {
                sel = iy;
            }
        }
        u.rect(x + 24, y + 48 + cats * rh + 2.5F, w - 32, 0.5F, p.sep);
        for (int i = 0; i < n; i++) {
            final int at = i;
            float iy = y + 48 + i * rh + (i >= cats ? 6 : 0);
            boolean on = sel == iy;
            String name = i < cats ? app.cats.get(i).name : i == cats ? "Profiles" : "HUD layout", ic = i < cats ? app.cats.get(i).icon : i == cats ? "folder" : "interface";
            Ui.Touch r = u.hit("cat" + i, x + 14, iy, w - 12, rh, Ui.Act.click(() -> {
                app.play("tab");
                if (at == cats) {
                    app.go(App.CONFIGS);
                    return;
                }
                if (at > cats) {
                    atlas.ui.look.Looks.show(new atlas.ui.hud.HudEditorScreen(new atlas.ui.look.LookScreen(App.MODULES)));
                    return;
                }
                app.cat = at;
                app.search = "";
                if (!list) {
                    app.go(App.MODULES);
                }
                Ui.Scroll q = u.scrollOf("mods");
                q.to = q.y = 0;
            }));
            if (!on) {
                u.rr(x + 14, iy, w - 12, rh, rh / 2, Col.fade(p.ink, 0.06F * r.t));
            }
            this.k.icon(ic, x + 27, iy + rh / 2, 13.5F, p.ink);
            u.text(name, x + 39, iy + rh / 2 + 0.2F, GlassKit.M, 10.5F, p.ink);
            if (on) {
                chosenName = name;
                chosenIcon = ic;
            }
            int c = i < cats ? app.cats.get(i).on() : 0;
            if (c > 0) {
                u.text(String.valueOf(c), x + w - 8, iy + rh / 2 + 0.2F, GlassKit.M, 9.5F, p.sec, 1);
            }
        }
        if (sel > 0) {
            final String name = chosenName, ic = chosenIcon;
            final float iy = sel;
            this.k.drop("cat", x + 14, sel, w - 12, rh, () -> {
                this.k.bold(ic, x + 27, iy + rh / 2, 13.5F, p.sel());
                u.text(name, x + 39, iy + rh / 2 + 0.2F, GlassKit.S, 10.5F, p.sel());
                App.Cat q = app.screen.equals(App.MODULES) ? app.cat() : null;
                if (q != null && q.on() > 0) {
                    u.text(String.valueOf(q.on()), x + w - 8, iy + rh / 2 + 0.2F, GlassKit.S, 9.5F, p.sel(), 1);
                }
            });
        }
        this.k.tones("r", x + 18, y + h - 70, 23, false, true);
        u.text(u.trim(app.inUse(), GlassKit.S, 10, 74), x + 20, y + h - 30, GlassKit.S, 10, p.ink);
        u.text(app.dirty ? "Not saved" : "Saved", x + 20, y + h - 19, GlassKit.M, 8.5F, app.dirty ? p.acc : p.sec);
        this.k.button("msave", x + w - 50, y + h - 36, 50, 22, "Save", null, app::saveConfig, app.dirty ? GlassKit.MAIN : 0, 9.5F);
        return w + 8;
    }

    private static float windowW(float w) {
        return Math.min(w - 36, 1120);
    }

    private static float windowH(float h) {
        return Math.min(h - 36, 620);
    }

    private void modules() {
        final App app = this.app;
        final Ui u = this.u;
        final GlassKit.Pal p = this.k.p;
        float w = windowW(u.w), h = windowH(u.h);
        u.push();
        this.window(w, h);
        float x = this.winX, y = this.winY, sw = this.rail(x, y, h);
        final List<App.Found> found = app.found();
        final List<Module> list = new ArrayList<Module>();
        if (found == null) {
            list.addAll(app.cat().modules);
        } else {
            for (App.Found q : found) {
                list.add(q.module);
            }
        }
        final float pw = Col.clamp((w - sw) * 0.5F, 290, 420), lx = x + sw + 14, lw = w - sw - pw - 38, rh = 38;

        String page = found == null ? app.cat().id : "?" + app.search;
        if (!page.equals(this.pageOf)) {
            if (found == null || this.pageOf.isEmpty() || !this.pageOf.startsWith("?")) {
                this.pageAt = u.now;
            }
            this.pageOf = page;
        }
        if (app.module != this.moduleOf) {
            this.moduleOf = app.module;
            this.moduleAt = u.now;
        }
        this.since = (float) ((u.now - this.pageAt) / 1000.0);
        int on = 0;
        for (Module m : list) {
            on += m.isEnabled() ? 1 : 0;
        }
        u.text(found != null ? "Results" : app.cat().name, lx + 4, y + 26, GlassKit.S, 17, p.ink, 0, -0.01F);
        boolean scripts = found == null && app.cat().id.equals("SCRIPTS");
        if (scripts) {
            this.k.button("sr", lx + lw - 74, y + 15, 74, 22, "Reload", "refresh", () -> app.scripts("reload"), 0, 9.5F);
            this.k.button("sf", lx + lw - 150, y + 15, 72, 22, "Folder", "folder", () -> app.scripts("folder"), 0, 9.5F);
        } else {
            u.text(found != null ? list.size() + " found" : on + " of " + list.size() + " on", lx + lw, y + 27, GlassKit.M, 9.5F, p.sec, 1);
        }
        if (list.isEmpty()) {
            u.text(found != null ? "Nothing matches \u201c" + app.search + "\u201d" : "Put .java scripts in the folder", lx + lw / 2, y + h / 2, GlassKit.M, 11, p.sec, 0.5F);
        }
        u.scroll("mods", lx, y + 42, lw, h - 50, list.size() * rh + 12, (sy, sh) -> {
            this.k.card(0, 0, lw, list.size() * rh, 14);
            int seen = 0;
            for (int i = 0; i < list.size(); i++) {
                final Module m = list.get(i);
                float my = i * rh;
                if (my + rh < sy || my > sy + sh) {
                    continue;
                }
                boolean sel = app.module == m;
                Ui.Touch r = u.hit("m:" + m.getName(), 0, my, lw, rh, Ui.Act.click(() -> {
                    app.open(m);
                    app.play("click");
                }).right(() -> app.toggle(m)));
                u.push();
                this.arrive(seen++, lw / 2, my + rh / 2, 16);
                float pick = u.spring("mp:" + m.getName(), sel ? 1 : 0, 320, 24, 0);
                if (pick > 0.01F) {
                    float in = 3 + (1 - pick) * 9;
                    u.rr(in, my + 3, lw - in * 2, rh - 6, 11, Col.fade(p.fill2, Math.min(1, pick)));
                }
                if (!sel) {
                    u.rr(3, my + 3, lw - 6, rh - 6, 11, Col.fade(p.ink, 0.045F * r.t));
                }
                String t = u.trim(m.getName(), GlassKit.S, 11, lw - 66);
                u.text(t, 13, my + 14, GlassKit.S, 11, p.ink);
                if (ModuleCategories.testing(m.getClass())) {
                    u.text("Testing", 19 + GlassKit.w(t, GlassKit.S, 11), my + 14.3F, GlassKit.M, 8, p.acc);
                }
                String d = found != null && found.get(i).setting != null ? "Setting: " + found.get(i).setting : m.getDescription();
                u.text(u.trim(d == null ? "" : d, GlassKit.M, 8.8F, lw - 66), 13, my + 27, GlassKit.M, 8.8F, p.sec);
                this.k.toggle("tm" + m.getName(), lw - 43, my + 10, m.isEnabled(), () -> app.toggle(m), 1);
                u.pop();
                if (i < list.size() - 1 && !sel) {
                    u.rect(13, my + rh - 0.4F, lw - 13, 0.4F, p.sep);
                }
            }
        });
        final Module m = app.module;
        final float px = lx + lw + 14;
        if (m != null) {
            float q = u.still ? 1 : Col.easeOut((float) ((u.now - this.moduleAt) / 260.0));
            u.push();
            u.alpha(q);
            u.tr((1 - q) * 14, 0);
            this.module(m, px, y, pw, h);
            u.pop();
        }
        u.pop();
        String t = app.tip;
        app.tip = "";
        if (!t.isEmpty()) {
            String tl = u.trim(t, GlassKit.M, 10, u.w - 80);
            float tw = GlassKit.w(tl, GlassKit.M, 10) + 26;
            u.rr(u.w / 2 - tw / 2, u.h - 30, tw, 23, 11.5F, p.tip);
            u.text(tl, u.w / 2, u.h - 18.3F, GlassKit.M, 10, p.ink, 0.5F);
        }
    }

    private void module(final Module m, float px, float y, final float pw, float h) {
        final App app = this.app;
        final Ui u = this.u;
        final GlassKit.Pal p = this.k.p;
        u.text(u.trim(m.getName(), GlassKit.S, 17, pw - 60), px + 4, y + 26, GlassKit.S, 17, p.ink, 0, -0.01F);
        this.k.toggle("big", px + pw - 38, y + 15, m.isEnabled(), () -> app.toggle(m), 1.18F);
        float yy = y + 48;
        String d = m.getDescription();
        if (d != null && !d.isEmpty()) {
            yy += u.para(d, px + 4, yy, GlassKit.M, 9.5F, p.sec, pw - 8, 13, 3) + 2;
        }
        final String mk = "mk" + m.getName();
        boolean on = mk.equals(app.listening);
        String[] text = {on ? "Press a key" : m.getKey() == 0 ? "Set key" : "Key " + atlas.util.KeyBindUtil.getKeyName(m.getKey()), m.isHidden() ? "Hidden in list" : "Shown in list", "Reset"};
        String[] icons = {"key", "eye", "reset"};
        Runnable[] acts = {() -> app.listen(mk, m::setKey), () -> {
            m.setHidden(!m.isHidden());
            app.touched();
            app.play(m.isHidden() ? "off" : "on");
        }, () -> app.resetModule(m)};
        float bx = px;
        for (int i = 0; i < 3; i++) {
            float z = GlassKit.wide(text[i], icons[i], 9.5F);
            this.k.button("mb" + i, bx, yy, z, 22, text[i], icons[i], acts[i], i == 0 && on ? GlassKit.MAIN : 0, 9.5F);
            bx += z + 5;
        }
        if (m instanceof ScriptHost) {
            this.k.button("mb3", bx, yy, 24, 22, null, "edit", () -> atlas.script.ScriptManager.get().openFile(((ScriptHost) m).entry()), 0, 9.5F);
        }
        yy += 32;
        final List<Row> rows = app.rows(m);
        if (rows.isEmpty()) {
            this.k.card(px, yy, pw, 40, 14);
            u.text("No settings for this module", px + pw / 2, yy + 20, GlassKit.M, 10, p.sec, 0.5F);
            return;
        }
        u.scroll("ms:" + m.getName(), px, yy, pw, y + h - yy - 8, this.k.formHeight(rows) + 12, (sy, sh) -> this.k.form("p:" + m.getName(), rows, 0, 0, pw, sy, sy + sh));
    }

    private void configs() {
        final App app = this.app;
        final Ui u = this.u;
        final GlassKit.Pal p = this.k.p;
        float w = windowW(u.w), h = windowH(u.h);
        u.push();
        this.window(w, h);
        float x = this.winX, y = this.winY, sw = this.rail(x, y, h);
        final float pw = Col.clamp((w - sw) * 0.38F, 240, 330), lx = x + sw + 14, lw = w - sw - pw - 38, rh = 48;
        final List<AtlasProfiles.Info> l = app.configs;
        u.text("Profiles", lx + 4, y + 26, GlassKit.S, 17, p.ink, 0, -0.01F);
        this.k.button("cnew", lx + lw - 58, y + 14, 58, 23, "New", "add", app::newConfig, 0, 10);
        u.scroll("cfgs", lx, y + 46, lw, h - 54, l.size() * rh + 10, (sy, sh) -> {
            this.k.card(0, 0, lw, l.size() * rh, 14);
            for (int i = 0; i < l.size(); i++) {
                final int at = i;
                AtlasProfiles.Info c = l.get(i);
                float cy = i * rh;
                if (cy + rh < sy || cy > sy + sh) {
                    continue;
                }
                boolean sel = i == app.config, use = app.used(c);
                Ui.Touch r = u.hit("cfg" + i, 0, cy, lw, rh, Ui.Act.click(() -> {
                    app.config = at;
                    if (app.twice("cfg" + at)) {
                        app.loadConfig();
                    } else {
                        app.play("click");
                    }
                }));
                u.rr(3, cy + 3, lw - 6, rh - 6, 11, sel ? p.fill2 : Col.fade(p.ink, 0.045F * r.t));
                this.k.tile(12, cy + 9, 30, GlassKit.hueOf(c.name), "folder", null);
                u.text(u.trim(c.name, GlassKit.S, 11.5F, lw - 140), 52, cy + 18, GlassKit.S, 11.5F, p.ink);
                String on = app.serversOf(c.name);
                u.text(u.trim((use ? AtlasOn.count(app) : c.enabled.size()) + " modules on" + (on.isEmpty() ? "" : "  \u00b7  loads on " + on), GlassKit.M, 9, lw - 140), 52, cy + 32, GlassKit.M, 9, p.sec);
                if (use) {
                    String t = app.dirty ? "Not saved" : "In use";
                    float z = GlassKit.w(t, GlassKit.S, 9) + 16;
                    u.rr(lw - 12 - z, cy + 15, z, 18, 9, Col.fade(p.acc, 0.16F));
                    u.text(t, lw - 12 - z / 2, cy + 24.2F, GlassKit.S, 9, p.acc, 0.5F);
                } else {
                    u.text(AtlasProfiles.age(c.modified), lw - 14, cy + 24, GlassKit.M, 9.5F, p.ter, 1);
                }
                if (i < l.size() - 1 && !sel) {
                    u.rect(52, cy + rh - 0.4F, lw - 52, 0.4F, p.sep);
                }
            }
        });
        final AtlasProfiles.Info c = app.config();
        final float px = lx + lw + 14;
        if (c != null) {
            u.text(u.trim(c.name, GlassKit.S, 17, pw - 8), px + 4, y + 26, GlassKit.S, 17, p.ink);
            u.text("Saved " + AtlasProfiles.age(c.modified), px + 4, y + 46, GlassKit.M, 9.5F, p.sec);
            int n = app.cats.size();
            float rh2 = Math.min(23, (h - 196) / n);
            this.k.card(px, y + 60, pw, rh2 * n + 8, 14);
            int[] count = app.counts(c);
            for (int i = 0; i < n; i++) {
                App.Cat t = app.cats.get(i);
                float cy = y + 64 + i * rh2 + rh2 / 2, bx = px + 94, bw = pw - 128;
                this.k.icon(t.icon, px + 16, cy, 12.5F, p.ink);
                u.text(t.name, px + 28, cy + 0.2F, GlassKit.M, 10, p.ink);
                u.rr(bx, cy - 2.5F, bw, 5, 2.5F, p.fill2);
                float q = u.ease("cv" + i, t.modules.isEmpty() ? 0 : count[i] / (float) t.modules.size(), 10);
                if (q > 0.005F) {
                    u.rr(bx, cy - 2.5F, Math.max(5, bw * q), 5, 2.5F, p.acc);
                }
                u.text(String.valueOf(count[i]), px + pw - 12, cy + 0.2F, GlassKit.M, 9.5F, p.sec, 1);
            }

            float ry = y + 60 + rh2 * n + 16;
            this.k.card(px, ry, pw, 27, 14);
            final String name = c.name;
            Ui.Field f = u.field("rule" + name, px + 78, ry + 3, pw - 84, 21, app.serversOf(name), 160, false, null, v -> app.setServersOf(name, v), null);
            u.text("Loads on", px + 11, ry + 13.5F, GlassKit.M, 10, p.ink);
            if (f.on) {
                u.rr(px + 78, ry + 4, pw - 84, 19, 6, p.fill2);
            }
            if (f.value.isEmpty() && !f.on) {
                u.text("no server by itself", px + pw - 11, ry + 13.5F, GlassKit.M, 10, p.ter, 1);
            } else {
                u.typed(f, px + pw - 12, ry + 13.5F, pw - 96, GlassKit.M, 10, f.on ? p.ink : p.sec, p.acc, 1, false);
            }
            if (f.on) {
                u.text("Part of an address, Enter to keep", px + pw - 11, ry + 34, GlassKit.M, 8.5F, p.sec, 1);
            }
            float b = (pw - 8) / 2, by = y + h - 72;
            this.k.button("cload", px, by, pw, 26, app.used(c) ? "Load again" : "Load", null, () -> {
                app.play("click");
                app.loadConfig();
            }, GlassKit.MAIN, 11);
            this.k.button("ccopy", px, by + 32, b, 24, "Duplicate", "copy", app::copyConfig, 0, 10);
            this.k.button("cdel", px + b + 8, by + 32, b, 24, "Delete", "delete", app::removeConfig, GlassKit.DANGER, 10);
        }
        u.pop();
    }

    static final class AtlasOn {
        static int count(App app) {
            int n = 0;
            for (App.Cat c : app.cats) {
                n += c.on();
            }
            return n;
        }
    }

    private float live;
    private String named = "";

    private interface Face {
        void draw(float w, float h);
    }

    private void tile(String id, float x, float y, float w, float h, boolean main, Runnable act, String name, Face face) {
        Ui u = this.u;
        Ui.Touch q = u.hit(id, x, y, w, h, Ui.Act.click(act));
        float z = u.spring("pt" + id, q.down ? 1.07F : q.over ? 1.02F : 1, 380, 16), d = (float) Math.hypot(x + w / 2 - u.w / 2, y + h / 2 - u.h / 2);
        z *= this.pop(d);
        if (q.over && name != null) {
            this.named = name;
            this.live = 1;
        }
        u.push();
        u.tr(x + w / 2, y + h / 2);
        u.sc(z);
        this.k.pane(-w / 2, -h / 2, w, h, 31, main ? this.k.p.main : this.k.p.regular, false, 11);
        u.rr(-w / 2, -h / 2, w, h, 31, Col.fade(main ? 0xFFFFFFFF : this.k.p.ink, 0.07F * q.t));
        face.draw(w, h);
        u.pop();
    }

    private float pop(float d) {
        float t = this.u.still ? 1 : Col.clamp((this.app.age() - d * 0.00055F) / 0.42F), gone = Col.easeInOut(this.app.out);
        return (0.55F + 0.45F * over(t)) * (1 - 0.18F * gone);
    }

    private Face wide(String t, String ic, int c) {
        return (w, h) -> {
            this.k.bold(ic, -w / 2 + 30, 0, 20, c);
            this.u.text(t, -w / 2 + 50, 0.3F, GlassKit.S, 12, c);
        };
    }

    private Face round(String ic, boolean on) {
        return (w, h) -> this.k.icon(ic, 0, 0, 21, on ? 0xFFFFFFFF : this.k.p.ink);
    }

    private void tall(String id, float x, float y, float w, float h, final Row s, String ic, String name) {
        final Ui u = this.u;
        u.push();
        u.sc(this.pop((float) Math.hypot(x + w / 2 - u.w / 2, y + h / 2 - u.h / 2)), x + w / 2, y + h / 2);
        this.k.pane(x, y, w, h, 31, this.k.p.regular, false, 11);
        float t = u.spring("tl" + id, s.part(), 240, 22, 0), top = y + h * (1 - t);
        u.clip(x, top, w, h * t + 1);
        u.rr(x, y, w, h, 31, this.k.p.dark ? 0xDBFFFFFF : 0xEBFFFFFF);
        u.unclip();
        final float y0 = y, h0 = h;
        Ui.Touch r = u.hit(id, x, y, w, h, new Ui.Act().drag((mx, my, dx, dy, start) -> {
            if (start) {
                this.app.play("click");
            }
            this.app.slide(s, s.min + Col.clamp(1 - (my - y0) / h0) * (s.max - s.min));
        }));
        if (r.over) {
            this.named = name;
            this.live = 1;
        }
        this.k.bold(ic, x + w / 2, y + h - 24, 20, t > 0.18F ? 0xFF1B2233 : this.k.p.ink);
        u.text(s.shown(), x + w / 2, y + 20, GlassKit.S, 10, t > 0.88F ? 0xFF1B2233 : this.k.p.ink, 0.5F);
        u.pop();
    }

    private Row volume, fov;

    private void pause() {
        final App app = this.app;
        final Ui u = this.u;

        final GlassKit.Pal kept = this.k.p, p = GlassKit.DARK;
        this.k.p = p;
        if (this.volume == null) {
            final net.minecraft.client.settings.GameSettings g = Minecraft.getMinecraft().gameSettings;
            this.volume = Row.number("Master volume", "", 0, 100, true, "%", () -> g.getSoundLevel(net.minecraft.client.audio.SoundCategory.MASTER) * 100,
                    v -> g.setSoundLevel(net.minecraft.client.audio.SoundCategory.MASTER, v / 100));
            this.fov = Row.number("Field of view", "", 30, 110, true, "\u00b0", () -> g.fovSetting, v -> g.fovSetting = v);
        }
        final float c = 62, g = 10, gw = c * 4 + g * 3, gh = c * 4 + g * 3 + 44 + g + 70, x0 = u.w / 2 - gw / 2, y0 = u.h / 2 - gh / 2 + 34;
        float t = u.spring("pz", 1, 280, 22, 0);
        u.ground(x0 - 36, y0 - 46, gw + 72, gh + 66);
        this.live = 0;
        u.push();
        u.tr(u.w / 2, u.h / 2);
        u.sc((0.9F + 0.1F * t) * (1 - 0.06F * Col.easeInOut(app.out)));
        u.tr(-u.w / 2, -u.h / 2);
        u.alpha(t * 1.4F * (1 - app.out) * (1 - app.out));
        int white = 0xF2FFFFFF, edge = 0x400A142C;
        Minecraft mc = Minecraft.getMinecraft();
        String where = mc.getCurrentServerData() == null ? mc.isIntegratedServerRunning() ? mc.getIntegratedServer().getWorldName() : "Atlas" : Servers.clean(mc.getCurrentServerData().serverName);
        String side = Minecraft.getDebugFPS() + " fps" + (HudFacts.ping() > 0 ? "   " + HudFacts.ping() + " ms" : "");
        u.halo(u.trim(where, GlassKit.S, 14, gw - 100), x0 + 6, y0 - 20, GlassKit.S, 14, white, edge, 1, 0);
        u.halo(side, x0 + gw - 6, y0 - 19, GlassKit.M, 10, 0xD9FFFFFF, edge, 1, 1);
        float s = c + g, two = c * 2 + g;
        this.tile("p0", x0, y0, two, c, true, () -> app.pause("resume"), null, this.wide("Resume", "play", 0xFFFFFFFF));
        this.tile("p1", x0 + 2 * s, y0, two, c, false, () -> app.pause(App.MODULES), null, this.wide("Modules", "client", p.ink));
        this.tile("p2", x0, y0 + s, c, c, false, () -> app.pause(App.CONFIGS), "Profiles", this.round("folder", false));
        this.tile("p3", x0 + s, y0 + s, c, c, false, () -> app.pause(App.SETTINGS), "Settings", this.round("settings", false));
        boolean own = mc.isSingleplayer();
        this.tile("p4", x0, y0 + 2 * s, c, c, false, () -> app.pause(own ? "lan" : "awards"), own ? "Open to LAN" : "Achievements", this.round(own ? "link" : "star", false));
        this.tile("p5", x0 + s, y0 + 2 * s, c, c, false, () -> app.pause("stats"), "Statistics", this.round("info", false));
        this.tall("pv", x0 + 2 * s, y0 + s, c, two, this.volume, "audio", "Master volume");
        this.tall("pf", x0 + 3 * s, y0 + s, c, two, this.fov, "eye", "Field of view");
        String[][] quick = {{"Fullbright", "theme"}, {"Sprint", "movement"}, {"KeyStrokes", "controls"}, {"HUD", "legit"}};
        for (int i = 0; i < quick.length; i++) {
            final Module m = atlas.Atlas.moduleManager.getModule(quick[i][0]);
            if (m != null) {
                this.tile("pq" + i, x0 + i * s, y0 + 3 * s, c, c, m.isEnabled(), () -> app.toggle(m), m.getName(), this.round(quick[i][1], m.isEnabled()));
            }
        }
        float yb = y0 + 4 * s;
        Ui.Touch r = u.hit("pl", x0, yb, gw, 44, Ui.Act.click(() -> app.pause("leave")));
        this.k.pane(x0, yb, gw, 44, 22, p.regular, false, 11);
        u.rr(x0, yb, gw, 44, 22, Col.fade(p.red, 0.14F * r.t));
        u.text(mc.isIntegratedServerRunning() ? "Save and leave" : "Disconnect", u.w / 2, yb + 22, GlassKit.S, 12, p.dark ? 0xFFFF8F88 : 0xFFA80F1C, 0.5F);
        this.k.tones("p", u.w / 2 - (GlassKit.tonesW(24) + 34) / 2, yb + 54, 24, true, true);
        float a = u.ease("pn", this.live, 20, 0);
        if (a > 0.02F && !this.named.isEmpty()) {
            u.push();
            u.alpha(a);
            float tw = GlassKit.w(this.named, GlassKit.S, 11) + 22;
            u.rr(u.w / 2 - tw / 2, yb + 90, tw, 23, 11.5F, p.tip);
            u.text(this.named, u.w / 2, yb + 101.7F, GlassKit.S, 11, p.ink, 0.5F);
            u.pop();
        }
        u.pop();
        this.k.p = kept;
    }

    public static final class HudFacts {
        public static int ping() {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.thePlayer == null || mc.isSingleplayer() || mc.getNetHandler() == null) {
                return 0;
            }
            net.minecraft.client.network.NetworkPlayerInfo i = mc.getNetHandler().getPlayerInfo(mc.thePlayer.getUniqueID());
            return i == null ? 0 : i.getResponseTime();
        }
    }

    @Override
    public void trip(App app, final Trip t) {
        this.on(app, app.u);
        Ui u = this.u;
        GlassKit.Pal p = this.k.p;
        float w = u.w, h = u.h;
        this.wall(true);
        String letter = t.name.isEmpty() ? "?" : t.name.substring(0, 1).toUpperCase();
        if (t.lost) {
            float cw = 330;
            List<String> l = u.wrap(t.reason.isEmpty() ? "Connection refused" : t.reason, GlassKit.M, 11, cw - 52, 12);
            float ch = 206 + l.size() * 15, x = w / 2 - cw / 2, y = h / 2 - ch / 2;
            this.k.pane(x, y, cw, ch, 34, p.regular, false, 26);
            u.circ(w / 2, y + 54, 26, Col.fade(p.red, 0.16F));
            this.k.icon("warn", w / 2, y + 52, 28, p.red);
            u.text(u.trim(t.step.isEmpty() ? "Connection lost" : t.step, GlassKit.S, 16, cw - 40), w / 2, y + 102, GlassKit.S, 16, p.ink, 0.5F);
            u.text(u.trim(t.name, GlassKit.M, 10.5F, cw - 40), w / 2, y + 121, GlassKit.M, 10.5F, p.sec, 0.5F);
            for (int i = 0; i < l.size(); i++) {
                u.text(l.get(i), w / 2, y + 143 + i * 15, GlassKit.M, 11, p.ink, 0.5F);
            }
            float b = (cw - 48) / 2;
            if (t.again == null) {
                this.k.button("rl", x + 20, y + ch - 46, cw - 40, 28, "Back", null, t.cancel, GlassKit.MAIN, 11);
            } else {
                this.k.button("rl", x + 20, y + ch - 46, b, 28, "Back", null, t.cancel, 0, 11);
                this.k.button("rj", x + 28 + b, y + ch - 46, b, 28, "Try again", null, t.again, GlassKit.MAIN, 11);
            }
        } else {
            float cw = 270, ch = t.cancel == null ? 216 : 268, x = w / 2 - cw / 2, y = h / 2 - ch / 2, cy = y + 84;
            float grow = u.spring("tripIn", 1, 210, 19, 0), beat = u.still ? 1 : 1 + 0.018F * (float) Math.sin(u.now / 420.0);
            u.push();
            u.alpha(grow * 1.5F);
            u.sc(0.86F + 0.14F * grow, w / 2, h / 2);
            this.k.pane(x, y, cw, ch, 34, p.regular, false, 26);
            u.ring(w / 2, cy, 45, p.fill2, 4);
            if (!u.still) {
                double q = u.now / 520.0;
                for (int i = 0; i < 8; i++) {
                    u.arc(w / 2, cy, 45, q + i * 0.09, q + i * 0.09 + 0.1, Col.fade(p.acc, 0.05F * i), 4, false);
                }
            }
            double top = -Math.PI / 2;
            if (t.part < 0) {
                double q = u.now / 420.0;
                u.arc(w / 2, cy, 45, q, q + 1.5, p.acc, 4, true);
            } else {
                u.arc(w / 2, cy, 45, top, top + Math.PI * 2 * Math.max(0.02F, u.ease("trip", t.part, 6, 0)), p.acc, 4, true);
            }
            Servers.Entry e = null;
            for (Servers.Entry q : app.servers.list) {
                if (!t.world && q.address().equals(t.address)) {
                    e = q;
                }
            }
            u.push();
            u.sc(beat, w / 2, cy);
            if (e != null) {
                this.k.server(e, w / 2 - 28, cy - 28, 56);
            } else {
                this.k.tile(w / 2 - 28, cy - 28, 56, GlassKit.hueOf(t.name), t.world ? "single" : null, t.world ? null : letter);
            }
            u.pop();
            u.text(u.trim(t.name, GlassKit.S, 16, cw - 40), w / 2, y + 154, GlassKit.S, 16, p.ink, 0.5F);
            u.text(u.trim(t.step, GlassKit.M, 10.5F, cw - 30), w / 2, y + 174, GlassKit.M, 10.5F, p.sec, 0.5F);
            if (t.cancel != null) {
                this.k.button("cx", w / 2 - 60, y + ch - 50, 120, 28, "Cancel", null, t.cancel, 0, 11);
            }
            u.pop();
        }
    }

    @Override
    public void splash(Ui u, float part, String step) {
        this.u = u;
        this.k.u = u;
        this.k.night = GlassKit.dark();
        this.k.p = this.k.night ? GlassKit.DARK : GlassKit.LIGHT;
        float w = u.w, h = u.h, fs = Math.min(h * 0.3F, w * 0.2F), bw = 190, x = w / 2 - bw / 2, y = h * 0.33F + fs * 0.62F;
        if (this.startedAt == 0) {
            this.startedAt = u.now;
        }

        float bar = part;
        part = Math.max(part, 0.62F * Col.easeInOut((float) ((u.now - this.startedAt) / 4500.0)));
        u.rect(0, 0, w, h, 0xFF04070F);
        Pics.Pic v = this.vista();
        float a = u.ease("splashA", v.ready() ? 1 : 0, 2.5F, 0);
        if (v.ready()) {
            u.strip(v, 0, 0, w, h, a, a);
            u.rect(0, 0, w, h, Col.argb(0.96F * (1 - Col.easeInOut((part - 0.35F) / 0.65F)), 4, 7, 16));
        }
        this.word(w / 2, h * 0.33F, fs, 0.25F + 0.75F * part);
        u.rr(x, y, bw, 5, 2.5F, 0x42FFFFFF);
        u.rr(x, y, Math.max(5, bw * bar), 5, 2.5F, 0xFFFFFFFF);
        u.text(u.trim(step, GlassKit.M, 10.5F, w - 80), w / 2, y + 22, GlassKit.M, 10.5F, 0xD9FFFFFF, 0.5F);
    }

    private double startedAt;

    private void pick(float w, float h) {
        final App app = this.app;
        final Ui u = this.u;
        GlassKit.Pal p = this.k.p;
        float cw = Math.min(300, (w - 80) / 3), ih = cw * 0.52F, ch = ih + 74, x = w / 2 - cw * 1.5F - 14, y = h / 2 - ch / 2 + 6;
        Ui.Touch back = u.hit("back", 18, 14, 74, 28, Ui.Act.click(app::back));
        this.k.pane(18, 14, 74, 28, 14, p.regular, false, 8);
        u.rr(18, 14, 74, 28, 14, Col.fade(p.ink, 0.06F * back.t));
        this.k.bold("back", 34 - back.t * 2, 28, 12, p.sec);
        u.text("Back", 45, 28.2F, GlassKit.S, 11, p.ink);
        u.text("Interface", w / 2, y - 52, GlassKit.S, 24, p.ink, 0.5F, -0.015F);
        u.text("Every screen, the HUD and the sounds go with it. It can be changed at any time, in the game, without a restart.", w / 2, y - 26, GlassKit.M, 11, p.sec, 0.5F);
        String[] text = {"The one from before, unchanged", "An old map: ink, contour lines, brass", "Clear glass that bends what is behind it"};
        for (int i = 0; i < 3; i++) {
            final String id = atlas.ui.look.Looks.IDS[i];
            float cx = x + i * (cw + 14);
            boolean now = LookSettings.get().style.equals(id);
            Ui.Touch r = u.hit("pick" + i, cx, y, cw, ch, Ui.Act.click(() -> {
                app.play("save");
                atlas.ui.look.Looks.choose(id);
            }));
            float z = u.spring("pz" + i, r.down ? 0.98F : r.over ? 1.025F : 1, 300, 20);
            u.push();
            u.sc(z, cx + cw / 2, y + ch / 2);
            u.shadow(cx, y, cw, ch, 22, 16, 0x38040814, 5);
            u.rr(cx, y, cw, ch, 22, p.dark ? 0xFF232736 : 0xFFF7F8FA);
            final int at = i;
            Pics.Pic shot = u.pic("shot" + i, "", 640, 334, 1.0F, 0, false, a -> {
                try (java.io.InputStream in = GlassLook.class.getResourceAsStream("/assets/atlas/look/pick-" + atlas.ui.look.Looks.IDS[at] + ".jpg")) {
                    a.g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                    a.g.drawImage(javax.imageio.ImageIO.read(in), 0, 0, 640, 334, null);
                } catch (Exception e) {
                    a.rect(0, 0, 640, 334, 0xFF303848);
                }
            });
            u.cover(shot, cx + 8, y + 8, cw - 16, ih - 8, 1, 15);
            u.text(atlas.ui.look.Looks.NAMES[i], cx + 18, y + ih + 18, GlassKit.S, 14, p.ink);
            u.text(text[i], cx + 18, y + ih + 36, GlassKit.M, 9.5F, p.sec);
            u.text(now ? "In use" : "Use this", cx + 18, y + ih + 56, GlassKit.S, 10.5F, now ? p.sec : p.acc);
            if (r.t > 0.01F) {
                u.rrs(cx, y, cw, ch, 22, Col.fade(p.acc, r.t), 2);
            }
            u.pop();
        }

        String[] names = {"By the clock", "Light", "Dark"}, icons = {"clock", "sun", "moon"};
        float bw = 112, bx = w / 2 - (bw * 3 + 16) / 2, by = y + ch + 24;
        for (int i = 0; i < 3; i++) {
            final int to = i;
            this.k.button("ptone" + i, bx + i * (bw + 8), by, bw, 28, names[i], icons[i], () -> app.tone(to), LookSettings.get().tone == i ? GlassKit.MAIN : 0, 10.5F);
        }
    }

    @Override
    public void ground(Ui u, boolean world) {
        this.on(this.app, u);
        if (world) {
            this.veil();
        } else {
            this.wall(true);
        }
    }

    @Override
    public void button(Ui u, String key, float x, float y, float w, float h, String text, boolean on, boolean over) {
        this.on(this.app, u);
        GlassKit.Pal p = this.k.p;
        float t = u.ease(key, over && on ? 1 : 0, 18, 0), fs = Math.min(10.5F, h * 0.56F);
        u.push();
        if (!on) {
            u.alpha(0.42F);
        }
        u.rr(x, y, w, h, h / 2, Col.mix(this.rest(), p.acc, t));
        u.rrs(x, y, w, h, h / 2, Col.fade(p.ink, 0.10F), 0.6F);
        u.text(u.trim(text, GlassKit.S, fs, w - 8), x + w / 2, y + h / 2 + 0.2F, GlassKit.S, fs, Col.mix(p.ink, 0xFFFFFFFF, t), 0.5F);
        u.pop();
    }

    private int rest() {
        boolean world = this.app.inGame();
        return this.k.p.dark ? world ? 0x9E262C3C : 0x38FFFFFF : world ? 0xC7F2F4F7 : 0xA3FAFBFC;
    }

    @Override
    public void slider(Ui u, String key, float x, float y, float w, float h, String text, float k, boolean on, boolean over) {
        this.on(this.app, u);
        GlassKit.Pal p = this.k.p;
        float t = u.ease(key, over && on ? 1 : 0, 18, 0), fs = Math.min(10.5F, h * 0.56F), kw = h * 0.9F, kx = x + 2 + (w - kw - 4) * k;
        u.rr(x, y, w, h, h / 2, this.rest());
        u.rr(x, y, Math.max(h, kx - x + kw + 2), h, h / 2, Col.fade(p.acc, 0.35F + 0.15F * t));
        u.rrs(x, y, w, h, h / 2, Col.fade(p.ink, 0.10F), 0.6F);
        u.rr(kx, y + 2, kw, h - 4, (h - 4) / 2, 0xFFFFFFFF);
        u.text(u.trim(text, GlassKit.S, fs, w - 8), x + w / 2, y + h / 2 + 0.2F, GlassKit.S, fs, p.ink, 0.5F);
    }

    @Override
    public void check(Ui u, String key, float x, float y, float z, String text, boolean ticked, boolean on, boolean over) {
        this.on(this.app, u);
        GlassKit.Pal p = this.k.p;
        u.rr(x, y, z, z, z * 0.3F, ticked ? p.acc : over ? p.fill3 : p.fill2);
        if (ticked) {
            this.k.bold("check", x + z / 2, y + z / 2, z * 0.8F, 0xFFFFFFFF);
        }
        u.text(text, x + z + 5, y + z / 2, GlassKit.M, 10, on ? p.ink : p.ter);
    }

    @Override
    public void field(Ui u, float x, float y, float w, float h, boolean focused, boolean on) {
        this.on(this.app, u);
        GlassKit.Pal p = this.k.p;
        u.rr(x, y, w, h, Math.min(9, h / 2), p.dark ? 0x40000000 : 0xB3FFFFFF);
        u.rrs(x, y, w, h, Math.min(9, h / 2), focused ? p.acc : Col.fade(p.ink, 0.16F), focused ? 1.4F : 0.7F);
    }

    @Override
    public void list(Ui u, float x, float y, float w, float h) {
        this.on(this.app, u);
        u.rect(x, y, w, h, this.k.p.dark ? 0x2E000000 : 0x52FFFFFF);
        u.rect(x, y, w, 0.5F, this.k.p.sep);
        u.rect(x, y + h - 0.5F, w, 0.5F, this.k.p.sep);
    }

    @Override
    public void chosen(Ui u, float x, float y, float w, float h) {
        this.on(this.app, u);
        u.rr(x, y, w, h, Math.min(10, h / 3), this.k.p.dark ? 0x24FFFFFF : 0x9EFFFFFF);
        u.rrs(x, y, w, h, Math.min(10, h / 3), this.k.p.acc, 1.2F);
    }

    @Override
    public void bar(Ui u, float x, float y, float h, float from, float to) {
        this.on(this.app, u);
        u.rr(x, y + 2, 4, h - 4, 2, this.k.p.fill);
        u.rr(x, y + 2 + (h - 4) * from, 4, Math.max(8, (h - 4) * (to - from)), 2, this.k.p.fill3);
    }

    @Override
    public void tip(Ui u, float x, float y, float w, float h) {
        this.on(this.app, u);
        u.shadow(x, y, w, h, 8, 7, 0x40040814, 2);
        u.rr(x, y, w, h, 8, this.k.p.dark ? 0xF5222635 : 0xF7FFFFFF);
    }

    @Override
    public int panel(boolean world) {
        return GlassKit.dark() ? 0xCC1C1F2A : 0xCCFFFFFF;
    }

    @Override
    public Fonts.Face face(boolean strong) {
        return strong ? GlassKit.S : GlassKit.M;
    }

    @Override
    public int ink(int c, boolean world) {
        if (GlassKit.dark()) {
            return c;
        }
        float[] q = Col.toHsb(c);
        int out = q[1] < 0.15F ? Col.mix(0xFF0E111A, 0xFF8A92A3, 1 - q[2]) : Col.hsb(q[0], Math.min(1, q[1] * 1.1F), Math.min(q[2], 0.62F));
        return out & 0xFFFFFF | c & 0xFF000000;
    }
}
