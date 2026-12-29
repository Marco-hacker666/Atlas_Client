package atlas.util;

import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class LeapPlanTest {
    /** Flies the plan with ordinary physics in between. @return the moves in which the speed was set, and how high he was in the end */
    private static double[] fly(LeapPlan plan, int moves, StringBuilder fast) {
        double y = 0.42;
        double up = (0.42 - 0.08) * 0.98;
        for (int k = 2; k <= moves; k++) {
            double[] go = plan.next(y, up, 0.0);
            if (go != null) {
                fast.append(k).append(' ');
                up = go[1];
            }
            y += up;
            up = (up - 0.08) * 0.98;
        }
        return new double[]{y};
    }

    @Test
    public void twoFastStepsInTheFirstArcAndTwoFromTheLiftOn() {
        LeapPlan plan = new LeapPlan();
        plan.begin(1.5, 4, 2, 0.29, 1);
        StringBuilder fast = new StringBuilder();
        fly(plan, 24, fast);
        assertEquals("2 6 12 16 ", fast.toString());
    }

    @Test
    public void withoutLiftsItOnlyFalls() {
        LeapPlan plan = new LeapPlan();
        plan.begin(1.5, 4, 2, 0.29, 0);
        StringBuilder fast = new StringBuilder();
        double y = fly(plan, 24, fast)[0];
        assertEquals("2 6 ", fast.toString());
        assertEquals(true, y < -5.0);
    }

    @Test
    public void aFastStepKeepsTheFallAsItIs() {
        LeapPlan plan = new LeapPlan();
        plan.begin(1.5, 4, 1, 0.29, 1);
        assertArrayEquals(new double[]{1.5, 0.33}, plan.next(0.42, 0.33, 0.0), 0.0);
        assertNull("one in each arc", plan.next(0.75, 0.25, 0.0));
        assertArrayEquals("the lift, just before he is below the start", new double[]{1.5, 0.29}, plan.next(0.1, -0.44, 0.0), 0.0);
        assertNull("and never again", plan.next(0.1, -0.44, 0.0));
    }
}
