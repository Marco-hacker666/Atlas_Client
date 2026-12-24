package atlas.util;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class EndedUseTest {
    private static final Object ME = new Object();
    private final EndedUse use = new EndedUse();

    private void tick(boolean before, boolean after, int held, int told) {
        this.use.before(before);
        this.use.after(ME, after, held, told);
    }

    @Test
    public void aSlotPutBackBeforeThePacketOwesARelease() {
        this.tick(true, false, 1, 0);
        assertTrue(this.use.owed(ME, 0, 0));
        assertFalse("once", this.use.owed(ME, 0, 0));
    }

    @Test
    public void aSlotPacketSaysItItself() {
        this.tick(true, false, 1, 0);
        assertFalse(this.use.owed(ME, 1, 0));
        assertFalse("and the way back needs nothing more", this.use.owed(ME, 0, 0));
    }

    @Test
    public void aUseThatGoesOnOrEndedOtherwiseOwesNothing() {
        this.tick(true, true, 1, 0);
        assertFalse(this.use.owed(ME, 0, 0));
        this.tick(false, false, 1, 0);
        assertFalse(this.use.owed(ME, 0, 0));

        this.tick(true, false, 0, 0);
        assertFalse(this.use.owed(ME, 0, 0));
    }

    @Test
    public void anotherPlayerOwesNothing() {
        this.tick(true, false, 1, 0);
        assertFalse("after a respawn", this.use.owed(new Object(), 0, 0));
    }
}
