package atlas.module.modules;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class SavedDashTest {
    @Test
    public void staysBelowWhatEachOfThemForgives() {
        assertTrue(SavedDash.most(CheckGaps.GRIM) * 50 < 1000);
        assertTrue(SavedDash.most(CheckGaps.HAWK) * 50 < 2000);
        assertTrue(SavedDash.most(CheckGaps.INTAVE) < 60);
        assertTrue(SavedDash.most(CheckGaps.POLAR) <= SavedDash.most(CheckGaps.GRIM));
    }

    @Test
    public void nothingWhereItIsNotForgiven() {
        assertEquals(0, SavedDash.most(CheckGaps.NCP));
        assertEquals(0, SavedDash.most(0));
    }
}
