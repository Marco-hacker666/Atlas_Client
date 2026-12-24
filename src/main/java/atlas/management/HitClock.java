package atlas.management;

import java.util.Arrays;

final class HitClock {
    static final long PAUSE_MS = 550L;
    static final long MIN_MS = 10L;
    static final long MAX_MS = 700L;
    private static final int KEEP = 20;
    private static final long NEVER = Long.MIN_VALUE / 4;

    private int target = Integer.MIN_VALUE;
    private long lastAttack = NEVER;
    private long lastHurt = NEVER;

    private long first = NEVER;

    private final long[] delays = new long[KEEP];
    private int count;
    private int next;

    synchronized void clear() {
        this.forgetTarget();
        this.count = 0;
        this.next = 0;
    }

    synchronized void forgetTarget() {
        this.target = Integer.MIN_VALUE;
        this.lastAttack = NEVER;
        this.lastHurt = NEVER;
        this.first = NEVER;
    }

    synchronized void attack(int id, long now) {
        if (id != this.target) {
            this.forgetTarget();
            this.target = id;
        }
        if (now - this.lastAttack >= PAUSE_MS && now - this.lastHurt >= PAUSE_MS) {
            this.first = now;
        }
        this.lastAttack = now;
    }

    synchronized void hurt(int id, long now) {
        if (id != this.target) {
            return;
        }
        this.lastHurt = now;
        long delay = now - this.first;
        if (this.first != NEVER && delay >= MIN_MS && delay <= MAX_MS) {
            this.add(delay);
        }
        this.first = NEVER;
    }

    synchronized void add(long delay) {
        this.delays[this.next] = delay;
        this.next = (this.next + 1) % KEEP;
        this.count = Math.min(KEEP, this.count + 1);
    }

    synchronized long estimate() {
        if (this.count == 0) {
            return -1L;
        }
        long[] sorted = Arrays.copyOf(this.delays, this.count);
        Arrays.sort(sorted);
        return sorted[(this.count - 1) / 3];
    }

    synchronized int samples() {
        return this.count;
    }
}
