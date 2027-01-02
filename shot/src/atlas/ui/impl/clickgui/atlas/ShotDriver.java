package atlas.ui.impl.clickgui.atlas;

import atlas.Atlas;
import atlas.module.Category;
import atlas.module.Module;
import atlas.module.ModuleCategories;
import atlas.module.modules.*;
import atlas.property.Property;
import atlas.property.properties.*;
import atlas.shot.Clock;
import com.mojang.authlib.GameProfile;
import net.minecraft.block.Block;
import net.minecraft.block.BlockBed;
import net.minecraft.block.BlockChest;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityOtherPlayerMP;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.world.World;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.DisplayMode;
import org.lwjgl.opengl.GL11;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.PrintWriter;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.util.*;
import java.util.concurrent.*;

public final class ShotDriver {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final File OUT = new File(System.getProperty("shot.out", "/tmp/shots"));
    private static final ConcurrentLinkedQueue<FutureTask<?>> END = new ConcurrentLinkedQueue<FutureTask<?>>();
    private static final Semaphore FRAMES = new Semaphore(0);
    private static volatile int budget;
    private static volatile int stepMs = 50;
    private static PrintWriter csv, log;

    public static void install() {
        OUT.mkdirs();
        MinecraftForge.EVENT_BUS.register(new ShotDriver());
        net.minecraftforge.fml.common.FMLCommonHandler.instance().bus().register(new ShotDriver());
        Thread t = new Thread(new Runnable() { public void run() { go(); } }, "shot driver");
        t.setDaemon(true);
        t.start();
    }


    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onRender(TickEvent.RenderTickEvent e) {
        if (e.phase == TickEvent.Phase.START) {
            if (budget > 0) {
                Clock.step(stepMs);
                budget--;
                stepped = true;
            }
            return;
        }
        if (stepped) {
            stepped = false;
            if (budget == 0) DONE.release();
        }
        FutureTask<?> t;
        while ((t = END.poll()) != null) t.run();
        FRAMES.release();
    }

    private static volatile boolean stepped;
    private static final Semaphore DONE = new Semaphore(0);

    private static <T> T at(Callable<T> c) throws Exception {
        FutureTask<T> t = new FutureTask<T>(c);
        END.add(t);
        return t.get(300, TimeUnit.SECONDS);
    }

    private static void run(final Runnable r) throws Exception {
        at(new Callable<Object>() { public Object call() { r.run(); return null; } });
    }

    private static void frames(int n) throws Exception {
        FRAMES.drainPermits();
        for (int i = 0; i < n; i++) if (!FRAMES.tryAcquire(120, TimeUnit.SECONDS)) throw new TimeoutException("frame");
    }

    /** exactly n frames of ms each on the fake clock */
    private static void steps(int n, int ms) throws Exception {
        DONE.drainPermits();
        stepMs = ms;
        budget = n;
        if (!DONE.tryAcquire(300, TimeUnit.SECONDS)) throw new TimeoutException("steps");
    }

    private static void say(String s) {
        System.out.println("[shot] " + s);
        log.println(s);
        log.flush();
    }

