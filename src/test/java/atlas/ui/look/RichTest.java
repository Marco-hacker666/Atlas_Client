package atlas.ui.look;

import atlas.ui.look.gfx.Fonts;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.Assert.assertEquals;

public class RichTest {
    private static final String CODES = "0123456789abcdef";

    private static List<String> old(String s) {
        List<String> out = new ArrayList<String>();
        int tone = -1;
        boolean bold = false, under = false, strike = false;
        int from = 0;
        for (int i = 0; i <= s.length(); i++) {
            boolean code = i == s.length() || s.charAt(i) == '\u00a7';
            if (!code) {
                continue;
            }
            if (i > from) {
                out.add(s.substring(from, i) + '|' + tone + '|' + bold + '|' + under + '|' + strike);
            }
            if (i + 1 >= s.length()) {
                break;
            }
            char k = Character.toLowerCase(s.charAt(++i));
            from = i + 1;
            int n = CODES.indexOf(k);
            if (n >= 0 || k == 'r') {
                tone = n < 0 ? -1 : tone(n);
                bold = under = strike = false;
            } else if (k == 'l') {
                bold = true;
            } else if (k == 'n') {
                under = true;
            } else if (k == 'm') {
                strike = true;
            }
        }
        return out;
    }

    private static int tone(int i) {
        int b = (i >> 3 & 1) * 85, r = (i >> 2 & 1) * 170 + b, g = (i >> 1 & 1) * 170 + b, l = (i & 1) * 170 + b;
        return (i == 6 ? r + 85 : r) << 16 | g << 8 | l;
    }

    private static String random(Random random) {
        String pieces = "\u00a7\u00a7\u00a7\u00a7rRlLnNmMkoO0123456789abcdefABCz WAT";
        StringBuilder text = new StringBuilder();
        for (int i = random.nextInt(12); i > 0; i--) {
            text.append(pieces.charAt(random.nextInt(pieces.length())));
        }
        return text.toString();
    }

    @Test
    public void theRunsOfALineAreTheSame() {
        Random random = new Random(11);
        for (int i = 0; i < 200000; i++) {
            String text = random(random);
            List<String> now = new ArrayList<String>();
            for (Rich.Run r : Rich.runs(text)) {
                now.add(r.text + '|' + r.tone + '|' + r.bold + '|' + r.under + '|' + r.strike);
            }
            assertEquals(text, old(text), now);
        }
    }

    @Test
    public void aRememberedWidthIsTheMeasuredOne() {
        Fonts.Face plain = Fonts.face("Inter-Medium.ttf"), strong = Fonts.face("Inter-SemiBold.ttf");
        float[] sizes = {8.0F, 9.0F, 11.0F};
        Random random = new Random(12);
        for (int i = 0; i < 100000; i++) {
            String text = random(random);
            float z = sizes[random.nextInt(sizes.length)];
            Fonts.Face b = random.nextBoolean() ? strong : plain;
            assertEquals(text, Rich.measure(text, plain, b, z), Rich.width(text, plain, b, z), 0.0F);
            float w = 0.0F;
            for (int c = 0; c < text.length(); c++) {
                w += plain.advance(text.charAt(c));
            }
            assertEquals(text, text.isEmpty() ? 0.0F : (w + (text.length() - 1) * 0.3F) * z, Fonts.width(plain, text, z, 0.3F), 0.0F);
        }
    }
}
