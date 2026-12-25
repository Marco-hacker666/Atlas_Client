package atlas.hand;

import java.util.Random;

public final class Finger {
    private static final double UNEVEN = 0.22;
    private static final double TICKS_PER_SECOND = 20.0;

    private final Random random;
    private double pace = 12.0;

    private double ready;

    public Finger(Random random) {
        this.random = random;
    }

    public void start(double low, double high) {
        double from = Math.min(low, high);
        this.pace = Math.max(1.0, from + this.random.nextDouble() * Math.abs(high - low));
        this.ready = 0.0;
    }

    public boolean ready(int tick) {
        return this.ready < tick + 1.0;
    }

    public void pressed(int tick) {
        double at = Math.max(this.ready, tick);
        double gap = TICKS_PER_SECOND / this.pace * Math.exp(UNEVEN * this.random.nextGaussian() - UNEVEN * UNEVEN / 2.0);
        this.ready = at + Math.max(0.8, Math.min(6.0, gap));
    }
}
