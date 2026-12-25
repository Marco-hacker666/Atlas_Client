package atlas.sim;

public final class IncomingHit {
    private static final double EYES = 1.62;
    private static final double BORDER = 0.1;
    private static final double HALF = 0.3;
    private static final double TALL = 1.8;

    public static final int VIEW_BEHIND = 2;

    private IncomingHit() {
    }

    public static final class Trail {
        private static final int KEEP = 64;
        private final double[][] at = new double[KEEP][];
        private int count;

        public void add(double x, double y, double z) {
            this.at[this.count++ % KEEP] = new double[]{x, y, z};
        }

        public void clear() {
            this.count = 0;
        }

        public boolean empty() {
            return this.count == 0;
        }

        double[] ago(int ticks) {
            double[] last = this.at[(this.count - 1) % KEEP];
            if (ticks <= 0) {
                if (ticks == 0 || this.count < 2) {
                    return last;
                }
                double[] before = this.at[(this.count - 2) % KEEP];
                return new double[]{last[0] - (last[0] - before[0]) * ticks, last[1], last[2] - (last[2] - before[2]) * ticks};
            }
            return this.at[(this.count - 1 - Math.min(ticks, Math.min(this.count, KEEP) - 1)) % KEEP];
        }
    }

    static double distance(double x, double y, double z, double[] to) {
        double eyes = y + EYES;
        double dx = beyond(x, to[0] - HALF - BORDER, to[0] + HALF + BORDER);
        double dy = beyond(eyes, to[1] - BORDER, to[1] + TALL + BORDER);
        double dz = beyond(z, to[2] - HALF - BORDER, to[2] + HALF + BORDER);
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static double beyond(double value, double min, double max) {
        return value < min ? min - value : value > max ? value - max : 0.0;
    }

    public static int due(TargetForecast enemy, int age, int roundTrip, Trail own, int theirs, double reach, int most) {
        if (enemy == null || own.empty()) {
            return -1;
        }
        for (int in = 0; in <= most; in++) {
            int at = age + roundTrip + in;
            if (at > enemy.moves()) {
                return -1;
            }
            if (distance(enemy.x[at], enemy.y[at], enemy.z[at], own.ago(theirs + VIEW_BEHIND - in)) <= reach) {
                return in;
            }
        }
        return -1;
    }

    public static int ours(TargetForecast enemy, int age, Trail own, double reach, int most) {
        if (enemy == null || own.empty()) {
            return -1;
        }
        for (int in = 0; in <= most; in++) {
            int seen = Math.max(0, age + in - VIEW_BEHIND);
            if (seen > enemy.moves()) {
                return -1;
            }
            double[] us = own.ago(-in);
            if (distance(us[0], us[1], us[2], new double[]{enemy.x[seen], enemy.y[seen], enemy.z[seen]}) <= reach) {
                return in;
            }
        }
        return -1;
    }

    private static final int ROOM = 2;

    public static boolean oursCanWin(int ours, int due) {
        return ours >= 0 && ours <= Math.max(0, due) + ROOM;
    }

    public static final class FirstOf {
        private final int apart;
        private int quiet;
        private boolean armed = true;
        private boolean waiting;

        public FirstOf(int apart) {
            this.apart = apart;
        }

        public void clear() {
            this.quiet = 0;
            this.armed = true;
            this.waiting = false;
        }

        public boolean now(int due, int early, boolean may, boolean wait) {
            this.waiting = false;
            if (due < 0) {
                if (++this.quiet >= this.apart) {
                    this.armed = true;
                }
                return false;
            }
            this.quiet = 0;
            if (!this.armed || due > early) {
                return false;
            }
            if (may && wait) {
                this.waiting = true;
                return false;
            }
            this.armed = false;
            return may;
        }

        public boolean hit() {
            if (!this.waiting) {
                return false;
            }
            this.waiting = false;
            this.armed = false;
            return true;
        }
    }
}
