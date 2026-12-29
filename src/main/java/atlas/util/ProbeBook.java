package atlas.util;

import java.util.EnumMap;
import java.util.Map;

/** What a server lets pass: one small odd movement for each situation in which some anticheat has looked away. */
public final class ProbeBook {
    public enum Probe {
        // what is put back makes some servers stricter for a while, so the likely ones come first; the blocks of the last two stay
        JUMP("ordinary jump", true),
        PUT_BACK("after a put-back", false),
        HOVER("stop in the air", false),
        SAVED_TIME("saved time", false),
        LATE_STEP("far step while nothing is answered", false),
        SLOW_FALL("slow fall", false),
        AIR_JUMP("jump in the air", false),
        FAR_STEP("far step", true),
        HIGH_STEP("high step", true),
        LADDER("out of a ladder", false),
        ROOF("out from under a roof", false);

        public final String title;
        /** Only there to show that the server answers as it should. */
        public final boolean control;

        Probe(String title, boolean control) {
            this.title = title;
            this.control = control;
        }
    }

    public enum Result { PASSED, BACK, SKIPPED }

    private final Map<Probe, Result> results = new EnumMap<Probe, Result>(Probe.class);

    public void clear() {
        this.results.clear();
    }

    public void note(Probe probe, Result result) {
        this.results.put(probe, result);
    }

    public Result of(Probe probe) {
        return this.results.get(probe);
    }

    /** The one after it, or null. */
    public static Probe after(Probe probe) {
        int next = probe == null ? 0 : probe.ordinal() + 1;
        return next < Probe.values().length ? Probe.values()[next] : null;
    }

    /** Whether something passed that does not pass without its situation: a single step is compared with the same one on plain ground. */
    public boolean opening(Probe probe) {
        if (probe.control || this.of(probe) != Result.PASSED) {
            return false;
        }
        Probe compare = probe == Probe.LADDER ? Probe.HIGH_STEP : probe == Probe.LATE_STEP ? Probe.FAR_STEP : null;
        return compare == null || this.of(compare) == Result.BACK;
    }

    /** One line to pass on: the number of each probe and + (passed), - (put back) or ? (left out). */
    public String line() {
        StringBuilder line = new StringBuilder();
        for (Probe probe : Probe.values()) {
            Result result = this.of(probe);
            line.append(line.length() == 0 ? "" : " ").append(probe.ordinal() + 1)
                    .append(result == Result.PASSED ? "+" : result == Result.BACK ? "-" : "?");
        }
        return line.toString();
    }

    /** What can be said about the server from the controls, or null if they came out as they should. */
    public String doubt() {
        if (this.of(Probe.JUMP) == Result.BACK) {
            return "even an ordinary jump was put back: the line or the place is no good, try again";
        }
        if (this.of(Probe.FAR_STEP) == Result.PASSED && this.of(Probe.HIGH_STEP) == Result.PASSED) {
            return "single steps pass anyway: this server forgives one, or does not look at all";
        }
        if (this.of(Probe.PUT_BACK) == Result.PASSED && this.of(Probe.SLOW_FALL) == Result.PASSED && this.of(Probe.AIR_JUMP) == Result.PASSED) {
            return "it counts first and puts back later: short moves pass, longer ones may not";
        }
        return null;
    }
}
