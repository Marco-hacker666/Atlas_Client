package atlas.util;

public final class Allowance {
    private final long most;
    private final long every;

    private long credit;
    private long seen = Long.MIN_VALUE;

    public Allowance(int most, long every) {
        this.most = most * every;
        this.every = every;
        this.credit = this.most;
    }

    public boolean has(long now) {
        if (this.seen != Long.MIN_VALUE && now > this.seen) {
            this.credit = Math.min(this.most, this.credit + now - this.seen);
        }
        this.seen = now;
        return this.credit >= this.every;
    }

    public void take(long now) {
        if (this.has(now)) {
            this.credit -= this.every;
        }
    }
}
