package atlas.module.modules;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class DelaySpreadTest {
    @Test
    public void aQuietConnectionLeavesRoomForAShortHoldOnly() {
        DelaySpread spread = new DelaySpread();
        assertTrue("" + spread.longest(), spread.longest() >= 65 && spread.longest() <= 85);
    }

    @Test
    public void usualHoldsMakeRoomForLongerOnes() {
        DelaySpread spread = new DelaySpread();
        int first = spread.longest();
        for (int i = 0; i < 6000; i++) {
            spread.answered(i % 3 == 0 ? spread.longest() : 0);
        }
        assertTrue(spread.longest() + " after " + first, spread.longest() > first + 30);
    }

    @Test
    public void oneHoldNowAndThenDoesNot() {
        DelaySpread spread = new DelaySpread();
        int first = spread.longest();
        for (int i = 0; i < 20000; i++) {
            spread.answered(i % 60 == 0 ? spread.longest() : 0);
        }
        assertTrue(spread.longest() + " after " + first, spread.longest() < first + 12);
    }

    @Test
    public void quietBringsItBack() {
        DelaySpread spread = new DelaySpread();
        int first = spread.longest();
        for (int i = 0; i < 4000; i++) {
            spread.answered(i % 3 == 0 ? 120 : 0);
        }
        for (int i = 0; i < 60000; i++) {
            spread.answered(0);
        }
        assertEquals(first, spread.longest(), 4);
    }

    @Test
    public void lateAllTheTimeTiresIt() {
        DelaySpread spread = new DelaySpread();
        assertFalse(spread.tired());
        for (int i = 0; i < 400; i++) {
            spread.answered(80);
        }
        assertTrue(spread.tired());
        for (int i = 0; i < 400; i++) {
            spread.answered(0);
        }
        assertFalse(spread.tired());
    }
}
