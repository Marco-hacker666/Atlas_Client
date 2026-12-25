package atlas.module.modules;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class HitWindowTest {
    @Test
    public void theNextOneCountsTenTicksAfterTheLastWasSentHoweverLongTheWay() {
        for (int delay = 1; delay <= 8; delay++) {
            HitWindow window = new HitWindow();
            assertTrue("open", window.until(100) <= 0);
            window.sent(100);
            assertEquals("taken to have landed", 7, window.until(103));
            for (int click = 102; click < 100 + delay; click += 2) {
                window.sent(click);
            }
            assertEquals(100, window.hurt(100 + delay, delay));
            assertEquals(110 - 100 - delay, window.until(100 + delay));
        }
    }

    @Test
    public void aHitNobodyAnsweredIsNotCounted() {
        HitWindow window = new HitWindow();
        window.sent(100);
        window.tick(108, 5);
        assertEquals(2, window.until(108));
        window.tick(109, 5);
        assertTrue("it missed", window.until(109) <= 0);
    }

    @Test
    public void afterAMissTheHitThatLandedIsFound() {
        HitWindow window = new HitWindow();
        window.sent(100);
        window.sent(102);
        window.sent(104);

        int found = window.hurt(107, 5);
        assertTrue("sent " + found, found == 100 || found == 102);
        assertTrue(window.until(107) >= 3 && window.until(107) <= 5);
    }

    @Test
    public void somebodyElsesHit() {
        HitWindow window = new HitWindow();
        assertEquals(-1, window.hurt(200, 5));
        assertEquals("its hurt began on the server a one-way trip ago", 5, window.until(200));
        window.seed(300, 7, 5);
        assertEquals(2, window.until(300));
        window.seed(300, 0, 5);
        assertTrue(window.until(300) <= 0);
    }

    @Test
    public void theTurnHasItsTickBeforeTheHitIsDue() {
        for (int shows = 5; shows <= 7; shows++) {
            HitWindow window = new HitWindow();
            int turns = -1;
            window.sent(100);
            for (int tick = 101; tick <= 112; tick++) {
                window.tick(tick, 6);
                if (tick == 100 + shows) {
                    assertEquals(100, window.hurt(tick, 6));
                }
                if (window.until(tick) == 0) {
                    assertEquals("one tick only", -1, turns);
                    turns = tick;
                }
            }
            assertEquals("hurt after " + shows, 110, turns);
        }
    }
}
