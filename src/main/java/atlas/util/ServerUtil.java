package atlas.util;

import net.minecraft.client.Minecraft;
import net.minecraft.scoreboard.Score;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.scoreboard.Scoreboard;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.stream.Collectors;

public class ServerUtil {
    private static final Minecraft mc = Minecraft.getMinecraft();

    public static ArrayList<String> getScoreboardLines() {
        if (ServerUtil.mc.theWorld == null) {
            return new ArrayList<>();
        }
        Scoreboard scoreboard = ServerUtil.mc.theWorld.getScoreboard();
        if (scoreboard == null) {
            return new ArrayList<>();
        }
        ScoreObjective scoreObjective = scoreboard.getObjectiveInDisplaySlot(1);
        if (scoreObjective == null) {
            return new ArrayList<>();
        }
        return (ArrayList<String>) scoreboard.getSortedScores(scoreObjective).stream().map(score -> ScorePlayerTeam.formatPlayerName(scoreboard.getPlayersTeam(score.getPlayerName()), score.getPlayerName())).collect(Collectors.toList());
    }

    private static String firstScoreboardLine() {
        Scoreboard scoreboard = ServerUtil.mc.theWorld == null ? null : ServerUtil.mc.theWorld.getScoreboard();
        ScoreObjective scoreObjective = scoreboard == null ? null : scoreboard.getObjectiveInDisplaySlot(1);
        if (scoreObjective == null) {
            return null;
        }
        Iterator<Score> scores = scoreboard.getSortedScores(scoreObjective).iterator();
        if (!scores.hasNext()) {
            return null;
        }
        String name = scores.next().getPlayerName();
        return ScorePlayerTeam.formatPlayerName(scoreboard.getPlayersTeam(name), name);
    }

    public static boolean isHypixel() {
        String first = ServerUtil.firstScoreboardLine();
        if (first == null) return false;
        if (first.equals("§ewww.hypixel.ne🎂§et")) return true;
        return first.equals("§ewww.hypixel.ne§g§et");
    }

    public static boolean hasPlayerCountInfo() {
        for (String s : ServerUtil.getScoreboardLines()) {
            if (!s.matches(".*Players: §a\\d+/\\d+.*")) continue;
            return true;
        }
        return false;
    }
}
