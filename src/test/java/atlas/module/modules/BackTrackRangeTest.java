package atlas.module.modules;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class BackTrackRangeTest {
    @Test
    public void onlyInOurOwnKnockbackMayTheTargetBeFarther() {
        assertEquals(3.0F, BackTrack.farthest(3.0F, 5.0F, false), 0.0F);
        assertEquals(5.0F, BackTrack.farthest(3.0F, 5.0F, true), 0.0F);
        assertEquals("never nearer than the range set", 6.0F, BackTrack.farthest(6.0F, 5.0F, true), 0.0F);
    }
}
