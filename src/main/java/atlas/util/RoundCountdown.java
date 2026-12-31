package atlas.util;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class RoundCountdown {
    private static final Pattern ONE_NUMBER = Pattern.compile("^(\\D*)(\\d{1,2})(\\D*)$");
    private static final Pattern BEGINNING = Pattern.compile("(?i)\\b(start|begin)");
    private static final Pattern LETTER = Pattern.compile("\\p{L}");

    private static final int FROM = 5;
    private static final long STEP_LEAST_MS = 500L;
    private static final long STEP_MOST_MS = 1600L;

    private static final long AFTER_MS = 2500L;

    private String line = "";
    private int number = -1;
    private long at;
    private long until;

    public void say(String text, long now) {
        Matcher m = ONE_NUMBER.matcher(text.trim());
        if (!m.matches()) {
            return;
        }
        String words = m.group(1) + "#" + m.group(3);
        if (LETTER.matcher(words).find() && !BEGINNING.matcher(words).find()) {
            return;
        }
        int next = Integer.parseInt(m.group(2));
        boolean step = words.equals(this.line) && next == this.number - 1
                && now - this.at >= STEP_LEAST_MS && now - this.at <= STEP_MOST_MS;
        this.line = words;
        this.number = next;
        this.at = now;
        if (step && next <= FROM) {
            this.until = now + next * 1000L + AFTER_MS;
        }
    }

    public boolean placing(long now) {
        return now < this.until;
    }
}