    // ---------- pictures ----------
    private static int[] grab() throws Exception {
        return at(new Callable<int[]>() { public int[] call() {
            int w = mc.displayWidth, h = mc.displayHeight;
            ByteBuffer b = BufferUtils.createByteBuffer(w * h * 4);
            mc.getFramebuffer().bindFramebuffer(false);
            GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 1);
            GL11.glReadPixels(0, 0, w, h, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, b);
            int[] out = new int[w * h];
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                int i = ((h - 1 - y) * w + x) * 4;
                out[y * w + x] = 0xFF000000 | (b.get(i) & 255) << 16 | (b.get(i + 1) & 255) << 8 | (b.get(i + 2) & 255);
            }
            return out;
        } });
    }

    private static void png(int[] px, String name) throws Exception {
        png(px, name, 0, 0, mc.displayWidth, mc.displayHeight);
    }

    private static void png(int[] px, String name, int x, int y, int w, int h) throws Exception {
        int W = mc.displayWidth;
        BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        for (int j = 0; j < h; j++) for (int i = 0; i < w; i++) im.setRGB(i, j, px[(y + j) * W + x + i]);
        File f = new File(OUT, name + ".png");
        f.getParentFile().mkdirs();
        javax.imageio.ImageIO.write(im, "png", f);
    }

    /** share of pixels that differ by more than 3 in any channel, per million, and mean difference of those */
    private static double[] diff(int[] a, int[] b) {
        long n = 0, sum = 0;
        for (int i = 0; i < a.length; i++) {
            int p = a[i], q = b[i];
            int d = Math.max(Math.abs((p >> 16 & 255) - (q >> 16 & 255)), Math.max(Math.abs((p >> 8 & 255) - (q >> 8 & 255)), Math.abs((p & 255) - (q & 255))));
            if (d > 1) { n++; sum += d; }
        }
        return new double[]{n, n == 0 ? 0 : sum / (double) n};
    }

    // ---------- properties ----------
    private static boolean numeric(Property<?> p) {
        return p instanceof IntProperty || p instanceof FloatProperty || p instanceof PercentProperty;
    }

    private static float min(Property<?> p) {
        return p instanceof IntProperty ? ((IntProperty) p).getMinimum() : p instanceof PercentProperty ? ((PercentProperty) p).getMinimum() : ((FloatProperty) p).getMinimum();
    }

    private static float max(Property<?> p) {
        return p instanceof IntProperty ? ((IntProperty) p).getMaximum() : p instanceof PercentProperty ? ((PercentProperty) p).getMaximum() : ((FloatProperty) p).getMaximum();
    }

    private static void put(Property<?> p, float t) {
        float v = min(p) + (max(p) - min(p)) * t;
        if (p instanceof FloatProperty) p.setValue(Float.valueOf(Math.round(v * 100.0F) / 100.0F));
        else p.setValue(Integer.valueOf(Math.round(v)));
    }

    private static Module m(Class<? extends Module> c) {
        Module found = Atlas.moduleManager.modules.get(c);
        if (found == null) found = atlas.module.ModuleBundle.of(c);
        if (found == null) throw new IllegalArgumentException("no module " + c);
        return found;
    }

    private static Property<?> prop(Module m, String name) {
        for (Property<?> p : ThemeFiles.propertiesOf(m)) if (p.getName().equalsIgnoreCase(name)) return p;
        throw new IllegalArgumentException(m.getName() + "." + name);
    }

    private static void set(Module m, String name, Object v) {
        Property<?> p = prop(m, name);
        if (p instanceof ModeProperty && v instanceof String) {
            String[] all; try { all = (String[]) field(ModeProperty.class, "modes").get(p); } catch (Exception e) { throw new RuntimeException(e); }
            for (int i = 0; i < all.length; i++) if (all[i].equalsIgnoreCase((String) v)) { p.setValue(i); return; }
            throw new IllegalArgumentException(name + " " + v);
        }
        if (p instanceof FloatProperty && v instanceof Integer) v = ((Integer) v).floatValue();
        p.setValue(v);
    }

    private static Field field(Class<?> c, String n) throws Exception {
        for (Class<?> k = c; k != null; k = k.getSuperclass()) {
            try { Field f = k.getDeclaredField(n); f.setAccessible(true); return f; } catch (NoSuchFieldException ignored) { }
        }
        throw new NoSuchFieldException(c + "." + n);
    }


    private static net.minecraft.util.Timer timer() {
        return ((atlas.mixin.IAccessorMinecraft) mc).getTimer();
    }

    private static void ticks(boolean on) {
        ((atlas.mixin.IAccessorTimer) timer()).setTimerSpeed(on ? 1.0F : 0.0F);
    }

    private static void runTicks() throws Exception {
        run(new Runnable() { public void run() { ticks(true); } });
        Thread.sleep(160L);
        frames(3);
        run(new Runnable() { public void run() { ticks(false); } });
    }

    private interface Scene { void settle() throws Exception; }

    private static final float[] STOPS = {0.0F, 0.25F, 0.5F, 0.75F, 1.0F};

    private static void sweep(String scene, String group, final Property<?> p, Scene s) throws Exception {
        final Object before = at(new Callable<Object>() { public Object call() { return p.getValue(); } });
        boolean visible = at(new Callable<Boolean>() { public Boolean call() { return p.isVisible(); } });
        int[][] shots = new int[STOPS.length + 1][];
        for (int i = 0; i <= STOPS.length; i++) {
            final float t = i == STOPS.length ? STOPS[0] : STOPS[i];
            run(new Runnable() { public void run() { put(p, t); Clock.reset(); } });
            s.settle();
            shots[i] = grab();
        }
        run(new Runnable() { public void run() { p.setValue(before); Clock.reset(); } });
        StringBuilder line = new StringBuilder(scene + "," + group + "," + p.getName() + "," + visible);
        for (int i = 0; i < STOPS.length - 1; i++) line.append(',').append((long) diff(shots[i], shots[i + 1])[0]);
        double[] all = diff(shots[0], shots[STOPS.length - 1]);
        line.append(',').append((long) all[0]).append(',').append(String.format(Locale.ROOT, "%.1f", all[1]));
        line.append(',').append((long) diff(shots[0], shots[STOPS.length])[0]);
        csv.println(line);
        csv.flush();
        System.out.println("[sweep] " + line);
        if (PICTURES) {
            String n = "sweep/" + scene + "-" + group + "-" + p.getName();
            png(shots[0], n + "-0");
            png(shots[STOPS.length - 1], n + "-1");
        }
    }

    private static final boolean PICTURES = Boolean.getBoolean("shot.pictures");

    private static void size(final int w, final int h, final int gui) throws Exception {
        mc.addScheduledTask(new Runnable() { public void run() {
            try {
                mc.gameSettings.guiScale = gui;
                Display.setDisplayMode(new DisplayMode(w, h));
                Method m = Minecraft.class.getDeclaredMethod("resize", int.class, int.class);
                m.setAccessible(true);
                mc.displayWidth = w;
                mc.displayHeight = h;
                m.invoke(mc, w, h);
            } catch (Exception e) { throw new RuntimeException(e); }
        } });
        frames(6);
        say("size " + mc.displayWidth + "x" + mc.displayHeight + " gui " + gui + " factor " + new net.minecraft.client.gui.ScaledResolution(mc).getScaleFactor());
    }

    private static void screen(final GuiScreen s) throws Exception {
        final CountDownLatch l = new CountDownLatch(1);
        mc.addScheduledTask(new Runnable() { public void run() { mc.displayGuiScreen(s); l.countDown(); } });
        if (!l.await(60, TimeUnit.SECONDS)) throw new TimeoutException("screen");
        frames(3);
    }

    private static void look(final double x, final double y, final double z, final float yaw, final float pitch) throws Exception {
        final MinecraftServer server = mc.getIntegratedServer();
        server.addScheduledTask(new Runnable() { public void run() {
            server.getConfigurationManager().playerEntityList.get(0).playerNetServerHandler.setPlayerLocation(x, y, z, yaw, pitch);
        } });
        for (int i = 0; i < 4; i++) { runTicks(); }
        run(new Runnable() { public void run() {
            mc.thePlayer.setPositionAndRotation(x, y, z, yaw, pitch);
            mc.thePlayer.prevRotationYaw = yaw; mc.thePlayer.prevRotationPitch = pitch;
            mc.thePlayer.lastTickPosX = mc.thePlayer.prevPosX = x; mc.thePlayer.lastTickPosY = mc.thePlayer.prevPosY = y; mc.thePlayer.lastTickPosZ = mc.thePlayer.prevPosZ = z;
            mc.thePlayer.motionX = mc.thePlayer.motionY = mc.thePlayer.motionZ = 0;
        } });
        for (int i = 0; i < 3; i++) runTicks();
    }

    private static EntityOtherPlayerMP other(String name, int id, double x, double z) throws Exception {
        GameProfile g = new GameProfile(UUID.nameUUIDFromBytes(name.getBytes()), name);
        EntityOtherPlayerMP p = new EntityOtherPlayerMP(mc.theWorld, g);
        p.setPositionAndRotation(x, 4, z, 180, 0);
        p.prevPosX = p.lastTickPosX = x; p.prevPosY = p.lastTickPosY = 4; p.prevPosZ = p.lastTickPosZ = z;
        p.setHealth(14.0F);
        mc.theWorld.addEntityToWorld(id, p);
        @SuppressWarnings("unchecked") Map<UUID, NetworkPlayerInfo> map = (Map<UUID, NetworkPlayerInfo>) field(mc.getNetHandler().getClass(), "playerInfoMap").get(mc.getNetHandler());
        map.put(g.getId(), new NetworkPlayerInfo(g));
        return p;
    }

    private static final Scene MENU = new Scene() { public void settle() throws Exception { steps(10, 50); } };
    private static final Scene STILL = new Scene() { public void settle() throws Exception { steps(3, 50); } };
    private static final Scene TICKED = new Scene() { public void settle() throws Exception { runTicks(); steps(12, 50); } };

    private static AtlasTheme theme() { return AtlasClickGui.getInstance().theme(); }

    private static void go() {
        try {
            csv = new PrintWriter(new File(OUT, "sweeps.csv"), "UTF-8");
            csv.println("scene,group,slider,visible,q1,q2,q3,q4,ends,mean,noise");
            log = new PrintWriter(new File(OUT, "log.txt"), "UTF-8");
            work();
            say("DONE");
        } catch (Throwable t) {
            t.printStackTrace();
            t.printStackTrace(log);
            log.flush();
            try { png(grab(), "failed"); } catch (Throwable ignored) { }
        }
        csv.close();
        log.close();
        net.minecraftforge.fml.common.FMLCommonHandler.instance().exitJava(0, true);
    }

    private static void part(String name, Callable<Object> c) {
        if (!(" " + System.getProperty("shot.parts", "all") + " ").contains(" " + name + " ") && !"all".equals(System.getProperty("shot.parts", "all"))) return;
        long t = System.currentTimeMillis();
        try {
            c.call();
            say("part " + name + " ok " + (System.currentTimeMillis() - t) / 1000 + "s");
        } catch (Throwable e) {
            say("part " + name + " FAILED " + e);
            e.printStackTrace();
            e.printStackTrace(log);
            log.flush();
            try { png(grab(), "failed-" + name); } catch (Throwable ignored) { }
        }
    }

    private static void work() throws Exception {
        frames(20);
        mc.gameSettings.pauseOnLostFocus = false;
        mc.gameSettings.clouds = 0;
        mc.gameSettings.viewBobbing = false;
        mc.gameSettings.renderDistanceChunks = 3;
        mc.gameSettings.particleSetting = 2;
        mc.gameSettings.limitFramerate = 260;
        mc.gameSettings.enableVsync = false;
        say("renderer " + at(new Callable<String>() { public String call() { return GL11.glGetString(GL11.GL_RENDERER) + " / " + GL11.glGetString(GL11.GL_VERSION); } }));
        png(grab(), "start");
        mc.addScheduledTask(new Runnable() { public void run() {
            WorldSettings s = new WorldSettings(7L, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT);
            s.enableCommands();
            mc.launchIntegratedServer("shot", "shot", s);
        } });
        for (int i = 0; i < 600 && (mc.theWorld == null || mc.thePlayer == null || mc.currentScreen != null); i++) Thread.sleep(200L);
        if (mc.theWorld == null) throw new IllegalStateException("no world");
        Thread.sleep(3000L);
        final MinecraftServer server = mc.getIntegratedServer();
        final CountDownLatch built = new CountDownLatch(1);
        server.addScheduledTask(new Runnable() { public void run() {
            World w = server.worldServers[0];
            w.getGameRules().setOrCreateGameRule("doDaylightCycle", "false");
            w.getGameRules().setOrCreateGameRule("doMobSpawning", "false");
            w.setWorldTime(6000L);
            w.getWorldInfo().setRaining(false);
            w.setBlockState(new BlockPos(0, 5, 3), Blocks.stone.getDefaultState());
            w.setBlockState(new BlockPos(-3, 4, 5), Blocks.chest.getDefaultState());
            w.setBlockState(new BlockPos(-5, 4, 6), Blocks.chest.getDefaultState());
            w.setBlockState(new BlockPos(-4, 4, 8), Blocks.ender_chest.getDefaultState());
            net.minecraft.block.state.IBlockState bed = Blocks.bed.getDefaultState().withProperty(BlockBed.FACING, EnumFacing.EAST);
            w.setBlockState(new BlockPos(4, 4, 7), bed.withProperty(BlockBed.PART, BlockBed.EnumPartType.FOOT), 2);
            w.setBlockState(new BlockPos(5, 4, 7), bed.withProperty(BlockBed.PART, BlockBed.EnumPartType.HEAD), 2);
            for (int i = 0; i < 2; i++) {
                EntityItem e = new EntityItem(w, 2.5 - i * 4.0, 4.2, 4.5, new ItemStack(Items.diamond, 5));
                e.motionX = e.motionZ = e.motionY = 0;
                e.setInfinitePickupDelay();
                w.spawnEntityInWorld(e);
            }
            built.countDown();
        } });
        built.await(60, TimeUnit.SECONDS);
        size(1280, 720, 2);
        final EntityOtherPlayerMP[] people = new EntityOtherPlayerMP[2];
        run(new Runnable() { public void run() { try {
            mc.thePlayer.inventory.mainInventory[0] = new ItemStack(Items.ender_pearl, 4);
            mc.thePlayer.inventory.currentItem = 0;
            people[0] = other("Opponent", -77, 2.6, 6.5);
            people[1] = other("Somebody", -78, -1.6, 7.5);
        } catch (Exception e) { throw new RuntimeException(e); } } });
        look(0.5, 4.0, 0.5, 0.0F, 0.0F);
        for (int i = 0; i < 10; i++) runTicks();
        png(grab(), "world");
        run(new Runnable() { public void run() { Clock.freeze(); ticks(false); } });
        // these show the frame rate or the clock, which would count as a change
        run(new Runnable() { public void run() {
            for (Class<?> c : new Class<?>[]{DynamicIsland.class, PlayTracker.class, Notifications.class}) m((Class<? extends Module>) c).setEnabled(false);
            set(m(HUD.class), "notifications", false);
            mc.ingameGUI.getChatGUI().clearChatMessages();
        } });
        final HUD hud = (HUD) m(HUD.class);
        final AtlasClickGui gui = at(new Callable<AtlasClickGui>() { public AtlasClickGui call() { return AtlasClickGui.getInstance(); } });

        for (int i = 0; i < 4; i++) {
            final int n = i;
            part("menu" + n, new Callable<Object>() { public Object call() throws Exception { menus(gui, n); return null; } });
        }
        part("motion", new Callable<Object>() { public Object call() throws Exception { motion(gui); return null; } });
        for (int i = 0; i < 3; i++) {
            final int n = i;
            part("hud" + n, new Callable<Object>() { public Object call() throws Exception { huds(hud, n); return null; } });
        }
        for (int i = 0; i < 3; i++) {
            final int n = i;
            part("world" + n, new Callable<Object>() { public Object call() throws Exception { groups(hud, n); return null; } });
        }
        for (final int n : new int[]{2, 3, 4, 0}) {
            part("text" + n, new Callable<Object>() { public Object call() throws Exception { texts(hud, gui, n); return null; } });
        }
    }

    private static void menus(final AtlasClickGui gui, int part) throws Exception {
        field(AtlasClickGui.class, "selected").set(gui, m(HUD.class));
        final ThemeStudio studio = new ThemeStudio(gui, null);
        for (final boolean light : new boolean[]{false, true}) {
            run(new Runnable() { public void run() {
                AtlasTheme t = theme();
                t.reset();
                t.mode.setValue(light ? 1 : 0);
                t.accent.setValue(8);
                t.tint.setValue(6);
                t.followCursor.setValue(false);
            } });
            for (int which = 0; which < 2; which++) {
                if ((light ? 2 : 0) + which != part) continue;
                screen(which == 0 ? gui : studio);
                String scene = (which == 0 ? "menu" : "themewindow") + (light ? "-light" : "");
                steps(20, 50);
                png(grab(), scene);
                for (Map.Entry<String, List<Property<?>>> g : theme().groups.entrySet()) {
                    if ("Motion".equals(g.getKey())) continue;
                    for (Property<?> p : g.getValue()) if (numeric(p) && theme().isLook(p)) sweep(scene, g.getKey(), p, MENU);
                }
                if (which == 1) {
                    for (int sec = 0; sec < 6; sec++) {
                        field(ThemeStudio.class, "section").set(studio, sec);
                        steps(20, 50);
                        png(grab(), scene + "-section" + sec);
                        float[] scroll = (float[]) field(ThemeStudio.class, "scroll").get(studio);
                        scroll[sec] = 9999.0F;
                        steps(20, 50);
                        png(grab(), scene + "-section" + sec + "-end");
                    }
                    field(ThemeStudio.class, "section").set(studio, 1);
                    steps(20, 50);
                }
                if (!light) {
                    for (final int style : new int[]{1, 2}) {
                        run(new Runnable() { public void run() { theme().selection.setValue(style); } });
                        sweep(scene, "Selection" + (style == 1 ? "Solid" : "Outline"), theme().selectionTint, MENU);
                    }
                    run(new Runnable() { public void run() { theme().selection.setValue(0); } });
                }
            }
        }
        screen(null);
    }

    private static void motion(final AtlasClickGui gui) throws Exception {
        size(1920, 1080, 2);
        final ThemeStudio wide = new ThemeStudio(gui, null);
        run(new Runnable() { public void run() { theme().reset(); theme().mode.setValue(0); theme().followCursor.setValue(false); theme().comets.setValue(false); } });
        for (int which = 0; which < 2; which++) {
            screen(which == 0 ? gui : wide);
            steps(20, 50);
            String scene = which == 0 ? "menu-wide" : "themewindow-wide";
            png(grab(), scene);
            sweep(scene, "Cosmos", theme().stars, MENU);
            sweep(scene, "Depth", theme().shadowSize, MENU);
        }
        size(1280, 720, 2);
        field(AtlasClickGui.class, "selected").set(gui, m(HUD.class));
        final ThemeStudio studio = new ThemeStudio(gui, null);
        run(new Runnable() { public void run() { theme().reset(); theme().mode.setValue(0); theme().followCursor.setValue(false); } });
        for (int which = 0; which < 2; which++) {
            final boolean menu = which == 0;
            screen(menu ? gui : studio);
            for (final Property<?> p : theme().groups.get("Motion")) {
                if (!numeric(p)) continue;
                for (final int frame : new int[]{3, 7}) {
                    sweep((menu ? "menu" : "themewindow") + "-moving" + frame, "Motion", p, new Scene() { public void settle() throws Exception {
                        // at rest on one row, then a jump to another, and a picture while things are on their way
                        run(new Runnable() { public void run() { jump(gui, studio, menu, 0); } });
                        steps(40, 50);
                        run(new Runnable() { public void run() { Clock.reset(); jump(gui, studio, menu, 1); } });
                        steps(frame, 16);
                    } });
                }
            }
        }
        screen(null);
    }

    private static void jump(AtlasClickGui gui, ThemeStudio studio, boolean menu, int to) {
        try {
            if (menu) {
                @SuppressWarnings("unchecked") List<String> c = new ArrayList<String>(((Map<String, ?>) field(AtlasClickGui.class, "byCategory").get(gui)).keySet());
                field(AtlasClickGui.class, "category").set(gui, c.get(to == 0 ? 0 : 3));
                theme().hintBar.setValue(true);
                theme().counts.setValue(to == 1);
            } else {
                field(ThemeStudio.class, "section").set(studio, to == 0 ? 1 : 4);
                theme().counts.setValue(to == 1);
            }
        } catch (Exception e) { throw new RuntimeException(e); }
    }

    private static void huds(final HUD hud, int part) throws Exception {
        screen(null);
        look(0.5, 4.0, 0.5, 180.0F, 15.0F);
        final Class<?>[] on = {BlockESP.class, HUD.class, Chams.class, ESP.class, NameTags.class, Tracers.class, FullBright.class, ChestESP.class, KeyStrokes.class, TargetHUD.class, Hotbar.class};
        run(new Runnable() { public void run() { try {
            theme().reset();
            for (Class<?> c : on) m((Class<? extends Module>) c).setEnabled(true);
            Method ed = atlas.ui.hud.HudLayout.class.getDeclaredMethod("setEditing", boolean.class);
            ed.setAccessible(true);
            ed.invoke(null, true);
            set(hud, "color", "ASTOLFO");
            set(hud, "offset-y", 20);
        } catch (Exception e) { throw new RuntimeException(e); } } });
        String[][] ctx = {{"jello-accent", "ATLAS", "JELLO", "y"}, {"jello", "ATLAS", "JELLO", "n"}, {"classic", "ATLAS", "CLASSIC", "n"},
                {"classic-accent", "ATLAS", "CLASSIC", "y"}, {"custom", "CUSTOM", "JELLO", "n"}, {"creida", "CREIDA", "JELLO", "n"}};
        int at = 0;
        for (final String[] c : ctx) {
            if (at++ / 2 != part) continue;
            run(new Runnable() { public void run() {
                set(hud, "interface", c[1]);
                set(hud, "hud-theme", c[2]);
                theme().accentEverywhere.setValue("y".equals(c[3]));
                if ("CUSTOM".equals(c[1])) {
                    set(hud, "list-color", "TRIPLE"); set(hud, "list-background", 1); set(hud, "list-corners", 1); set(hud, "list-bar", 1);
                    set(hud, "list-blur", true); set(hud, "list-glow", true); set(hud, "list-bg-opacity", 55);
                }
            } });
            for (int i = 0; i < 4; i++) runTicks();
            steps(20, 50);
            png(grab(), "hud-" + c[0]);
            List<String> names = new ArrayList<String>(Arrays.asList("color-speed", "color-saturation", "color-brightness", "color-dist"));
            names.addAll(Arrays.asList("CUSTOM".equals(c[1]) ? HUD.LIST_SETTINGS : new String[]{"background", "corner-radius", "padding", "blur-radius", "glow-alpha", "glow-radius"}));
            for (String n : names) {
                Property<?> p = prop(hud, n);
                if (!numeric(p)) continue;
                if (n.equals("list-anim-time")) continue;
                sweep("hud-" + c[0], "HUD", p, TICKED);
            }
            if (c[0].equals("jello-accent") || c[0].equals("custom")) {
                final Module style = m(HUDStyle.class);
                run(new Runnable() { public void run() { set(style, "outline", true); set(style, "shadow", 60); } });
                for (Property<?> p : ThemeFiles.propertiesOf(style)) if (numeric(p)) sweep("hud-" + c[0], "HUDStyle", p, TICKED);
                run(new Runnable() { public void run() { set(style, "outline", false); set(style, "shadow", 25); } });
            }
        }
        run(new Runnable() { public void run() { set(hud, "interface", "ATLAS"); set(hud, "hud-theme", "JELLO"); theme().reset(); } });
    }

    private static void groups(final HUD hud, int part) throws Exception {
        screen(null);
        look(0.5, 4.0, 0.5, 0.0F, 0.0F);
        final Class<?>[] on = {BlockESP.class, ESP.class, Tracers.class, ChestESP.class, BedESP.class, ItemESP.class, BlockOverlay.class, Trajectories.class, Chams.class, NameTags.class, Radar.class, Hotbar.class, TargetHUD.class, HUD.class};
        run(new Runnable() { public void run() {
            theme().reset();
            theme().accentEverywhere.setValue(false);
            for (Class<?> c : on) m((Class<? extends Module>) c).setEnabled(true);
            ((BedESP) m(BedESP.class)).outline.setValue(true); ((ItemESP) m(ItemESP.class)).outline.setValue(true);
            set(hud, "hud-theme", "CLASSIC"); set(hud, "interface", "ATLAS");
            m(Theme.class).setEnabled(true);
            set(m(Theme.class), "mode", "GRADIENT"); set(m(Theme.class), "color-1", 0x1040FF); ((TargetHUD) m(TargetHUD.class)).color.setValue(1); set(m(Theme.class), "color-2", 0xFF3010);
        } });
        for (int i = 0; i < 6; i++) runTicks();
        steps(10, 50);
        png(grab(), "world-esp");
        Class<?>[] types = {PlayerColors.class, TracerColors.class, BedColors.class, ChestColors.class, ItemColors.class, BlockColors.class, ProjectileColors.class,
                InterfaceColors.class, ChamsColors.class, NameTagColors.class, WidgetColors.class, TargetColors.class, Theme.class};
        int at = 0;
        for (Class<?> type : types) {
            if (at++ % 3 != part) continue;
            final Module g = m((Class<? extends Module>) type);
            run(new Runnable() { public void run() {
                if (g instanceof TargetColors) {
                    m(TargetOrbit.class).setEnabled(false); m(TargetESP.class).setEnabled(true);
                    for (Object o : mc.theWorld.playerEntities) if (o instanceof EntityOtherPlayerMP) { fake = (EntityOtherPlayerMP) o; break; }
                } else fake = null;
                g.setEnabled(true);
                set(g, "mode", "GRADIENT"); set(g, "color-1", 0x1040FF); set(g, "color-2", 0xFF3010); set(g, "breathe", true);
            } });
            steps(4, 50);
            png(grab(), "world-" + g.getName());
            for (Property<?> p : ThemeFiles.propertiesOf(g)) if (numeric(p)) sweep("world", g.getName(), p, STILL);
            run(new Runnable() { public void run() {
                set(g, "breathe", false);
                if (!(g instanceof Theme)) { set(g, "mode", "THEME"); }
            } });
        }
    }

    /** Stands in for the one being fought; read by Auras.target() in the test copy only. */
    public static volatile net.minecraft.entity.EntityLivingBase fake;

    private static void texts(final HUD hud, final AtlasClickGui gui, final int only) throws Exception {
        screen(null);
        look(0.5, 4.0, 0.5, 0.0F, -90.0F);
        final Class<?>[] on = {BlockESP.class, HUD.class, Chams.class, ESP.class, NameTags.class, Tracers.class, FullBright.class, ChestESP.class, TargetHUD.class, WaterMark.class};
        run(new Runnable() { public void run() { try {
            theme().reset();
            m(Hotbar.class).setEnabled(false); m(Radar.class).setEnabled(false); m(KeyStrokes.class).setEnabled(false);
            for (Class<?> c : on) m((Class<? extends Module>) c).setEnabled(true);
            Method ed = atlas.ui.hud.HudLayout.class.getDeclaredMethod("setEditing", boolean.class);
            ed.setAccessible(true);
            ed.invoke(null, true);
            set(hud, "interface", "ATLAS"); set(hud, "hud-theme", "JELLO"); set(hud, "offset-y", 60); set(hud, "offset-x", 4);
            set(m(WaterMark.class), "offset-x", 200);
        } catch (Exception e) { throw new RuntimeException(e); } } });
        for (final int g : new int[]{only}) {
            size(1920, 1080, g);
            for (final float s : new float[]{1.0F, 1.5F}) {
                run(new Runnable() { public void run() {
                    set(hud, "scale", s); set(m(TargetHUD.class), "scale", s == 1.0F ? 1.0F : 2.0F); set(m(TargetHUD.class), "text-size", s == 1.0F ? 100 : 160);
                    set(m(WaterMark.class), "scale", s == 1.0F ? 1.0F : 2.0F);
                } });
                for (int i = 0; i < 3; i++) runTicks();
                steps(20, 50);
                png(grab(), "text/hud-gui" + g + "-x" + s);
            }
            run(new Runnable() { public void run() { set(hud, "interface", "CUSTOM"); } });
            for (int i = 0; i < 4; i++) runTicks();
            steps(10, 50);
            png(grab(), "text/customlist-gui" + g);
            run(new Runnable() { public void run() { set(hud, "interface", "CREIDA"); } });
            for (int i = 0; i < 4; i++) runTicks();
            steps(10, 50);
            png(grab(), "text/creida-gui" + g);
            run(new Runnable() { public void run() { set(hud, "interface", "ATLAS"); } });
            for (int fonts = 0; fonts < 7; fonts++) {
                if (g != 4) continue;
                final int f = fonts;
                run(new Runnable() { public void run() { set(hud, "font-mode", f); } });
                for (int i = 0; i < 4; i++) runTicks();
                steps(10, 50);
                png(grab(), "text/font" + f + "-gui4", 0, 0, 1100, 1080);
            }
            run(new Runnable() { public void run() { set(hud, "font-mode", 6); } });
            screen(gui);
            for (final int ts : new int[]{90, 100, 115}) {
                run(new Runnable() { public void run() { theme().textSize.setValue(ts); } });
                steps(20, 50);
                png(grab(), "text/menu-gui" + g + "-text" + ts);
            }
            final ThemeStudio st = new ThemeStudio(gui, null);
            screen(st);
            steps(20, 50);
            png(grab(), "text/themewindow-gui" + g + "-text115");
            run(new Runnable() { public void run() { theme().textSize.setValue(100); } });
            screen(null);
            for (final String style : new String[]{"chart", "glass"}) {
                mc.addScheduledTask(new Runnable() { public void run() { atlas.ui.look.Looks.choose(style); } });
                frames(4);
                for (int i = 0; i < 3; i++) runTicks();
                steps(30, 50);
                png(grab(), "text/look-" + style + "-gui" + g + "-x1.5");
            }
            mc.addScheduledTask(new Runnable() { public void run() { atlas.ui.look.Looks.choose("previous"); } });
            frames(4);
        }
        look(0.5, 4.0, 0.5, 0.0F, 0.0F);
        if (only != 2 && only != 0) return;
        for (final int g : new int[]{only}) {
            size(1920, 1080, g);
            for (final int mode : new int[]{0, 1}) {
                run(new Runnable() { public void run() { set(m(NameTags.class), "mode", mode); set(m(NameTags.class), mode == 0 ? "scale" : "raven-scale", 2.0F); m(Chams.class).setEnabled(false); m(ESP.class).setEnabled(false); m(Tracers.class).setEnabled(false); } });
                for (int i = 0; i < 3; i++) runTicks();
                steps(6, 50);
                png(grab(), "text/nametags" + mode + "-gui" + g);
            }
        }
    }
}
