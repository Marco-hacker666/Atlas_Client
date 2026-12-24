package atlas.management;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.assertEquals;

public class LandingWaitTest {
    private static LandingWait.Cell at(int x, int y, int z) {
        return new LandingWait.Cell(x, y, z);
    }

    @Test
    public void onABlockOnABlockOfTheTickBefore() {
        LandingWait wait = new LandingWait();
        wait.placed(at(0, 85, 0), at(0, 84, 0), 10);
        wait.placed(at(0, 86, 0), at(0, 85, 0), 11);
        assertEquals("this tick", 2, wait.ticks(Collections.singletonList(at(0, 86, 0)), 11));
        assertEquals("the next", 1, wait.ticks(Collections.singletonList(at(0, 86, 0)), 12));
        assertEquals("3 ticks after the first", 0, wait.ticks(Collections.singletonList(at(0, 86, 0)), 13));
    }

    @Test
    public void sidewaysAsClutchDoes() {
        LandingWait wait = new LandingWait();
        wait.placed(at(133, 89, -1088), at(132, 89, -1088), 5);
        wait.placed(at(134, 89, -1088), at(133, 89, -1088), 6);
        assertEquals(2, wait.ticks(Collections.singletonList(at(134, 89, -1088)), 6));
    }

    @Test
    public void aBlockOnTheWorldNeedsNoWait() {
        LandingWait wait = new LandingWait();
        wait.placed(at(0, 85, 0), at(0, 84, 0), 10);
        assertEquals(0, wait.ticks(Collections.singletonList(at(0, 85, 0)), 10));
        assertEquals("not ours", 0, wait.ticks(Collections.singletonList(at(5, 85, 5)), 10));
        assertEquals("in the air", 0, wait.ticks(Collections.<LandingWait.Cell>emptyList(), 10));
    }

    @Test
    public void oneGoodBlockUnderTheFeetIsEnough() {
        LandingWait wait = new LandingWait();
        wait.placed(at(0, 85, 0), at(0, 84, 0), 10);
        wait.placed(at(0, 86, 0), at(0, 85, 0), 11);
        assertEquals(0, wait.ticks(Arrays.asList(at(0, 86, 0), at(1, 86, 0)), 11));
        wait.clear();
        assertEquals(0, wait.ticks(Collections.singletonList(at(0, 86, 0)), 11));
    }
}
