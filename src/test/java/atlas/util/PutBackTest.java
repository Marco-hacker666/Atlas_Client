package atlas.util;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PutBackTest {
    @Test
    public void asManyPacketsAsTicks() {
        PutBack back = new PutBack();
        back.begin();
        int packets = 0;
        int ticks = PutBack.EVERY * 20;
        int most = 0;
        for (int i = 0; i < ticks; i++) {
            back.next();
            assertFalse("the far step needs its tick", back.due() && back.silent());
            packets += back.silent() ? 0 : back.due() ? 3 : 1;
            most = Math.max(most, packets - i - 1);
        }
        assertEquals("one a tick", ticks, packets, 2);
        assertTrue("never far ahead of the clock: " + most, most <= 2);
    }

    @Test
    public void theFirstTickAsksAlready() {
        PutBack back = new PutBack();
        back.begin();
        back.next();
        assertTrue(back.due());
    }

    /** The server compares the square of the step, less the square of how fast he falls by its own count, with a hundred. */
    @Test
    public void farEnoughHoweverLongHeFlies() {
        double fall = 0.0;
        for (int i = 0; i < 2000; i++) {
            fall = (fall - 0.08) * 0.98;
        }
        assertTrue(PutBack.FAR * PutBack.FAR - fall * fall > 100.0);
    }

    @Test
    public void onlyWhatWasAskedForIsKeptBack() {
        PutBack back = new PutBack();
        back.begin();
        back.sent(1.0, 4.0, 1.0);
        back.sent(2.0, 4.0, 1.0);
        back.sent(3.0, 4.0, 1.0);
        assertFalse("somewhere else: a real one", back.expected(7.0, 4.0, 1.0));
        assertTrue(back.expected(2.0, 4.0, 1.0));
        assertFalse("each only once", back.expected(2.0, 4.0, 1.0));
        assertFalse("overtaken", back.expected(1.0, 4.0, 1.0));
        assertEquals(1, back.open());
        back.forget();
        assertFalse(back.expected(3.0, 4.0, 1.0));
    }

    private static double fly(double wanted, int ticks) {
        PutBack back = new PutBack();
        back.begin();
        int counted = 0;
        double y = 0.0;
        for (int i = 0; i < ticks; i++) {
            back.next();
            double up = back.up(wanted);
            y += up;
            back.went(up, false);
            counted += up >= -0.03125 ? 1 : 0;
            assertTrue("thrown out after " + i, counted < 80);
        }
        return y;
    }

    @Test
    public void nobodyIsThrownOutForFloating() {
        fly(0.5, 2000);
        fly(0.0, 2000);
        assertEquals("and he keeps his height for twenty seconds", 0.0, fly(0.0, 300), 0.4);
    }

    @Test
    public void groundNearbyStartsTheCountAgain() {
        PutBack back = new PutBack();
        back.begin();
        for (int i = 0; i < 70; i++) {
            back.went(0.0, false);
        }
        assertEquals(70, back.floated());
        back.went(0.0, true);
        assertEquals(0, back.floated());
        assertEquals("down as he likes", -1.0, back.up(-1.0), 0.0);
    }
}
