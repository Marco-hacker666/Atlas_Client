package atlas.util;

public final class RoofExit {
    private static final int LONG_ENOUGH = 3;

    private static final double SEEN = 1.0 / 256.0;

    private static final double KEPT = 0.98;
    private static final double LEFT = 0.93;

    private static final double WALKING = 0.2;
    private static final double NOTHING = 0.05;
    private static final double STOPS = 0.3;

    private int under;
    private double rest;

    public void reset() {
        this.under = 0;
        this.rest = 0.0;
    }

    public void moved(boolean fromUnder, double x, double y, double z) {
        double far = x * x + y * y + z * z;
        if (far == 0.0) {
            return;
        }
        this.under = fromUnder && far > SEEN ? this.under + 1 : 0;
    }

    public boolean ready() {
        return this.under >= LONG_ENOUGH;
    }

    public double first(double speed) {
        this.under = 0;
        this.rest = speed * KEPT;
        return speed;
    }

    public void went(double far) {
        if (far < STOPS) {
            this.rest = 0.0;
        }
    }

    public double next() {
        this.rest *= LEFT;
        return this.rest < NOTHING ? 0.0 : this.rest + WALKING;
    }

    public static double distance(double speed) {
        double sum = speed;
        double rest = speed * KEPT;
        for (int i = 1; i < 12; i++) {
            rest *= LEFT;
            sum += rest + WALKING;
        }
        return sum;
    }

    public static double margin(double top, double up) {
        double margin = Math.max(0.0, up);
        double ref = top + margin;
        ref = ref - Math.floor(ref) + 0.35;
        for (double bound = 1.0; bound > 0.0; bound -= 0.25) {
            if (ref >= bound) {
                return margin + bound + 0.35 - ref;
            }
        }
        return margin;
    }
}
