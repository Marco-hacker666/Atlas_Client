package atlas.ui.impl.clickgui.atlas;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class LightGlassTest {
    @Test
    public void theDefaultsLookAsTheyDid() {
        assertEquals(72.0F, AtlasTheme.lightOpacity(42), 0.001F);
        assertEquals(1.12F, AtlasTheme.lightBrightness(62), 0.001F);
    }

    @Test
    public void everyStopChangesSomething() {
        for (int set = 0; set < 90; set++) {
            assertTrue("opacity " + set, AtlasTheme.lightOpacity(set + 1) > AtlasTheme.lightOpacity(set));
        }
        for (int set = 30; set < 130; set++) {
            assertTrue("brightness " + set, AtlasTheme.lightBrightness(set + 1) > AtlasTheme.lightBrightness(set));
        }
    }

    @Test
    public void lightGlassStaysThickEnoughToReadOn() {
        assertTrue(AtlasTheme.lightOpacity(0) >= 50.0F);
        assertTrue(AtlasTheme.lightOpacity(90) <= 100.0F);
    }
}
