package atlas.util;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AllowanceTest {
    @Test
    public void twoAtOnceThenOneAfterAWhile() {
        Allowance jumps = new Allowance(2, 7000L);
        for (int i = 0; i < 2; i++) {
            assertTrue(jumps.has(1000L));
            jumps.take(1000L);
        }
        assertFalse(jumps.has(1000L));
        assertFalse(jumps.has(7999L));
        assertTrue(jumps.has(8000L));
        jumps.take(8000L);
        assertFalse(jumps.has(14999L));
        assertTrue(jumps.has(15000L));
    }

    @Test
    public void askingOftenDoesNotDelayIt() {
        for (long step : new long[]{1L, 7L, 50L, 1000L}) {
            Allowance jumps = new Allowance(2, 10000L);
            jumps.take(1000L);
            jumps.take(1000L);
            for (long now = 1000L; now < 11000L; now += step) {
                assertFalse(jumps.has(now));
            }
            assertTrue(jumps.has(11000L));
        }
    }

    @Test
    public void doesNotSaveUpMore() {
        Allowance jumps = new Allowance(2, 7000L);
        assertTrue(jumps.has(0L));
        assertTrue(jumps.has(1000000L));
        jumps.take(1000000L);
        jumps.take(1000000L);
        jumps.take(1000000L);
        assertFalse(jumps.has(1000000L));
        assertTrue(jumps.has(1007000L));
    }

    @Test
    public void aClockThatGoesBackGivesNothing() {
        Allowance jumps = new Allowance(1, 100L);
        jumps.take(5000L);
        assertFalse(jumps.has(4000L));
        assertFalse(jumps.has(4099L));
        assertTrue(jumps.has(4100L));
    }
}
