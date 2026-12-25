package atlas.module.modules;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FreshStackTest {
    private static final double HALF = 0.3;

    private static boolean refused(int now, double over, double falling, double x) {
        FreshStack stack = new FreshStack();
        stack.placed(0, 85, 0, 10);
        return stack.refused(0, 86, 0, now, x, 87.0 + over, 0.5, 0.0, falling, 0.29, HALF, 1);
    }

    @Test
    public void theOnesThatWereRefused() {
        assertTrue(refused(11, 0.10, -0.45, 0.5));
        assertTrue(refused(11, 0.02, -0.23, 0.5));
        assertTrue(refused(11, 0.14, -0.59, 0.5));
    }

    @Test
    public void theOnesThatWereTaken() {
        assertFalse("the lower one is two ticks old", refused(12, 0.10, -0.45, 0.5));
        assertFalse("still above it after the step", refused(11, 0.75, -0.30, 0.5));
        assertFalse("rising", refused(11, 0.10, 0.25, 0.5));
        assertFalse("beside it", refused(11, 0.10, -0.45, 2.0));
        assertFalse("already below its top", refused(11, -0.60, -0.45, 0.5));
    }

    @Test
    public void aStepFurtherIfAskedTo() {
        FreshStack stack = new FreshStack();
        stack.placed(0, 85, 0, 10);

        assertFalse(stack.refused(0, 86, 0, 11, 0.5, 87.51, 0.5, 0.0, -0.30, 0.1, HALF, 1));
        assertTrue(stack.refused(0, 86, 0, 11, 0.5, 87.51, 0.5, 0.0, -0.30, 0.1, HALF, 2));
        assertFalse("three steps off", stack.refused(0, 86, 0, 11, 0.5, 87.95, 0.5, 0.0, -0.23, 0.1, HALF, 2));
        assertFalse("past it by then", stack.refused(0, 86, 0, 11, 0.5, 87.51, 1.1, 0.0, -0.30, 0.29, HALF, 2));
    }

    @Test
    public void onTheWorldsOwnBlocksItIsFine() {
        FreshStack stack = new FreshStack();
        stack.placed(5, 85, 0, 10);
        assertFalse(stack.refused(0, 86, 0, 11, 0.5, 87.1, 0.5, 0.0, -0.45, 0.29, HALF, 2));
        stack.placed(0, 85, 0, 10);
        stack.clear();
        assertFalse(stack.refused(0, 86, 0, 11, 0.5, 87.1, 0.5, 0.0, -0.45, 0.29, HALF, 2));
    }

    @Test
    public void onlyTheLastMomentIsLeftOut() {
        FreshStack stack = new FreshStack();
        double feet = 85.0;
        double motion = 0.42;
        int top = 85;
        int left = 0;
        int put = 0;
        for (int tick = 0; tick < 40; tick++) {
            boolean room = feet >= top + 1.0;
            if (room && feet - top < 3.0) {
                if (stack.refused(0, top, 0, tick, 0.5, feet, 0.5, 0.0, motion, 0.0, HALF, 1)) {
                    left++;
                } else {
                    stack.placed(0, top, 0, tick);
                    top++;
                    put++;
                }
            }
            double next = feet + motion;
            motion = (motion - 0.08) * 0.98;
            if (next <= top) {
                next = top;
                motion = 0.42;
            }
            feet = next;
        }
        assertTrue("it still goes up: " + put, put >= 3);
        assertTrue("left out " + left + " of " + (left + put), left <= put);
        assertEquals(85 + put, top);
    }
}
