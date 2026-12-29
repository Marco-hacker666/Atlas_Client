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

    public static String key(String address) {
        String plain = address == null ? "" : address.trim().toLowerCase(Locale.ROOT);
        return plain.isEmpty() ? "local" : Integer.toHexString(plain.hashCode());
    }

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

    public String note(Probe probe, Result result) {
        return result == Result.SKIPPED ? null : this.line(probe.name(), result.name());
    }

    public String moved(Probe probe) {
        return this.line(probe.name(), MOVED);
    }

    public boolean movedBefore(Probe probe) {
        return this.moved.contains(probe);
    }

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

    public String report() {
        return this.report;
    }

    public Map<Probe, Result> results() {
        return this.results;
    }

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
