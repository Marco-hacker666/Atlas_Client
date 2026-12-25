package atlas.management;

public final class KnockbackModel {
    public enum Source { UNKNOWN, LINE, MIXED, LOOK }

    private static final int KEEP = 40;

    private static final double TELLING = 6.0;
    private static final double WIDEST = 90.0;
    private static final int ENOUGH = 6;

    private final double[] look = new double[KEEP];
    private final double[] push = new double[KEEP];
    private int told;
    private int nextTold;
    private final double[] across = new double[KEEP];
    private final double[] up = new double[KEEP];
    private int count;
    private int next;

    public synchronized void clear() {
        this.told = 0;
        this.nextTold = 0;
        this.count = 0;
        this.next = 0;
    }

    public synchronized void taken(double lookOff, double pushOff, double strength, double height) {
        if (telling(lookOff)) {
            this.told(lookOff, pushOff);
        }
        this.force(strength, height);
    }

    private void told(double lookOff, double pushOff) {
        this.look[this.nextTold] = lookOff;
        this.push[this.nextTold] = pushOff;
        this.nextTold = (this.nextTold + 1) % KEEP;
        this.told = Math.min(KEEP, this.told + 1);
    }

    private void force(double strength, double height) {
        this.across[this.next] = strength;
        this.up[this.next] = height;
        this.next = (this.next + 1) % KEEP;
        this.count = Math.min(KEEP, this.count + 1);
    }

    synchronized KnockbackMemory.Hits hits() {
        return new KnockbackMemory.Hits(oldestFirst(this.look, this.push, this.told, this.nextTold),
                oldestFirst(this.across, this.up, this.count, this.next));
    }

    private static double[][] oldestFirst(double[] a, double[] b, int count, int next) {
        double[][] out = new double[count][];
        for (int i = 0; i < count; i++) {
            int at = (next - count + i + KEEP) % KEEP;
            out[i] = new double[]{a[at], b[at]};
        }
        return out;
    }

    synchronized void restore(KnockbackMemory.Hits hits) {
        this.clear();
        for (double[] hit : hits.looks) {
            if (telling(hit[0])) {
                this.told(hit[0], hit[1]);
            }
        }
        for (double[] hit : hits.forces) {
            this.force(hit[0], hit[1]);
        }
    }

    public synchronized double[] slope() {
        double xx = 0.0;
        double xy = 0.0;
        int n = this.told;
        for (int i = 0; i < n; i++) {
            xx += this.look[i] * this.look[i];
            xy += this.look[i] * this.push[i];
        }
        if (n < 2) {
            return new double[]{Double.NaN, Double.NaN, n};
        }
        double slope = xy / xx;
        double rest = 0.0;
        for (int i = 0; i < n; i++) {
            double off = this.push[i] - slope * this.look[i];
            rest += off * off;
        }

        double spread = Math.max(4.0, Math.sqrt(rest / (n - 1)));
        return new double[]{slope, spread / Math.sqrt(xx), n};
    }

    private static boolean telling(double lookOff) {
        return Math.abs(lookOff) >= TELLING && Math.abs(lookOff) <= WIDEST;
    }

    public synchronized Source source() {
        double[] s = this.slope();
        if (s[2] < ENOUGH) {
            return Source.UNKNOWN;
        }
        double low = s[0] - 2.0 * s[1];
        double high = s[0] + 2.0 * s[1];
        if (high < 0.38) {
            return Source.LINE;
        }
        if (low > 0.72) {
            return Source.LOOK;
        }
        return low > 0.2 && high < 0.9 ? Source.MIXED : Source.UNKNOWN;
    }

    public synchronized boolean measured() {
        return this.count >= 3;
    }

    public synchronized double[] strength(boolean sprint) {
        if (!measured()) {
            return sprint ? new double[]{0.8, 0.38} : new double[]{0.6, 0.34};
        }
        Integer[] order = new Integer[this.count];
        for (int i = 0; i < this.count; i++) {
            order[i] = i;
        }
        java.util.Arrays.sort(order, (a, b) -> Double.compare(this.across[a], this.across[b]));
        int at = order[(int) ((this.count - 1) * (sprint ? 0.8 : 0.25))];
        return new double[]{this.across[at], this.up[at]};
    }
}
