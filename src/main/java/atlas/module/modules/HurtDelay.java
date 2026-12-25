package atlas.module.modules;

import java.util.Arrays;

final class HurtDelay {
    private static final int KEEP = 12;

    private static final int NEEDED = 3;

    private final int[] ticks = new int[KEEP];
    private int count;
    private int next;

    void clear() {
        this.count = 0;
        this.next = 0;
    }

    void add(int ticks) {
        this.ticks[this.next] = ticks;
        this.next = (this.next + 1) % KEEP;
        this.count = Math.min(KEEP, this.count + 1);
    }

    int ticks(int guess) {
        if (this.count < NEEDED) {
            return guess;
        }
        int[] sorted = Arrays.copyOf(this.ticks, this.count);
        Arrays.sort(sorted);
        return sorted[(this.count - 1) / 3];
    }
}
