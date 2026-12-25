package atlas.util;

final class PingFigure {
    static final int NONE = -1;

    static final long RAMP_MS = 20000L;

    static final long DUE_MS = 35000L;

    private String server;
    private long joined = Long.MIN_VALUE / 4;

    private int figure = NONE;
    private long set;
    private int settled = NONE;

    synchronized void joined(String server, long now) {
        if (server == null || !server.equals(this.server)) {
            this.settled = NONE;
        }
        this.server = server;
        this.joined = now;
        this.figure = NONE;
    }

    synchronized void see(int shown, int floor, long now) {
        if (shown < floor) {
            this.figure = NONE;
            return;
        }
        if (shown != this.figure) {
            this.figure = shown;
            this.set = now;
        }
        if (this.set - this.joined >= RAMP_MS || now - this.set >= DUE_MS || this.settled != NONE && shown >= this.settled) {
            this.settled = shown;
        }
    }

    synchronized int settled() {
        return this.settled;
    }
}
