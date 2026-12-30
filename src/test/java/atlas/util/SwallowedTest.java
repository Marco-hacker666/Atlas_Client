package atlas.util;

import org.junit.After;
import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class SwallowedTest {
    @After
    public void clean() {
        Swallowed.forget();
    }

    @Test
    public void saysItOnceAndThenOnceAMinute() {
        Throwable error = new IllegalStateException("x");
        assertNotNull(Swallowed.line("HUD.draw", error, 1000L));
        for (long now = 1050L; now < 1000L + Swallowed.AGAIN_MS; now += 50L) {
            assertNull(Swallowed.line("HUD.draw", error, now));
        }
        assertTrue(Swallowed.line("HUD.draw", error, 1000L + Swallowed.AGAIN_MS).contains("1199 more"));
    }

    @Test
    public void anotherPlaceOrKindIsSaidAtOnce() {
        assertNotNull(Swallowed.line("a", new IllegalStateException(), 1L));
        assertNotNull(Swallowed.line("b", new IllegalStateException(), 1L));
        assertNotNull(Swallowed.line("a", new NullPointerException(), 1L));
        assertNull(Swallowed.line("a", new IllegalStateException(), 1L));
    }

    @Test
    public void whatTheErrorSaysStaysOut() {
        String line = Swallowed.line("a", new IllegalStateException("token=secret"), 1L);
        assertFalse(line, line.contains("secret"));
        assertTrue(line, line.contains("SwallowedTest.java:"));
    }
}
