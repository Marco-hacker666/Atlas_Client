package atlas.module.modules;

import org.junit.Test;

import java.util.Random;

import static org.junit.Assert.*;

public class SecondTryTest {
    private static final int DELAY = 6;

    private static int landed(boolean second, int spare, int ticks, long seed) {
        Random random = new Random(seed);
        HitWindow window = new HitWindow();
        SecondTry again = new SecondTry();
        int[] hurtShows = new int[ticks + 50];
        int immuneUntil = -100;
        int lastArrival = -100;
        int landed = 0;
        for (int tick = 0; tick < ticks; tick++) {
            window.tick(tick, DELAY);
            if (hurtShows[tick] > 0) {
                window.hurt(tick, DELAY);
                again.clear();
            }
            boolean due = window.until(tick) + spare <= 0;
            boolean repeat = second && !due && again.open(tick);
            if (!due && !repeat) {
                continue;
            }
            if (due) {
                again.first(tick);
            } else {
                again.clear();
            }
            window.sent(tick);

            int arrives = Math.max(lastArrival, tick * 10 + random.nextInt(21) - 10);
            lastArrival = arrives;
            if (arrives >= immuneUntil) {
                immuneUntil = arrives + 100;
                landed++;
                hurtShows[tick + DELAY] = 1;
            }
        }
        return landed;
    }

    @Test
    public void aSecondClickLandsMoreHits() {
        for (int spare = 0; spare <= 1; spare++) {
            int one = 0;
            int two = 0;
            for (int seed = 0; seed < 20; seed++) {
                one += landed(false, spare, 4000, seed);
                two += landed(true, spare, 4000, seed);
            }
            assertTrue("spare " + spare + ": one " + one + ", two " + two, two >= one);
            if (spare == 0) {
                assertTrue("one " + one + ", two " + two, two > one * 1.15);
            }
        }
    }

    @Test
    public void theDelayIsCountedInTicksWhicheverTryItWas() {
        HurtDelay delay = new HurtDelay();
        assertEquals(5, delay.ticks(5));
        delay.add(6);
        delay.add(7);
        assertEquals("two are too few", 5, delay.ticks(5));
        delay.add(6);
        assertEquals(6, delay.ticks(5));

        for (int i = 0; i < 12; i++) {
            delay.add(i % 3 == 0 ? 6 : 8);
        }
        assertEquals(6, delay.ticks(5));

        for (int i = 0; i < 12; i++) {
            delay.add(3);
        }
        assertEquals(3, delay.ticks(5));
        delay.clear();
        assertEquals(5, delay.ticks(5));
    }

    @Test
    public void onlyRightBehindTheFirstAndOnlyOnce() {
        SecondTry again = new SecondTry();
        assertFalse(again.open(5));
        again.first(10);
        assertFalse(again.open(10));
        assertTrue(again.open(11));
        assertTrue(again.open(13));
        assertFalse(again.open(14));
        again.clear();
        assertFalse(again.open(12));
    }
}
