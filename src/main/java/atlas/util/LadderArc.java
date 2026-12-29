package atlas.util;

public final class LadderArc {
    private static final double GRAVITY = 0.08;
    private static final double DRAG = 0.98;

    private static final double PUSH = 0.0254;
    private static final double SLOWS = 0.91;

    public static final class Step {
        public double speed;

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

    public int damage() {
        return Math.max(0, (int) Math.ceil(this.height - 3.0));
    }
}
