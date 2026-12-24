package atlas.module.modules;

final class TargetHold {
    static final int NONE = -1;

    private int current = NONE;
    private int ticks;

    int current() {
        return this.current;
    }

    void clear() {
        this.current = NONE;
        this.ticks = 0;
    }

    boolean holds(int delayTicks) {
        return this.current != NONE && this.ticks < delayTicks;
    }

    int choose(int best, boolean currentStands, int crosshair, int delayTicks) {
        boolean handElsewhere = crosshair != NONE && crosshair != this.current;
        if (best != this.current && !(currentStands && !handElsewhere && holds(delayTicks))) {
            this.current = best;
            this.ticks = 0;
        }
        this.ticks++;
        return this.current;
    }
}
