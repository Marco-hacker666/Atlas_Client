package atlas.module.modules;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class TimeBankTest {
    private static long run(TimeBank bank, long now, int ticks, double gap, int ping) {
        double at = now;
        for (int i = 0; i < ticks; i++) {
            at += gap;
            bank.tick(Math.round(at), ping);
        }
        return Math.round(at);
    }

    @Test
    public void nothingIsSavedAtNormalSpeed() {
        TimeBank bank = new TimeBank();
        run(bank, 0, 400, 50.0, 250);
        assertEquals(0, bank.ticks());
    }

    @Test
    public void fourTicksAtFourFifthsOfTheSpeedSaveOne() {
        TimeBank bank = new TimeBank();
        bank.tick(0, 250);
        long now = run(bank, 0, 4, 62.5, 250);
        assertEquals(1, bank.ticks());
        run(bank, now, 12, 62.5, 250);
        assertEquals(4, bank.ticks());
    }

    @Test
    public void whatIsRunAtOnceIsGone() {
        TimeBank bank = new TimeBank();
        bank.tick(0, 250);
        long now = run(bank, 0, 16, 62.5, 250);
        run(bank, now, 3, 0.0, 250);
        assertEquals(1, bank.ticks());
    }

    @Test
    public void theServersCountNeverRunsAheadOfTheClock() {
        for (int ping : new int[]{0, 30, 80, 250}) {
            TimeBank bank = new TimeBank();
            double now = 0, count = 0, most = -1000;
            java.util.Random r = new java.util.Random(ping);
            bank.tick(0, ping);
            for (int i = 0; i < 20000; i++) {
                now += r.nextInt(3) == 0 ? 62.5 : 50.0;
                count = Math.max(count + 50.0, now - ping - 50.0);
                bank.tick(Math.round(now), ping);
                int spend = r.nextInt(20) == 0 ? bank.ticks() : 0;
                for (int k = 0; k < spend; k++) {
                    count += 50.0;
                    bank.tick(Math.round(now), ping);
                }
                most = Math.max(most, count - now);
            }
            assertTrue("ping " + ping + ": " + most, most < 49.0);
        }
    }

    @Test
    public void aRoundTripIsAllThatCanBeSaved() {
        TimeBank bank = new TimeBank();
        bank.tick(0, 30);
        run(bank, 0, 200, 62.5, 30);
        assertEquals(1, bank.ticks());
        assertEquals(6, TimeBank.room(250));
        assertEquals(1, TimeBank.room(-1));
    }

    @Test
    public void twoPullBacksAfterAUseMakeTheNextSmaller() {
        TimeBank bank = new TimeBank();
        bank.use(3, 1000);
        assertFalse(bank.pulledBack(1300, 250));
        bank.use(3, 9000);
        assertTrue(bank.pulledBack(9300, 250));
        assertEquals(2, bank.most(250));

        bank.use(2, 20000);
        assertFalse(bank.pulledBack(23000, 250));
        assertEquals(2, bank.most(250));
        bank.forget();
        assertEquals(6, bank.most(250));
    }
}
