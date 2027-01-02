package atlas.ui.look;

import atlas.event.EventTarget;
import atlas.event.types.Priority;
import atlas.events.Render2DEvent;
import atlas.management.NotificationManager;
import atlas.module.Module;
import atlas.module.modules.HUD;
import atlas.ui.hud.HudLayout;
import atlas.ui.look.gfx.Col;
import atlas.ui.look.gfx.Fonts;
import atlas.ui.look.gfx.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.scoreboard.Score;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class LookHud {
    private static final Minecraft MC = Minecraft.getMinecraft();
    private static final FloatBuffer MATRIX = BufferUtils.createFloatBuffer(16);
    private static Ui u;
    private static int factor = 2;

    @EventTarget(Priority.HIGHEST)
    public void frame(Render2DEvent event) {
        if (!on()) {
            SHOWN.clear();
            NOTES.clear();
            return;
        }
        if (u == null) {
            u = Looks.app().u.sibling();
        }
        ScaledResolution sr = new ScaledResolution(MC);
        factor = sr.getScaleFactor();
        u.still = LookSettings.get().still;
        u.fresh(System.nanoTime());
        frames++;
        inside = true;
        listen();
        HudRoom.frame(sr.getScaledWidth(), sr.getScaledHeight(), u.dt, u.still);
    }

    @EventTarget(Priority.LOWEST)
    public void rest(Render2DEvent event) {
        inside = false;
        if (u == null || SHOWN.isEmpty()) {
            return;
        }
        for (Iterator<Shown> it = SHOWN.values().iterator(); it.hasNext(); ) {
            Shown v = it.next();
            if (frames - v.frame <= (v.late ? 1 : 0)) {
                continue;
            }
            v.in = u.still ? 0 : v.in - u.dt / 0.2F;
            if (v.in <= 0 || !on()) {
                it.remove();
            } else {
                draw(v.x, v.y, v.s, v.part, v.in);
            }
        }
    }

    public static boolean on() {
        return Looks.hud() != null;
    }

    private static HudLook look() {
        return Looks.hud().hud();
    }

    private static boolean covered() {
        return MC.currentScreen instanceof LookScreen;
    }

    private interface Part {
        void draw(Ui u);
    }

    private static final class Shown {
        float x, y, s, in;
        long frame;

        boolean late;
        Part part;
    }

    private static final Map<String, Shown> SHOWN = new LinkedHashMap<String, Shown>();
    private static long frames;
    private static boolean inside;

    private static void at(String id, float x, float y, float s, Part part) {
        x += HudRoom.dx();
        y += HudRoom.dy();
        float in = 1;
        if (id != null && u != null) {
            Shown v = SHOWN.get(id);
            if (v == null) {
                SHOWN.put(id, v = new Shown());
            }
            v.x = x;
            v.y = y;
            v.s = s;
            v.part = part;
            v.frame = frames;
            v.late = !inside;
            v.in = in = u.still ? 1 : Math.min(1, v.in + u.dt / 0.22F);
        }
        draw(x, y, s, part, in);
    }

    private static void draw(float x, float y, float s, Part part, float in) {
        if (u == null) {
            return;
        }
        float f = factor, k = in * in * (3 - 2 * in);
        u.part(MC.displayWidth, MC.displayHeight, f * s, 0, 0, f * s, x * f, (y - (1 - k) * 7) * f);
        try {
            u.alpha(k);
            part.draw(u);
        } catch (RuntimeException e) {
            Looks.fail(e);
        } finally {
            u.end();
        }
    }

    private static final Map<Module, HudLook.Line> LINES = new IdentityHashMap<Module, HudLook.Line>();

    public interface Named {
        String name(Module m);

        String info(Module m);
    }

    public static float[] list(List<Module> modules, final Named named, final boolean right, final boolean low, float offX, float offY, final float s) {
        final HudLook look = look();
        if (u == null) {
            return null;
        }
        List<HudLook.Line> order = new ArrayList<HudLook.Line>();
        for (Module m : modules) {
            HudLook.Line l = LINES.get(m);
            if (l == null) {
                LINES.put(m, l = new HudLook.Line());
                l.at = -1;
            }
            l.name = named.name(m);
            l.info = named.info(m);
            l.wide = look.rowWidth(l);
            order.add(l);
        }
        Collections.sort(order, (a, b) -> Float.compare(b.wide, a.wide));
        final List<HudLook.Line> shown = new ArrayList<HudLook.Line>(order);
        float w = 0;
        float step = u.still ? 1 : 1 - (float) Math.exp(-13 * u.dt);
        for (int i = 0; i < order.size(); i++) {
            HudLook.Line l = order.get(i);
            l.at = l.at < 0 ? i : l.at + (i - l.at) * step;
            l.in += (1 - l.in) * step;
            w = Math.max(w, l.wide);
        }
        for (Iterator<Map.Entry<Module, HudLook.Line>> it = LINES.entrySet().iterator(); it.hasNext(); ) {
            HudLook.Line l = it.next().getValue();
            if (!order.contains(l)) {
                l.in -= l.in * step;
                if (l.in < 0.02F) {
                    it.remove();
                } else {
                    shown.add(l);
                }
            }
        }
        if (shown.isEmpty()) {
            return null;
        }

        final float lw = w > 0 ? w : listW, lh = Math.max(1, order.size()) * look.rowHeight();
        listW = lw;
        ScaledResolution sr = new ScaledResolution(MC);
        final float[] box = {right ? sr.getScaledWidth() - offX - (lw + 24) * s : offX, low ? sr.getScaledHeight() - offY - (lh + 13) * s : offY, (lw + 24) * s, (lh + 13) * s};
        at("list", box[0], box[1], s, q -> look.list(q, shown, lw + 24, lh + 13, right, low));
        return box;
    }

    private static float listW;

    private static final HudLook.Facts FACTS = new HudLook.Facts();

    private static HudLook.Facts facts() {
        FACTS.fps = Minecraft.getDebugFPS();
        FACTS.local = MC.isSingleplayer();
        FACTS.ping = 0;
        if (!FACTS.local && MC.getNetHandler() != null && MC.thePlayer != null) {
            NetworkPlayerInfo i = MC.getNetHandler().getPlayerInfo(MC.thePlayer.getUniqueID());
            FACTS.ping = i == null ? 0 : i.getResponseTime();
        }
        FACTS.server = FACTS.local || MC.getCurrentServerData() == null ? "" : MC.getCurrentServerData().serverIP;
        FACTS.user = MC.getSession().getUsername();
        FACTS.heading = MC.thePlayer == null ? 0 : ((MC.thePlayer.rotationYaw + 180) % 360 + 360) % 360;
        return FACTS;
    }

    private static final String CAME = " was toggled successfully", WENT = " was untoggled successfully";

    private static final List<App.Note> NOTES = new ArrayList<App.Note>();
    private static final Set<NotificationManager.NotificationEntry> TOLD = Collections.newSetFromMap(new IdentityHashMap<NotificationManager.NotificationEntry, Boolean>());
    private static final int MOST = 8;

    private static void listen() {
        if (atlas.Atlas.notificationManager == null) {
            return;
        }
        List<NotificationManager.NotificationEntry> now = atlas.Atlas.notificationManager.getActive();
        for (NotificationManager.NotificationEntry e : now) {
            if (TOLD.add(e) && !covered()) {
                tell(e);
            }
        }
        TOLD.retainAll(now);
        for (Iterator<App.Note> it = NOTES.iterator(); it.hasNext(); ) {
            App.Note n = it.next();
            if (n.age() > n.life + 700L) {
                it.remove();
            } else if (n.kind <= App.OFF && n.age() < n.life) {
                Module m = atlas.Atlas.moduleManager.getModule(n.text);
                n.kind = m == null ? n.kind : m.isEnabled() ? App.ON : App.OFF;
            }
        }
        while (NOTES.size() > MOST) {
            NOTES.remove(0);
        }
    }

    private static void tell(NotificationManager.NotificationEntry e) {
        String t = Servers(e.message);
        boolean came = t.endsWith(CAME), went = t.endsWith(WENT);
        int kind = came ? App.ON : went ? App.OFF : e.color == 0xFF0000 ? App.WARN : App.INFO;
        String text = came ? t.substring(0, t.length() - CAME.length()) : went ? t.substring(0, t.length() - WENT.length()) : t;
        for (int i = NOTES.size() - 1; i >= 0; i--) {
            App.Note n = NOTES.get(i);
            if (n.text.equals(text) && n.age() < n.life && (n.kind <= App.OFF) == (kind <= App.OFF)) {
                n.kind = kind;
                n.at = System.currentTimeMillis() - 400L;
                NOTES.remove(i);
                NOTES.add(n);
                return;
            }
        }
        App.Note n = new App.Note(text, kind, System.currentTimeMillis());
        n.life = e.durationMillis <= 0 ? 600000L : Math.max(900L, Math.min(9000L, e.durationMillis - 300L));
        NOTES.add(n);
    }

    private static List<App.Note> newest(int most) {
        if (covered()) {
            return new ArrayList<App.Note>();
        }
        return new ArrayList<App.Note>(NOTES.subList(Math.max(0, NOTES.size() - most), NOTES.size()));
    }

    private static boolean wanted() {
        Module own = atlas.Atlas.moduleManager.modules.get(atlas.module.modules.Notifications.class);
        HUD hud = (HUD) atlas.Atlas.moduleManager.modules.get(HUD.class);
        return own != null && own.isEnabled() || hud != null && hud.isEnabled() && hud.notifications.getValue();
    }

    private static int most() {
        atlas.module.modules.Notifications own = (atlas.module.modules.Notifications) atlas.Atlas.moduleManager.modules.get(atlas.module.modules.Notifications.class);
        return own == null ? 4 : own.maxNotifications.getValue();
    }

    private static String Servers(String s) {
        return atlas.ui.look.data.Servers.clean(s);
    }

    public static float[] notes(float offX, float offY, float s) {
        if (u == null || look().notesOnTop() && islanded()) {
            return null;
        }
        ScaledResolution sr = new ScaledResolution(MC);
        final List<App.Note> l = newest(most());
        boolean top = look().notesOnTop();
        float[] z = look().notesSize(Math.min(3, most()));
        float x = top ? sr.getScaledWidth() / 2.0F + offX : sr.getScaledWidth() - 8 + offX, y = top ? 8 + offY : sr.getScaledHeight() - 52 + offY;
        float[] room = {top ? x - z[0] * s / 2 : x - z[0] * s, top ? y : y - z[1] * s, z[0] * s, z[1] * s};
        if (!l.isEmpty()) {
            HudRoom.seen("Notifications", room[0], room[1], room[2], room[3], null);
        }
        HudRoom.part("Notifications");
        at(null, x, y, s, q -> look().notes(q, l));
        return room;
    }

    public static float[] island(float offX, float offY, float s) {
        final HudLook.Facts f = facts();
        float[] z = look().islandSize(f);
        ScaledResolution sr = new ScaledResolution(MC);
        float x = sr.getScaledWidth() / 2.0F + offX, y = 8 + offY;
        final List<App.Note> l = look().notesOnTop() && wanted() ? newest(most()) : new ArrayList<App.Note>();
        islandAt = System.currentTimeMillis();
        if (!covered()) {
            at("island", x, y, s, q -> look().island(q, f, l));
        }

        float w = z[0], h = z[1];
        if (look().notesOnTop() && wanted()) {
            float[] n = look().notesSize(1);
            w = Math.max(w, n[0]);
            h = Math.max(h, n[1]);
        }
        return new float[]{x - w * s / 2, y, w * s, h * s};
    }

    private static long islandAt;

    static boolean islanded() {
        return System.currentTimeMillis() - islandAt < 500L;
    }

    public static float[] mark(float offX, float offY, float s) {
        final HudLook.Facts f = facts();
        float[] z = look().markSize(f);
        at("mark", 4 + offX, 4 + offY, s, q -> look().mark(q, f));
        return new float[]{4 + offX, 4 + offY, z[0] * s, z[1] * s};
    }

    private static EntityLivingBase target;
    private static final HudLook.Target TARGET = new HudLook.Target();
    private static float wasHealth;

    public static float[] targetSize() {
        return look().targetSize();
    }

    public static boolean target(EntityLivingBase e, float health, float x, float y, float s, ResourceLocation skin) {
        if (u == null) {
            return false;
        }
        final HudLook.Target t = TARGET;
        if (e != null && e != target) {
            target = e;
            t.hurt = 0;
            wasHealth = health;
            u.forget("tgHp");
            u.forget("tgHp2");
            if (t.in < 0.2F) {
                u.forget("tgIn");
            }
        }
        if (target == null) {
            return false;
        }
        t.in = u.spring("tgIn", e == null ? 0 : 1, 260, 22, 0);
        if (e == null && t.in < 0.02F) {
            target = null;
            return false;
        }
        t.hurt = Math.max(0, t.hurt - u.dt * 3);
        if (e != null) {
            if (health < wasHealth - 0.01F) {
                t.hurt = 1;
            }
            wasHealth = health;
            t.name = Servers(atlas.util.TeamUtil.stripName(e));
            t.health = health;
            t.most = Math.max(1, e.getMaxHealth() + e.getAbsorptionAmount());
            t.own = MC.thePlayer.getHealth() + MC.thePlayer.getAbsorptionAmount();
            t.distance = MC.thePlayer.getDistanceToEntity(e);
            t.armor = e.getTotalArmorValue();
            double dx = e.posX - MC.thePlayer.posX, dz = e.posZ - MC.thePlayer.posZ;
            t.bearing = (float) ((Math.toDegrees(Math.atan2(dx, -dz)) + 360) % 360);
            t.skin = 0;
            if (skin != null) {
                MC.getTextureManager().bindTexture(skin);
                t.skin = MC.getTextureManager().getTexture(skin).getGlTextureId();
            }
        }
        at(null, x, y, s, q -> look().target(q, t));
        return true;
    }

    public static float[] keysSize(boolean space, boolean mouse) {
        return look().keysSize(space, mouse);
    }

    public static void keys(final HudLook.Keys k, float x, float y, float s) {
        at("keys", x, y, s, q -> look().keys(q, k));
    }

    public static float[] board(ScoreObjective objective, ScaledResolution sr, float offX, float offY, HudLayout.Mover mover) {
        if (u == null) {
            return null;
        }
        Scoreboard board = objective.getScoreboard();
        List<Score> scores = new ArrayList<Score>();
        for (Score s : board.getSortedScores(objective)) {
            if (s.getPlayerName() != null && !s.getPlayerName().startsWith("#")) {
                scores.add(s);
            }
        }
        if (scores.size() > 15) {
            scores = scores.subList(scores.size() - 15, scores.size());
        }
        if (scores.isEmpty()) {
            return null;
        }
        final List<String[]> lines = new ArrayList<String[]>();
        for (int i = scores.size() - 1; i >= 0; i--) {
            Score s = scores.get(i);
            ScorePlayerTeam team = board.getPlayersTeam(s.getPlayerName());
            lines.add(new String[]{ScorePlayerTeam.formatPlayerName(team, s.getPlayerName()), String.valueOf(s.getScorePoints())});
        }
        final String title = objective.getDisplayName();
        final float[] z = look().boardSize(title, lines);
        float[] own = boardPlace(z, sr);
        float dx = own[0], dy = own[1];
        float[] m = HudRoom.board(dx + offX, dy + offY, z[0], z[1], offX != 0 || offY != 0);
        HudLayout.reportGame("Scoreboard", "Scoreboard", dx + offX, dy + offY, z[0], z[1], m[0], m[1], mover);
        float x = dx + offX + m[0], y = dy + offY + m[1];
        if (!HudLayout.isEditing()) {
            x = HudLayout.inside(x, z[0], sr.getScaledWidth());
            y = HudLayout.inside(y, z[1], sr.getScaledHeight());
        }
        at("board", x, y, 1, q -> look().board(q, title, lines, z[0], z[1]));

        return new float[]{x, y, z[0], z[1], dx + m[0], dy + m[1]};
    }

    private static float[] boardPlace(float[] size, ScaledResolution sr) {
        return new float[]{sr.getScaledWidth() - size[0] - 6, sr.getScaledHeight() / 2.0F - size[1] / 2 + 10};
    }

    public static float[] emptyBoard(int rows, ScaledResolution sr) {
        if (!on() || u == null) {
            return null;
        }
        List<String[]> lines = new ArrayList<String[]>();
        for (int i = rows; i > 0; i--) {
            lines.add(new String[]{"Scoreboard line", String.valueOf(i)});
        }
        float[] size = look().boardSize("Scoreboard", lines), place = boardPlace(size, sr);
        return new float[]{place[0], place[1], size[0], size[1]};
    }

    public static void hotbar(final int chosen, float x, float y, final float w, final float h, float pivotX, float pivotY, float s, final boolean panel) {
        at("hotbar", pivotX + (x - pivotX) * s, pivotY + (y - pivotY) * s, s, q -> look().hotbar(q, chosen, w, h, panel));
    }

    private static void under() {
        MATRIX.clear();
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, MATRIX);
        float f = factor;
        u.part(MC.displayWidth, MC.displayHeight, f * MATRIX.get(0), f * MATRIX.get(1), f * MATRIX.get(4), f * MATRIX.get(5), f * MATRIX.get(12), f * MATRIX.get(13));
    }

    static int light(int c) {
        float seen = 0.3F * (c >> 16 & 255) + 0.59F * (c >> 8 & 255) + 0.11F * (c & 255);
        return seen >= 120 ? c : Col.mix(c, c | 0xFFFFFF, (120 - seen) / 150);
    }

    static int write(String t, float x, float y, int color, boolean shadow, Fonts.Face plain, Fonts.Face strong, float size) {
        if (u == null) {
            return (int) x;
        }
        under();
        try {
            u.alpha(HudRoom.fade());
            float end = Rich.draw(u, t, x, y + 4.0F, plain, strong, size, light(color), LookHud::light, shadow ? 0x7A060A12 : 0);
            HudRoom.measure(x * MATRIX.get(0) + MATRIX.get(12), y * MATRIX.get(5) + MATRIX.get(13), (end - x) * MATRIX.get(0), 9 * MATRIX.get(5));
            return (int) Math.ceil(end);
        } finally {
            u.end();
        }
    }

    public static void panel(final float x, final float y, final float x2, final float y2, final float r, final float fade) {
        if (u == null) {
            return;
        }
        under();
        HudRoom.measure(x * MATRIX.get(0) + MATRIX.get(12), y * MATRIX.get(5) + MATRIX.get(13), (x2 - x) * MATRIX.get(0), (y2 - y) * MATRIX.get(5));
        try {
            u.alpha(Col.clamp(fade) * HudRoom.fade());
            look().panel(u, x, y, x2 - x, y2 - y, r);
        } catch (RuntimeException e) {
            Looks.fail(e);
        } finally {
            u.end();
        }
    }

    static HudLayout.Mover mover(atlas.property.properties.IntProperty x, int sx, atlas.property.properties.IntProperty y, int sy) {
        return HudLayout.ints(x, sx, y, sy);
    }
}
