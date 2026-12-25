package atlas.ui.look;

import atlas.management.UsageReporter;
import atlas.mixin.IAccessorGuiConnecting;
import atlas.mixin.IAccessorGuiDisconnected;
import atlas.mixin.IAccessorGuiYesNo;
import atlas.setup.OneConfigPatcher;
import atlas.setup.SetupScreen;
import atlas.setup.SetupState;
import atlas.ui.ConsentScreen;
import atlas.ui.impl.mainmenu.AtlasMainMenu;
import atlas.ui.look.data.Servers;
import me.ksyz.accountmanager.gui.GuiAccountManager;
import me.ksyz.accountmanager.utils.Nan0EventRegister;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiConfirmOpenLink;
import net.minecraft.client.gui.GuiDisconnected;
import net.minecraft.client.gui.GuiDownloadTerrain;
import net.minecraft.client.gui.GuiIngameMenu;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiMultiplayer;
import net.minecraft.client.gui.GuiOptions;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiSelectWorld;
import net.minecraft.client.gui.GuiYesNo;
import net.minecraft.client.multiplayer.GuiConnecting;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.util.IChatComponent;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.GuiModList;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.lwjgl.input.Keyboard;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

public final class Looks {
    public static final String[] IDS = {LookSettings.PREVIOUS, LookSettings.CHART, LookSettings.GLASS};
    public static final String[] NAMES = {"Previous", "Chart", "Liquid Glass"};

    private static App app;
    private static boolean broken;

    private static final Set<GuiScreen> KEPT = Collections.newSetFromMap(new WeakHashMap<GuiScreen, Boolean>());
    private static boolean patched;

    private Looks() {
    }

    public static void init() {
        try {
            Nan0EventRegister.register(MinecraftForge.EVENT_BUS, new Looks());
            Nan0EventRegister.register(MinecraftForge.EVENT_BUS, new Corner());
        } catch (Throwable t) {
            broken = true;
            System.err.println("[Atlas] looks off: " + t);
        }
        LookSplash.free();
        atlas.event.EventManager.register(new LookHud());
        if (active()) {
            LookSounds.prepare(LookSettings.get().style);
            atlas.ui.look.gfx.Pics.later(Servers::network);
        }

        final Minecraft mc = Minecraft.getMinecraft();
        mc.addScheduledTask(() -> {
            GuiScreen s = mc.currentScreen;
            if (s != null && ours(s) != null && (active() || !LookSettings.get().asked)) {
                mc.displayGuiScreen(s);
            }
        });
    }

    public static boolean toggled(boolean on) {
        LookSettings s = LookSettings.get();
        if (!active() || !s.sounds || !s.moduleSounds || s.volume <= 0) {
            return false;
        }
        if (!LookSounds.clickMuted()) {
            LookSounds.play(app().look.sounds, on ? "on" : "off");
        }
        return true;
    }

    private static String version;

    public static String version() {
        if (version == null) {
            try (java.io.Reader in = new java.io.InputStreamReader(Looks.class.getResourceAsStream("/atlas-version.json"), "UTF-8")) {
                version = new com.google.gson.JsonParser().parse(in).getAsJsonObject().get("version").getAsString();
            } catch (Exception e) {
                version = "dev";
            }
        }
        return version;
    }

    public static boolean active() {
        return !broken && !LookSettings.get().style.equals(LookSettings.PREVIOUS) && !atlas.mommy.Panic.active();
    }

    public static Look hud() {
        return active() && LookSettings.get().hud ? app().look : null;
    }

    public static App app() {
        if (app == null) {
            app = new App();
            app.look = make(LookSettings.get().style);
        }
        return app;
    }

    private static Look make(String id) {
        if (id.equals(LookSettings.CHART)) {
            return new atlas.ui.look.chart.ChartLook();
        }
        return new atlas.ui.look.glass.GlassLook();
    }

    public static int index(String id) {
        for (int i = 0; i < IDS.length; i++) {
            if (IDS[i].equals(id)) {
                return i;
            }
        }
        return 0;
    }

    static void fail(RuntimeException e) {
        guard(() -> {
            throw e;
        });
    }

