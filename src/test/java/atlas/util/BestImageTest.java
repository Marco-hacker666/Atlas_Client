package atlas.util;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class BestImageTest {
    private static final double REACH = 2.9;

    @Test
    public void whoeverIsCloseByIsShownWhereHeIs() {
        assertEquals(3, BestImage.letIn(2.0, new double[]{2.1, 2.3, 2.6}, 0, REACH));
        assertEquals("nothing is kept", 0, BestImage.letIn(2.0, new double[0], 0, REACH));
    }

    @Test
    public void whoeverLeavesStaysAtTheLastPlaceInReach() {
        assertEquals(2, BestImage.letIn(2.4, new double[]{2.6, 2.8, 3.1, 3.4}, 0, REACH));
        assertEquals("he stays where he is shown", 0, BestImage.letIn(2.8, new double[]{3.1, 3.4}, 0, REACH));
    }

    @Test
    public void whoeverComesBackIsShownAtOnce() {
        assertEquals(4, BestImage.letIn(2.8, new double[]{3.6, 4.1, 3.5, 2.7}, 0, REACH));
    }

    @Test
    public void outOfReachTheNearestCounts() {
        assertEquals(2, BestImage.letIn(4.5, new double[]{4.2, 3.8, 4.0}, 0, REACH));
        assertEquals("none of them is nearer", 0, BestImage.letIn(3.5, new double[]{3.6, 3.9}, 0, REACH));
    }

    @Test
    public void whatIsTooOldIsLetInAnyway() {
        assertEquals(2, BestImage.letIn(2.8, new double[]{3.1, 3.4, 3.8}, 2, REACH));
        assertEquals("and a later one may be better", 3, BestImage.letIn(2.8, new double[]{3.1, 3.4, 2.5}, 2, REACH));
        assertEquals(3, BestImage.letIn(2.8, new double[]{3.1, 3.4, 3.3, 3.6}, 2, REACH));
    }
}
