package atlas.util;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ShieldTest {
    @Test
    public void staysUpAsLongAsHeIsHit() {
        Shield shield = new Shield(1500L, 10000L, 300L);
        assertFalse(shield.up());
        assertFalse(shield.over(99999L));
        assertTrue(shield.push(0L));
        assertTrue(shield.up());
        assertFalse(shield.over(1499L));
        assertTrue(shield.over(1500L));
        assertTrue(shield.push(1000L));
        assertFalse(shield.over(2499L));
        assertTrue(shield.over(2500L));
    }

    @Test
    public void endsAtTheLatestAfterTheLongest() {
        Shield shield = new Shield(1500L, 3000L, 300L);
        for (long now = 0L; now < 3000L; now += 100L) {
            assertTrue(shield.push(now));
            assertFalse(shield.over(now));
        }
        assertTrue(shield.push(3000L));
        assertTrue(shield.over(3000L));
    }

    @Test
    public void aPauseBeforeTheNext() {
        Shield shield = new Shield(1500L, 3000L, 300L);
        assertTrue(shield.push(100L));
        assertEquals(400L, shield.age(500L));
        shield.down(1000L);
        assertFalse(shield.up());
        assertFalse(shield.push(1299L));
        assertFalse(shield.up());
        assertTrue(shield.push(1300L));
        assertEquals(0L, shield.age(1300L));
    }

    @Test
    public void nothingToEndNoPause() {
        Shield shield = new Shield(1500L, 3000L, 300L);
        shield.down(1000L);
        assertTrue(shield.push(1001L));
    }
}
