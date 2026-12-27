package atlas.util;

public final class JumpBudget {
    public static final double MOST = 0.68;

    private static final long[] AFTER = {0L, 5000L, 10000L, 20000L, 33000L};
    private static final double[] THERE = {0.0, 0.12, 0.24, 0.42, 0.66};

    private static final long JOINED = 5000L;

    private JumpBudget() {
    }

    public static double cost(double forward, double up) {
        return Math.sqrt(forward * forward + 9.0 * up * up);
    }

    public static double there(long used, long joined) {
        if (joined < JOINED) {
            return 0.0;
        }
        if (used < 0L || used >= AFTER[AFTER.length - 1]) {
            return MOST;
        }
        for (int i = 1; i < AFTER.length; i++) {
            if (used < AFTER[i]) {
                double part = (double) (used - AFTER[i - 1]) / (AFTER[i] - AFTER[i - 1]);
                return THERE[i - 1] + (THERE[i] - THERE[i - 1]) * part;
            }
        }
        return MOST;
    }

    public static double part(double cost, double there) {
        return cost <= 0.0 ? 0.0 : Math.min(1.0, there / cost);
    }
}
