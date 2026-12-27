package atlas.util;

public final class InventoryLock {
    private static final int SETTLE = 2;

    private static final int GIVE_UP = 60;

    private static final int LEAVE = 20;

    public enum State { OPEN, ASKED, LOCKED }

    private State state = State.OPEN;
    private short number;
    private int waited;
    private int leave;

    public synchronized State state() {
        return this.state;
    }

    public synchronized boolean mayAsk() {
        return this.state == State.OPEN && this.leave == 0;
    }

    public synchronized void asked(short number) {
        this.state = State.ASKED;
        this.number = number;
        this.waited = -1;
    }

    public synchronized boolean answer(int window, short number, boolean accepted) {
        if (this.state != State.ASKED || window != 0 || accepted || number != this.number || this.waited >= 0) {
            return false;
        }
        this.waited = 0;
        return true;
    }

    public synchronized void tick() {
        if (this.leave > 0) {
            this.leave--;
        }
        if (this.state != State.ASKED) {
            return;
        }
        if (this.waited >= 0) {
            if (++this.waited >= SETTLE) {
                this.state = State.LOCKED;
            }
        } else if (--this.waited < -GIVE_UP) {
            this.state = State.OPEN;
            this.leave = LEAVE;
        }
    }

    public synchronized boolean isLocked() {
        return this.state == State.LOCKED;
    }

    public synchronized Short release() {
        boolean owed = this.state == State.LOCKED || this.state == State.ASKED && this.waited >= 0;
        this.state = State.OPEN;
        this.leave = LEAVE;
        return owed ? Short.valueOf(this.number) : null;
    }

    public synchronized void forget() {
        this.state = State.OPEN;
        this.leave = 0;
    }
}
