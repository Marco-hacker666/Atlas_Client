package atlas.util;

import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class KeptPushesTest {
    @Test
    public void everyPushGetsTheQuestionRightAfterIt() {
        KeptPushes kept = new KeptPushes();
        kept.asked(1);
        kept.add(0.0, 0.36, 0.4, true);
        assertNull(kept.peek(false).question());
        kept.asked(2);
        kept.asked(3);
        kept.add(0.1, 0.3, 0.0, true);
        kept.asked(4);
        assertEquals(Integer.valueOf(2), kept.next(false).question());
        assertEquals(Integer.valueOf(4), kept.next(false).question());
        assertTrue(kept.isEmpty());
        assertNull(kept.next(false));
    }

    @Test
    public void onlyTheLastLeavesTheOthersOut() {
        KeptPushes kept = new KeptPushes();
        kept.add(0.0, 0.36, 0.4, true);
        kept.asked(6);
        kept.add(0.5, 0.3, 0.0, true);
        kept.asked(7);
        assertEquals(2, kept.size());
        assertEquals(0.5, kept.peek(true).x, 0.0);
        assertEquals(0.5, kept.next(true).x, 0.0);
        assertTrue(kept.isEmpty());
    }

    @Test
    public void knockbackSetsTheSpeedAndAnExplosionAddsToIt() {
        KeptPushes kept = new KeptPushes();
        kept.add(0.1, 0.36, 0.0, true);
        kept.asked(1);
        kept.add(0.1, 0.36, 0.0, false);
        assertArrayEquals(new double[]{0.1, 0.36, 0.0}, kept.next(false).on(0.2, 0.0, 0.2), 1.0E-9);
        assertArrayEquals(new double[]{0.3, 0.36, 0.2}, kept.next(false).on(0.2, 0.0, 0.2), 1.0E-9);
    }

    @Test
    public void whatComesWithTheSameQuestionIsOnePush() {
        KeptPushes kept = new KeptPushes();
        kept.add(0.0, 0.86, 0.2, false);
        kept.add(0.3, 1.5, 0.4, true);
        kept.asked(1);
        assertEquals(1, kept.size());
        assertArrayEquals(new double[]{0.3, 1.5, 0.4}, kept.next(false).on(1.0, 1.0, 1.0), 1.0E-9);
        kept.add(0.3, 0.4, 0.4, true);
        kept.add(0.0, 0.1, 0.2, false);
        kept.asked(2);
        assertArrayEquals(new double[]{0.3, 0.5, 0.6}, kept.next(false).on(1.0, 1.0, 1.0), 1.0E-9);
        assertTrue(kept.isEmpty());
    }

    @Test
    public void whatHasBeenTakenIsNotLeftOver() {
        KeptPushes kept = new KeptPushes();
        kept.add(0.3, 0.1, 0.0, false);
        kept.asked(1);
        kept.add(0.0, 0.2, 0.4, false);
        kept.asked(2);
        kept.next(false);
        assertArrayEquals("only the second explosion", new double[]{1.0, 0.2, 0.4}, kept.rest().on(1.0, 0.0, 0.0), 1.0E-9);
        kept.add(0.0, 0.36, -0.4, true);
        kept.asked(3);
        kept.add(0.1, 0.0, 0.0, false);
        kept.asked(4);
        assertArrayEquals("knockback replaces, what follows adds", new double[]{0.1, 0.36, -0.4}, kept.rest().on(1.0, 0.0, 0.0), 1.0E-9);
        kept.next(true);
        assertTrue(kept.rest().isEmpty());
    }
}
