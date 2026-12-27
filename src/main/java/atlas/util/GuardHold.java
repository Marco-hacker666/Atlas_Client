package atlas.util;

public final class GuardHold {
    public enum State { DOWN, OPEN, SLOW, UP }

    public enum Reply { IDLE, SENT, REFUSED, ITEMS }

    public enum Step {
        NONE,

        OPEN,

        CLICK,

        RELEASE
    }

    private State state = State.DOWN;
    private Reply reply = Reply.IDLE;
    private short action;
    private int last = -1;
    private long tick;
    private long began;
    private boolean answered;

    public synchronized Step beginTick(boolean wanted) {
        this.tick++;
        if (this.state == State.SLOW && this.answered && this.tick - this.began >= 2) {
            this.state = State.UP;
        }
        if (this.state == State.DOWN && wanted && this.reply == Reply.IDLE) {
            this.state = State.OPEN;
            return Step.OPEN;
        }
        if (this.state == State.OPEN) {
            this.state = State.SLOW;
            this.reply = Reply.SENT;
            this.began = this.tick;
            this.answered = false;
            this.last = -1;
            return Step.CLICK;
        }
        if (this.state == State.UP && !wanted) {
            this.state = State.DOWN;
            return Step.RELEASE;
        }
        return Step.NONE;
    }

    public synchronized void clicked(short action) {
        this.action = action;
    }

    public synchronized void refusal(short number) {
        if (this.reply == Reply.SENT && number == this.action) {
            this.reply = Reply.REFUSED;
        } else if (this.reply == Reply.ITEMS && this.last == -1) {
            this.last = number & 0xFFFF;
        }
    }

    public synchronized void items() {
        if (this.reply == Reply.REFUSED) {
            this.reply = Reply.ITEMS;
        }
    }

    public synchronized void answered(short number) {
        if (this.reply == Reply.ITEMS && this.last == (number & 0xFFFF)) {
            this.reply = Reply.IDLE;
            if (this.state == State.SLOW) {
                this.answered = true;
            }
        }
    }

    public synchronized void dropped() {
        this.state = State.DOWN;
    }

    public synchronized void reset() {
        this.state = State.DOWN;
        this.reply = Reply.IDLE;
        this.answered = false;
        this.last = -1;
    }

    public synchronized State state() {
        return this.state;
    }

    public synchronized Reply reply() {
        return this.reply;
    }
}
