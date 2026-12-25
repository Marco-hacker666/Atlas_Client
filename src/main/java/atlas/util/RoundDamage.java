package atlas.util;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class RoundDamage {
    public static final float CUT = 0.6F;

    static final float FINE = 0.8F;

    static final int CUT_HITS = 5;

    static final int WORTH = 5;

    private static final int BLOCKS = 3;

    private static final int SIZES = 5;
    private static final int SAME = 3;
    private static final float SAME_WITHIN = 0.04F;

    public static final int COUNTED = 1;
    public static final int IGNORED = -1;
    public static final int UNCLEAR = 0;

    private static final class Ours {
        long at;
        float dealt;
        float least;
        int hits;
        Map<String, Integer> done;
    }

    private static final class Size {
        long at;
        float factor;

        int usual;
        Map<String, Integer> done;
    }

    private final List<Ours> ours = new ArrayList<Ours>();
    private final List<String> enemies = new ArrayList<String>();
    private final Deque<Integer> blocks = new ArrayDeque<Integer>();
    private final Deque<Size> sizes = new ArrayDeque<Size>();
    private Map<String, Integer> atStart = Collections.emptyMap();
    private long first;
    private long last;
    private int taken;
    private int counted;
    private int ignored;
    private int raised;
    private float raisedSum;
    private int usual;

    private Size raisedFrom;

    public void ours(long at, String target, float dealt, int hits, float least, Map<String, Integer> done) {
        if (Float.isNaN(least) || least <= 0.0F || hits <= 0) {
            return;
        }
        this.begin(at, done);
        Ours hit = new Ours();
        hit.at = at;

        hit.dealt = Math.min(dealt, least * 1.5F + 1.0F);
        hit.least = least;
        hit.hits = hits;
        hit.done = done;
        this.ours.add(hit);
        this.enemy(target);
    }

    public void taken(long at, String from, float lost, float full, int block, Map<String, Integer> done) {
        this.begin(at, done);
        this.taken++;
        this.enemy(from);
        if (block != UNCLEAR) {
            this.blocks.addLast(block);
            while (this.blocks.size() > BLOCKS) {
                this.blocks.removeFirst();
            }
            if (block == COUNTED) {
                this.counted++;
            } else {
                this.ignored++;
            }
        }
        float factor = factor(lost, full);
        if (factor > 0.0F) {
            Size size = new Size();
            size.at = at;
            size.factor = factor;
            size.usual = this.usual;
            size.done = done;
            this.sizes.addLast(size);
            while (this.sizes.size() > SIZES) {
                this.sizes.removeFirst();
            }
            if (isRaised(factor)) {
                this.raised++;
                this.raisedSum += factor;
                if (this.raisedFrom == null) {
                    this.raisedFrom = this.run();
                }
            } else {
                this.usual++;
            }
        }
    }

    public long raisedAt() {
        return this.raisedFrom == null || this.raisedFrom.usual < 2 ? 0L : this.raisedFrom.at;
    }

    private void begin(long at, Map<String, Integer> done) {
        if (this.first == 0L) {
            this.first = at;
            this.atStart = done;
        }
        this.last = Math.max(this.last, at);
    }

    private void enemy(String name) {
        if (name != null && !this.enemies.contains(name)) {
            this.enemies.add(name);
        }
    }

    public long lastAt() {
        return this.last;
    }

    public static float factor(float lost, float full) {
        if (full <= 0.0F) {
            return 0.0F;
        }
        float times = lost / full;
        if (times >= 0.95F && times < 1.42F) {
            return times;
        }
        return times >= 1.425F && times < 2.13F ? times / 1.5F : 0.0F;
    }

    private static boolean isRaised(float factor) {
        return factor > 1.06F;
    }

    public static int block(String verdict, float factor, long up, long clear) {
        if (up < clear || up < 0L) {
            return UNCLEAR;
        }
        if ("REDUCED".equals(verdict)) {
            return COUNTED;
        }
        return "FULL".equals(verdict) || isRaised(factor) ? IGNORED : UNCLEAR;
    }

    public enum Word {
        CONFIRMS, NOTHING, AGAINST
    }

    public static final class Evidence {
        public final Word word;
        public final String text;

        Evidence(Word word, String text) {
            this.word = word;
            this.text = text;
        }
    }

    public Evidence evidence() {
        int no = 0;
        for (int block : this.blocks) {
            no += block == IGNORED ? 1 : 0;
        }
        int yes = this.blocks.size() - no;
        float times = this.common();
        StringBuilder text = new StringBuilder();
        if (no >= 2) {
            text.append(no).append(" of the last ").append(this.blocks.size()).append(" blocks did nothing");
        }
        if (times > 0.0F) {
            text.append(text.length() > 0 ? ", " : "").append(String.format("hits taken cost %.2f times as much", times));
        }
        if (text.length() > 0) {
            return new Evidence(Word.CONFIRMS, text.toString());
        }
        return yes >= 2 && no == 0 ? new Evidence(Word.AGAINST, "the last " + yes + " blocks worked")
                : new Evidence(Word.NOTHING, "");
    }

    private float common() {
        Size run = this.run();
        if (run == null) {
            return 0.0F;
        }
        int same = 0;
        float sum = 0.0F;
        for (Size size : this.sizes) {
            if (Math.abs(size.factor - run.factor) <= SAME_WITHIN) {
                same++;
                sum += size.factor;
            }
        }
        return sum / same;
    }

    private Size run() {
        for (Size first : this.sizes) {
            int same = 0;
            for (Size size : this.sizes) {
                same += isRaised(first.factor) && Math.abs(size.factor - first.factor) <= SAME_WITHIN ? 1 : 0;
            }
            if (same >= SAME) {
                return first;
            }
        }
        return null;
    }

    public static final class Summary {
        public final long from;
        public final long to;
        public final List<String> enemies;
        public final int hits;

        public final float share;
        public final float before;
        public final float since;

        public final long cutAt;
        public final int hitsBefore;
        public final int counted;
        public final int ignored;
        public final int taken;
        public final int raised;
        public final float raisedBy;

        public final long raisedAt;

        public final Map<String, Integer> doneBefore;
        public final Map<String, Integer> done;

        Summary(RoundDamage round, int split, Map<String, Integer> done) {
            this.from = round.first;
            this.to = round.last;
            this.enemies = new ArrayList<String>(round.enemies);
            int n = round.ours.size();
            this.hits = round.count(0, n);
            this.share = round.share(0, n);
            boolean cut = split >= 0;
            this.before = cut ? round.share(0, split) : this.share;
            this.since = cut ? round.share(split, n) : Float.NaN;
            this.cutAt = cut ? round.ours.get(split).at : 0L;
            this.hitsBefore = cut ? round.count(0, split) : 0;
            this.counted = round.counted;
            this.ignored = round.ignored;
            this.taken = round.taken;
            this.raised = round.raised;
            this.raisedBy = round.raised == 0 ? 1.0F : round.raisedSum / round.raised;
            this.raisedAt = round.raisedAt();
            boolean takenFirst = this.raisedAt != 0L && (!cut || this.raisedAt < this.cutAt);
            this.doneBefore = takenFirst ? minus(round.raisedFrom.done, round.atStart)
                    : cut ? minus(round.ours.get(split).done, round.atStart) : null;
            this.done = minus(done, round.atStart);
        }

        public boolean cut() {
            return this.cutAt != 0L;
        }
    }

    public Summary end(Map<String, Integer> done, float normal) {
        if (this.count(0, this.ours.size()) < WORTH && this.taken < WORTH) {
            return null;
        }
        return new Summary(this, this.split(normal), done);
    }

    public static float normal(List<Float> shares) {
        if (shares.size() < 5) {
            return 1.0F;
        }
        List<Float> sorted = new ArrayList<Float>(shares);
        Collections.sort(sorted);
        float middle = sorted.get(sorted.size() / 2);
        return middle >= FINE ? 1.0F : Math.max(0.2F, middle);
    }

    private int split(float normal) {
        int n = this.ours.size();
        int best = -1;
        double least = Double.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            float since = this.share(i, n);
            float before = this.share(0, i);
            if (this.count(i, n) < CUT_HITS || since > CUT * normal || since <= 0.0F || i > 0 && before < FINE * normal) {
                continue;
            }
            double off = this.off(0, i, before) + this.off(i, n, since);
            if (off < least) {
                least = off;
                best = i;
            }
        }
        return best;
    }

    private double off(int from, int to, float share) {
        double sum = 0.0;
        for (Ours hit : this.ours.subList(from, to)) {
            double by = hit.dealt / hit.least - share;
            sum += by * by * hit.hits;
        }
        return sum;
    }

    private int count(int from, int to) {
        int hits = 0;
        for (Ours hit : this.ours.subList(from, to)) {
            hits += hit.hits;
        }
        return hits;
    }

    private float share(int from, int to) {
        float dealt = 0.0F;
        float least = 0.0F;
        for (Ours hit : this.ours.subList(from, to)) {
            dealt += hit.dealt * hit.hits;
            least += hit.least * hit.hits;
        }
        return least <= 0.0F ? Float.NaN : dealt / least;
    }

    static Map<String, Integer> minus(Map<String, Integer> now, Map<String, Integer> then) {
        Map<String, Integer> left = new HashMap<String, Integer>();
        for (Map.Entry<String, Integer> entry : now.entrySet()) {
            Integer was = then.get(entry.getKey());
            int more = entry.getValue() - (was == null ? 0 : was);
            if (more > 0) {
                left.put(entry.getKey(), more);
            }
        }
        return left;
    }

    public static String list(Map<String, Integer> done, int most) {
        List<Map.Entry<String, Integer>> sorted = new ArrayList<Map.Entry<String, Integer>>(done.entrySet());
        Collections.sort(sorted, (a, b) -> a.getValue().equals(b.getValue())
                ? a.getKey().compareTo(b.getKey()) : b.getValue().compareTo(a.getValue()));
        StringBuilder text = new StringBuilder();
        for (Map.Entry<String, Integer> entry : sorted.subList(0, Math.min(most, sorted.size()))) {
            text.append(text.length() > 0 ? ", " : "").append(entry.getKey()).append(' ').append(entry.getValue());
        }
        return text.length() == 0 ? "nothing" : text.toString();
    }
}
