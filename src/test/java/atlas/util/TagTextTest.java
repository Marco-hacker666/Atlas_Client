package atlas.util;

import atlas.enums.ChatColors;
import org.junit.Test;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.Random;

import static org.junit.Assert.assertEquals;

public class TagTextTest {
    private static final DecimalFormat healthFormatter = new DecimalFormat("0.0", new DecimalFormatSymbols(Locale.US));

    private static String old(String teamName, int distanceMode, double distance, int healthMode, float health, float absorption, Integer score) {
        String distanceText = "";
        switch (distanceMode) {
            case 1:
                distanceText = String.format("&7%dm&r ", (int) distance);
                break;
            case 2:
                distanceText = String.format("&a[&f%d&a]&r ", (int) distance);
        }
        String healText = "";
        switch (healthMode) {
            case 1:
                healText = String.format(" %d%s", (int) health, absorption > 0.0F ? String.format(" &6%d&r", (int) absorption) : "&r");
                break;
            case 2:
                healText = String.format(" %s%s", healthFormatter.format((double) health / 2.0),
                        absorption > 0.0F ? String.format(" &6%s&r", healthFormatter.format((double) absorption / 2.0)) : "&r");
                break;
            case 3:
                if (score != null) {
                    healText = String.format(" &e%d&r", score);
                }
        }
        return ChatColors.formatColor(String.format("%s&f%s&r%s", distanceText, teamName, healText));
    }

    @Test
    public void sameTextAsBeforeAlsoWhenItIsRemembered() {
        String[] names = {"Someone", "\u00a7cRed", "\u00a7a[G] Aa", "BB", "Aa", "50% off %d", "&cOdd", ""};
        float[] healths = {20.0F, 19.5F, 0.4F, 0.0F, -0.0F, 13.25F, 1024.0F, Float.NaN};
        float[] absorptions = {0.0F, -0.0F, 4.0F, 0.5F};
        Random random = new Random(3);
        for (int i = 0; i < 150000; i++) {
            String name = names[random.nextInt(names.length)];
            int distanceMode = random.nextInt(3), healthMode = random.nextInt(4);
            double distance = random.nextInt(3) + random.nextDouble();
            float health = healths[random.nextInt(healths.length)], absorption = absorptions[random.nextInt(absorptions.length)];
            Integer score = random.nextInt(3) == 0 ? null : Integer.valueOf(random.nextInt(3));
            assertEquals(old(name, distanceMode, distance, healthMode, health, absorption, score),
                    TagText.of(name, distanceMode, (int) distance, healthMode, health, absorption, score));
        }
    }
}
