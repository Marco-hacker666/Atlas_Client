package atlas.util;

/**
 * NoCheatPlus remembers how fast somebody came out from under a roof and lets him go on nearly as fast, as if something had pushed
 * him. This counts whether he was under it long enough and says how fast each step may be afterwards.
 */
public final class RoofExit {
    private static final int LONG_ENOUGH = 3;
    /** The server does not look at a move shorter than this, squared. */
    private static final double SEEN = 1.0 / 256.0;
    /** What is remembered of the first step, and how much of that is left after each one. */
    private static final double KEPT = 0.98;
    private static final double LEFT = 0.93;
    /** Walking on top of it. */
    private static final double WALKING = 0.2;
    private static final double NOTHING = 0.05;
    private static final double STOPS = 0.3;

    private int under;
    private double rest;

    public void reset() {
        this.under = 0;
        this.rest = 0.0;
    }

    /** A move has been sent. @param fromUnder whether his head was under something where it began */
    public void moved(boolean fromUnder, double x, double y, double z) {
        double far = x * x + y * y + z * z;
        if (far == 0.0) {
            return;
        }
        this.under = fromUnder && far > SEEN ? this.under + 1 : 0;
    }

    /** The next move sets the speed, if it begins outside. */
    public boolean ready() {
        return this.under >= LONG_ENOUGH;
    }

    /** The step that comes out. */
    public double first(double speed) {
        this.under = 0;
        this.rest = speed * KEPT;
        return speed;
    }

    /** A step no longer than a walking one, against a wall or because he brakes, and the server forgets the rest. */
    public void went(double far) {
        if (far < STOPS) {
            this.rest = 0.0;
        }
    }

    /** Every step after it. @return blocks, or 0 once there is nothing left of it */
    public double next() {
        this.rest *= LEFT;
        return this.rest < NOTHING ? 0.0 : this.rest + WALKING;
    }

    /** How far a jump on level ground carries. */
    public static double distance(double speed) {
        double sum = speed;
        double rest = speed * KEPT;
        for (int i = 1; i < 12; i++) {
            rest *= LEFT;
            sum += rest + WALKING;
        }
        return sum;
    }

    /** How far above his head the server looks. @param top where his head ends @param up how far he goes up in this move */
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
