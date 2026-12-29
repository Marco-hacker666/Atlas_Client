package atlas.util;

public final class LeapPoints {
    static final double EACH = 10.0;
    static final double MOST = 60.0;

    private static final double LESS = 0.031;
    private static final double WRONG_MOST = 1.0;
    private static final double WRONG_HIGH = 0.6;
    private static final double BIG_STEP = 0.68;
    private static final double NEARLY_NOTHING = 0.02;

    private double points;
    private double wrong;

    public void jumped() {
        this.points += EACH;
        this.wrong = WRONG_MOST;
    }

    public void stepped() {
        this.wrong = Math.min(WRONG_MOST, this.wrong + BIG_STEP);
    }

    public void moved() {
        this.points = Math.max(0.0, this.points - LESS);
        this.wrong = forgiven(this.wrong);
    }

    private static double forgiven(double wrong) {
        return Math.max(0.0, wrong - (wrong > WRONG_HIGH ? 0.002 : 0.001));
    }

    public void forget() {
        this.points = 0.0;
        this.wrong = 0.0;
    }

    public int ticksUntil(int jumps) {
        int first = 0;
        for (double left = this.wrong; left > NEARLY_NOTHING; first++) {
            left = forgiven(left);
        }
        double over = this.points + jumps * EACH - MOST;
        return Math.max(first, over <= 0.0 ? 0 : (int) Math.ceil(over / LESS));
    }
}
