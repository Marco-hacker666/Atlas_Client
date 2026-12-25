package atlas.module.modules;

final class HitWindow {
    static final int IMMUNE = 10;

    static final int LATE = 3;
    private static final int NEVER = -1000000;
    private static final int KEEP = 40;

    private final int[] sent = new int[KEEP];
    private int count;

    private int open = NEVER;

    private int guessed = NEVER;
    private int openBefore = NEVER;

    void clear() {
        this.count = 0;
        this.open = NEVER;
        this.guessed = NEVER;
        this.openBefore = NEVER;
    }

    void seed(int now, int hurtTime, int delay) {
        this.clear();
        if (hurtTime > 0) {
            this.open = now + hurtTime - delay;
        }
    }

    void tick(int now, int delay) {
        if (this.guessed != NEVER && now - this.guessed > delay + LATE) {
            this.open = this.openBefore;
            this.guessed = NEVER;
        }
    }

    int until(int now) {
        return this.open == NEVER ? NEVER : this.open - now;
    }

    void sent(int now) {
        if (this.count == KEEP) {
            System.arraycopy(this.sent, 1, this.sent, 0, KEEP - 1);
            this.count--;
        }
        this.sent[this.count++] = now;
        if (this.guessed == NEVER && now >= this.open) {
            this.guessed = now;
            this.openBefore = this.open;
            this.open = now + IMMUNE;
        }
    }

    int hurt(int now, int delay) {
        int from = this.guessed != NEVER ? this.openBefore : this.open;
        this.guessed = NEVER;

        int best = -1;
        for (int i = 0; i < this.count; i++) {
            int at = this.sent[i];

            if (at >= from - 1 && now - at <= delay + LATE + 1 && now - at >= Math.max(1, delay - LATE)
                    && (best < 0 || Math.abs(now - at - delay) < Math.abs(now - best - delay))) {
                best = at;
            }
        }
        if (best >= 0) {
            this.open = best + IMMUNE;
            return best;
        }
        this.open = now - delay + IMMUNE;
        return -1;
    }
}
