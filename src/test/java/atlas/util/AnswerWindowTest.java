package atlas.util;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AnswerWindowTest {
    private static final int PING = 6;

    private static boolean seen(int sent, int holdFrom, int holdTo, int ticks) {
        AnswerWindow window = new AnswerWindow(sent, ticks, 63);
        int there = holdFrom <= sent + PING && holdTo > sent ? Math.max(sent, holdTo) + PING : sent + PING;
        for (int tick = sent; tick <= there; tick++) {
            if (tick >= holdFrom && tick < holdTo) {
                window.late(tick - holdFrom + 1);
            }
            if (tick < there && window.over(tick)) {
                return false;
            }
        }
        return true;
    }

    @Test
    public void withNothingHeldItIsThePingAndALittle() {
        assertTrue(seen(100, 0, 0, 12));
        assertFalse(seen(100, 0, 0, 4));
    }

    @Test
    public void theAnswerAfterAHoldIsStillSeen() {
        assertTrue("held before the hit already", seen(100, 90, 124, 12));
        assertTrue("it began with the hit", seen(100, 100, 134, 12));
        assertTrue("or a little after it", seen(100, 104, 137, 12));
    }

    @Test
    public void whereTheOldGoesAllTheWhileItIsNotWaitedForEver() {
        AnswerWindow window = new AnswerWindow(100, 12, 63);
        for (int tick = 100; tick < 120; tick++) {
            assertFalse(window.over(tick));
            window.late(8);
        }
        assertEquals(120, window.until());
        assertTrue(window.over(120));
        assertFalse(window.unknown());
    }

    @Test
    public void longerThanTheRecordItSaysNothing() {
        AnswerWindow window = new AnswerWindow(100, 12, 63);
        window.late(51);
        assertFalse(window.unknown());
        window.late(52);
        assertEquals(63, window.ticks());
        assertTrue(window.unknown());
    }
}
