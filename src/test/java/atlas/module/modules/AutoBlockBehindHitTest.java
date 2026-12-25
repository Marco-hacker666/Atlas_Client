package atlas.module.modules;

import atlas.module.modules.AutoBlockBehindHit.Drop;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class AutoBlockBehindHitTest {
    @Test
    public void downAsSoonAsItIsOfNoUse() {
        assertEquals("the hit it was for is here", Drop.HURT, AutoBlockBehindHit.drop(3, 8, true, true, false));
        assertEquals("thrown back", Drop.OUT_OF_REACH, AutoBlockBehindHit.drop(3, 8, false, false, false));
        assertEquals("the target can be hurt again", Drop.OUR_TURN, AutoBlockBehindHit.drop(3, 8, false, true, true));
        assertEquals(Drop.LONG_ENOUGH, AutoBlockBehindHit.drop(8, 8, false, true, false));
        assertEquals(Drop.KEEP, AutoBlockBehindHit.drop(3, 8, false, true, false));
    }

    @Test
    public void atLeastATickSoThatTheServerSeesAMoveBetween() {
        assertEquals(Drop.KEEP, AutoBlockBehindHit.drop(0, 8, false, false, true));
        assertEquals("a hold of one", Drop.LONG_ENOUGH, AutoBlockBehindHit.drop(1, 1, false, true, false));
    }

    @Test
    public void noHitThatCountsIsKeptBack() {
        for (int trip = 1; trip <= 8; trip++) {
            HitWindow window = new HitWindow();
            int landed = -100;
            int shows = -100;
            int hits = 0;
            int up = 0;
            int held = -1;
            boolean lowered = false;
            for (int tick = 0; tick < 1000; tick++) {
                window.tick(tick, trip);
                if (tick == shows) {
                    window.hurt(tick, trip);
                }
                if (held >= 0) {
                    held++;
                    if (AutoBlockBehindHit.drop(held, 8, false, true, window.until(tick) <= 1) != Drop.KEEP) {
                        held = -1;
                        lowered = true;
                    }
                }
                up += held >= 0 ? 1 : 0;

                if (held < 0 && !lowered) {
                    boolean counts = window.until(tick) <= 0;
                    window.sent(tick);
                    if (tick - landed >= 10) {
                        landed = tick;
                        shows = tick + trip;
                        hits++;
                    }
                    if (counts) {
                        held = 0;
                    }
                }
                lowered = false;
            }
            assertTrue(trip + ": " + hits + " hits in 1000 ticks", hits >= 95);
            assertTrue(trip + ": up " + up, up >= 500);
        }
    }
}
