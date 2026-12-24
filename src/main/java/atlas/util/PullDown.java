package atlas.util;

public final class PullDown {
    static final int MAX_GAP = 5;

    static final double SAME_COLUMN = 0.1;

    static final double DRIFT = 0.3;

    static final double RISEN = 0.1;

    static final double MAX_FALL = 3.92;
    private static final double EPSILON = 0.001;

    private boolean known;
    private boolean pulling;
    private int tick;
    private double x;
    private double y;
    private double z;
    private double drop;

    public void reset() {
        this.known = false;
        this.pulling = false;
        this.drop = 0.0;
    }

    public boolean next(int tick, double x, double y, double z, double playerX, double playerY, double playerZ) {
        boolean tail = this.known && isTail(tick, x, y, z, playerX, playerY, playerZ);
        this.drop = tail ? Math.max(0.0, this.y - y) : 0.0;
        this.known = true;
        this.pulling = tail;
        this.tick = tick;
        this.x = x;
        this.y = y;
        this.z = z;
        return tail;
    }

    public double drop() {
        return this.drop;
    }

    private boolean isTail(int tick, double x, double y, double z, double playerX, double playerY, double playerZ) {
        int gap = tick - this.tick;
        if (gap < 0 || gap > MAX_GAP) {
            return false;
        }
        if (Math.hypot(x - this.x, z - this.z) > SAME_COLUMN || Math.hypot(x - playerX, z - playerZ) > DRIFT) {
            return false;
        }
        if (playerY > this.y + RISEN) {
            return false;
        }
        double down = this.y - y;

        if (down <= EPSILON) {
            return this.pulling && down >= -EPSILON;
        }
        return down <= MAX_FALL * Math.max(1, gap);
    }
}
