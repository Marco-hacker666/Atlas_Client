package atlas.util;

public final class HoverClock {
    private boolean on;
    private double x;
    private double y;
    private double z;

    public boolean isOn() {
        return this.on;
    }

    public void start(double x, double y, double z) {
        this.on = true;
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public double[] stop() {
        this.on = false;
        return new double[]{this.x, this.y, this.z};
    }

    public void drop() {
        this.on = false;
    }

    public static float pitchFor(int drawTicks) {
        double f = drawTicks / 20.0;
        f = Math.min(1.0, (f * f + f * 2.0) / 3.0);
        double speed = Math.max(0.3, f * 3.0);

        double across = 0.4 * 0.05 / (2.0 * speed * speed);
        return (float) -Math.toDegrees(Math.acos(Math.min(1.0, across)));
    }

    public static double landsAt(int drawTicks, float pitch) {
        double f = drawTicks / 20.0;
        double speed = Math.min(1.0, (f * f + f * 2.0) / 3.0) * 3.0;
        double up = -Math.toRadians(pitch);
        return speed * Math.cos(up) * 2.0 * speed * Math.sin(up) / 0.05;
    }

    public static int ticksToStop(double y, double motionY, double floor, boolean atTop) {
        double at = y;
        double v = motionY;
        for (int t = 0; t < 60; t++) {
            if (atTop ? v <= 0.0 : PushStore.due(at, v, floor)) {
                return t;
            }
            at += v;
            v = (v - 0.08) * 0.98F;
        }
        return 60;
    }
}
