package atlas.ui.look.data;

import net.minecraft.client.Minecraft;
import net.minecraft.network.play.client.C16PacketClientStatus;
import net.minecraft.stats.Achievement;
import net.minecraft.stats.AchievementList;
import net.minecraft.stats.StatBase;
import net.minecraft.stats.StatFileWriter;
import net.minecraft.stats.StatList;

import java.util.ArrayList;
import java.util.List;

public final class Records {
    public static final class Entry {
        public final String name, text, value;

        public final boolean done, open;

        Entry(String name, String text, String value, boolean done, boolean open) {
            this.name = name;
            this.text = text;
            this.value = value;
            this.done = done;
            this.open = open;
        }
    }

    private Records() {
    }

    public static void ask() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.getNetHandler() != null) {
            mc.getNetHandler().addToSendQueue(new C16PacketClientStatus(C16PacketClientStatus.EnumState.REQUEST_STATS));
        }
    }

    private static StatFileWriter file() {
        return Minecraft.getMinecraft().thePlayer.getStatFileWriter();
    }

    public static List<Entry> stats() {
        List<Entry> out = new ArrayList<Entry>();
        StatFileWriter f = file();
        for (Object o : StatList.generalStats) {
            StatBase s = (StatBase) o;
            out.add(new Entry(Servers.clean(s.getStatName().getUnformattedText()), "", s.format(f.readStat(s)), false, false));
        }
        java.util.Collections.sort(out, (a, b) -> a.name.compareToIgnoreCase(b.name));
        return out;
    }

    public static List<Entry> awards() {
        List<Entry> done = new ArrayList<Entry>(), next = new ArrayList<Entry>(), rest = new ArrayList<Entry>();
        StatFileWriter f = file();
        for (Object o : AchievementList.achievementList) {
            Achievement a = (Achievement) o;
            boolean has = f.hasAchievementUnlocked(a), can = f.canUnlockAchievement(a);
            String text = has || can ? Servers.clean(a.getDescription()) : "Requires " + (a.parentAchievement == null ? "another" : Servers.clean(a.parentAchievement.getStatName().getUnformattedText()));
            Entry e = new Entry(Servers.clean(a.getStatName().getUnformattedText()), text, has ? "Taken" : a.getSpecial() ? "Special" : "", has, can);
            (has ? done : can ? next : rest).add(e);
        }
        next.addAll(done);
        next.addAll(rest);
        return next;
    }
}
