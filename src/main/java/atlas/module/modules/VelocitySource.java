package atlas.module.modules;

final class VelocitySource {
    enum Kind {
        FAKE,
        HIT,
        EXPLOSION
    }

    static final long EXPLOSION_MS = 1000L;

    private boolean hurt;
    private boolean explosion;
    private long explosionAt;

    synchronized void reset() {
        this.hurt = false;
        this.explosion = false;
    }

    synchronized void hurt() {
        this.hurt = true;
    }

    synchronized void explosion(long now) {
        this.explosion = true;
        this.explosionAt = now;
    }

    synchronized Kind next(long now, boolean fakeCheck) {
        if (this.explosion && now - this.explosionAt > EXPLOSION_MS) {
            this.explosion = false;
        }
        if (fakeCheck && !this.hurt) {
            return Kind.FAKE;
        }
        boolean boom = this.explosion;
        this.reset();
        return boom ? Kind.EXPLOSION : Kind.HIT;
    }
}
