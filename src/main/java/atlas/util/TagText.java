package atlas.util;

import atlas.enums.ChatColors;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

public final class TagText {
    public static final int NONE = 0, POINTS = 1, HEARTS = 2, TAB = 3;
    private static final int PLAIN = 1, BRACKETS = 2;
    private static final DecimalFormat HALVES = new DecimalFormat("0.0", new DecimalFormatSymbols(Locale.US));

    private static final class Made {
        final String name, text;
        final int distanceMode, distance, healthMode, score;
        final int health, absorption;

        Made(String name, int distanceMode, int distance, int healthMode, int health, int absorption, int score, String text) {
            this.name = name;
            this.distanceMode = distanceMode;
            this.distance = distance;
            this.healthMode = healthMode;
            this.health = health;
            this.absorption = absorption;
            this.score = score;
            this.text = text;
        }
    }

    private static final Made[] MADE = new Made[512];

    private TagText() {
    }

    public static String of(String name, int distanceMode, int distance, int healthMode, float health, float absorption, Integer score) {
        boolean tab = healthMode == TAB && score != null, hp = healthMode == POINTS || healthMode == HEARTS;
        int mode = healthMode == TAB && !tab ? NONE : healthMode, points = tab ? score : 0;
        int away = distanceMode == PLAIN || distanceMode == BRACKETS ? distance : 0;
        int h = hp ? Float.floatToIntBits(health) : 0, a = hp ? Float.floatToIntBits(absorption) : 0;
        int at = name.hashCode();
        at = (at ^ at >>> 9 ^ at >>> 18) & MADE.length - 1;
        Made m = MADE[at];
        if (m == null || m.distance != away || m.health != h || m.absorption != a || m.score != points || m.distanceMode != distanceMode
                || m.healthMode != mode || !m.name.equals(name)) {
            MADE[at] = m = new Made(name, distanceMode, away, mode, h, a, points, make(name, distanceMode, distance, mode, health, absorption, points));
        }
        return m.text;
    }

    static String make(String name, int distanceMode, int distance, int healthMode, float health, float absorption, int score) {
        String distanceText = "";
        switch (distanceMode) {
            case PLAIN:
                distanceText = String.format("&7%dm&r ", distance);
                break;
            case BRACKETS:
                distanceText = String.format("&a[&f%d&a]&r ", distance);
        }
        String healText = "";
        switch (healthMode) {
            case POINTS:
                healText = String.format(" %d%s", (int) health, absorption > 0.0F ? String.format(" &6%d&r", (int) absorption) : "&r");
                break;
            case HEARTS:
                healText = String.format(
                        " %s%s",
                        HALVES.format((double) health / 2.0),
                        absorption > 0.0F ? String.format(" &6%s&r", HALVES.format((double) absorption / 2.0)) : "&r"
                );
                break;
            case TAB:
                healText = String.format(" &e%d&r", score);
        }
        return ChatColors.formatColor(String.format("%s&f%s&r%s", distanceText, name, healText));
    }
}
