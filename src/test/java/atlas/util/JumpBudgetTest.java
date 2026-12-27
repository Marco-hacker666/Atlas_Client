package atlas.util;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class JumpBudgetTest {
    @Test
    public void theWholeJumpFitsOnceItIsBack() {
        double cost = JumpBudget.cost(0.60, 0.11);
        for (long used : new long[]{-1L, 33000L, 60000L}) {
            double part = JumpBudget.part(cost, JumpBudget.there(used, 60000L));
            assertTrue("" + part, part > 0.99 && part <= 1.0);
            assertTrue("never more than is let by", part * cost <= JumpBudget.MOST + 1.0E-9);
        }
    }

    @Test
    public void lessRightAfterOneAndNothingAfterJoining() {
        assertEquals(0.12, JumpBudget.there(5000L, 60000L), 1.0E-9);
        assertEquals(0.33, JumpBudget.there(15000L, 60000L), 1.0E-9);
        assertEquals(0.0, JumpBudget.there(-1L, 4999L), 0.0);
        double before = 0.0;
        for (long ms = 0L; ms < 40000L; ms += 100L) {
            double there = JumpBudget.there(ms, 60000L);
            assertTrue(there >= before);
            before = there;
        }
    }
}
