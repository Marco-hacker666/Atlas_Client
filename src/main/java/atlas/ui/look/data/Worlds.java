package atlas.ui.look.data;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiCreateWorld;
import net.minecraft.util.ChatAllowedCharacters;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraft.world.storage.ISaveFormat;
import net.minecraft.world.storage.SaveFormatComparator;
import net.minecraft.world.storage.WorldInfo;
import org.apache.commons.io.FileUtils;
import org.apache.commons.lang3.StringUtils;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Random;

public final class Worlds {
    public static final class Entry {
        public final String dir;
        public String name;
        public final long played;
        public final String date, mode;
        public final boolean cheats, hardcore, old;

        public volatile String size = "", seed = "";

        Entry(SaveFormatComparator s) {
            this.dir = s.getFileName();
            this.name = StringUtils.isBlank(s.getDisplayName()) ? s.getFileName() : Servers.clean(s.getDisplayName());
            this.played = s.getLastTimePlayed();
            this.date = this.played <= 0L ? "" : new SimpleDateFormat("yyyy-MM-dd HH:mm").format(new Date(this.played));
            this.hardcore = s.isHardcoreModeEnabled();
            this.cheats = s.getCheatsEnabled();
            this.old = s.requiresConversion();
            String m = s.getEnumGameType().getName();
            this.mode = this.hardcore ? "Hardcore" : m.isEmpty() ? "Unknown" : Character.toUpperCase(m.charAt(0)) + m.substring(1);
        }
    }

    public List<Entry> list = new ArrayList<Entry>();
    public String error = "";

    private static ISaveFormat saves() {
        return Minecraft.getMinecraft().getSaveLoader();
    }

    public void open() {
        List<Entry> now = new ArrayList<Entry>();
        this.error = "";
        try {
            List<SaveFormatComparator> found = new ArrayList<SaveFormatComparator>(saves().getSaveList());
            Collections.sort(found);
            for (SaveFormatComparator s : found) {
                now.add(new Entry(s));
            }
        } catch (Exception e) {
            this.error = "The worlds could not be read: " + e.getMessage();
        }
        this.list = now;
        final List<Entry> measure = now;
        atlas.ui.look.gfx.Pics.later(() -> {
            for (Entry e : measure) {
                File dir = folder(e.dir);
                e.size = size(FileUtils.sizeOfDirectory(dir));
                WorldInfo info = saves().getWorldInfo(e.dir);
                if (info != null) {
                    e.seed = String.valueOf(info.getSeed());
                }
            }
        });
    }

    private static File folder(String dir) {
        return new File(new File(Minecraft.getMinecraft().mcDataDir, "saves"), dir);
    }

    private static String size(long bytes) {
        long mb = bytes / 1048576L;
        return mb >= 1024L ? String.format("%.1f GB", mb / 1024.0) : Math.max(1L, mb) + " MB";
    }

    public void rename(Entry e, String name) {
        saves().renameWorld(e.dir, name);
        e.name = name;
    }

    public void remove(Entry e) {
        ISaveFormat s = saves();
        s.flushCache();
        s.deleteWorldDirectory(e.dir);
        this.open();
    }

    public void copy(Entry e, java.util.function.Consumer<String> done) {
        final String to = GuiCreateWorld.getUncollidingSaveDirName(saves(), e.dir + "-copy");
        final Minecraft mc = Minecraft.getMinecraft();
        final String name = e.name + " copy";
        atlas.ui.look.gfx.Pics.later(() -> {
            String error = null;
            try {
                FileUtils.copyDirectory(folder(e.dir), folder(to), f -> !f.getName().equals("session.lock"));
            } catch (Exception x) {
                error = String.valueOf(x.getMessage());
            }
            final String result = error;
            mc.addScheduledTask(() -> {
                if (result == null) {
                    saves().renameWorld(to, name);
                    this.open();
                }
                done.accept(result);
            });
        });
    }

    public static final class Plan {
        public String name = "New World", seed = "", generator = "";
        public int mode, type;
        public boolean structures = true, cheats, bonus;

        public static final String[] MODES = {"Survival", "Hardcore", "Creative", "Adventure"};

        public static List<WorldType> types() {
            List<WorldType> out = new ArrayList<WorldType>();
            for (WorldType t : WorldType.worldTypes) {
                if (t != null && t.getCanBeCreated() && t != WorldType.DEBUG_WORLD) {
                    out.add(t);
                }
            }
            return out;
        }

        public static String[] typeNames() {
            List<String> out = new ArrayList<String>();
            for (WorldType t : types()) {
                out.add(net.minecraft.client.resources.I18n.format(t.getTranslateName()));
            }
            return out.toArray(new String[0]);
        }
    }

    public static void create(Plan p) {
        Minecraft mc = Minecraft.getMinecraft();
        String dir = p.name.trim();
        for (char c : ChatAllowedCharacters.allowedCharactersArray) {
            dir = dir.replace(c, '_');
        }
        dir = GuiCreateWorld.getUncollidingSaveDirName(saves(), StringUtils.isEmpty(dir) ? "World" : dir);
        long seed = new Random().nextLong();
        String s = p.seed.trim();
        if (!s.isEmpty()) {
            try {
                long v = Long.parseLong(s);
                if (v != 0L) {
                    seed = v;
                }
            } catch (NumberFormatException e) {
                seed = s.hashCode();
            }
        }
        boolean hard = p.mode == 1;
        WorldSettings.GameType type = p.mode == 2 ? WorldSettings.GameType.CREATIVE : p.mode == 3 ? WorldSettings.GameType.ADVENTURE : WorldSettings.GameType.SURVIVAL;
        List<WorldType> types = Plan.types();
        WorldType wt = types.get(Math.min(p.type, types.size() - 1));
        wt.onGUICreateWorldPress();
        WorldSettings w = new WorldSettings(seed, type, p.structures, hard, wt);
        w.setWorldName(p.generator);
        if (p.bonus && !hard) {
            w.enableBonusChest();
        }
        if (p.cheats && !hard) {
            w.enableCommands();
        }
        mc.launchIntegratedServer(dir, p.name.trim(), w);
    }
}
