package atlas.module.modules;

import atlas.property.properties.ColorProperty;
import org.junit.Test;

import java.awt.Color;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class RadarColorsTest {
    private static int cut(Color c) {
        return ColorProperty.parseHex(String.format("%06X", c.getRGB()).substring(0, 6));
    }

    @Test
    public void theThreeGreysCutToSixDigitsAreKnownAgain() {
        assertTrue(Radar.cutColors(cut(Color.GRAY), cut(Color.DARK_GRAY), cut(Color.LIGHT_GRAY)));
    }

    @Test
    public void theGreysThemselvesAndAChoiceOfOnesOwnAreLeftAlone() {
        assertFalse(Radar.cutColors(Color.GRAY.getRGB(), Color.DARK_GRAY.getRGB(), Color.LIGHT_GRAY.getRGB()));
        assertFalse(Radar.cutColors(0xFF8080, 0x202020, 0xFFC0C0));
    }

    @Test
    public void whatIsSavedNowComesBackWhole() {
        assertEquals(Color.GRAY.getRGB(), ColorProperty.parseHex(String.format("%06X", Color.GRAY.getRGB())));
    }
}
