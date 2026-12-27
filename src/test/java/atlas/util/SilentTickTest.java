package atlas.util;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SilentTickTest {
    @Test
    public void oneTickForEveryTimeAsked() {
        SilentTick.clear();
        assertFalse(SilentTick.take());
        SilentTick.ask();
        assertTrue(SilentTick.take());
        assertFalse(SilentTick.take());
        SilentTick.ask();
        SilentTick.clear();
        assertFalse(SilentTick.take());
    }
}
