package atlas.module.modules;

final class DelaySpread {
    private static final int WIDTH_MS = 10;
    private static final int BUCKETS = 100;

    static final int BEFORE = 5000;
    private static final int FORGET_AT = 10000;

    private static final double LEAST_SPREAD_MS = 25.0;

    private static final double FAR_MS = 90.0;

    private static final double SPREADS = 3.0;

    private static final double RECENT = 250.0;

    private static final double RECENT_MOST_MS = 40.0;

    private final double[] counts = new double[BUCKETS];
    private double size;
    private double recent;

    DelaySpread() {
        reset();
    }

    synchronized void reset() {
        java.util.Arrays.fill(this.counts, 0.0);
        this.counts[0] = BEFORE;
        this.size = BEFORE;
        this.recent = 0.0;
    }

    synchronized void answered(long lateMs) {
        long late = Math.max(0L, Math.min(lateMs, WIDTH_MS * BUCKETS - 1L));
        this.counts[(int) (late / WIDTH_MS)]++;
        this.recent += (late - this.recent) / RECENT;
        if (++this.size >= FORGET_AT) {
            for (int i = 0; i < BUCKETS; i++) {
                this.counts[i] /= 2.0;
            }
            this.size /= 2.0;
        }
    }

    synchronized int longest() {
        double mean = 0.0;
        for (int i = 0; i < BUCKETS; i++) {
            mean += this.counts[i] * i * WIDTH_MS;
        }
        mean /= this.size;
        double sum = 0.0;
        for (int i = 0; i < BUCKETS; i++) {
            double off = Math.min(FAR_MS, Math.abs(i * WIDTH_MS - mean));
            sum += this.counts[i] * off * off;
        }
        return (int) (mean + SPREADS * Math.max(LEAST_SPREAD_MS, Math.sqrt(sum / this.size)));
    }

    synchronized boolean tired() {
        return this.recent > RECENT_MOST_MS;
    }
}
