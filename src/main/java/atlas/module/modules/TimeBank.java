package atlas.module.modules;

final class TimeBank {
    static final double TICK_MS = 50.0;

    static final int MOST = 10;

    private static final double SLACK_MS = 5.0;
    private static final int STRIKES = 2;
    private static final int CLEAN_USES = 30;

    private double savedMs;
    private long last;
    private boolean started;
    private int allowed = MOST;
    private int strikes;
    private int cleanUses;
    private int used;
    private long usedAt = Long.MIN_VALUE / 2;

    void tick(long nowMs, int pingMs) {
        if (!this.started) {
            this.started = true;
            this.last = nowMs;
            this.savedMs = 0.0;
            return;
        }

        this.savedMs = Math.max(0.0, this.savedMs + (nowMs - this.last) - TICK_MS);
        this.savedMs = Math.min(this.savedMs, room(pingMs) * TICK_MS);
        this.last = nowMs;
    }

    static int room(int pingMs) {
        return Math.max(1, Math.min(MOST, 1 + Math.max(0, pingMs) / (int) TICK_MS));
    }

    int ticks() {
        return Math.min(this.allowed, (int) Math.floor((this.savedMs + SLACK_MS) / TICK_MS));
    }

    int most(int pingMs) {
        return Math.min(this.allowed, room(pingMs));
    }

    void use(int ticks, long nowMs) {
        this.used = ticks;
        this.usedAt = nowMs;
        if (++this.cleanUses >= CLEAN_USES) {
            this.cleanUses = 0;
            this.strikes = 0;
        }
    }

    boolean pulledBack(long nowMs, int pingMs) {
        this.savedMs = 0.0;
        this.cleanUses = 0;
        if (this.used <= 0 || nowMs - this.usedAt > Math.max(0, pingMs) + 300L) {
            return false;
        }
        int size = this.used;
        this.used = 0;
        if (++this.strikes < STRIKES) {
            return false;
        }
        this.strikes = 0;
        this.allowed = Math.max(0, Math.min(this.allowed, size - 1));
        return true;
    }

    void restart() {
        this.started = false;
        this.savedMs = 0.0;
        this.used = 0;
    }

    void forget() {
        restart();
        this.allowed = MOST;
        this.strikes = 0;
        this.cleanUses = 0;
    }
}
