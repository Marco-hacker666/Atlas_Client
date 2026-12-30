package atlas.module.modules;

final class HealthCost {
    private float before;
    private float lowest;
    private float most;

    void begin(float health) {
        this.before = health;
        this.lowest = health;
    }

    void forget() {
        this.before = 0.0F;
    }

    void see(float health) {
        if (this.before > 0.0F) {
            this.lowest = Math.min(this.lowest, health);
        }
    }

    float most() {
        if (this.before > 0.0F) {
            this.most = Math.max(this.most, this.before - this.lowest);
            this.before = 0.0F;
        }
        return this.most;
    }
}
