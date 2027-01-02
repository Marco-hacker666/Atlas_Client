package atlas.util;

import org.apache.commons.lang3.StringUtils;
import org.junit.Test;

import java.util.Random;
import java.util.regex.Pattern;

import static org.junit.Assert.assertEquals;

public class CodeTextTest {
    private static final Pattern TRAILING_CODE = Pattern.compile("\u00a7\\S$");
    private static final Pattern RESET_CODE = Pattern.compile("(?i)\u00a7r");
    private static final Pattern ANY_CODE = Pattern.compile("(?i)\u00a7[0-9A-FK-OR]");
    private static final String PIECES = "\u00a7\u00a7\u00a7\u00a7rRrRfFaAkKlozZ09 \t\n\r\u0085\u2028\u00a0\u3000ab\u4e2d\ud83c\udf82\u007f\u212a";

    private static String oldPlainEnd(String text) {
        text = TRAILING_CODE.matcher(text).replaceAll("");
        return RESET_CODE.matcher(text).replaceAll("\u00a7f").trim();
    }

    private static boolean oldBlank(String text) {
        return StringUtils.isBlank(ANY_CODE.matcher(text).replaceAll(""));
    }

    private static String random(Random random) {
        StringBuilder out = new StringBuilder();
        for (int i = random.nextInt(9); i > 0; i--) {
            out.append(PIECES.charAt(random.nextInt(PIECES.length())));
        }
        return out.toString();
    }

    @Test
    public void sameAsTheExpressions() {
        Random random = new Random(7);
        for (int i = 0; i < 400000; i++) {
            String text = random(random);
            assertEquals(text, oldPlainEnd(text), CodeText.plainEnd(text));
            assertEquals(text, oldBlank(text), CodeText.blank(text));
        }
    }

    @Test
    public void aNameAsTheGameSendsIt() {
        assertEquals("\u00a7c[R] Someone", CodeText.plainEnd("\u00a7c[R] Someone\u00a7r"));
        assertEquals("\u00a77a\u00a7fb\u00a7f", CodeText.plainEnd("\u00a77a\u00a7rb\u00a7r\u00a7r"));
    }
}
