package atlas.util;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public final class ProbeBook {
    public enum Group {
        MOVES("M"), CLOCK("C"), PACKETS("P"), BLOCKS("B"), IDEAS("I"), SWITCHES("S"), LIMITS("L"), PUSHES("K"), FOLLOW_UP("F");

        public final String letter;

        Group(String letter) {
            this.letter = letter;
        }
    }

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
        EXTRA_STEPS(Group.PACKETS, "three empty steps in one tick", false),

        PLACE(Group.BLOCKS, "ordinary block", true),
        PLACE_NO_ARM(Group.BLOCKS, "block without the arm", false),
        PLACE_BLIND(Group.BLOCKS, "block without looking", false),
        PLACE_TWO(Group.BLOCKS, "two blocks in one tick", false),
        PLACE_AIR(Group.BLOCKS, "block in the air", false),
        BREAK_EARLY(Group.BLOCKS, "break a block early", false),
        BREAK_BLIND(Group.BLOCKS, "break a block without looking", false),
        GHOST(Group.BLOCKS, "stand on a refused block", false),

        DRIFT_IDEAS(Group.IDEAS, "drift", true),
        SMALL_UP(Group.IDEAS, "once 0.1 more up", false),
        SMALL_AHEAD(Group.IDEAS, "once 0.1 more ahead", false),
        WEAK_6(Group.IDEAS, "gravity 6 percent weaker", false),
        WEAK_25(Group.IDEAS, "gravity 25 percent weaker", false),
        POTION_JUMP(Group.IDEAS, "jump as with a potion", false),
        POTION_RUN(Group.IDEAS, "run as with a potion", false),
        LOW_ROOF(Group.IDEAS, "hop as under a low roof", false),
        PULSE(Group.IDEAS, "a push every fifth tick", false),
        NO_CHUNK(Group.IDEAS, "fall as in a chunk that is not there", false),
        CLIMB(Group.IDEAS, "climb in the air as on a ladder", false),
        CREEP(Group.IDEAS, "level steps too small to be told", false),
        CREEP_FAST(Group.IDEAS, "three small steps in one tick", false),
        OUT_BACK(Group.IDEAS, "out and back in one tick", false),
        REST_STEP(Group.IDEAS, "a step after 2 s of rest in the air", false),
        SILENT_STEP(Group.IDEAS, "a step after 2 s of silence in the air", false),
        FORGOTTEN(Group.IDEAS, "a step whose beginning is forgotten", false),

        DRIFT_SWITCHES(Group.SWITCHES, "drift", true),
        USE_PLAIN(Group.SWITCHES, "use an item at full speed", true),
        USE_DIG(Group.SWITCHES, "... while beginning to dig", false),
        USE_SPRINTS(Group.SWITCHES, "... while switching sprint", false),
        USE_UNANSWERED(Group.SWITCHES, "... while no confirmation is answered", false),
        CLOCK_PLAIN(Group.SWITCHES, "clock 50 percent fast", true),
        CLOCK_UNANSWERED(Group.SWITCHES, "... while no confirmation is answered", false),
        CLOCK_PUT_BACK(Group.SWITCHES, "... after a put-back", false),
        DRIFT_SLOTS(Group.SWITCHES, "drift while changing the slot", false),
        DRIFT_DIG(Group.SWITCHES, "drift while beginning to dig", false),
        DRIFT_SNEAKS(Group.SWITCHES, "drift while switching sneak", false),
        DRIFT_UNANSWERED(Group.SWITCHES, "drift while no confirmation is answered", false),
        FAST_UNANSWERED(Group.SWITCHES, "8 percent too fast while no confirmation is answered", false),
        LONG_UNANSWERED(Group.SWITCHES, "ordinary hops for 8 s while no confirmation is answered", false),

        JUMP_44(Group.LIMITS, "jump 0.44", false),
        JUMP_48(Group.LIMITS, "jump 0.48", false),
        JUMP_52(Group.LIMITS, "jump 0.52", false),
        JUMP_56(Group.LIMITS, "jump 0.56", false),
        JUMP_60(Group.LIMITS, "jump 0.60", false),
        RUN_1(Group.LIMITS, "1 percent too fast", false),
        RUN_3(Group.LIMITS, "3 percent too fast", false),
        RUN_5(Group.LIMITS, "5 percent too fast", false),
        FALL_1(Group.LIMITS, "gravity 1 percent weaker", false),
        FALL_3(Group.LIMITS, "gravity 3 percent weaker", false),
        FALL_10(Group.LIMITS, "gravity 10 percent weaker", false),
        CLOCK_1(Group.LIMITS, "clock 1 percent fast", false),
        CLOCK_3(Group.LIMITS, "clock 3 percent fast", false),
        CLOCK_5(Group.LIMITS, "clock 5 percent fast", false),

        PUSH_TAKEN(Group.PUSHES, "own fireball, push taken at once", true),
        PUSH_LINE(Group.PUSHES, "... everything the server says 1.5 s late", false),
        PUSH_LATE(Group.PUSHES, "... push 1.5 s late, confirmations and keep-alives kept", false),
        PUSH_CONFIRMS(Group.PUSHES, "... push 1.5 s late, only confirmations kept", false),
        PUSH_LONG(Group.PUSHES, "... push 5 s late, confirmations and keep-alives kept", false),
        PUSH_NEVER(Group.PUSHES, "... push left out, confirmations and keep-alives kept 1.5 s", false),
        PUSH_PLAIN(Group.PUSHES, "... push left out, everything answered", true),
        PUSH_LATE_PLAIN(Group.PUSHES, "... push 1.5 s late, everything answered", true),

        CLOCK_FOLLOW(Group.FOLLOW_UP, "clock 50 percent fast", true),
        USE_LONG(Group.FOLLOW_UP, "use an item at full speed for 3 s", false),
        USE_EAT(Group.FOLLOW_UP, "eat at full speed until it is eaten", false),
        USE_RUN(Group.FOLLOW_UP, "use an item as fast as a runner", false),
        SAVED_TRIPLE(Group.FOLLOW_UP, "1.8 s saved, 3 times as fast", false),
        SAVED_3(Group.FOLLOW_UP, "3 s saved, twice as fast for 1.8 s", false),
        HOVER_3(Group.FOLLOW_UP, "stop in the air for 3 s", false),
        QUIET_DRIFT(Group.FOLLOW_UP, "drift after 1.5 s without an answer", false),
        QUIET_JUMP(Group.FOLLOW_UP, "jump in the air after 2 s without an answer", false),
        QUIET_JUMPS(Group.FOLLOW_UP, "3 jumps in the air after 1 s without an answer", false),
        SILENT_FLOAT(Group.FOLLOW_UP, "3 s to and fro in the air while no confirmation is answered", false),
        SILENT_PLACE(Group.FOLLOW_UP, "drift 11 blocks while no confirmation is answered, and place a block there", false);

        public final Group group;
        public final String title;
        public final boolean control;

        Probe(Group group, String title, boolean control) {
            this.group = group;
            this.title = title;
            this.control = control;
        }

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

        public boolean odd() {
            switch (this) {
                case STEER:
                case FLY_CLAIM:
                case NOWHERE:
                case WAKE:
                case SPECTATE:
                case RESPAWN:
                case SPRINTS:
                case SAME_SLOT:
                case ALIVE:
                case ANSWERS:
                case ODD_ORDER:
                case EXTRA_STEPS:
                case USE_DIG:
                case USE_SPRINTS:
                case DRIFT_DIG:
                case DRIFT_SNEAKS:
                case CREEP_FAST:
                case OUT_BACK:
                case FORGOTTEN:
                    return true;
                default:
                    return false;
            }
        }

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
                case CREEP:
                case CREEP_FAST:
                case REST_STEP:
                case SILENT_STEP:
                case FORGOTTEN:
                    return DRIFT_IDEAS;
                case USE_DIG:
                case USE_SPRINTS:
                case USE_UNANSWERED:
                    return USE_PLAIN;
                case CLOCK_UNANSWERED:
                case CLOCK_PUT_BACK:
                    return CLOCK_PLAIN;
                case SAVED_TRIPLE:
                case SAVED_3:
                    return CLOCK_FOLLOW;
                case DRIFT_SLOTS:
                case DRIFT_DIG:
                case DRIFT_SNEAKS:
                case DRIFT_UNANSWERED:
                    return DRIFT_SWITCHES;
                case PUSH_LINE:
                case PUSH_LATE:
                case PUSH_CONFIRMS:
                case PUSH_LONG:
                    return PUSH_LATE_PLAIN;
                case PUSH_NEVER:
                    return PUSH_PLAIN;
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

    public static List<Probe> plan(Group group, int only, boolean odd) {
        List<Probe> plan = new ArrayList<Probe>();
        for (Probe probe : Probe.values()) {
            if ((group == null || probe.group == group) && (odd || !probe.odd())) {
                if (only <= 0 || group == null || probe.key().equals(group.letter + only)) {
                    plan.add(probe);
                }
            }
        }
        if (plan.size() > 1 && plan.remove(Probe.WATER)) {
            plan.add(Probe.WATER);
        }
        return plan;
    }

    public boolean opening(Probe probe) {
        if (probe.control || this.of(probe) != Result.PASSED) {
            return false;
        }
        Probe compare = probe.compare();
        return compare == null || this.of(compare) != Result.PASSED;
    }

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

    public String doubt() {
        if (this.of(Probe.JUMP) == Result.BACK) {
            return "even an ordinary jump was put back: the line or the place is no good, try again";
        }
        if (this.of(Probe.PUSH_TAKEN) == Result.BACK) {
            return "even a push that was taken at once was put back: the line or the place is no good, try again";
        }
        if (this.of(Probe.PLACE) == Result.REFUSED) {
            return "you may not place blocks here: the block probes say nothing";
        }
        if (this.passed(Probe.DRIFT) || this.passed(Probe.DRIFT_CLOCK) || this.passed(Probe.DRIFT_PACKETS) || this.passed(Probe.DRIFT_IDEAS) || this.passed(Probe.DRIFT_SWITCHES)) {
            return "even the plain drift passed: this server counts first and puts back later, or does not look at all";
        }
        if (this.passed(Probe.FAR_STEP) || this.passed(Probe.SLOW_FALL) && this.passed(Probe.AIR_JUMP)) {
            return "it counts first and puts back later: short moves pass, longer ones may not";
        }
        if (this.passed(Probe.PUSH_LATE_PLAIN)) {
            return "even a push out of nowhere passed: this server counts first and puts back later, so the others say little";
        }
        return null;
    }
}
