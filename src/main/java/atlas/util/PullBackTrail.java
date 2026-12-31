package atlas.util;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class PullBackTrail {
    static final int KEEP = 1200;

    public static final int FRESH = 1;

    static final double SAME_PLACE = 0.6;

    static final long OLD_MS = 1000L;
    private static final double SAME_SPAWN = 0.1;

    private static final double SAME_SPAWN_UP = 1.5;
    private static final int BLOCKS = 2048;

    public enum Ground {
        AIR, MAP, OWN, FRESH
    }

    static final class Step {
        long at;
        double x;
        double y;
        double z;
        Ground ground;

        int age;
        String on;
        String said = "";
    }

    private final Deque<Step> steps = new ArrayDeque<Step>();

    private final Map<Long, Integer> placed = new LinkedHashMap<Long, Integer>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, Integer> eldest) {
            return this.size() > BLOCKS;
        }
    };

    private final List<double[]> spawns = new ArrayList<double[]>();
    private StringBuilder said = new StringBuilder();
    private int tick;

    public void clear() {
        this.steps.clear();
        this.placed.clear();
        this.spawns.clear();
        this.said = new StringBuilder();
    }

    public void placed(long block) {
        this.placed.put(block, this.tick);
    }

    public int age(long block) {
        Integer at = this.placed.get(block);
        return at == null ? -1 : this.tick - at;
    }

    public void say(String what) {
        this.said.append(this.said.length() > 0 ? ", " : "").append(what);
    }

    public void step(long now, double x, double y, double z, boolean ground, String on, int age) {
        Step step = new Step();
        step.at = now;
        step.x = x;
        step.y = y;
        step.z = z;
        step.age = age;
        step.on = on;
        if (ground && on == null) {
            Step left = this.lastGround();
            step.age = left == null || left.age < 0 ? -1 : left.age + 1;
            step.on = left == null ? null : left.on;
            age = step.age;
        }
        step.ground = !ground ? Ground.AIR : age < 0 ? Ground.MAP : age <= FRESH ? Ground.FRESH : Ground.OWN;
        step.said = this.said.toString();
        this.said = new StringBuilder();
        this.steps.addLast(step);
        while (this.steps.size() > KEEP) {
            this.steps.removeFirst();
        }
        this.tick++;
    }

    public void moved(double x, double y, double z, long now) {
        if (!this.isSpawn(x, y, z) && this.back(x, y, z, now, 0L).ago < 0L) {
            this.spawns.add(new double[]{x, y, z});
        }
    }

    private boolean isSpawn(double x, double y, double z) {
        for (double[] spawn : this.spawns) {
            if (Math.abs(spawn[0] - x) <= SAME_SPAWN && Math.abs(spawn[1] - y) <= SAME_SPAWN_UP && Math.abs(spawn[2] - z) <= SAME_SPAWN) {
                return true;
            }
        }
        return false;
    }

    public static final class Back {
        public final long ago;

        public final double off;

        public final int map;
        public final int own;
        public final int fresh;
        public final int air;

        public final String landing;

        Back(long ago, double off, int[] since, String landing) {
            this.ago = ago;
            this.off = off;
            this.map = since[Ground.MAP.ordinal()];
            this.own = since[Ground.OWN.ordinal()];
            this.fresh = since[Ground.FRESH.ordinal()];
            this.air = since[Ground.AIR.ordinal()];
            this.landing = landing;
        }

        @Override
        public String toString() {
            String place = this.ago < 0L ? "to no place of the last minute" : String.format("to where we were %.1f s before (%.1f off)"
                    + " | since then on the map %dt, on own blocks %dt, on new ones %dt, in the air %dt", this.ago / 1000.0, this.off,
                    this.map, this.own, this.fresh, this.air);
            return place + " | " + (this.landing == null ? "no landing in question" : "answers a landing on " + this.landing);
        }
    }

    public Back back(double x, double y, double z, long now, long ping) {
        Step best = null;
        double least = Double.MAX_VALUE;
        for (Iterator<Step> it = this.steps.descendingIterator(); it.hasNext(); ) {
            Step step = it.next();
            double off = Math.sqrt((step.x - x) * (step.x - x) + (step.y - y) * (step.y - y) + (step.z - z) * (step.z - z));
            if (off < least - 1.0E-6) {
                least = off;
                best = step;
            }
            if (off <= SAME_PLACE / 2.0) {
                break;
            }
        }
        int[] since = new int[Ground.values().length];
        boolean there = best != null && least <= SAME_PLACE;
        if (there) {
            for (Step step : this.steps) {
                if (step.at > best.at) {
                    since[step.ground.ordinal()]++;
                }
            }
        }
        return new Back(there ? now - best.at : -1L, least, since, this.landing(now - ping));
    }

    private String landing(long moment) {
        Step before = null;
        Step found = null;
        for (Step step : this.steps) {
            boolean landed = before != null && before.ground == Ground.AIR && step.ground != Ground.AIR;
            if (landed && Math.abs(step.at - moment) <= 150L
                    && (found == null || Math.abs(step.at - moment) < Math.abs(found.at - moment))) {
                found = step;
            }
            before = step;
        }
        return found == null ? null : found.on + (found.age < 0 ? " of the map" : " placed " + found.age + "t before");
    }

    private Step lastGround() {
        for (Iterator<Step> it = this.steps.descendingIterator(); it.hasNext(); ) {
            Step step = it.next();
            if (step.ground != Ground.AIR) {
                return step;
            }
        }
        return null;
    }

    public long offMap(long now) {
        for (Iterator<Step> it = this.steps.descendingIterator(); it.hasNext(); ) {
            Step step = it.next();
            if (step.ground == Ground.MAP) {
                return now - step.at;
            }
        }
        return this.steps.isEmpty() ? 0L : now - this.steps.peekFirst().at;
    }

    public boolean isFarBack(double x, double y, double z, long now) {
        if (this.isSpawn(x, y, z)) {
            return false;
        }
        Back back = this.back(x, y, z, now, 0L);
        return back.ago >= OLD_MS;
    }

    public List<String> lines(long since, long zero) {
        List<String> lines = new ArrayList<String>();
        for (Step step : this.steps) {
            if (step.at > since) {
                lines.add(String.format("%7.2f  %9.2f %6.2f %9.2f  %s%s%s", (step.at - zero) / 1000.0, step.x, step.y, step.z,
                        step.ground == Ground.AIR ? "air" : step.ground.name().toLowerCase(java.util.Locale.ROOT) + " " + step.on,
                        step.age < 0 || step.ground == Ground.AIR ? "" : " placed " + step.age + "t before",
                        step.said.isEmpty() ? "" : "  | " + step.said));
            }
        }
        return lines;
    }
}
