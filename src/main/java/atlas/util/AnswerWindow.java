package atlas.util;

public final class AnswerWindow {
    public final int from;
    private final int own;
    private final int most;
    private int until;
    private boolean unknown;

    public AnswerWindow(int from, int ticks, int most) {
        this.from = from;
        this.own = Math.min(ticks, most);
        this.most = most;
        this.until = from + this.own;
    }

    public void late(int ticks) {
        this.unknown |= this.own + ticks > this.most;
        this.until = Math.max(this.until, this.from + Math.min(this.own + ticks, this.most));
    }

    public int until() {
        return this.until;
    }

    public int ticks() {
        return this.until - this.from;
    }

    public boolean over(int tick) {
        return this.until <= tick;
    }

    public boolean unknown() {
        return this.unknown;
    }
}
