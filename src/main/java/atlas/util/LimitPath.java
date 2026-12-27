package atlas.util;

public final class LimitPath {
    public static final double BASE = 0.221 * 1.3;

    public static final double LIGHT = 0.0505;
    public static final double PLAIN = 0.0784;
    public static final double HEAVY = 0.082;

    private final double fall;
    private final double rise;
    private final double first;
    private int step;
    private int ridden;
    private double push;
    private double across;
    private double up;

    public LimitPath(double fall, double rise, double first) {
        this.fall = fall;
        this.rise = rise;
        this.first = first;
    }

    private static double cap(double base, int step) {
        return 1.255 * base * Math.pow(0.99, Math.min(step, 9)) - 0.0005;
    }

    public void hop() {
        this.step++;
        if (this.step == 1) {
            this.up = 0.42;
            this.across = Math.min(this.first, 2.12 * BASE);
            return;
        }
        this.up = this.up * 0.98 - (this.up > 0.0 ? this.rise : this.fall);
        this.across = this.step == 2 ? this.across - 0.665 * (this.across - BASE) : Math.min(cap(BASE, this.step), this.across - 0.0013);
    }

    public void push(double across, double up) {
        this.ridden = 1;
        this.push = across;
        this.up = up;
        this.across = Math.max(this.across, across);
    }

    public void ride() {
        this.ridden++;
        this.up = this.up * 0.98 - this.fall;
        this.across = Math.max(reach(this.push, this.ridden) - 0.004, BASE - 0.001);
    }

    public static double reach(double push, int steps) {
        return BASE + push * Math.pow(0.93, steps);
    }

    public boolean rides() {
        return this.ridden > 0;
    }

    public double nextUp() {
        return this.up * 0.98 - PLAIN;
    }

    public int step() {
        return this.step;
    }

    public double across() {
        return this.across;
    }

    public double up() {
        return this.up;
    }

    public static final class Blocking {
        private static final double FIRST = 1.6;
        private int step;
        private double base;
        private double across;
        private double up;

        public void next(boolean onGround) {
            if (onGround) {
                this.step = 0;
            }
            this.step++;
            if (this.step == 1) {
                this.base = 0.23;
                this.up = 0.42;
                this.across = FIRST * this.base;
                return;
            }
            this.up = this.up * 0.98 - 0.0825;
            this.base = Math.max(0.08, this.base * (this.step == 2 ? 0.6 : 0.96));
            this.across = this.step == 2 ? this.across - 0.665 * (this.across - this.base) : Math.min(cap(this.base, this.step), this.across - 0.0013);
        }

        public double across() {
            return this.across;
        }

        public double up() {
            return this.up;
        }
    }
}
