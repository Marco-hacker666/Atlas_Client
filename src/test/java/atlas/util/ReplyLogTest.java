package atlas.util;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class ReplyLogTest {
    @Test
    public void timesFromTheStartAndFromTheOddThing() {
        ReplyLog log = new ReplyLog();
        log.begin(1000L);
        log.got("health 20.0, food 20", 1010L);
        log.sent("ahead 1.2", 1050L);
        log.got("position, 0.000 0.000 -1.200 from him", 1290L);
        log.got("push 0 0 0", 1300L);
        assertEquals("position, 0.000 0.000 -1.200 from him after 240 ms", log.brief());
        List<String> lines = log.lines();
        assertEquals(4, lines.size());
        assertEquals("   +50 ms > ahead 1.2", lines.get(1));
        assertEquals("  +290 ms < position, 0.000 0.000 -1.200 from him", lines.get(2));
    }

    @Test
    public void theLastThingBeforeTheAnswerIsWhatIsAnswered() {
        ReplyLog log = new ReplyLog();
        log.begin(0L);
        log.sent("a packet", 0L);
        log.sent("a step", 500L);
        log.got("position", 730L);
        log.sent("later", 800L);
        assertEquals("position after 230 ms", log.brief());
    }

    @Test
    public void anythingTellsMoreThanABlock() {
        ReplyLog log = new ReplyLog();
        log.begin(0L);
        log.sent("a click", 0L);
        log.got(ReplyLog.BLOCK + "0 0 0 from him: tile.stone", 200L);
        assertTrue(log.brief().startsWith(ReplyLog.BLOCK));
        log.got("push 0.1 0.4 0.0", 260L);
        assertEquals("push 0.1 0.4 0.0 after 260 ms", log.brief());
    }

    @Test
    public void confirmationsAreCountedTogether() {
        ReplyLog log = new ReplyLog();
        log.begin(0L);
        assertNull(log.rhythm());
        for (int i = 0; i < 21; i++) {
            log.confirmation(-100 - i, false, i * 50L);
        }
        assertEquals("21 confirmations, 20 a second, ids -100 to -120, each -1", log.rhythm());
        log.confirmation(-500, true, 1050L);
        assertTrue(log.rhythm(), log.rhythm().contains("not in even steps") && log.rhythm().contains("21 say no"));
        assertEquals(1, log.lines().size());
        log.begin(0L);
        assertNull(log.rhythm());
        assertEquals("", log.brief());
    }

    @Test
    public void itDoesNotGrowForever() {
        ReplyLog log = new ReplyLog();
        log.begin(0L);
        for (int i = 0; i < 500; i++) {
            log.got("health", i);
        }
        List<String> lines = log.lines();
        assertTrue(lines.size() < 60);
        assertTrue(lines.get(lines.size() - 1).contains("more"));
    }
}
