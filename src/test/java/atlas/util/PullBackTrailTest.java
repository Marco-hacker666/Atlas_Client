package atlas.util;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class PullBackTrailTest {
    private final PullBackTrail trail = new PullBackTrail();
    private long now = 100_000L;

    private void walk(double x, double y, double z, boolean ground, long block) {
        this.now += 50L;
        this.trail.step(this.now, x, y, z, ground, ground ? "block " + block : null, ground ? this.trail.age(block) : -1);
    }

    private void bridge() {
        this.trail.moved(1000.5, 85.0, 971.5, this.now);
        for (int i = 0; i < 20; i++) {
            this.walk(1003.38, 86.0, 940.95, true, -1L);
        }
        for (int i = 0; i < 200; i++) {
            if (i % 10 == 0) {
                this.trail.placed(i);
            }
            this.walk(1000.0, i % 10 >= 8 ? 86.0 : 87.0, 941.0 + i * 0.25, i % 10 >= 8, i / 10 * 10);
        }
        this.walk(1000.1, 89.3, 990.8, false, -1L);
        this.trail.placed(9999L);
        this.walk(1000.15, 89.0, 990.7, true, 9999L);
    }

    @Test
    public void itSaysHowOldThePlaceIsAndWhatWeStoodOnSince() {
        this.bridge();
        PullBackTrail.Back back = this.trail.back(1003.38, 86.0, 940.95, this.now + 250L, 250L);
        assertEquals(202 * 50L + 250L, back.ago);
        assertEquals(0.0, back.off, 1.0E-6);
        assertEquals("nothing of the map since", 0, back.map);
        assertEquals(40, back.own);
        assertEquals(1, back.fresh);
        assertEquals(161, back.air);
        assertEquals("block 9999 placed 0t before", back.landing);
    }

    @Test
    public void farBackIsAnOldPlaceOfOursAndNoSpawn() {
        this.bridge();
        assertTrue(this.trail.isFarBack(1003.38, 86.0, 940.95, this.now));
        assertFalse("the spawn the server put us at", this.trail.isFarBack(1000.5, 85.0, 971.5, this.now));
        assertFalse("a place we never were at", this.trail.isFarBack(1200.0, 85.0, 971.5, this.now));
        assertFalse("where we were just now", this.trail.isFarBack(1000.15, 89.0, 990.7, this.now + 250L));
    }

    @Test
    public void aSpawnIsKnownAgainABlockLower() {
        this.trail.moved(-996.5, 28.0, -307.5, this.now);
        for (int i = 0; i < 60; i++) {
            this.walk(-996.5, 27.0, -307.5, true, -1L);
        }
        for (int i = 0; i < 190; i++) {
            this.walk(-996.5 - i * 0.13, 27.0 - i * 0.2, -307.5 - i * 0.2, false, -1L);
        }
        assertFalse(this.trail.isFarBack(-996.5, 27.0, -307.5, this.now));
        assertTrue("beside it is another place", this.trail.isFarBack(-997.8, 25.0, -309.5, this.now));
    }

    @Test
    public void aPlaceWeStoodOnIsNoSpawnWhenWeArePutBackThere() {
        this.bridge();
        this.trail.moved(1003.38, 86.0, 940.95, this.now);
        assertTrue(this.trail.isFarBack(1003.38, 86.0, 940.95, this.now));
    }

    @Test
    public void overAnEdgeIsStillWhatWeLeft() {
        this.walk(1000.0, 86.0, 940.0, true, -1L);
        this.trail.placed(7L);
        this.walk(1000.0, 86.0, 941.0, true, 7L);

        this.now += 50L;
        this.trail.step(this.now, 1000.4, 86.0, 941.3, true, null, -1);
        assertEquals(100L, this.trail.offMap(this.now));
        assertTrue(this.trail.lines(this.now - 1L, this.now).get(0).contains("block 7 placed 1t before"));
    }

    @Test
    public void howLongWeAreOffTheMap() {
        assertEquals("nothing known", 0L, this.trail.offMap(this.now));
        this.bridge();
        assertEquals("the whole bridge", 202 * 50L, this.trail.offMap(this.now));
        this.walk(1000.0, 86.0, 991.0, true, -1L);
        assertEquals("a block that is not ours", 0L, this.trail.offMap(this.now));
    }

    @Test
    public void anotherWorldStartsOver() {
        this.bridge();
        this.trail.clear();
        assertEquals(-1L, this.trail.back(1003.38, 86.0, 940.95, this.now, 0L).ago);
        assertEquals(-1, this.trail.age(9999L));
        assertNull(this.trail.back(1003.38, 86.0, 940.95, this.now, 0L).landing);
    }

    @Test
    public void theRecordHasALineATickWithWhatHappened() {
        this.trail.say("knocked");
        this.trail.say("refused 1,2,3");
        this.trail.placed(5L);
        this.walk(1.0, 2.0, 3.0, true, 5L);
        this.walk(1.0, 2.5, 3.0, false, 5L);
        List<String> lines = this.trail.lines(this.now - 100L, this.now);
        assertEquals(2, lines.size());
        assertTrue(lines.get(0), lines.get(0).contains("fresh block 5 placed 0t before  | knocked, refused 1,2,3"));
        assertTrue(lines.get(1), lines.get(1).endsWith("air"));
    }
}
