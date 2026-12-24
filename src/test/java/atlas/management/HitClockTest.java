package atlas.management;

import org.junit.Test;

import java.util.Random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class HitClockTest {
    private static HitClock fights(long roundTrip, int gap, double misses, Random random) {
        HitClock clock = new HitClock();
        java.util.TreeMap<Long, Boolean> events = new java.util.TreeMap<Long, Boolean>();
        long landed = -10000L;
        int phase = random.nextInt(50);
        long t = 1000L;
        while (t < 61000L) {
            long until = t + 700L + random.nextInt(1500);
            for (; t < until; t += gap + random.nextInt(31) - 15) {
                events.put(t * 2L, Boolean.TRUE);
                long arrives = (t + roundTrip / 2L - phase) / 50L * 50L + 50L + phase;
                if (arrives - landed >= 500L && random.nextDouble() >= misses) {
                    landed = arrives;
                    events.put((arrives + roundTrip / 2L) * 2L + 1L, Boolean.FALSE);
                }
            }
            t += 600L + random.nextInt(1500);
        }
        for (java.util.Map.Entry<Long, Boolean> event : events.entrySet()) {
            if (event.getValue()) {
                clock.attack(7, event.getKey() / 2L);
            } else {
                clock.hurt(7, event.getKey() / 2L);
            }
        }
        return clock;
    }

    @Test
    public void clickingFastDoesNotHideTheDelay() {
        Random random = new Random(4L);
        for (long roundTrip : new long[]{40L, 120L, 250L, 330L}) {
            for (int gap : new int[]{70, 90, 125, 300}) {
                for (double misses : new double[]{0.0, 0.2}) {
                    int right = 0;
                    for (int i = 0; i < 40; i++) {
                        HitClock clock = fights(roundTrip, gap, misses, random);
                        long found = clock.estimate();
                        right += clock.samples() >= 5 && found >= roundTrip - 5L && found <= roundTrip + 60L ? 1 : 0;
                    }
                    assertTrue(roundTrip + " ms, clicks " + gap + " apart, misses " + misses + ": right " + right + "/40", right >= 38);
                }
            }
        }
    }

    @Test
    public void onlyTheFirstAfterAPauseCounts() {
        HitClock clock = new HitClock();
        clock.hurt(7, 900L);
        clock.attack(7, 1000L);
        clock.hurt(8, 1200L);
        assertEquals("another target", -1L, clock.estimate());
        clock.attack(7, 1100L);
        clock.hurt(7, 1250L);
        assertEquals(250L, clock.estimate());
        clock.attack(7, 1300L);
        clock.hurt(7, 1750L);
        assertEquals("in the middle of a run", 1, clock.samples());
        clock.attack(7, 1850L);
        clock.hurt(7, 1855L);
        assertEquals(1, clock.samples());
    }

    @Test
    public void somebodyElsesHitJustBefore() {
        HitClock clock = new HitClock();
        clock.attack(7, 1000L);
        clock.hurt(7, 1240L);
        clock.hurt(7, 3000L);

        clock.attack(7, 3100L);
        clock.hurt(7, 3600L);
        assertEquals(1, clock.samples());
        assertEquals(240L, clock.estimate());
    }

    @Test
    public void aNewTargetKeepsTheDelay() {
        HitClock clock = new HitClock();
        clock.attack(7, 1000L);
        clock.hurt(7, 1200L);
        clock.attack(8, 1250L);
        assertEquals(200L, clock.estimate());
        clock.clear();
        assertEquals(-1L, clock.estimate());
    }
}
