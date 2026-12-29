package atlas.util;

/**
 * Which place a Bukkit server last told its plugins about, going by the packets sent to it. It tells them of a move only once it adds up
 * to more than a sixteenth of a block or ten degrees. NoCheatPlus finds the beginning of a move among the last sixty packets; when it is
 * older than that it can not tell any more how somebody got away from there.
 */
public final class LostMoves {
    private static final double FAR = 1.0 / 256.0;
    private static final float TURN = 10.0F;
    /** So many packets it remembers, and some more in case one gets lost on the way. */
    private static final int REMEMBERED = 60;
    private static final int SPARE = 3;
    /** Up by this, and gravity takes him down by the same in the next tick. */
    public static final double DOWN = 0.0784 / 1.98;
    /** The least the plugins are told of, with some to spare. */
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

    /** The server has put him somewhere: the next place he sends is the one it starts from. */
    public synchronized void putBack() {
        this.known = false;
    }

    /** A movement packet that says nothing about where he is. */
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

    /** Whether the server has him exactly there. */
    public synchronized boolean at(double x, double y, double z) {
        return this.known && this.x == x && this.y == y && this.z == z;
    }

    /** Whether he is somewhere else for the server than for its plugins. */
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
