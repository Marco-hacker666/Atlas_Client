package atlas.util;

public final class PingClimb {
    private static final double KEEPS = 0.75;
    private double extra;

    public synchronized void answered(double late) {
        this.extra = this.extra * KEEPS + late * (1.0 - KEEPS);
    }

    public synchronized long extra() {
        return Math.round(this.extra);
    }

    public synchronized void reset() {
        this.extra = 0.0;
    }
}
