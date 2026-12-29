package atlas.util;

public final class Allowance {
    private final int most;
    private final long every;
    private double left;
    private long seen = Long.MIN_VALUE;

    public Allowance(int most, long every) {
        this.most = most;
        this.every = every;
        this.left = most;
    }

    public boolean has(long now) {
        if (this.seen != Long.MIN_VALUE && now > this.seen) {
            this.left = Math.min(this.most, this.left + (now - this.seen) / (double) this.every);
        }
        this.seen = now;
        return this.left >= 1.0;
    }

    public void take(long now) {
        if (this.has(now)) {
            this.left -= 1.0;
        }
    }
}
