package atlas.module.extra;

import atlas.util.SilentTick;
import atlas.util.TimerControl;

public final class TimeBank implements TimerControl.PartOf {
    private final Object whole;
    public int most;
    public float speed = 2.0F;
    private double saved;
    private boolean fast;

    public TimeBank() {
        this(null);
    }

    public TimeBank(Object whole) {
        this.whole = whole;
    }

    @Override
    public Object whole() {
        return this.whole;
    }

    public boolean save() {
        if (this.saved + 1.0 > this.most) {
            return false;
        }
        SilentTick.ask();
        this.saved++;
        return true;
    }

    public void spend() {
        this.spend(0);
    }

    public void spend(int keep) {
        if (this.fast) {
            this.saved = Math.max(0.0, this.saved - (1.0 - 1.0 / this.speed));
        }
        if (this.saved < 1.0 + keep || this.speed <= 1.0F) {
            this.normal();
            return;
        }
        this.fast = true;
        TimerControl.set(this, this.speed);
    }

    public void normal() {
        if (this.fast) {
            this.fast = false;
            TimerControl.release(this);
        }
    }

    public void close() {
        this.normal();
        this.saved = 0.0;
    }

    public double saved() {
        return this.saved;
    }
}
