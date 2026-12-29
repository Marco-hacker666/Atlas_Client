package atlas.module.extra;

import atlas.util.SilentTick;
import org.junit.After;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class TimeBankTest {
    @After
    public void clear() {
        SilentTick.clear();
    }

    @Test
    public void itSavesNoMoreThanItMay() {
        TimeBank bank = new TimeBank();
        assertFalse("switched off", bank.save());
        bank.most = 3;
        assertTrue(bank.save());
        assertTrue("that tick is left out", SilentTick.take());
        assertTrue(bank.save());
        assertTrue(bank.save());
        assertFalse(bank.save());
        assertEquals(3.0, bank.saved(), 0.0);
    }

    @Test
    public void twiceAsFastCostsHalfATickEach() {
        TimeBank bank = new TimeBank();
        bank.most = 10;
        bank.speed = 2.0F;
        for (int i = 0; i < 10; i++) {
            bank.save();
        }
        int ticks = 0;
        while (bank.saved() >= 1.0) {
            bank.spend();
            ticks++;
            assertTrue(ticks < 100);
        }
        // the first one only switches the clock
        assertEquals(20, ticks);
        assertTrue("never more than there was", bank.saved() >= 0.0);
    }

    @Test
    public void afterClosingThereIsNothingLeft() {
        TimeBank bank = new TimeBank();
        bank.most = 5;
        bank.save();
        bank.close();
        assertEquals(0.0, bank.saved(), 0.0);
        bank.speed = 1.0F;
        bank.save();
        bank.spend();
        assertEquals("normal speed uses nothing", 1.0, bank.saved(), 0.0);
    }

    @Test
    public void theReserveIsNeverTouched() {
        for (float speed : new float[]{1.5F, 2.0F, 3.0F}) {
            for (int there = 1; there <= 38; there++) {
                TimeBank bank = new TimeBank();
                bank.most = 38;
                bank.speed = speed;
                for (int i = 0; i < there; i++) {
                    bank.save();
                }
                for (int i = 0; i < 200; i++) {
                    bank.spend(4);
                }
                assertTrue(speed + " from " + there + ": " + bank.saved(), bank.saved() >= Math.min(there, 4) - 1.0E-6);
            }
        }
    }
}
