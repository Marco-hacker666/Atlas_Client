package atlas.module.modules;

final class SecondTry {
    static final int WITHIN = 3;
    private static final int NEVER = -1000;

    private int firstAt = NEVER;

    void first(int tick) {
        this.firstAt = tick;
    }

    void clear() {
        this.firstAt = NEVER;
    }

    boolean open(int tick) {
        return this.firstAt != NEVER && tick > this.firstAt && tick - this.firstAt <= WITHIN;
    }
}
