package atlas.util;

public final class ResyncOrder {
    private static final int SLOW_AT_LEAST = 2;

    private int stage;
    private short click;
    private short last;
    private int slowed;
    private boolean free;

    public synchronized void begin(short click) {
        this.stage = 1;
        this.click = click;
        this.slowed = 0;
        this.free = false;
    }

    public synchronized void end() {
        this.stage = 0;
        this.free = false;
    }

    public synchronized void confirmationIn(int window, short action, boolean accepted) {
        if (window != 0 || accepted) {
            return;
        }
        if (this.stage == 1 && action == this.click) {
            this.stage = 2;
        } else if (this.stage == 3) {
            this.stage = 4;
            this.last = action;
        }
    }

    public synchronized void inventoryIn(int window) {
        if (window == 0 && this.stage == 2) {
            this.stage = 3;
        }
    }

    public synchronized void confirmationOut(int window, short action) {
        if (window == 0 && this.stage == 4 && action == this.last) {
            this.stage = 5;
        }
    }

    public synchronized boolean slowedStep() {
        if (this.free) {
            return false;
        }
        this.slowed++;
        if (this.stage == 5 && this.slowed >= SLOW_AT_LEAST) {
            this.free = true;
        }
        return true;
    }

    public synchronized boolean isFree() {
        return this.free;
    }
}
