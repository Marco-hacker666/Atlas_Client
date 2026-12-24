package atlas.util;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class PingTest {
    @Test
    public void theLastRealFigureOfThisServerComesFirst() {
        assertEquals(256, Ping.without(256, 47L));
        assertEquals("no figure yet", 47, Ping.without(-1, 47L));
        assertEquals(-1, Ping.without(-1, -1L));
        assertEquals(-1, Ping.without(-1, 0L));
    }
}
