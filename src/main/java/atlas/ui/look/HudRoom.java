package atlas.ui.look;

import atlas.module.Module;
import atlas.ui.hud.HudLayout;
import atlas.ui.hud.MobileHud;
import atlas.util.render.DeviceProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiNewChat;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.boss.BossStatus;
import net.minecraft.entity.player.EntityPlayer;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class HudRoom {
    static final float GAP = 4;
    private static final long GONE_MS = 250L, SHRINK_MS = 1500L;

    private static final List<String> ORDER = Arrays.asList("Hotbar", "WaterMark", "DynamicIsland", "HUD.list", "Scoreboard", "KeyStrokes", "LegitHUD.keys",
            "LegitHUD.info", "Radar", "Statistics", "PlayTracker", "InventoryHUD", "ArmorHUD", "FPScounter", "FKCounter", "BedwarUtils", "BedTracker", "MurderMystery",
            "PlayerList", "ClosestPlayerHUD", "HitCheck", "Humanization");
    private static final List<String> PASSING = Arrays.asList("TargetHUD", "FlagDetector", "EffectsHUD", "PotionHUD", "Notifications");

    private static final List<String> SILENT = Arrays.asList("PlayTracker", "HitCheck", "Humanization", "BedwarUtils", "MurderMystery");

    private static final List<String> FIXED = Arrays.asList("Hotbar");

    static final class Part {
        final String id;

        float l, t, r, b;

        float dx, dy, toX, toY;

        float in;
        boolean own, fixed, held, snap = true;
        long seen, wide;

        Part(String id) {
            this.id = id;
            this.fixed = FIXED.contains(id);
        }

        int rank() {
            int i = ORDER.indexOf(this.id), p = PASSING.indexOf(this.id);
            int k = i >= 0 ? i : p >= 0 ? 200 + p : 100;

            return k + (this.held ? -2000 : this.fixed ? -1000 : p < 0 && this.own ? -500 : 0);
        }
    }

    private static final Map<String, Part> PARTS = new LinkedHashMap<String, Part>();
    private static final Map<Object, String> OF = new IdentityHashMap<Object, String>();
    private static final Map<String, Boolean> TELLS = new HashMap<String, Boolean>();
    private static final List<float[]> FIXTURES = new ArrayList<float[]>();
    private static Module now;
    private static Part moved;
    private static float[] measured;
    private static FontRenderer kept;
    private static LookFont font;
    private static boolean changed, pushed;
    private static int visible;

    private HudRoom() {
    }

    static boolean apart() {
        return LookSettings.get().apart;
    }

    public static boolean enter(Object source) {
        if (!(source instanceof Module) || !((Module) source).isEnabled() || !LookHud.on()) {
            return false;
        }
        Module m = (Module) source;
        String id = OF.get(m);
        if (id == null) {
            OF.put(m, id = SILENT.contains(m.getName()) ? m.getName() : "");
        }
        now = m;
        measured = null;
        moved = id.isEmpty() ? null : PARTS.get(id);
        push(moved);
        if (!id.isEmpty()) {
            Minecraft mc = Minecraft.getMinecraft();
            if (font == null) {
                font = new LookFont(true);
            }
            kept = mc.fontRendererObj;
            mc.fontRendererObj = font;
        }
        return true;
    }

    public static void leave() {
        pop();
        if (kept != null) {
            Minecraft.getMinecraft().fontRendererObj = kept;
            kept = null;
        }
        String id = OF.get(now);
        if (measured != null && id != null && !id.isEmpty() && SILENT.contains(id)) {
            float x = moved == null ? 0 : moved.dx, y = moved == null ? 0 : moved.dy;
            seen(id, measured[0] - x - 3, measured[1] - y - 3, measured[2] - x + 3, measured[3] - y + 3, true);
        }
        now = null;
        moved = null;
        measured = null;
    }

    private static void push(Part p) {
        if (p != null && (p.dx != 0 || p.dy != 0 || p.in < 1)) {
            GlStateManager.pushMatrix();
            GlStateManager.translate(p.dx, p.dy + (1 - p.in) * 7, 0);
            pushed = true;
        }
    }

    private static void pop() {
        if (pushed) {
            GlStateManager.popMatrix();
            pushed = false;
        }
    }

    static float fade() {
        return moved == null ? 1 : moved.in;
    }

    public static void part(String id) {
        if (now != null) {
            pop();
            push(moved = PARTS.get(id));
        }
    }

    static float dx() {
        return moved == null ? 0 : moved.dx;
    }

    static float dy() {
        return moved == null ? 0 : moved.dy;
    }

    static void measure(float x, float y, float w, float h) {
        if (now == null || w <= 0) {
            return;
        }
        if (measured == null) {
            measured = new float[]{x, y, x + w, y + h};
        } else {
            measured[0] = Math.min(measured[0], x);
            measured[1] = Math.min(measured[1], y);
            measured[2] = Math.max(measured[2], x + w);
            measured[3] = Math.max(measured[3], y + h);
        }
    }

    public static float[] seen(String id, float x, float y, float w, float h, HudLayout.Mover mover) {
        if (!LookHud.on()) {
            return new float[2];
        }
        if (now != null) {
            String was = OF.get(now);
            if (was == null || was.isEmpty()) {
                OF.put(now, id);
            }
        }
        Boolean own = mover == null ? Boolean.FALSE : Boolean.valueOf(!mover.atDefault());
        Part p = seen(id, x, y, x + w, y + h, own);
        return new float[]{p.dx, p.dy};
    }

    static float[] board(float x, float y, float w, float h, boolean own) {
        Part p = seen("Scoreboard", x, y, x + w, y + h, own);
        return new float[]{p.dx, p.dy};
    }

    private static Part seen(String id, float l, float t, float r, float b, boolean own) {
        Part p = PARTS.get(id);
        long time = System.currentTimeMillis();
        if (p == null) {
            PARTS.put(id, p = new Part(id));
        }
        if (time - p.seen > GONE_MS) {
            p.snap = true;
            changed = true;
            p.wide = 0;
            p.in = 0;
        }
        p.seen = time;
        if (p.own != own) {
            p.own = own;
            changed = true;
        }
        if (Math.abs(p.l - l) + Math.abs(p.t - t) + Math.abs(p.r - r) + Math.abs(p.b - b) < 0.5F) {
            p.wide = 0;
            return p;
        }
        boolean within = l >= p.l - 0.5F && t >= p.t - 0.5F && r <= p.r + 0.5F && b <= p.b + 0.5F;
        if (within && !HudLayout.isEditing() && !p.snap) {
            if (p.wide == 0) {
                p.wide = time;
            }
            if (time - p.wide < SHRINK_MS) {
                return p;
            }
        }
        p.wide = 0;
        p.l = l;
        p.t = t;
        p.r = r;
        p.b = b;
        changed = true;
        return p;
    }

    static void frame(float sw, float sh, float dt, boolean still) {
        long time = System.currentTimeMillis();
        List<Part> here = new ArrayList<Part>();
        for (Part p : PARTS.values()) {
            if (time - p.seen <= GONE_MS) {
                here.add(p);
            }
        }
        List<float[]> fixtures = fixtures(sw, sh);
        boolean other = here.size() != visible || fixtures.size() != FIXTURES.size();
        for (int i = 0; !other && i < fixtures.size(); i++) {
            other = !Arrays.equals(fixtures.get(i), FIXTURES.get(i));
        }
        visible = here.size();
        if (changed || other) {
            changed = false;
            FIXTURES.clear();
            FIXTURES.addAll(fixtures);
            settle(here, FIXTURES, sw, sh, apart());
        }
        float k = still ? 1 : 1 - (float) Math.exp(-11 * dt);
        for (Part p : here) {
            p.in = still ? 1 : Math.min(1, p.in + dt / 0.22F);
            if (p.snap || Math.abs(p.toX - p.dx) + Math.abs(p.toY - p.dy) < 0.2F) {
                p.dx = p.toX;
                p.dy = p.toY;
                p.snap = false;
            } else {
                p.dx += (p.toX - p.dx) * k;
                p.dy += (p.toY - p.dy) * k;
            }
        }
    }

    public static void again() {
        changed = true;
    }

    private static List<float[]> fixtures(float sw, float sh) {
        Minecraft mc = Minecraft.getMinecraft();
        List<float[]> out = new ArrayList<float[]>();

        out.add(new float[]{sw / 2 - 91, sh - 60, sw / 2 + 91, sh});
        out.add(new float[]{sw / 2 - 12, sh / 2 - 12, sw / 2 + 12, sh / 2 + 12});
        if (BossStatus.bossName != null && BossStatus.statusBarTime > 0) {
            out.add(new float[]{sw / 2 - 92, 0, sw / 2 + 92, 19});
        }
        if (mc.gameSettings.chatVisibility != EntityPlayer.EnumChatVisibility.HIDDEN) {
            float x = atlas.module.modules.RenderFixes.getChatPlaceX(), y = atlas.module.modules.RenderFixes.getChatPlaceY();
            float w = GuiNewChat.calculateChatboxWidth(mc.gameSettings.chatWidth) + 6, h = GuiNewChat.calculateChatboxHeight(mc.gameSettings.chatHeightUnfocused);
            out.add(new float[]{x, sh - 28 - h + y, x + w, sh - 24 + y});
        }
        if (DeviceProfile.isMobile()) {
            for (float[] z : MobileHud.zones()) {
                out.add(new float[]{z[0] * sw, z[1] * sh, z[2] * sw, z[3] * sh});
            }
        }
        return out;
    }

    static void settle(List<Part> parts, List<float[]> fixtures, float sw, float sh, boolean apart) {
        List<Part> order = new ArrayList<Part>(parts);
        Collections.sort(order, (a, b) -> Integer.compare(a.rank(), b.rank()));
        List<float[]> taken = new ArrayList<float[]>(fixtures);
        for (Part p : order) {
            float w = p.r - p.l, h = p.b - p.t;
            float[] at = !apart || p.fixed || p.held ? null : place(p.l, p.t, w, h, p.toX, p.toY, taken, sw, sh);
            p.toX = at == null ? 0 : at[0] - p.l;
            p.toY = at == null ? 0 : at[1] - p.t;
            taken.add(new float[]{p.l + p.toX, p.t + p.toY, p.r + p.toX, p.b + p.toY});
        }
    }

    private static boolean free(float x, float y, float w, float h, List<float[]> taken, float gap) {
        for (float[] o : taken) {
            if (x < o[2] + gap && x + w > o[0] - gap && y < o[3] + gap && y + h > o[1] - gap) {
                return false;
            }
        }
        return true;
    }

    static float[] place(float x, float y, float w, float h, float wasX, float wasY, List<float[]> taken, float sw, float sh) {
        if (x >= -1 && y >= -1 && x + w <= sw + 1 && y + h <= sh + 1 && free(x, y, w, h, taken, 0)) {
            return null;
        }
        float cx = Math.max(0, Math.min(sw - w, x)), cy = Math.max(0, Math.min(sh - h, y));
        List<Float> xs = new ArrayList<Float>(), ys = new ArrayList<Float>();
        Collections.addAll(xs, cx, GAP, sw - w - GAP);
        Collections.addAll(ys, cy, GAP, sh - h - GAP);
        for (float[] o : taken) {
            Collections.addAll(xs, o[0] - w - GAP, o[2] + GAP);
            Collections.addAll(ys, o[1] - h - GAP, o[3] + GAP);
        }
        float[] best = null;
        float least = Float.MAX_VALUE;
        for (float nx : xs) {
            if (nx < 0 || nx + w > sw) {
                continue;
            }
            for (float ny : ys) {
                if (ny < 0 || ny + h > sh) {
                    continue;
                }
                float cost = Math.abs(nx - x) * 1.6F + Math.abs(ny - y) + (Math.abs(nx - x - wasX) + Math.abs(ny - y - wasY)) * 0.2F;
                if (cost < least && free(nx, ny, w, h, taken, GAP - 0.1F)) {
                    least = cost;
                    best = new float[]{nx, ny};
                }
            }
        }
        return best;
    }

    public static void hold(HudLayout.Element e) {
        Part p = PARTS.get(e.id);
        if (p == null || p.held || !LookHud.on() || System.currentTimeMillis() - p.seen > GONE_MS) {
            return;
        }
        int[] did = e.mover.moveBy(Math.round(p.dx), Math.round(p.dy));
        p.l += did[0];
        p.r += did[0];
        p.t += did[1];
        p.b += did[1];
        p.dx = p.dy = p.toX = p.toY = 0;
        p.held = true;
        changed = true;
    }

    public static void drop() {
        for (Part p : PARTS.values()) {
            p.held = false;
        }
        changed = true;
    }
}
