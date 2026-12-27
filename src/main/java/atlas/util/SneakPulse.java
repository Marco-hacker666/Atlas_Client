package atlas.util;

public final class SneakPulse {
    public static final double PUSH = 0.034;
    private static final double LIMIT = 0.07;

    private int air;
    private boolean now;
    private boolean before;

    public static boolean aligned(double yaw) {
        double off = ((yaw % 90) + 90) % 90;
        return Math.min(off, 90 - off) <= 8;
    }

    public boolean tick(boolean onGround, boolean moving) {
        this.before = this.now;
        this.air = onGround ? 0 : this.air + 1;
        this.now = moving && !onGround && this.air % 2 == 0;
        return this.now;
    }

    public void skip() {
        this.now = false;
    }

    public int airTicks() {
        return this.air;
    }

    public double push(double x, double z, double ux, double uz) {
        if (this.air == 0 || !this.now && !this.before) {
            return 0;
        }
        return Math.min(Math.abs(x + ux * PUSH), Math.abs(z + uz * PUSH)) < LIMIT ? PUSH : 0;
    }
}
