package atlas.management;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class CombatTracesTest {
    @Test
    public void aHitWhileTheSwordIsUp() {
        SwordTrace sword = new SwordTrace();
        sword.up(1000L);
        sword.down(1150L);
        SwordTrace.Verdict verdict = sword.at(1100L);
        assertTrue(verdict.up);
        assertEquals("sword up 100 ms before it, down 50 ms after", verdict.toString());
        assertTrue("the moment it goes up counts", sword.at(1000L).up);
        assertFalse("the moment it comes down does not", sword.at(1150L).up);
    }

    @Test
    public void stillUp() {
        SwordTrace sword = new SwordTrace();
        sword.up(1000L);
        assertEquals("sword up 40 ms before it, still up", sword.at(1040L).toString());
    }

    @Test
    public void downTooEarlyOrUpTooLateWhicheverWasNearer() {
        SwordTrace sword = new SwordTrace();
        sword.up(1000L);
        sword.down(1100L);
        sword.up(1400L);
        assertEquals("sword down 80 ms too early", sword.at(1180L).toString());
        assertEquals("sword up 60 ms too late", sword.at(1340L).toString());
        assertEquals("sword up 200 ms too late", sword.at(800L).toString());
        assertEquals("no block near it", sword.at(100L).toString());
    }

    @Test
    public void aSecondUseWhileItIsUpIsTheSameBlock() {
        SwordTrace sword = new SwordTrace();
        sword.up(1000L);
        sword.up(1050L);
        sword.down(1100L);
        sword.down(1120L);
        assertEquals("sword up 60 ms before it, down 40 ms after", sword.at(1060L).toString());
    }

    @Test
    public void onlyTheLastBlocksAreKept() {
        SwordTrace sword = new SwordTrace();
        for (int i = 0; i < 100; i++) {
            sword.up(i * 100L);
            sword.down(i * 100L + 50L);
        }
        assertTrue(sword.at(9920L).up);
        assertTrue(sword.at(6820L).up);
        assertFalse("forgotten", sword.at(6720L).up);
    }

    private static List<String> list(String... lines) {
        return java.util.Arrays.asList(lines);
    }

    @Test
    public void aFightBegunWithTheWeapon() {
        WeaponTrace trace = new WeaponTrace();
        assertEquals(list("vs Bob | first attack with Iron Sword | AutoWeapon changed nothing"),
                trace.attack(1, "Bob", 100, "Iron Sword", true));
        assertTrue("one line a fight", trace.attack(1, "Bob", 110, "Iron Sword", true).isEmpty());
        assertEquals(0, trace.wrongFirst);
    }

    @Test
    public void theWaitAndTheAttacksBeforeIt() {
        WeaponTrace trace = new WeaponTrace();
        assertTrue(trace.attack(1, "Bob", 100, "Wool", false).isEmpty());
        assertTrue(trace.attack(1, "Bob", 101, "Wool", false).isEmpty());
        trace.changed(102, 2, 1.8F);
        assertEquals(list("vs Bob | first attack with Wool | Iron Sword after 2 attacks, 3t"
                        + " | AutoWeapon changed the slot 2t after the first attack (waited 2t, drew 1.8)"),
                trace.attack(1, "Bob", 103, "Iron Sword", true));
        assertEquals(1, trace.fights);
        assertEquals(1, trace.wrongFirst);
        assertEquals(2, trace.wrongAttacks);
    }

    @Test
    public void aFightWhereItNeverCameOut() {
        WeaponTrace trace = new WeaponTrace();
        trace.attack(1, "Bob", 100, "Wool", false);
        assertTrue(trace.tick(160).isEmpty());
        assertEquals(list("vs Bob | 1 attack with Wool, the weapon never came out | AutoWeapon changed nothing"),
                trace.tick(161));
        assertTrue(trace.tick(162).isEmpty());
        List<String> none = new ArrayList<String>();
        trace.end(none);
        assertTrue(none.isEmpty());
    }

    @Test
    public void framesOfATickAreOneTurn() {
        CloseAimTrace trace = new CloseAimTrace();
        assertNull(trace.tick(0.0F, 0.0F));
        for (int frame = 0; frame < 3; frame++) {
            trace.turn(1, "Bob", 0.6, 0.5, 2.0F, 1.0F, 30.0F, false, false);
        }
        assertNull(trace.tick(6.0F, 3.0F));
        trace.turn(1, "Bob", 0.3, 0.5, 0.0F, 0.0F, 62.0F, true, true);
        assertNull(trace.tick(6.0F, 3.0F));
        String line = null;
        for (int i = 0; i < CloseAimTrace.IDLE_TICKS; i++) {
            assertNull(line);
            line = trace.tick(6.0F, 3.0F);
        }
        assertEquals("point-blank with Bob | 2t | nearest 0.30, 0.50 higher | assist turned at most 6.0 yaw 3.0 pitch"
                + " a tick, 6 / 3 in all | view at most 6.0 / 3.0 a tick | steepest pitch asked 62"
                + " | left alone: yaw 1t, pitch 1t", line);
        assertEquals(1, trace.times);
        assertEquals(6.0F, trace.worstYaw, 0.0F);
    }

    @Test
    public void totalsCountOnlyWhatCostHealth() {
        HitTotals totals = new HitTotals();
        assertFalse(totals.any());
        totals.add(false, false, 4.0F);
        totals.add(true, true, 2.0F);
        totals.add(true, true, 3.0F);
        totals.add(true, false, 0.0F);
        assertEquals("blocked: first hits 0/1, next hits 2/3 | average blocked 2.50 hp (2), open 4.00 hp (1)",
                totals.toString());
        totals.clear();
        assertFalse(totals.any());
    }
}
