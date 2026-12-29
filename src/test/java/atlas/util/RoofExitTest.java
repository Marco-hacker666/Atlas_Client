package atlas.util;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class RoofExitTest {
    /** What the server lets him do: the first step is remembered, and each later one takes 7 percent of that. */
    private static void fits(double speed) {
        RoofExit exit = new RoofExit();
        double allowed = exit.first(speed) * 0.98;
        assertEquals(speed, allowed / 0.98, 1.0E-9);
        for (int step = 0; step < 60; step++) {
            allowed *= 0.93;
            double far = exit.next();
            assertTrue("step " + step + " at " + speed + ": " + far, far <= allowed + 0.221);
        }
        assertEquals(0.0, step(exit, 200), 0.0);
    }

    private static double step(RoofExit exit, int times) {
        double far = 0.0;
        for (int i = 0; i < times; i++) {
            far = exit.next();
        }
        return far;
    }

    @Test
    public void neverFasterThanWhatIsRemembered() {
        for (double speed = 1.0; speed <= 8.0; speed += 0.5) {
            fits(speed);
        }
    }

    @Test
    public void threeMovesUnderTheRoofAreNeeded() {
        RoofExit exit = new RoofExit();
        exit.moved(true, 0.2, 0.0, 0.0);
        exit.moved(true, 0.2, 0.0, 0.0);
        assertFalse(exit.ready());
        exit.moved(true, 0.2, 0.0, 0.0);
        assertTrue(exit.ready());
        exit.moved(false, 0.2, 0.0, 0.0);
        assertFalse("one step too late", exit.ready());
    }

    @Test
    public void standingStillChangesNothingAndCreepingCountsForNothing() {
        RoofExit exit = new RoofExit();
        for (int i = 0; i < 3; i++) {
            exit.moved(true, 0.2, 0.0, 0.0);
        }
        exit.moved(true, 0.0, 0.0, 0.0);
        assertTrue(exit.ready());
        exit.moved(true, 0.05, 0.0, 0.0);
        assertFalse("the server does not see a move this short", exit.ready());
    }

    @Test
    public void aWallOrTheBrakeEndsIt() {
        RoofExit exit = new RoofExit();
        exit.first(5.0);
        exit.went(4.8);
        assertTrue(exit.next() > 4.0);
        exit.went(0.0);
        assertEquals(0.0, exit.next(), 0.0);
        assertEquals(0.0, exit.next(), 0.0);
    }

    @Test
    public void farEnoughForThirtyBlocks() {
        assertTrue(RoofExit.distance(4.0) > 30.0);
        assertTrue(RoofExit.distance(8.0) > 60.0);
        assertTrue(RoofExit.distance(3.0) < RoofExit.distance(4.0));
    }

    @Test
    public void looksAsFarUpAsTheServer() {
        // standing: his head ends 0.2 below a roof two blocks high
        assertEquals(6.0, 5.8 + RoofExit.margin(5.8, 0.0), 1.0E-6);
        // on a slab under a roof that is two and a half blocks above it nothing is in the way
        assertTrue(6.3 + RoofExit.margin(6.3, 0.0) < 7.0);
        // jumping he looks half a block into it
        assertEquals(6.5, 5.8 + RoofExit.margin(5.8, 0.42), 1.0E-6);
    }
}
