package atlas.util;

public final class Shield {
    private final long quiet;
    private final long most;
    private final long pause;
    private long since = -1L;
    private long last;
    private long notBefore = Long.MIN_VALUE;

    public Shield(long quiet, long most, long pause) {
        this.quiet = quiet;
        this.most = most;
        this.pause = pause;
    }

    public synchronized boolean push(long now) {
        if (this.since < 0L) {
            if (now < this.notBefore) {
                return false;
            }
            this.since = now;
        }
        this.last = now;
        return true;
    }

    public long quiet() {
        return this.quiet;
    }

    public long most() {
        return this.most;
    }

    public synchronized boolean up() {
        return this.since >= 0L;
    }

    public synchronized boolean over(long now) {
        return this.since >= 0L && (now - this.last >= this.quiet || now - this.since >= this.most);
    }

    public synchronized void down(long now) {
        if (this.since >= 0L) {
            this.notBefore = now + this.pause;
        }
        this.since = -1L;
    }

    public synchronized long age(long now) {
        return this.since < 0L ? 0L : now - this.since;
    }
}
