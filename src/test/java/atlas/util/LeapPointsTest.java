package atlas.util;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class LeapPointsTest {
    private static LeapPoints after(int jumps) {
        LeapPoints points = new LeapPoints();
        points.stepped();
        for (int i = 0; i < jumps; i++) {
            points.jumped();
        }
        return points;
    }

    @Test
    public void atFirstEverythingIsPossible() {
        assertEquals(0, new LeapPoints().ticksUntil(6));
        assertTrue("seven at once never", new LeapPoints().ticksUntil(7) > 0);
    }

    @Test
    public void afterAFullLeapItTakesAboutAMinuteOfWalking() {
        int ticks = after(5).ticksUntil(5);
        assertTrue(ticks + " ticks", ticks > 60 * 20 && ticks < 70 * 20);
    }

    @Test
    public void withoutJumpsInTheAirTheBigStepAloneHasToBeForgiven() {
        int alone = after(0).ticksUntil(0);
        assertTrue(alone + " ticks", alone > 30 * 20 && alone < 35 * 20);
        int more = after(1).ticksUntil(0);
        assertTrue(more + " ticks", more > alone && more < 45 * 20);
    }

    @Test
    public void walkingIsWhatHelps() {
        LeapPoints points = after(5);
        int ticks = points.ticksUntil(5);
        for (int i = 0; i < ticks; i++) {
            assertTrue(points.ticksUntil(5) > 0);
            points.moved();
        }
        assertEquals(0, points.ticksUntil(5));
        points.jumped();
        points.forget();
        assertEquals(0, points.ticksUntil(6));
    }
}
