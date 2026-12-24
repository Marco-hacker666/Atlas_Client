package atlas.module.modules;

import org.junit.Test;

import static atlas.module.modules.VelocitySource.Kind.EXPLOSION;
import static atlas.module.modules.VelocitySource.Kind.FAKE;
import static atlas.module.modules.VelocitySource.Kind.HIT;
import static org.junit.Assert.assertEquals;

public class VelocitySourceTest {
    private final VelocitySource source = new VelocitySource();

    @Test
    public void aPushWithoutAHurtIsFake() {
        assertEquals(FAKE, this.source.next(0L, true));
        assertEquals(HIT, this.source.next(0L, false));
    }

    @Test
    public void aHurtCountsForOnePush() {
        this.source.hurt();
        assertEquals(HIT, this.source.next(0L, true));
        assertEquals(FAKE, this.source.next(0L, true));
    }

    @Test
    public void anExplosionThatHurtsIsAnExplosion() {
        this.source.explosion(100L);
        this.source.hurt();
        assertEquals(EXPLOSION, this.source.next(150L, true));
        this.source.hurt();
        assertEquals(HIT, this.source.next(700L, true));
    }

    @Test
    public void anExplosionThatDidNotHurtIsNotTheNextHits() {
        this.source.explosion(100L);
        assertEquals(FAKE, this.source.next(150L, true));
        this.source.hurt();
        assertEquals(HIT, this.source.next(100L + VelocitySource.EXPLOSION_MS + 1L, true));
    }

    @Test
    public void resetForgetsBoth() {
        this.source.explosion(100L);
        this.source.hurt();
        this.source.reset();
        assertEquals(FAKE, this.source.next(150L, true));
    }
}
