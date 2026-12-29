package atlas.module.extra;

import atlas.util.SilentTick;
import atlas.util.TimerControl;

/**
 * Ticks left out while standing still and played faster later. An anticheat measures a player's time from the
 * confirmations he answers; while those are held back, a pause without movement looks like a slow connection, and what
 * follows may come as fast as it would after one. Every single step stays as it is, only the clock runs faster.
 */
public final class TimeBank {
    /** What it may hold at most. */
    public int most;
    public float speed = 2.0F;
    private double saved;
    private boolean fast;

    /** Leaves out the tick that is about to begin. Only while confirmations are held back and nothing has to be sent. */
    public boolean save() {
        if (this.saved + 1.0 > this.most) {
            return false;
        }
        SilentTick.ask();
        this.saved++;
        return true;
    }

    /** At the start of a tick in flight: runs faster while there is something left. */
    public void spend() {
        this.spend(0);
    }

    /** @param keep ticks that are not used up, for a server that counts closely */
    public void spend(int keep) {
        if (this.fast) {
            // the tick that has just passed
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

    /** The server's clock is right again: what is left is worth nothing. */
    public void close() {
        this.normal();
        this.saved = 0.0;
    }

    public double saved() {
        return this.saved;
    }
}
