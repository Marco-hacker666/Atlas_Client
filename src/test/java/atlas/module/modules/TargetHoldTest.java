package atlas.module.modules;

import org.junit.Test;

import static org.junit.Assert.*;

public class TargetHoldTest {
    @Test
    public void twoEnemiesTakingTurnsAsTheNearestDoNotSwapEveryTick() {
        TargetHold hold = new TargetHold();
        int swaps = 0;
        int last = hold.choose(1, false, TargetHold.NONE, 5);
        for (int tick = 1; tick < 100; tick++) {
            int now = hold.choose(tick % 2 == 0 ? 1 : 2, true, TargetHold.NONE, 5);
            swaps += now != last ? 1 : 0;
            last = now;
        }
        assertTrue("swaps " + swaps, swaps > 0 && swaps <= 20);
    }

    @Test
    public void aTargetIsKeptForTheWholeDelay() {
        TargetHold hold = new TargetHold();
        assertEquals(1, hold.choose(1, false, TargetHold.NONE, 5));
        for (int i = 0; i < 4; i++) {
            assertEquals(1, hold.choose(2, true, TargetHold.NONE, 5));
        }
        assertEquals(2, hold.choose(2, true, TargetHold.NONE, 5));
    }

    @Test
    public void aTargetThatIsGoneIsLeftAtOnce() {
        TargetHold hold = new TargetHold();
        hold.choose(1, false, TargetHold.NONE, 5);
        assertEquals(2, hold.choose(2, false, TargetHold.NONE, 5));
    }

    @Test
    public void theCrosshairOnAnotherEnemyEndsTheHold() {
        TargetHold hold = new TargetHold();
        hold.choose(1, false, TargetHold.NONE, 5);
        assertEquals(1, hold.choose(2, true, 1, 5));
        assertEquals(2, hold.choose(2, true, 2, 5));
    }

    @Test
    public void zeroIsTheOldBehaviour() {
        TargetHold hold = new TargetHold();
        for (int tick = 0; tick < 10; tick++) {
            assertEquals(tick % 2, hold.choose(tick % 2, true, TargetHold.NONE, 0));
        }
    }

    @Test
    public void clearForgets() {
        TargetHold hold = new TargetHold();
        hold.choose(1, false, TargetHold.NONE, 5);
        assertTrue(hold.holds(5));
        hold.clear();
        assertFalse(hold.holds(5));
        assertEquals(TargetHold.NONE, hold.current());
    }
}
