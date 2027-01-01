package atlas.util;

import java.util.regex.Pattern;

public final class CodeText {
    private static final char SECTION = '\u00a7';
    private static final Pattern TRAILING_CODE = Pattern.compile("\u00a7\\S$");

    private CodeText() {
    }

    public static String plainEnd(String text) {
        text = withoutLastCode(text);
        char[] out = null;
        for (int i = text.indexOf(SECTION); i >= 0 && i + 1 < text.length(); i = text.indexOf(SECTION, i + 1)) {
            char code = text.charAt(i + 1);
            if (code == 'r' || code == 'R') {
                if (out == null) {
                    out = text.toCharArray();
                }
                out[i + 1] = 'f';
            }
        }
        return (out == null ? text : new String(out)).trim();
    }

    public static boolean blank(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == SECTION && i + 1 < text.length() && "0123456789abcdefklmnorABCDEFKLMNOR".indexOf(text.charAt(i + 1)) >= 0) {
                i++;
            } else if (!Character.isWhitespace(c)) {
                return false;
            }
        }
        return true;
    }

    private static String withoutLastCode(String text) {
        int n = text.length();
        if (n < 2) {
            return text;
        }
        char last = text.charAt(n - 1);
        if (last > ' ' && last < 0x80) {
            return text.charAt(n - 2) == SECTION ? text.substring(0, n - 2) : text;
        }
        return TRAILING_CODE.matcher(text).replaceAll("");
    }
}
