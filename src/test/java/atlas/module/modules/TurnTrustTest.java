package atlas.module.modules;

import org.junit.Test;

import java.util.Random;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class TurnTrustTest {
    private static int stopped(double plain, double turned, int seed) {
        Random random = new Random(seed);
        int stopped = 0;
        for (int game = 0; game < 400; game++) {
            TurnTrust trust = new TurnTrust();
            boolean over = false;
            for (int i = 0; i < 30 && !over; i++) {
                trust.hit(false, random.nextDouble() < plain);
                trust.hit(true, random.nextDouble() < turned);
                over = trust.dropped();
            }
            stopped += over ? 1 : 0;
        }
        return stopped;
    }

    @Test
    public void turnsThatLandLikePlainHitsGoOn() {
        int same = stopped(0.52, 0.52, 1);
        assertTrue("stopped " + same + " of 400", same <= 80);
        int better = stopped(0.52, 0.72, 2);
        assertTrue("stopped " + better + " of 400", better <= 8);
    }

    @Test
    public void aServerThatDropsThemIsNoticed() {
        TurnTrust trust = new TurnTrust();
        for (int i = 0; i < 7; i++) {
            trust.hit(true, false);
            assertFalse("not after " + (i + 1), trust.dropped());
        }
        trust.hit(true, false);
        assertTrue("8 of 8 lost", trust.dropped());
        trust.clear();
        assertFalse(trust.dropped());
        int most = stopped(0.52, 0.05, 3);
        assertTrue("stopped " + most + " of 400", most >= 390);

        int half = stopped(0.95, 0.5, 4);
        assertTrue("stopped " + half + " of 400", half >= 340);
    }
}
