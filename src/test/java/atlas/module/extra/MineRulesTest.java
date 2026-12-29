package atlas.module.extra;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class MineRulesTest {
    private static final double STONE = 1.0 / 5.625;

    @Test
    public void theServerTakesABlockFromSevenTenthsOn() {
        MineRules rules = new MineRules(MineRules.Kind.INTAVE);
        assertFalse(rules.mayStop(2, STONE, 0));
        assertTrue(rules.mayStop(3, STONE, 0));
        assertFalse(rules.mayStop(3, STONE, 1));
        assertTrue(rules.mayStop(4, STONE, 1));
    }

    @Test
    public void grimsSumOfShortPausesIsNeverFull() {
        MineRules rules = new MineRules(MineRules.Kind.GRIM);
        int started = 0;
        while (rules.mayStart(1)) {
            started++;
            assertTrue("250 each, of 1000", started < 4);
        }
        assertEquals(3, started);
        assertTrue("a whole pause always goes", rules.mayStart(6));
        assertFalse(rules.mayStart(1));
        for (int i = 0; i < 5; i++) {
            rules.mayStart(6);
        }
        assertTrue(rules.mayStart(1));
    }

    @Test
    public void grimsSumOfPausesIsTakenDownAfterAFullOne() {
        MineRules rules = new MineRules(MineRules.Kind.GRIM);
        assertEquals("nothing to take down", 0, rules.pairs(6));
        while (rules.mayStart(1)) {
            assertEquals("only after a full pause", 0, rules.pairs(1));
        }
        assertTrue(rules.mayStart(6));
        assertEquals(24, rules.pairs(6));
        assertEquals("no tick for nothing after it", 56.0, rules.cost(5, STONE), 1.0E-9);
        assertEquals("once", 0, rules.pairs(6));
        rules.stopped(6, STONE);
        assertTrue(rules.mayStart(1));
        assertEquals("a tick for nothing behind a STOP", 0.0, rules.cost(5, STONE), 0.0);
        assertTrue(rules.mayStart(1));
        assertEquals("none behind a block that was let go", 56.0, rules.cost(5, STONE), 1.0E-9);
        assertTrue(rules.mayStart(1));
        assertFalse(rules.mayStart(1));
        MineRules other = new MineRules(MineRules.Kind.NCP);
        assertEquals(0, other.pairs(6));
    }

    @Test
    public void grimsSumOfEarlyBlocksIsNeverFullEither() {
        MineRules rules = new MineRules(MineRules.Kind.GRIM);
        double share = 1.0 / 15.0;
        double sum = 0.0;
        for (int block = 0; block < 40; block++) {
            int ticks = 0;
            while (!rules.mayStop(ticks, share, 0)) {
                ticks++;
            }
            double cost = rules.cost(ticks, share);
            sum = cost > 0.0 ? sum + cost : sum * 0.9;
            assertTrue(sum <= 1000.0);
            rules.stopped(ticks, share);
        }
    }

    @Test
    public void noCheatPlusOnlyAsksForTheTime() {
        MineRules rules = new MineRules(MineRules.Kind.NCP);
        assertTrue(rules.mayStart(0));
        assertEquals(0.0, rules.cost(5, STONE), 0.0);
        assertTrue(rules.cost(3, STONE) > 85.0);
    }

    @Test
    public void aSecondBlockIsPaidForOnGrimAndLeavesRoomForTheNextStart() {
        MineRules rules = new MineRules(MineRules.Kind.GRIM);
        assertTrue(rules.maySecond(6, STONE));
        rules.second(6, STONE);
        assertTrue("the block after it, one tick later", rules.canStart(1));
        assertTrue(rules.mayStart(1));
        rules.stopped(6, STONE);
        int seconds = 1;
        while (rules.maySecond(1, STONE)) {
            rules.second(1, STONE);
            assertTrue(rules.mayStart(1));
            rules.stopped(6, STONE);
            seconds++;
            assertTrue("never more than Grim's sums take", seconds < 4);
        }
        assertFalse("a block that breaks at once needs none", rules.maySecond(6, 1.0));
        assertFalse(new MineRules(MineRules.Kind.NCP).maySecond(6, STONE));
        assertTrue(new MineRules(MineRules.Kind.INTAVE).maySecond(1, STONE));
    }

    @Test
    public void askingWhetherAStartIsPossibleCostsNothing() {
        MineRules rules = new MineRules(MineRules.Kind.GRIM);
        for (int i = 0; i < 20; i++) {
            assertTrue(rules.canStart(1));
        }
        assertTrue(rules.mayStart(1));
        assertTrue(rules.mayStart(1));
        assertTrue(rules.mayStart(1));
        assertFalse(rules.canStart(1));
        assertTrue(rules.canStart(6));
    }
}
