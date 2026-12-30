package atlas.util;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class ConfirmationsTest {
    @Test
    public void beforePingsOnlyWindowZeroAsks() {
        assertEquals(Integer.valueOf(-448), Confirmations.question(0, -448, false));
        assertNull("a click in a chest", Confirmations.question(3, 12, false));
    }

    @Test
    public void aPingHasItsNumberWhereTheWindowWas() {
        assertEquals(Integer.valueOf(-448), Confirmations.question(-448, 0, true));
        assertEquals(Integer.valueOf(0), Confirmations.question(0, 0, true));
    }
}
