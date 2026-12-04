package atlas.module.modules;

import org.junit.Test;

import static org.junit.Assert.*;

public class KnockbackDelayClassicTest {
    @Test
    public void theChanceIsTheShareOfRollsTaken() {
        int taken = 0;
        for (int roll = 0; roll < 100; roll++) {
            if (KnockbackDelay.classicRoll(roll, 40)) {
                taken++;
            }
        }
        assertEquals(40, taken);
        assertFalse(KnockbackDelay.classicRoll(99, 0));
        assertTrue(KnockbackDelay.classicRoll(0, 100));
    }

    @Test
    public void theHoldIsDrawnEvenlyAndRoundedDown() {
        assertEquals(50L, KnockbackDelay.classicDelay(50, 100, 0.0));
        assertEquals(99L, KnockbackDelay.classicDelay(50, 100, 0.9999));
        assertEquals(225L, KnockbackDelay.classicDelay(250, 200, 0.5));
        assertEquals(0L, KnockbackDelay.classicDelay(0, 0, 0.7));
    }

    @Test
    public void classicIsTheFourthModeWithItsOwnDefaults() {
        KnockbackDelay delay = new KnockbackDelay();
        assertTrue(delay.mode.parseString("Classic"));
        assertEquals(3, delay.mode.getValue().intValue());
        assertTrue(delay.classicChance.isVisible());
        assertFalse(delay.airDelay.isVisible());
        assertEquals(40, delay.classicChance.getValue().intValue());
        assertEquals(50, delay.classicAirMin.getValue().intValue());
        assertEquals(100, delay.classicAirMax.getValue().intValue());
        assertEquals(200, delay.classicGroundMin.getValue().intValue());
        assertEquals(250, delay.classicGroundMax.getValue().intValue());
        assertEquals(475L, KnockbackDelay.CLASSIC_COOLDOWN_MS);
        assertEquals(3, KnockbackDelay.CLASSIC_GROUND_TICKS);
    }
}
