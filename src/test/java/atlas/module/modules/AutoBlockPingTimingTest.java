package atlas.module.modules;

import org.junit.Test;

import java.util.Random;

import static org.junit.Assert.*;

public class AutoBlockPingTimingTest {
    private static double covered(int ping, int hurtLimit, int hold) {
        Random random = new Random(ping * 31L + hold);
        int n = 20000;
        int covered = 0;
        for (int i = 0; i < n; i++) {
            double seen = Math.max(1.0, ping / 2.0 + random.nextGaussian() * 8.0);
            double phase = random.nextDouble() * 50.0;
            double press = phase + 50.0 * (Math.max(0.0, Math.ceil((seen - phase) / 50.0)) + 10 - hurtLimit);
            double up = Math.ceil((press + Math.max(1.0, ping / 2.0 + random.nextGaussian() * 8.0)) / 50.0);
            double down = Math.ceil((press + 50.0 * hold + Math.max(1.0, ping / 2.0 + random.nextGaussian() * 8.0)) / 50.0);
            int hit = 10 + random.nextInt(2);
            covered += up <= hit && hit < down ? 1 : 0;
        }
        return 100.0 * covered / n;
    }

    @Test
    public void aHoldOfThreeOrMoreCoversTheNextHitAtAnyPing() {
        for (int ping = 20; ping <= 350; ping += 5) {
            for (int hold = 3; hold <= 5; hold++) {
                double share = covered(ping, AutoBlockRules.pingHurtLimit(ping, hold, 6), hold);
                assertTrue(ping + " ms, hold " + hold + ": " + share, share >= 90.0);
            }
        }
    }

    @Test
    public void aHoldOfTwoCoversMostOfThem() {
        for (int ping = 20; ping <= 350; ping += 5) {
            double share = covered(ping, AutoBlockRules.pingHurtLimit(ping, 2, 6), 2);
            assertTrue(ping + " ms: " + share, share >= 65.0);
        }
    }

    @Test
    public void theFixedHurtTimeMissedThem() {
        assertEquals(0.0, covered(50, 6, 2), 1.0);
        assertEquals(0.0, covered(120, 6, 2), 1.0);
        assertTrue(covered(236, 6, 2) > 70.0);
    }

    @Test
    public void anUnknownPingUsesTheSetting() {
        assertEquals(6, AutoBlockRules.pingHurtLimit(-1, 5, 6));
        assertEquals(3, AutoBlockRules.pingHurtLimit(-1, 2, 3));
    }

    @Test
    public void theLimitStaysOneToTen() {
        assertEquals(2, AutoBlockRules.pingHurtLimit(0, 5, 6));
        assertEquals(1, AutoBlockRules.pingHurtLimit(0, 1, 6));
        assertEquals(10, AutoBlockRules.pingHurtLimit(3000, 5, 6));
    }
}
