package atlas.module.modules;

final class WeaponWait {
    static final int NONE = -1;

    private int target = NONE;
    private int ticks;
    private float need;

    void reset() {
        this.target = NONE;
        this.ticks = 0;
    }

    int waited() {
        return this.ticks;
    }

    float drawn() {
        return this.need;
    }

    boolean tick(int targetId, int waitTicks, float roll) {
        if (targetId == NONE) {
            reset();
            return false;
        }
        if (targetId != this.target) {
            this.target = targetId;
            this.ticks = 0;
            this.need = Math.max(0.0F, waitTicks - 0.4F + roll);
        }
        if (this.ticks >= this.need) {
            return true;
        }
        this.ticks++;
        return false;
    }
}
