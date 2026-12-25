package atlas.module.modules;

import java.util.ArrayDeque;

final class TurnTrust {
    private static final int TURNED = 20;
    private static final int PLAIN = 40;

    private static final int ENOUGH = 8;

    private static final double PRIOR = 8.0;
    private static final double CHANCE = 0.05;

    private final ArrayDeque<Boolean> turned = new ArrayDeque<Boolean>();
    private final ArrayDeque<Boolean> plain = new ArrayDeque<Boolean>();

    void clear() {
        this.turned.clear();
        this.plain.clear();
    }

    void hit(boolean turnedAway, boolean landed) {
        ArrayDeque<Boolean> of = turnedAway ? this.turned : this.plain;
        of.addLast(landed);
        if (of.size() > (turnedAway ? TURNED : PLAIN)) {
            of.removeFirst();
        }
    }

    private static int landed(ArrayDeque<Boolean> hits) {
        int n = 0;
        for (boolean hit : hits) {
            n += hit ? 1 : 0;
        }
        return n;
    }

    boolean dropped() {
        int n = this.turned.size();
        if (n < ENOUGH) {
            return false;
        }
        double usual = (landed(this.plain) + PRIOR / 2.0) / (this.plain.size() + PRIOR);

        double term = Math.pow(1.0 - usual, n);
        double chance = term;
        for (int k = 1; k <= landed(this.turned); k++) {
            term *= (n - k + 1.0) / k * usual / (1.0 - usual);
            chance += term;
        }
        return chance < CHANCE;
    }

    @Override
    public String toString() {
        return landed(this.turned) + " of " + this.turned.size() + " turned hits landed, " + landed(this.plain) + " of "
                + this.plain.size() + " plain ones";
    }
}
