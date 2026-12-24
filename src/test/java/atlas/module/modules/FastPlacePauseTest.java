package atlas.module.modules;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FastPlacePauseTest {
    @Test
    public void noBlockIsClickedDuringACorrection() {
        assertTrue(FastPlace.stopsClick(true, true, false));
    }

    @Test
    public void everythingElseIsLeftAlone() {
        assertFalse(FastPlace.stopsClick(false, true, false));
        assertFalse(FastPlace.stopsClick(true, false, false));
        assertFalse(FastPlace.stopsClick(true, true, true));
    }
}
