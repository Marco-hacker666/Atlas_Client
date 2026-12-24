package atlas.util;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PullDownTest {
    private static final double X = 2999.96;
    private static final double Z = 4010.63;

    @Test
    public void theFallAfterASetbackIsItsTail() {
        double[] y = {95.04, 94.84, 94.56, 94.20, 93.76, 93.24, 92.64, 91.97, 91.22, 90.39, 89.54, 88.69, 87.84, 87.84};
        PullDown pull = new PullDown();
        assertFalse("the setback itself", pull.next(100, X, y[0], Z, 3000.02, 96.25, 4011.35));
        double depth = 0.0;
        for (int i = 1; i < y.length; i++) {
            assertTrue("step " + i, pull.next(100 + i, X, y[i], Z, X, y[i - 1], Z));
            depth += pull.drop();
        }
        assertEquals(7.2, depth, 1.0E-6);
    }

    @Test
    public void unevenPacketsStayOneTail() {
        PullDown pull = new PullDown();
        pull.next(10, X, 90.0, Z, X, 91.0, Z + 1.0);

        assertTrue(pull.next(13, X, 89.8, Z, X, 89.76, Z + 0.03));

        assertTrue(pull.next(13, X, 89.52, Z, X, 89.8, Z));
    }

    @Test
    public void theSamePlaceTwiceIsTwoSetbacks() {
        PullDown pull = new PullDown();
        pull.next(10, X, 90.0, Z, X, 91.0, Z);
        assertFalse(pull.next(11, X, 90.0, Z, X, 90.0, Z + 0.2));
    }

    @Test
    public void aClientGoingUpIsANewSetback() {
        PullDown pull = new PullDown();
        pull.next(10, X, 90.0, Z, X, 91.0, Z);
        assertFalse(pull.next(12, X, 89.8, Z, X, 90.42, Z));
    }

    @Test
    public void aClientGoingAwayIsANewSetback() {
        PullDown pull = new PullDown();
        pull.next(10, X, 90.0, Z, X, 91.0, Z);
        assertFalse("target moved", pull.next(11, X, 89.8, Z - 0.5, X, 90.0, Z));
        pull.next(20, X, 90.0, Z, X, 91.0, Z);
        assertFalse("player moved", pull.next(21, X, 89.8, Z, X, 90.0, Z + 0.6));
    }

    @Test
    public void lateOrTooFarIsANewSetback() {
        PullDown pull = new PullDown();
        pull.next(10, X, 90.0, Z, X, 91.0, Z);
        assertFalse("late", pull.next(10 + PullDown.MAX_GAP + 1, X, 89.8, Z, X, 90.0, Z));
        pull.next(30, X, 90.0, Z, X, 91.0, Z);
        assertFalse("too far", pull.next(31, X, 85.0, Z, X, 90.0, Z));
    }

    @Test
    public void nothingBeforeAReset() {
        PullDown pull = new PullDown();
        assertFalse(pull.next(1, X, 90.0, Z, X, 90.5, Z));
        pull.reset();
        assertFalse(pull.next(2, X, 89.8, Z, X, 90.0, Z));
        assertEquals(0.0, pull.drop(), 0.0);
    }
}
