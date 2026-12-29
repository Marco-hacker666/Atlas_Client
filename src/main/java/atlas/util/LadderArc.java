package atlas.util;

/** Straight up at a given speed, then an ordinary fall: how high, how long and how far. */
public final class LadderArc {
    private static final double GRAVITY = 0.08;
    private static final double DRAG = 0.98;
    /** Sprinting in the air from a standstill. */
    private static final double PUSH = 0.0254;
    private static final double SLOWS = 0.91;

    /** One tick after the other. */
    public static final class Step {
        /** Up in the next step. */
        public double speed;
        /** Blocks ahead so far. */
        public double ahead;
        private double across;

        public Step(double up) {
            this.speed = up;
        }

        public void next() {
            this.across += PUSH;
            this.ahead += this.across;
            this.across *= SLOWS;
            this.speed = (this.speed - GRAVITY) * DRAG;
        }
    }

    public final double height;
    public final int ticks;
    public final double blocks;

    public LadderArc(double up) {
        double y = 0.0;
        double top = 0.0;
        int n = 0;
        Step step = new Step(up);
        do {
            y += step.speed;
            step.next();
            top = Math.max(top, y);
            n++;
        } while (y > 0.0 && n < 1000);
        this.height = top;
        this.ticks = n;
        this.blocks = step.ahead;
    }

    /** Half hearts lost where he comes down on the height he started from. */
    public int damage() {
        return Math.max(0, (int) Math.ceil(this.height - 3.0));
    }
}
