package atlas.util;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** What a server lets pass: one small odd thing for each situation in which some anticheat has looked away. */
public final class ProbeBook {
    public enum Group {
        MOVES("M"), CLOCK("C"), PACKETS("P"), BLOCKS("B");

        public final String letter;

        Group(String letter) {
            this.letter = letter;
        }
    }

    /** What is put back makes some servers stricter for a while, so the likely ones come first in their group; what leaves blocks behind comes last. */
    public enum Probe {
        JUMP(Group.MOVES, "ordinary jump", true),
        PUT_BACK(Group.MOVES, "after a put-back", false),
        SLOW_FALL(Group.MOVES, "slow fall", false),
        AIR_JUMP(Group.MOVES, "jump in the air", false),
        LOW_HOP(Group.MOVES, "low hop", false),
        FAST_FALL(Group.MOVES, "fast fall", false),
        AIR_TURN(Group.MOVES, "sharp turn in the air", false),
        TOO_FAST(Group.MOVES, "8 percent too fast", false),
        BACKWARDS(Group.MOVES, "sprint backwards", false),
        SNEAK_FAST(Group.MOVES, "sneak at full speed", false),
        USE_FAST(Group.MOVES, "use an item at full speed", false),
        GROUND_CLAIM(Group.MOVES, "claim ground in the air", false),
        FAR_STEP(Group.MOVES, "far step", true),
        HIGH_STEP(Group.MOVES, "high step", true),
        DRIFT(Group.MOVES, "drift", true),
        WATER(Group.MOVES, "out of water", false),
        LADDER(Group.MOVES, "out of a ladder", false),
        ONTO_BLOCK(Group.MOVES, "onto a block in one step", false),
        ROOF(Group.MOVES, "out from under a roof", false),

        // a clock that runs fast is paid for with silence, so nothing silent may come before it
        DRIFT_CLOCK(Group.CLOCK, "drift", true),
        CLOCK_10(Group.CLOCK, "clock 10 percent fast", false),
        CLOCK_50(Group.CLOCK, "clock 50 percent fast", false),
        KEPT_STEPS(Group.CLOCK, "1 s of steps at once", false),
        HOVER(Group.CLOCK, "stop in the air", false),
        SAVED_TIME(Group.CLOCK, "0.7 s saved", false),
        SAVED_LONG(Group.CLOCK, "1.8 s saved", false),
        QUIET_2(Group.CLOCK, "no answer for 2 s", false),
        LATE_DRIFT(Group.CLOCK, "drift while nothing is answered", false),
        LATE_JUMP(Group.CLOCK, "jump in the air while nothing is answered", false),
        QUIET_8(Group.CLOCK, "no answer for 8 s", false),

        FACTS(Group.PACKETS, "what the server sends", true),
        DRIFT_PACKETS(Group.PACKETS, "drift", true),
        STEER(Group.PACKETS, "drift with steering", false),
        FLY_CLAIM(Group.PACKETS, "drift with flying claimed", false),
        NOWHERE(Group.PACKETS, "drift with an empty place", false),
        WAKE(Group.PACKETS, "drift with getting out of bed", false),
        SPECTATE(Group.PACKETS, "drift with watching himself", false),
        RESPAWN(Group.PACKETS, "drift with asking for a respawn", false),
        INVENTORY(Group.PACKETS, "drift with the inventory open", false),
        SPRINTS(Group.PACKETS, "drift with sprint on and off", false),
        SAME_SLOT(Group.PACKETS, "drift with the same slot again", false),
        ALIVE(Group.PACKETS, "drift with a keep-alive nobody asked for", false),
        ANSWERS(Group.PACKETS, "drift with answers nobody asked for", false),
        ODD_ORDER(Group.PACKETS, "drift with two answers swapped", false),
        // some throw him out for this one
        EXTRA_STEPS(Group.PACKETS, "three empty steps in one tick", false),

