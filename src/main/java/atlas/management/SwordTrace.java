package atlas.management;

final class SwordTrace {
    private static final int KEEP = 32;

    static final long NEAR_MS = 700L;

    static final class Verdict {
        final boolean up;
        final long before;
        final long after;

        final long early;
        final long late;

        Verdict(boolean up, long before, long after, long early, long late) {
            this.up = up;
            this.before = before;
            this.after = after;
            this.early = early;
            this.late = late;
        }

        @Override
        public String toString() {
            if (this.up) {
                return "sword up " + this.before + " ms before it"
                        + (this.after < 0L ? ", still up" : ", down " + this.after + " ms after");
            }
            if (this.early < 0L && this.late < 0L) {
                return "no block near it";
            }
            if (this.late < 0L || this.early >= 0L && this.early <= this.late) {
                return "sword down " + this.early + " ms too early";
            }
            return "sword up " + this.late + " ms too late";
        }
    }

    private final long[] from = new long[KEEP];

    private final long[] to = new long[KEEP];
    private int count;

    synchronized void clear() {
        this.count = 0;
    }

    private boolean isUp() {
        return this.count > 0 && this.to[(this.count - 1) % KEEP] < 0L;
    }

    synchronized void up(long now) {
        if (!this.isUp()) {
            this.from[this.count % KEEP] = now;
            this.to[this.count % KEEP] = -1L;
            this.count++;
        }
    }

    synchronized void down(long now) {
        if (this.isUp()) {
            this.to[(this.count - 1) % KEEP] = now;
        }
    }

    synchronized Verdict at(long moment) {
        long early = -1L;
        long late = -1L;
        for (int i = Math.max(0, this.count - KEEP); i < this.count; i++) {
            long start = this.from[i % KEEP];
            long end = this.to[i % KEEP];
            if (start <= moment && (end < 0L || end > moment)) {
                return new Verdict(true, moment - start, end < 0L ? -1L : end - moment, -1L, -1L);
            }
            if (start > moment) {
                if (late < 0L && start - moment <= NEAR_MS) {
                    late = start - moment;
                }
            } else if (moment - end <= NEAR_MS) {
                early = moment - end;
            }
        }
        return new Verdict(false, -1L, -1L, early, late);
    }
}
