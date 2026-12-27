package atlas.util;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SneakPulseTest {
    @Test
    public void sneaksOnEverySecondTickInTheAirAndNeverOnTheFirst() {
        SneakPulse pulse = new SneakPulse();
        assertFalse(pulse.tick(true, true));
        assertFalse(pulse.tick(false, true));
        assertTrue(pulse.tick(false, true));
        assertFalse(pulse.tick(false, true));
        assertTrue(pulse.tick(false, true));
        assertFalse("landed", pulse.tick(true, true));
    }

    @Test
    public void pushesOnlyOnASneakingTickAndTheOneBehindIt() {
        SneakPulse pulse = new SneakPulse();
        pulse.tick(true, true);
        assertEquals(0.0, pulse.push(0.0, 0.3, 0.0, 1.0), 0.0);
        pulse.tick(false, true);
        assertEquals(0.0, pulse.push(0.0, 0.3, 0.0, 1.0), 0.0);
        pulse.tick(false, true);
        assertEquals(SneakPulse.PUSH, pulse.push(0.0, 0.3, 0.0, 1.0), 0.0);
        pulse.tick(false, true);
        assertEquals(SneakPulse.PUSH, pulse.push(0.0, 0.3, 0.0, 1.0), 0.0);
        assertEquals("aslant it would be written down", 0.0, pulse.push(0.2, 0.3, 0.6, 0.8), 0.0);
    }

    @Test
    public void onlyAlongTheFourDirections() {
        assertTrue(SneakPulse.aligned(0.0));
        assertTrue(SneakPulse.aligned(-93.0));
        assertTrue(SneakPulse.aligned(727.0));
        assertFalse(SneakPulse.aligned(45.0));
        assertFalse(SneakPulse.aligned(10.0));
    }
}
