package atlas.util;

public final class PendingPush {
    private double x;
    private double y;
    private double z;
    private boolean sets;
    private boolean any;

    public synchronized void clear() {
        this.x = 0.0;
        this.y = 0.0;
        this.z = 0.0;
        this.sets = false;
        this.any = false;
    }

    public synchronized void set(double x, double y, double z) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.sets = true;
        this.any = true;
    }

    public synchronized void add(double x, double y, double z) {
        this.x += x;
        this.y += y;
        this.z += z;
        this.any = true;
    }

    public synchronized boolean isEmpty() {
        return !this.any;
    }

    public synchronized double[] on(double motionX, double motionY, double motionZ) {
        if (!this.any) {
            return null;
        }
        return this.sets ? new double[]{this.x, this.y, this.z} : new double[]{motionX + this.x, motionY + this.y, motionZ + this.z};
    }
}