    static void guard(Runnable part) {
        try {
            part.run();
        } catch (Throwable t) {
            broken = true;
            System.err.println("[Atlas] The look failed, the previous interface takes over:");
            t.printStackTrace();
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.currentScreen instanceof LookScreen) {
                mc.addScheduledTask(() -> mc.displayGuiScreen(mc.theWorld == null ? new AtlasMainMenu() : null));
            }
        }
    }

    private static Look picker;

    static Look drawer(String screen) {
        if (!screen.equals(App.PICK)) {
            return app().look;
        }
        if (picker == null) {
            picker = app().look instanceof atlas.ui.look.glass.GlassLook ? app().look : new atlas.ui.look.glass.GlassLook();
        }
        return picker;
    }

    public static void choose(String id) {
        LookSettings s = LookSettings.get();
        boolean had = !s.style.equals(LookSettings.PREVIOUS);
        s.style = id;
        s.asked = true;
        s.save();
        broken = false;
        Minecraft mc = Minecraft.getMinecraft();
        if (id.equals(LookSettings.PREVIOUS)) {
            if (mc.currentScreen instanceof LookScreen) {
                mc.displayGuiScreen(mc.theWorld == null ? new AtlasMainMenu() : new GuiIngameMenu());
            }
            return;
        }
        LookSounds.prepare(id);
        App a = app();
        if (!a.look.id.equals(id)) {
            a.look = make(id);
        }
        if (mc.currentScreen instanceof LookScreen) {
            String at = ((LookScreen) mc.currentScreen).id;
            if (at.equals(App.PICK)) {
                mc.displayGuiScreen(new LookScreen(a.cameFrom()));
            } else {
                a.look.enter(a, at, at);
            }
        } else if (mc.currentScreen != null && !had) {
            String to = ours(mc.currentScreen);
            mc.displayGuiScreen(to != null ? new LookScreen(to) : mc.theWorld == null ? new LookScreen(App.MENU) : null);
        }
    }

    public static void show(GuiScreen screen) {
        if (screen != null && !(screen instanceof LookScreen)) {
            KEPT.add(screen);
        }
        Minecraft.getMinecraft().displayGuiScreen(screen);
    }

    public static boolean openMenu() {
        if (!active() || !LookSettings.get().menu) {
            return false;
        }
        Minecraft mc = Minecraft.getMinecraft();
        app().under = mc.currentScreen instanceof LookScreen ? null : mc.currentScreen;
        mc.displayGuiScreen(new LookScreen(App.MODULES));
        consent(null);
        return true;
    }

    static void consent(final Runnable after) {
        if (UsageReporter.consent() != null) {
            return;
        }
        final App a = app();
        a.show(new Dialog(ConsentScreen.TITLE, "Agree", d -> {
            UsageReporter.setConsent(true);
            name(after, UsageReporter.alias(), "");
        }).text(ConsentScreen.words()).no("Don't share", () -> {
            UsageReporter.setConsent(false);
            if (after != null) {
                after.run();
            }
        }));
    }

    private static void name(final Runnable after, String now, String problem) {
        final App a = app();
        a.show(new Dialog(ConsentScreen.NAME_TITLE, "Use this name", d -> {
            if (!UsageReporter.setAlias(d.value(0))) {
                name(after, d.value(0), "That name cannot be shown. Try another.\n");
            } else if (after != null) {
                after.run();
            }
        }).text(problem + ConsentScreen.nameWords()).field("Name", now, true).no("Keep suggested", after));
    }

    private static String ours(GuiScreen g) {
        Class<?> c = g.getClass();
        if (c == GuiMainMenu.class || c == AtlasMainMenu.class) {
            return App.MENU;
        }
        if (c == GuiMultiplayer.class) {
            return App.SERVERS;
        }
        if (c == GuiSelectWorld.class) {
            return App.WORLDS;
        }
        if (c == GuiOptions.class) {
            return App.SETTINGS;
        }
        if (c == GuiIngameMenu.class) {
            return App.PAUSE;
        }
        if (c == GuiModList.class) {
            return App.MODS;
        }
        if (c == GuiAccountManager.class) {
            return App.ACCOUNTS;
        }
        if (c == atlas.ui.impl.clickgui.atlas.ThemeStudio.class && LookSettings.get().menu) {
            return "theme";
        }
        return c == SetupScreen.class ? App.SETUP : null;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void open(GuiOpenEvent event) {
        GuiScreen g = event.gui;
        Minecraft mc = Minecraft.getMinecraft();
        leaving = null;
        if (g == null && mc.theWorld != null && mc.currentScreen instanceof LookScreen && active() && !LookSettings.get().still) {
            leaving = ((LookScreen) mc.currentScreen).id;
            leftAt = System.nanoTime();
        }
        if (g == null || g instanceof LookScreen) {
            return;
        }
        if (!LookSettings.get().asked && !broken && g.getClass() == AtlasMainMenu.class && SetupState.isDone()) {
            event.gui = new LookScreen(App.PICK);
            return;
        }
        if (!active() || KEPT.contains(g)) {
            return;
        }
        String id = ours(g);
        if (id == null) {
            return;
        }
        if (id.equals(App.MENU)) {
            if (mc.theWorld != null) {
                return;
            }
            if (!patched && mc.mcDataDir != null) {
                patched = true;
                try {
                    OneConfigPatcher.run(mc.mcDataDir, false);
                } catch (Exception ignored) {
                }
            }
            if (!SetupState.isDone()) {
                id = App.SETUP;
            }
        }
        if (id.equals("theme")) {
            id = App.MODULES;
            app().cat = atlas.module.Category.THEME.ordinal();
        }
        if (id.equals(App.SETUP) && g instanceof SetupScreen) {
            app().setup.started();
        }
        String said = g instanceof GuiAccountManager ? ((GuiAccountManager) g).message() : null;
        event.gui = new LookScreen(id);
        if (said != null) {
            app().quietNote(Servers.clean(said), said.contains("\u00a7c") ? App.WARN : App.GOOD);
        }
    }

    private static String leaving;
    private static long leftAt;
    private static final float LEAVE = 0.17F;

    @SubscribeEvent
    public void after(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.END || leaving == null) {
            return;
        }
        final float t = (System.nanoTime() - leftAt) / 1.0E9F / LEAVE;
        if (t >= 1.0F || !active() || Minecraft.getMinecraft().currentScreen != null || Minecraft.getMinecraft().theWorld == null) {
            leaving = null;
            return;
        }
        final String id = leaving;
        guard(() -> app().frame(a -> {
            a.out = t;
            a.u.dead = true;
            try {
                a.look.draw(a, id);
            } finally {
                a.u.dead = false;
                a.out = 0.0F;
            }
        }));
    }

    private static GuiScreen over;
    private static Look.Trip trip;
    private static ServerData lastTried;

    static boolean drawnOver(GuiScreen g) {
        return active() && !KEPT.contains(g) && (g instanceof GuiConnecting || g instanceof GuiDisconnected || g instanceof GuiDownloadTerrain
                || g.getClass() == GuiYesNo.class || g.getClass() == GuiConfirmOpenLink.class);
    }

    private static void begin(final GuiScreen g) {
        if (over == g) {
            return;
        }
        over = g;
        trip = null;
        final App a = app();
        final Minecraft mc = Minecraft.getMinecraft();
        ServerData data = mc.getCurrentServerData();
        a.dialog = null;
        a.pop = null;
        a.u.loose();
        if (g instanceof GuiYesNo) {
            final IAccessorGuiYesNo q = (IAccessorGuiYesNo) g;
            String text = Servers.clean(q.getMessageLine2());
            Dialog d = new Dialog(Servers.clean(q.getMessageLine1()), Servers.clean(q.getConfirmButtonText()),
                    x -> q.getParentScreen().confirmClicked(true, q.getParentButtonClickedId())).text(text)
                    .no(Servers.clean(q.getCancelButtonText()), () -> q.getParentScreen().confirmClicked(false, q.getParentButtonClickedId()));
            if (g instanceof GuiConfirmOpenLink) {
                d.row(atlas.ui.look.data.Row.action("Only copy the link", "Copy", "", () -> {
                    ((GuiConfirmOpenLink) g).copyLinkToClipboard();
                    a.back();
                }));
            }
            a.show(d);
            return;
        }
        String was = a.screen;
        a.screen = g instanceof GuiDisconnected ? App.LOST : App.CONNECT;
        a.changed = a.u.now;
        if (!was.equals(a.screen)) {
            a.look.enter(a, a.screen, was);
        }
        trip = new Look.Trip();
        trip.world = mc.isIntegratedServerRunning() && mc.getIntegratedServer() != null;
        if (data != null && !trip.world) {
            lastTried = data;
        }
        ServerData shown = data == null ? lastTried : data;
        trip.name = trip.world ? mc.getIntegratedServer().getWorldName() : shown == null ? "Server" : Servers.clean(shown.serverName);
        trip.address = trip.world || shown == null ? "" : shown.serverIP;
        if (g instanceof GuiDisconnected) {
            IAccessorGuiDisconnected l = (IAccessorGuiDisconnected) g;
            IChatComponent m = l.getMessage();
            trip.lost = true;
            trip.step = Servers.clean(l.getReason());
            trip.reason = m == null ? "" : Servers.clean(m.getFormattedText()).trim();
            trip.cancel = () -> {
                a.play("back");
                mc.displayGuiScreen(l.getParentScreen());
            };
            if (lastTried != null) {
                final ServerData again = lastTried;
                trip.again = () -> a.join(again);
            }
            a.play("error");
        } else if (g instanceof GuiConnecting) {
            trip.cancel = () -> {
                a.play("back");
                for (Object b : ((atlas.mixin.IAccessorGuiButtons) g).getButtons()) {
                    if (((net.minecraft.client.gui.GuiButton) b).id == 0) {
                        ((atlas.mixin.IAccessorGuiScreen) g).callActionPerformed((net.minecraft.client.gui.GuiButton) b);
                        return;
                    }
                }
            };
        } else {
            a.play("connect");
        }
    }

    private static void draw(GuiScreen g) {
        begin(g);
        final Look.Trip t = trip;
        if (t != null && g instanceof GuiConnecting) {
            boolean in = ((IAccessorGuiConnecting) g).getNetworkManager() != null;
            t.step = in ? "Logging in" : "Looking up the address";
            t.part = in ? 0.66F : 0.33F;
        } else if (t != null && g instanceof GuiDownloadTerrain) {
            t.step = "Joining the world";
            t.part = 0.9F;
            app().warm();
        }
        app().frame(a -> {
            if (t == null) {
                a.look.draw(a, "question");
            } else {
                a.look.trip(a, t);
            }
        });
    }

    @SubscribeEvent
    public void draw(final GuiScreenEvent.DrawScreenEvent.Pre event) {
        if (event.gui instanceof LookScreen) {
            over = null;
        } else if (drawnOver(event.gui)) {
            event.setCanceled(true);
            guard(() -> draw(event.gui));
        } else {
            guard(() -> Dress.begin(event.gui));
        }
    }

    @SubscribeEvent
    public void drawn(GuiScreenEvent.DrawScreenEvent.Post event) {
        Dress.end();
    }

    @SubscribeEvent
    public void init(final GuiScreenEvent.InitGuiEvent.Pre event) {
        guard(() -> Dress.init(event.gui));
    }

    private static long loadedAt;

    public static boolean loading(String title, String step, int part) {
        if (!active()) {
            return false;
        }
        long now = System.currentTimeMillis();
        if (now - loadedAt < 30L) {
            return true;
        }
        loadedAt = now;
        final Look.Trip t = new Look.Trip();
        t.world = true;
        t.name = title == null || title.isEmpty() ? "World" : Servers.clean(title);
        t.step = step == null ? "" : Servers.clean(step);
        t.part = part < 0 ? -1 : part / 100.0F;
        Minecraft mc = Minecraft.getMinecraft();
        mc.getFramebuffer().bindFramebuffer(true);
        guard(() -> app().frame(a -> a.look.trip(a, t)));
        mc.getFramebuffer().unbindFramebuffer();
        if (net.minecraft.client.renderer.OpenGlHelper.isFramebufferEnabled()) {
            mc.getFramebuffer().framebufferRender(mc.displayWidth, mc.displayHeight);
        }
        mc.updateDisplay();
        Thread.yield();
        return true;
    }

    @SubscribeEvent
    public void mouse(final GuiScreenEvent.MouseInputEvent.Pre event) {
        if (!(event.gui instanceof LookScreen) && over == event.gui && drawnOver(event.gui)) {
            event.setCanceled(true);
            guard(() -> app().mouse());
        }
    }

    @SubscribeEvent
    public void key(final GuiScreenEvent.KeyboardInputEvent.Pre event) {
        if (event.gui instanceof LookScreen || over != event.gui || !drawnOver(event.gui) || !Keyboard.getEventKeyState()) {
            return;
        }
        final int code = Keyboard.getEventKey();
        if (code == Keyboard.KEY_F11 || code == Keyboard.KEY_F2) {
            return;
        }
        event.setCanceled(true);
        guard(() -> {
            if (trip == null) {
                app().key(Keyboard.getEventCharacter(), code);
            } else if (code == Keyboard.KEY_ESCAPE && trip.cancel != null) {
                trip.cancel.run();
            }
        });
    }
}
