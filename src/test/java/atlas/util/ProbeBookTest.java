package atlas.util;

import atlas.util.ProbeBook.Probe;
import atlas.util.ProbeBook.Result;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class ProbeBookTest {
    private static ProbeBook all(Result result) {
        ProbeBook book = new ProbeBook();
        for (Probe probe = ProbeBook.after(null); probe != null; probe = ProbeBook.after(probe)) {
            book.note(probe, result);
        }
        return book;
    }

    @Test
    public void everyProbeOnce() {
        assertEquals("1- 2- 3- 4- 5- 6- 7- 8- 9- 10- 11-", all(Result.BACK).line());
        assertEquals(Probe.JUMP, ProbeBook.after(null));
        assertNull(ProbeBook.after(Probe.ROOF));
    }

    @Test
    public void whatWasNotTriedIsNotAnOpening() {
        ProbeBook book = all(Result.BACK);
        book.note(Probe.JUMP, Result.PASSED);
        book.note(Probe.LADDER, Result.SKIPPED);
        assertFalse(book.opening(Probe.LADDER));
        assertFalse(book.opening(Probe.JUMP));
        assertTrue(book.line().contains("10?"));
        assertNull(book.doubt());
    }

    @Test
    public void aLadderCountsOnlyWhereTheSameStepIsPutBackElsewhere() {
        ProbeBook book = all(Result.BACK);
        book.note(Probe.JUMP, Result.PASSED);
        book.note(Probe.LADDER, Result.PASSED);
        book.note(Probe.ROOF, Result.PASSED);
        assertTrue(book.opening(Probe.LADDER));
        assertTrue(book.opening(Probe.ROOF));
        book.note(Probe.HIGH_STEP, Result.PASSED);
        assertFalse(book.opening(Probe.LADDER));
        assertTrue("many steps in a row are not forgiven by chance", book.opening(Probe.ROOF));
    }

    @Test
    public void saysWhenTheControlsAreOdd() {
        assertNotNull(all(Result.PASSED).doubt());
        assertNotNull(all(Result.BACK).doubt());
        ProbeBook book = all(Result.PASSED);
        book.note(Probe.HIGH_STEP, Result.BACK);
        assertTrue("somebody who counts first lets all short moves pass", book.doubt().contains("counts first"));
        book.note(Probe.AIR_JUMP, Result.BACK);
        assertNull(book.doubt());
    }

    @Test
    public void startsAgainEmpty() {
        ProbeBook book = all(Result.PASSED);
        book.clear();
        assertEquals("1? 2? 3? 4? 5? 6? 7? 8? 9? 10? 11?", book.line());
    }
}
