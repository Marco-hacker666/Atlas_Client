package atlas.module.extra;

public final class MineRules {
    public enum Kind { INTAVE, GRIM, NCP }

    private static final double MOST = 850.0;

    private static final int PAUSE = 6;

    private static final int PAIRS = 24;
    private static final double PAIRS_ABOVE = 300.0;

    private final Kind kind;
    private double early;
    private double pauses;

    private boolean open;
    private boolean calmed;

    public MineRules(Kind kind) {
        this.kind = kind;
    }

    public Kind kind() {
        return this.kind;
    }

    public boolean mayStart(int gap) {
        if (this.kind == Kind.INTAVE) {
            return gap >= 1;
        }
        if (this.kind == Kind.NCP) {
            return true;
        }
        if (gap >= PAUSE) {
            this.pauses *= 0.9;
            this.started();
            return true;
        }
        double cost = 300.0 - gap * 50.0;
        if (this.pauses + cost > MOST) {
            return false;
        }
        this.pauses += cost;
        this.started();
        return true;
    }

    private void started() {
        this.calmed = this.open;
        this.open = true;
    }

    public int pairs(int gap) {
        if (this.kind != Kind.GRIM || gap < PAUSE || this.pauses <= PAIRS_ABOVE) {
            return 0;
        }
        this.pauses *= Math.pow(0.9, PAIRS);
        this.calmed = true;
        return PAIRS;
    }

    /** Whether the pause before the next START can be paid for. Changes nothing yet. */
    public boolean canStart(int gap) {
        return this.kind == Kind.INTAVE ? gap >= 1 : this.kind == Kind.NCP || gap >= PAUSE || this.pauses + 300.0 - gap * 50.0 <= MOST;
    }

    private double pauseOfSecond(int gap) {
        return gap < PAUSE ? 300.0 - gap * 50.0 : 0.0;
    }

    /**
     * A second block is started and stopped in the same tick; the server then finishes it by itself.
     * The block after it follows one tick later and needs its own share of the pauses.
     */
    public boolean maySecond(int gap, double share) {
        if (this.kind == Kind.NCP || share >= 1.0) {
            return false;
        }
        return this.kind == Kind.INTAVE || this.early + full(share) * 50.0 - 44.0 <= MOST && this.pauses + pauseOfSecond(gap) + 250.0 <= MOST;
    }

    public void second(int gap, double share) {
        this.open = false;
        if (this.kind == Kind.GRIM) {
            this.early += full(share) * 50.0 - 44.0;
            this.pauses = gap < PAUSE ? this.pauses + pauseOfSecond(gap) : this.pauses * 0.9;
        }
    }

    static int full(double share) {
        return (int) Math.ceil(1.0 / share - 1.0E-6);
    }

    double cost(int ticks, double share) {
        if (this.kind == Kind.INTAVE) {
            return 0.0;
        }
        if (this.kind == Kind.NCP) {
            double missing = 50.0 / share - ticks * 50.0;
            return missing > 85.0 ? missing : 0.0;
        }
        double missing = full(share) * 50.0 - ticks * 50.0 - (this.calmed ? 0.0 : 50.0);
        return missing >= 20.0 ? missing + 6.0 : 0.0;
    }

    public boolean mayStop(int ticks, double share, int margin) {
        int least = Math.max(0, (int) Math.ceil(0.7 / share - 1.0 - 1.0E-6)) + margin;
        double cost = this.cost(ticks, share);
        return ticks >= least && (cost == 0.0 || this.kind == Kind.GRIM && this.early + cost <= MOST) || ticks >= full(share) + margin;
    }

    public void stopped(int ticks, double share) {
        this.open = false;
        if (this.kind == Kind.GRIM && share < 1.0) {
            double cost = this.cost(ticks, share);
            this.early = cost > 0.0 ? this.early + cost : this.early * 0.9;
        }
    }
}
