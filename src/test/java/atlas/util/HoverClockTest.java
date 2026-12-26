package atlas.util;

import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class HoverClockTest {
    @Test
    public void goesOnFromTheMotionItStoppedWith() {
        HoverClock clock = new HoverClock();
        assertFalse(clock.isOn());
        clock.start(0.1, -0.2, 0.3);
        assertTrue(clock.isOn());
        assertArrayEquals(new double[]{0.1, -0.2, 0.3}, clock.stop(), 0.0);
        assertFalse(clock.isOn());
    }

    @Test
    public void theTopOfAJumpAndTheHeightItStartedFrom() {
        assertEquals("a jump rises six ticks", 6, HoverClock.ticksToStop(60.0, 0.42, 60.0, true));
        int level = HoverClock.ticksToStop(60.0, 0.42, 60.0, false);

        double y = 60.0;
        double v = 0.42;
        for (int t = 0; t < level; t++) {
            y += v;
            v = (v - 0.08) * 0.98F;
        }
        assertTrue(y >= 60.0 && y + v < 60.0);
        assertEquals("falling at the height already", 0, HoverClock.ticksToStop(60.0, -0.1, 60.0, false));
        assertEquals("the top is behind", 0, HoverClock.ticksToStop(60.0, -0.1, 50.0, true));
    }

    @Test
    public void theLookOfTheNextTickIsTheOneItIsShotWith() {
        for (int draw = 4; draw <= 12; draw++) {
            double lands = HoverClock.landsAt(draw, HoverClock.pitchFor(draw));
            assertTrue(draw + " lands " + lands, lands > 0.3 && lands < 0.5);
        }
    }

    @Test
    public void theArrowComesDownWithinThePlayer() {
        for (int draw = 3; draw <= 8; draw++) {
            double f = draw / 20.0;
            f = Math.min(1.0, (f * f + f * 2.0) / 3.0);
            double pitch = Math.toRadians(-HoverClock.pitchFor(draw));
            double vy = f * 3.0 * Math.sin(pitch);
            double vx = f * 3.0 * Math.cos(pitch);
            double y = 0.0;
            double x = 0.0;
            int t = 0;
            while (y >= 0.0 || t < 2) {
                x += vx;
                y += vy;
                vx *= 0.99;
                vy = vy * 0.99 - 0.05;
                t++;
            }
            assertTrue("draw " + draw + " lands " + x, x > 0.2 && x < 0.55);
            assertTrue("it may hit its shooter only from the fifth tick on: " + t, t >= 5);
        }
    }
}
