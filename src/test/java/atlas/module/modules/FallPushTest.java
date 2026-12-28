package atlas.module.modules;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FallPushTest {
    /** Jumping off a step of this height: how far down it goes, and how much of that is the last tick. */
    private static double[] jumpDown(double step) {
        double y = step;
        double up = 0.42F;
        double fallen = 0.0;
        while (true) {
            double next = Math.max(0.0, y + up);
            fallen += Math.max(0.0, y - next);
            if (next == 0.0) {
                return new double[]{fallen, y};
            }
            y = next;
            up = (up - 0.08) * 0.9800000190734863;
        }
    }

    private static boolean hurts(double step) {
        double[] fall = jumpDown(step);
        return FallPush.hurts(fall[0], fall[1]);
    }

    @Test
    public void threeBlocksHurtAndTwoDoNot() {
        assertFalse("a plain hop", hurts(0.0));
        assertFalse(hurts(1.0));
        assertFalse("the last tick is not counted, two blocks miss it by a little", hurts(2.0));
        assertTrue(hurts(2.5));
        assertTrue(hurts(3.0));
        assertTrue(hurts(8.0));
    }
}
