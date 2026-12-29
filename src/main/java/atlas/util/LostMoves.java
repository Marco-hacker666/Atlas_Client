package atlas.util;

public final class LostMoves {
    private static final double FAR = 1.0 / 256.0;
    private static final float TURN = 10.0F;

    private static final int REMEMBERED = 60;
    private static final int SPARE = 3;

    public static final double DOWN = 0.0784 / 1.98;

    public static final double SEEN = 0.09;

    private double toldX;
    private double toldY;
    private double toldZ;
    private float toldYaw;
    private float toldPitch;
    private double x;
    private double y;
    private double z;
    private float yaw;
    private float pitch;
    private boolean known;
    private int since;

    public synchronized void putBack() {
        this.known = false;
    }

    public synchronized void empty() {
        this.since++;
    }

    public synchronized void look(float yaw, float pitch) {
        this.yaw = yaw;
        this.pitch = pitch;
        this.arrived();
    }

    public synchronized void place(double x, double y, double z) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.arrived();
    }

    public synchronized void both(double x, double y, double z, float yaw, float pitch) {
        this.yaw = yaw;
        this.pitch = pitch;
        this.place(x, y, z);
    }

    private void arrived() {
        this.since++;
        double dx = this.x - this.toldX;
        double dy = this.y - this.toldY;
        double dz = this.z - this.toldZ;
        if (!this.known || dx * dx + dy * dy + dz * dz > FAR || Math.abs(this.yaw - this.toldYaw) + Math.abs(this.pitch - this.toldPitch) > TURN) {
            this.known = true;
            this.toldX = this.x;
            this.toldY = this.y;
            this.toldZ = this.z;
            this.toldYaw = this.yaw;
            this.toldPitch = this.pitch;
            this.since = 0;
        }
    }

    public synchronized boolean at(double x, double y, double z) {
        return this.known && this.x == x && this.y == y && this.z == z;
    }

    public synchronized boolean apart() {
        return this.known && (this.x != this.toldX || this.y != this.toldY || this.z != this.toldZ);
    }

    public synchronized boolean forgotten() {
        return this.apart() && this.since >= REMEMBERED + SPARE;
    }

    public synchronized int percent() {
        return Math.min(100, this.since * 100 / (REMEMBERED + SPARE));
    }

    public synchronized double x() {
        return this.x;
    }

    public synchronized double y() {
        return this.y;
    }

    public synchronized double z() {
        return this.z;
    }
}
