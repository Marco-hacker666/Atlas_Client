package atlas.util;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class LostMovesTest {
    private static LostMoves at(double x, double y, double z) {
        LostMoves lost = new LostMoves();
        lost.both(x, y, z, 0.0F, 0.0F);
        return lost;
    }

    @Test
    public void smallMovesAddUpUntilThePluginsAreTold() {
        LostMoves lost = at(0.0, 64.0, 0.0);
        lost.place(0.03, 64.0, 0.0);
        assertTrue(lost.apart());
        lost.place(0.06, 64.0, 0.0);
        assertTrue(lost.apart());
        lost.place(0.07, 64.0, 0.0);
        assertFalse("more than a sixteenth from where they had him", lost.apart());
    }

    @Test
    public void turningIsToldAsWell() {
        LostMoves lost = at(0.0, 64.0, 0.0);
        lost.place(0.03, 64.0, 0.0);
        lost.look(6.0F, 3.0F);
        assertTrue(lost.apart());
        lost.look(6.0F, 5.0F);
        assertFalse(lost.apart());
    }

    @Test
    public void theBeginningIsForgottenAfterSixtyPackets() {
        LostMoves lost = at(0.0, 64.0, 0.0);
        lost.place(0.0, 64.0 - LostMoves.DOWN, 0.0);
        for (int i = 0; i < 61; i++) {
            assertFalse(lost.forgotten());
            lost.empty();
        }
        lost.empty();
        assertTrue(lost.forgotten());
        assertEquals(100, lost.percent());
        lost.place(3.0, 64.0, 0.0);
        assertFalse(lost.forgotten());
        assertEquals(0, lost.percent());
    }

    @Test
    public void whoStandsStillIsNotApartHoweverLong() {
        LostMoves lost = at(0.0, 64.0, 0.0);
        for (int i = 0; i < 100; i++) {
            lost.empty();
        }
        assertFalse(lost.forgotten());
    }

    @Test
    public void knowsWhetherTheServerHasHimExactlyThere() {
        LostMoves lost = at(1.0, 64.0, 2.0);
        assertTrue(lost.at(1.0, 64.0, 2.0));
        assertFalse(lost.at(1.02, 64.0, 2.0));
        assertFalse(new LostMoves().at(0.0, 0.0, 0.0));
    }

    @Test
    public void aPutBackBeginsAnew() {
        LostMoves lost = at(0.0, 64.0, 0.0);
        lost.place(0.03, 64.0, 0.0);
        lost.putBack();
        lost.place(0.0, 64.0, 0.0);
        assertFalse(lost.apart());
        lost.place(0.0, 63.97, 0.0);
        assertTrue(lost.apart());
    }

    /** What goes up in one step has to come down by the same as gravity takes it, and too little for the plugins to be told. */
    @Test
    public void theHoverIsWhatGravityDoes() {
        assertEquals(-LostMoves.DOWN, (LostMoves.DOWN - 0.08) * 0.98, 1.0E-9);
        assertTrue(LostMoves.DOWN < 1.0 / 16.0);
        assertTrue(LostMoves.SEEN > 1.0 / 16.0);
    }
}