        PLACE(Group.BLOCKS, "ordinary block", true),
        PLACE_NO_ARM(Group.BLOCKS, "block without the arm", false),
        PLACE_BLIND(Group.BLOCKS, "block without looking", false),
        PLACE_TWO(Group.BLOCKS, "two blocks in one tick", false),
        PLACE_AIR(Group.BLOCKS, "block in the air", false),
        BREAK_EARLY(Group.BLOCKS, "break a block early", false),
        BREAK_BLIND(Group.BLOCKS, "break a block without looking", false),
        GHOST(Group.BLOCKS, "stand on a refused block", false);

        public final Group group;
        public final String title;
        /** Only there to compare with, or to tell something. */
        public final boolean control;

        Probe(Group group, String title, boolean control) {
            this.group = group;
            this.title = title;
            this.control = control;
        }

        /** A letter for the group and the number in it. */
        public String key() {
            int number = 1;
            for (Probe before : values()) {
                if (before == this) {
                    break;
                }
                number += before.group == this.group ? 1 : 0;
            }
            return this.group.letter + number;
        }

        /** The same thing without its situation, or null if it needs no comparison. */
        public Probe compare() {
            switch (this) {
                case WATER:
                case LADDER:
                case ONTO_BLOCK:
                    return HIGH_STEP;
                case PUT_BACK:
                    return DRIFT;
                case LATE_DRIFT:
                    return DRIFT_CLOCK;
                case EXTRA_STEPS:
                    return null;
                default:
                    return this.group == Group.PACKETS && !this.control ? DRIFT_PACKETS : null;
            }
        }
    }

    public enum Result {
        PASSED("+", "&apassed"), BACK("-", "&cput back"), REFUSED("-", "&crefused"), KICKED("x", "&4thrown out"), SKIPPED("?", "&7left out");

        public final String sign;
        public final String words;

        Result(String sign, String words) {
            this.sign = sign;
            this.words = words;
        }
    }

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

    /** @param group null = all @param only the number in the group, 0 = all of them */
    public static List<Probe> plan(Group group, int only) {
        List<Probe> plan = new ArrayList<Probe>();
        for (Probe probe : Probe.values()) {
            if (group == null || probe.group == group) {
                if (only <= 0 || group == null || probe.key().equals(group.letter + only)) {
                    plan.add(probe);
                }
            }
        }
        // water runs over the place where the others stand, so it comes when they are done
        if (plan.size() > 1 && plan.remove(Probe.WATER)) {
            plan.add(Probe.WATER);
        }
        return plan;
    }

    /** Whether something passed that does not pass without its situation. Not compared yet counts as well. */
    public boolean opening(Probe probe) {
        if (probe.control || this.of(probe) != Result.PASSED) {
            return false;
        }
        Probe compare = probe.compare();
        return compare == null || this.of(compare) != Result.PASSED;
    }

    /** One line to pass on: the number of each probe and + passed, - put back or refused, x thrown out, ? left out. */
    public String line(Group group) {
        StringBuilder line = new StringBuilder(group.letter);
        for (Probe probe : Probe.values()) {
            if (probe.group == group && this.of(probe) != null) {
                line.append(' ').append(probe.key().substring(1)).append(this.of(probe).sign);
            }
        }
        return line.toString();
    }

    public boolean tried(Group group) {
        for (Probe probe : this.results.keySet()) {
            if (probe.group == group) {
                return true;
            }
        }
        return false;
    }

    private boolean passed(Probe probe) {
        return this.of(probe) == Result.PASSED;
    }

    /** What can be said about the server from the controls, or null if they came out as they should. */
    public String doubt() {
        if (this.of(Probe.JUMP) == Result.BACK) {
            return "even an ordinary jump was put back: the line or the place is no good, try again";
        }
        if (this.of(Probe.PLACE) == Result.REFUSED) {
            return "you may not place blocks here: the block probes say nothing";
        }
        if (this.passed(Probe.DRIFT) || this.passed(Probe.DRIFT_CLOCK) || this.passed(Probe.DRIFT_PACKETS)) {
            return "even the plain drift passed: this server counts first and puts back later, or does not look at all";
        }
        if (this.passed(Probe.FAR_STEP) || this.passed(Probe.SLOW_FALL) && this.passed(Probe.AIR_JUMP)) {
            return "it counts first and puts back later: short moves pass, longer ones may not";
        }
        return null;
    }
}
