package atlas.util;

import atlas.util.ProbeBook.Probe;
import atlas.util.ProbeBook.Result;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * What the probe has found out about one server so far, so that it can go on after it was interrupted. It is kept as lines that are only
 * ever added to a file, and the last one about a probe counts: nothing is lost if the game closes in between.
 */
public final class ProbeProgress {
    private static final String AGAIN = "AGAIN";
    private static final String MOVED = "MOVED";
    private static final String REPORT = "REPORT";

    private final String server;
    private final Map<Probe, Result> results = new EnumMap<Probe, Result>(Probe.class);
    private final Set<Probe> moved = EnumSet.noneOf(Probe.class);
    private String report;

    public ProbeProgress(String server) {
        this.server = server;
    }

    public String server() {
        return this.server;
    }

    /** Tells servers apart without writing down where somebody plays. */
    public static String key(String address) {
        String plain = address == null ? "" : address.trim().toLowerCase(Locale.ROOT);
        return plain.isEmpty() ? "local" : Integer.toHexString(plain.hashCode());
    }

    /** A line of the file; those of other servers or of another version are passed over. */
    public void read(String line) {
        String[] parts = line.trim().split(" ");
        if (parts.length != 3 || !parts[0].equals(this.server)) {
            return;
        }
        if (parts[1].equals(REPORT)) {
            this.report = parts[2];
            return;
        }
        Probe probe = null;
        for (Probe each : Probe.values()) {
            probe = each.name().equals(parts[1]) ? each : probe;
        }
        if (probe == null) {
            return;
        }
        if (parts[2].equals(AGAIN)) {
            this.results.remove(probe);
            this.moved.remove(probe);
        } else if (parts[2].equals(MOVED)) {
            this.moved.add(probe);
        } else {
            for (Result result : Result.values()) {
                if (result.name().equals(parts[2])) {
                    this.results.put(probe, result);
                }
            }
        }
    }

    private String line(String about, String what) {
        String line = this.server + " " + about + " " + what;
        this.read(line);
        return line;
    }

    /** @return the line to keep, or null: what he had no item or no room for is tried again next time */
    public String note(Probe probe, Result result) {
        return result == Result.SKIPPED ? null : this.line(probe.name(), result.name());
    }

    /** He was in another world while this one ran. Once can be chance. @return the line to keep */
    public String moved(Probe probe) {
        return this.line(probe.name(), MOVED);
    }

    public boolean movedBefore(Probe probe) {
        return this.moved.contains(probe);
    }

    /** Forgets these. @param unfinished also that he was taken to another world during one without a result @return the lines to keep */
    public List<String> again(List<Probe> probes, boolean unfinished) {
        List<String> lines = new ArrayList<String>();
        for (Probe probe : probes) {
            if (this.results.containsKey(probe) || unfinished && this.moved.contains(probe)) {
                lines.add(this.line(probe.name(), AGAIN));
            }
        }
        return lines;
    }

    public String report(String name) {
        return this.line(REPORT, name);
    }

    /** The file all of it is written to, or null if there is none yet. */
    public String report() {
        return this.report;
    }

    public Map<Probe, Result> results() {
        return this.results;
    }

    /** Those that have no result yet, in the same order. */
    public List<Probe> left(List<Probe> plan) {
        List<Probe> left = new ArrayList<Probe>();
        for (Probe probe : plan) {
            if (!this.results.containsKey(probe)) {
                left.add(probe);
            }
        }
        return left;
    }
}
