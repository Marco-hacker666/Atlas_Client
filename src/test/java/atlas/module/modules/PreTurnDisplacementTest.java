package atlas.module.modules;

import org.junit.Test;

import static org.junit.Assert.*;

public class PreTurnDisplacementTest {
    @Test
    public void preturnIsHitflicksFifthModeAndDoesNotRunDisplace() {
        Hitflick flick = new Hitflick();
        assertTrue(flick.mode.parseString("PRETURN"));
        assertEquals(Hitflick.MODE_PRETURN, flick.mode.getValue().intValue());
        assertFalse(flick.displaceSelected());
        flick.mode.setValue(2);
        assertTrue(flick.displaceSelected());
        flick.mode.setValue(Hitflick.MODE_VOID);
        assertTrue(flick.displaceSelected());
        flick.mode.setValue(1);
        assertFalse(flick.displaceSelected());
    }

    @Test
    public void onlyTheKindsOwnSettingsShow() {
        PreTurnDisplacement turn = new PreTurnDisplacement();
        assertTrue(turn.yawOffsetMin.isVisible());
        assertFalse(turn.candidates.isVisible());
        turn.kind.setValue(1);
        assertFalse(turn.yawOffsetMin.isVisible());
        assertTrue(turn.candidates.isVisible());
        assertTrue(turn.fallbackYawMin.isVisible());
        turn.fallback.setValue(1);
        assertFalse(turn.fallbackYawMin.isVisible());
    }

    @Test
    public void directionKeysShowUpToTheirCount() {
        PreTurnDisplacement turn = new PreTurnDisplacement();
        assertFalse(turn.key1.isVisible());
        turn.keys.setValue(2);
        assertTrue(turn.key1.isVisible());
        assertTrue(turn.key2Max.isVisible());
        assertFalse(turn.key3.isVisible());
    }

    @Test
    public void theDefaultsAreTheOriginals() {
        PreTurnDisplacement turn = new PreTurnDisplacement();
        assertEquals(80, turn.yawOffsetMin.getValue().intValue());
        assertEquals(100, turn.yawOffsetMax.getValue().intValue());
        assertEquals(20, turn.minFall.getValue().intValue());
        assertEquals(16, turn.candidates.getValue().intValue());
        assertEquals(-5.0F, turn.pitchOffsetMin.getValue(), 0.0F);
        assertEquals(5.0F, turn.pitchOffsetMax.getValue(), 0.0F);
        assertTrue(turn.forceAttack.getValue());
        assertFalse(turn.onlyAuraTarget.getValue());
        assertEquals(0, turn.maxHurtTime.getValue().intValue());
        assertEquals(0, turn.keys.getValue().intValue());
    }
}
