package atlas.util;

import java.util.HashMap;
import java.util.Map;

public final class Swallowed {
    static final long AGAIN_MS = 60000L;
    private static final int PLACES = 256;
    private static final Map<String, long[]> SEEN = new HashMap<String, long[]>();

    private Swallowed() {
    }

    public static void note(String place, Throwable error) {
        String line = line(place, error, System.currentTimeMillis());
        if (line != null) {
            DiagNotes.note("error", line);
        }
    }

    static synchronized String line(String place, Throwable error, long now) {
        String kind = error.getClass().getSimpleName();
        String key = place + "|" + kind;
        long[] seen = SEEN.get(key);
        if (seen != null && now - seen[0] < AGAIN_MS) {
            seen[1]++;
            return null;
        }
        long more = seen == null ? 0L : seen[1];
        if (seen == null && SEEN.size() >= PLACES) {
            SEEN.clear();
        }
        SEEN.put(key, new long[]{now, 0L});
        return place + ": " + kind + where(error) + (more > 0L ? ", " + more + " more since the last time" : "");
    }

    private static String where(Throwable error) {
        StackTraceElement[] trace = error.getStackTrace();
        StackTraceElement ours = null;
        for (StackTraceElement each : trace) {
            if (each.getClassName().startsWith("atlas.")) {
                ours = each;
                break;
            }
        }
        StringBuilder where = new StringBuilder();
        if (trace.length > 0) {
            where.append(" in ").append(trace[0].getClassName()).append('.').append(trace[0].getMethodName());
        }
        if (ours != null) {
            where.append(" at ").append(ours.getFileName()).append(':').append(ours.getLineNumber());
        }
        return where.toString();
    }

    static synchronized void forget() {
        SEEN.clear();
    }
}
