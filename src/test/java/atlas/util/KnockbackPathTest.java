package atlas.util;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.*;

public class KnockbackPathTest {
    private static final KnockbackPath.Ground FLOOR = (x, y, z) -> y == 63;
    private static final KnockbackPath.Ground VOID = (x, y, z) -> false;

    private static final KnockbackPath.Ground LEDGE = (x, y, z) -> y == 63 && x < 0;

    @Test
    public void onAFloorTheFlightLands() {
        KnockbackPath.Flight flight = KnockbackPath.fly(FLOOR, -3.0, 0.5, 0.0, 64.0, 0.5, 0.0, 0.0, 0.0,
                0.6F, 0.0F, 20);
        assertFalse(flight.offEdge);
        assertTrue("y " + flight.y, flight.y > 63.0 && flight.y < 64.1);
    }

    @Test
    public void overNothingItFallsUntilTheSetDistanceWithTheDeepestDropEachTick() {
        KnockbackPath.Flight flight = KnockbackPath.fly(VOID, -3.0, 0.5, 0.0, 64.0, 0.5, 0.0, 0.0, 0.0,
                0.6F, 0.0F, 20);
        assertTrue(flight.offEdge);
        assertTrue(64.0 - flight.y > 20.0);
        assertEquals(0.0, flight.dropScore % KnockbackPath.MAX_DROP, 1.0E-9);
        assertTrue(flight.dropScore > 0.0);
    }

    @Test
    public void theBestYawSendsTheTargetOffTheLedge() {
        float yaw = KnockbackPath.bestYaw(LEDGE, -3.0, 0.5, -0.5, 64.0, 0.5, 0.0, 0.0, 0.0, 0.6F, 16, 20);
        assertFalse(Float.isNaN(yaw));

        assertTrue("yaw " + yaw, yaw >= -135.0F && yaw <= -45.0F);
    }

    @Test
    public void noLedgeNoYaw() {
        assertTrue(Float.isNaN(KnockbackPath.bestYaw(FLOOR, -3.0, 0.5, 0.0, 64.0, 0.5, 0.0, 0.0, 0.0, 0.6F,
                16, 20)));
    }

    @Test
    public void facingTheTargetTurnsNothing() {
        assertEquals(0.0F, KnockbackPath.turnedBy(0.0, 0.0, 0.0, 3.0, 0.0F), 1.0E-3F);
        assertTrue(KnockbackPath.turnedBy(0.0, 0.0, 0.0, 3.0, 90.0F) > 30.0F);
        assertEquals(0.0F, KnockbackPath.turnedBy(1.0, 1.0, 1.0, 1.0, 90.0F), 0.0F);
    }

    @Test
    public void theFeetReachAcrossTheBodysWidth() {
        KnockbackPath.Ground one = (x, y, z) -> x == 0 && y == 63 && z == 0;
        assertTrue(KnockbackPath.supported(one, 1.2, 64.0, 0.5, 0.3));
        assertFalse(KnockbackPath.supported(one, 1.4, 64.0, 0.5, 0.3));
        assertEquals(3, KnockbackPath.dropDepth(one, 0.5, 67.0, 0.5, 0.3, 24));
    }

    @Test
    public void wholeRollsIncludeBothEnds() {
        Set<Integer> seen = new HashSet<Integer>();
        for (int i = 0; i < 2000; i++) {
            int roll = KnockbackPath.rollInt(82, 80);
            assertTrue(roll >= 80 && roll <= 82);
            seen.add(roll);
        }
        assertEquals(3, seen.size());
        assertEquals(5, KnockbackPath.rollInt(5, 5));
        assertEquals(1.0, KnockbackPath.rollDouble(1.0, 1.0), 0.0);
        for (int i = 0; i < 200; i++) {
            double roll = KnockbackPath.rollDouble(5.0, -5.0);
            assertTrue(roll >= -5.0 && roll < 5.0);
        }
    }
}
