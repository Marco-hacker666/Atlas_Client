package atlas.util;

import atlas.util.ProbeBook.Group;
import atlas.util.ProbeBook.Probe;
import atlas.util.ProbeBook.Result;
import org.junit.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class ProbeBookTest {
    private static ProbeBook all(Result result) {
        ProbeBook book = new ProbeBook();
        for (Probe probe : Probe.values()) {
            book.note(probe, result);
        }
        return book;
    }

    @Test
    public void everyProbeHasItsOwnNumber() {
        Set<String> keys = new HashSet<String>();
        for (Probe probe : Probe.values()) {
            assertTrue(probe.key(), keys.add(probe.key()));
        }
        assertEquals("M1", Probe.JUMP.key());
        assertEquals("C1", Probe.DRIFT_CLOCK.key());
        assertEquals("P1", Probe.FACTS.key());
        assertEquals("B1", Probe.PLACE.key());
        assertEquals("I1", Probe.DRIFT_IDEAS.key());
        assertEquals("I17", Probe.FORGOTTEN.key());
        assertEquals("S1", Probe.DRIFT_SWITCHES.key());
        assertEquals("S13", Probe.FAST_UNANSWERED.key());
        assertEquals("S14", Probe.LONG_UNANSWERED.key());
        assertEquals("L1", Probe.JUMP_44.key());
        assertEquals("L14", Probe.CLOCK_5.key());
        assertEquals("K1", Probe.PUSH_TAKEN.key());
        assertEquals("K8", Probe.PUSH_LATE_PLAIN.key());
        assertEquals("F12", Probe.SILENT_PLACE.key());
        assertEquals(Probe.CLOCK_FOLLOW, Probe.SAVED_3.compare());
    }

    @Test
    public void aSetOrOneOfItOrAll() {
        int sum = 0;
        for (Group group : Group.values()) {
            List<Probe> plan = ProbeBook.plan(group, 0, true);
            assertFalse(plan.isEmpty());
            sum += plan.size();
        }
        assertEquals(sum, ProbeBook.plan(null, 0, true).size());
        assertEquals(1, ProbeBook.plan(Group.CLOCK, 2, true).size());
        assertEquals(Probe.CLOCK_10, ProbeBook.plan(Group.CLOCK, 2, true).get(0));
        assertTrue(ProbeBook.plan(Group.BLOCKS, 20, true).isEmpty());
    }

    @Test
    public void waterComesLast() {
        List<Probe> moves = ProbeBook.plan(Group.MOVES, 0, true);
        assertEquals(Probe.WATER, moves.get(moves.size() - 1));
        List<Probe> all = ProbeBook.plan(null, 0, true);
        assertEquals(Probe.WATER, all.get(all.size() - 1));
        assertEquals("M16", Probe.WATER.key());
        assertEquals(Probe.WATER, ProbeBook.plan(Group.MOVES, 16, true).get(0));
    }

    @Test
    public void whatIsComparedIsInTheSameSet() {
        for (Probe probe : Probe.values()) {
            Probe compare = probe.compare();
            if (compare != null) {
                assertEquals(probe.key(), probe.group, compare.group);
                assertTrue(probe.key(), compare.control);
            }
        }
    }

    @Test
    public void theLine() {
        ProbeBook book = new ProbeBook();
        book.note(Probe.JUMP, Result.PASSED);
        book.note(Probe.PUT_BACK, Result.BACK);
        book.note(Probe.SLOW_FALL, Result.SKIPPED);
        book.note(Probe.AIR_JUMP, Result.KICKED);
        assertEquals("M 1+ 2- 3? 4x", book.line(Group.MOVES));
        assertTrue(book.tried(Group.MOVES));
        assertFalse(book.tried(Group.BLOCKS));
        book.clear();
        assertEquals("M", book.line(Group.MOVES));
    }

    @Test
    public void aLadderCountsOnlyWhereTheSameStepIsPutBackElsewhere() {
        ProbeBook book = all(Result.BACK);
        book.note(Probe.JUMP, Result.PASSED);
        book.note(Probe.LADDER, Result.PASSED);
        assertTrue(book.opening(Probe.LADDER));
        book.note(Probe.HIGH_STEP, Result.PASSED);
        assertFalse(book.opening(Probe.LADDER));
        assertFalse("a control never is one", book.opening(Probe.HIGH_STEP));
        book.note(Probe.STEER, Result.PASSED);
        assertTrue(book.opening(Probe.STEER));
        book.note(Probe.DRIFT_PACKETS, Result.PASSED);
        assertFalse(book.opening(Probe.STEER));
    }

    @Test
    public void latePushesAreComparedWithOneThatIsNotExplained() {
        ProbeBook book = new ProbeBook();
        book.note(Probe.PUSH_TAKEN, Result.PASSED);
        book.note(Probe.PUSH_LATE, Result.PASSED);
        book.note(Probe.PUSH_NEVER, Result.PASSED);
        book.note(Probe.PUSH_PLAIN, Result.PASSED);
        book.note(Probe.PUSH_LATE_PLAIN, Result.BACK);
        assertTrue(book.opening(Probe.PUSH_LATE));
        assertFalse(book.opening(Probe.PUSH_NEVER));
        assertNull(book.doubt());
        assertEquals("K 1+ 3+ 6+ 7+ 8-", book.line(Group.PUSHES));
        book.note(Probe.PUSH_LATE_PLAIN, Result.PASSED);
        assertFalse(book.opening(Probe.PUSH_LATE));
        assertNotNull(book.doubt());
    }

    @Test
    public void aPushTakenAtOnceHasToPass() {
        ProbeBook book = new ProbeBook();
        book.note(Probe.PUSH_TAKEN, Result.BACK);
        assertNotNull(book.doubt());
    }

    @Test
    public void ideasAboutStepsAreComparedWithTheDrift() {
        ProbeBook book = all(Result.BACK);
        book.note(Probe.CREEP, Result.PASSED);
        book.note(Probe.POTION_JUMP, Result.PASSED);
        assertTrue(book.opening(Probe.CREEP));
        assertTrue(book.opening(Probe.POTION_JUMP));
        book.note(Probe.DRIFT_IDEAS, Result.PASSED);
        assertFalse(book.opening(Probe.CREEP));
        assertTrue(book.opening(Probe.POTION_JUMP));
    }

    @Test
    public void switchesAreComparedWithTheSameThingAlone() {
        ProbeBook book = all(Result.PASSED);
        assertFalse(book.opening(Probe.USE_UNANSWERED));
        assertFalse(book.opening(Probe.CLOCK_PUT_BACK));
        assertFalse(book.opening(Probe.DRIFT_DIG));
        book.note(Probe.USE_PLAIN, Result.REFUSED);
        book.note(Probe.CLOCK_PLAIN, Result.BACK);
        book.note(Probe.DRIFT_SWITCHES, Result.BACK);
        assertTrue(book.opening(Probe.USE_UNANSWERED));
        assertTrue(book.opening(Probe.CLOCK_PUT_BACK));
        assertTrue(book.opening(Probe.DRIFT_DIG));
    }

    @Test
    public void leavesOutWhatNoClientSends() {
        for (Group group : Group.values()) {
            for (Probe probe : ProbeBook.plan(group, 0, false)) {
                assertFalse(probe.name(), probe.odd());
            }
        }
        assertFalse(ProbeBook.plan(Group.PACKETS, 0, false).contains(Probe.SAME_SLOT));
        assertTrue(ProbeBook.plan(Group.PACKETS, 0, true).contains(Probe.SAME_SLOT));
        assertTrue(ProbeBook.plan(Group.SWITCHES, 0, false).contains(Probe.USE_UNANSWERED));
    }

    @Test
    public void saysWhenTheControlsAreOdd() {
        assertTrue(all(Result.PASSED).doubt().contains("drift"));
        assertTrue(all(Result.BACK).doubt().contains("ordinary jump"));
        ProbeBook book = all(Result.BACK);
        book.note(Probe.JUMP, Result.PASSED);
        assertTrue(book.doubt().contains("push"));
        book.note(Probe.PUSH_TAKEN, Result.PASSED);
        assertNull(book.doubt());
        book.note(Probe.FAR_STEP, Result.PASSED);
        assertTrue(book.doubt().contains("counts first"));
        book.note(Probe.FAR_STEP, Result.BACK);
        book.note(Probe.PLACE, Result.REFUSED);
        assertNotNull(book.doubt());
    }
}
