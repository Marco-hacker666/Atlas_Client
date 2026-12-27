package atlas.util;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class LimitPathTest {
    @Test
    public void aHopIsNeverLongerThanTheLimitOfItsStep() {
        LimitPath path = new LimitPath(LimitPath.HEAVY, LimitPath.HEAVY, 0.609);
        path.hop();
        assertEquals(0.42, path.up(), 1.0E-9);
        assertEquals(0.609, path.across(), 1.0E-3);
        double before = path.across();
        for (int step = 2; step < 14; step++) {
            path.hop();
            assertTrue(path.across() < before);
            if (step > 2) {
                assertTrue(path.across() <= 1.255 * LimitPath.BASE * Math.pow(0.99, Math.min(step, 9)));
            }
            before = path.across();
        }
    }

    @Test
    public void aPushWearsOffStepByStepToTheGroundSpeed() {
        LimitPath path = new LimitPath(LimitPath.LIGHT, LimitPath.PLAIN, 0.612);
        path.hop();
        path.push(1.2, 0.5);
        assertTrue(path.rides());
        assertEquals(1.2, path.across(), 1.0E-9);
        for (int step = 0; step < 80; step++) {
            path.ride();
        }
        assertEquals(LimitPath.BASE, path.across(), 0.005);
        assertTrue(path.up() < -1.0);
    }

    @Test
    public void withTheSwordUpTheJumpIsShortAndTheRestIsSlow() {
        LimitPath.Blocking path = new LimitPath.Blocking();
        path.next(true);
        assertEquals(0.368, path.across(), 1.0E-9);
        for (int step = 2; step < 12; step++) {
            path.next(false);
            assertTrue(path.across() < 0.25);
        }
        path.next(true);
        assertEquals(0.42, path.up(), 1.0E-9);
    }
}
