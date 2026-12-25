package atlas.module.modules;

import atlas.management.KnockbackModel;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class VoidZoneTest {
    private static final double DISTANCE = 2.5;
    private static final double BRIDGE = 4.0;

    private static VoidZone.Reading at(FlickPlan.Ground ground, double x, double z) {
        return VoidZone.read(new FlickPlan.Scene(ground, x - 2.0, z, x, 65.0, z, 0.0, 0.0, 0.3,
                FlickPlan.Kick.fixed(KnockbackModel.Source.LOOK, 0.87, 0.39)), DISTANCE, BRIDGE);
    }

    private static final FlickPlan.Ground ISLAND = (x, y, z) -> x < 20 && y == 64;

    private static FlickPlan.Ground bridge(int wide) {
        return (x, y, z) -> z >= 0 && z < wide && y == 64;
    }

    @Test
    public void inTheMiddleOfAnIslandIsNoZone() {
        VoidZone.Reading reading = at(ISLAND, 0.5, 0.5);
        assertEquals("no edge near", reading.toString());
        assertFalse(reading.within(DISTANCE, BRIDGE));
    }

    @Test
    public void theEdgeIsMeasuredFromTheTarget() {
        assertEquals(2.0, at(ISLAND, 18.0, 0.5).edge, 0.02);
        assertTrue(at(ISLAND, 18.0, 0.5).within(DISTANCE, BRIDGE));
        assertFalse("four blocks off, where one hit might still do it", at(ISLAND, 16.0, 0.5).within(DISTANCE, BRIDGE));
    }

    @Test
    public void aBridgeCountsByItsWidth() {
        assertEquals(1.0, at(bridge(1), 0.5, 0.5).width, 0.03);
        assertEquals(3.0, at(bridge(3), 0.5, 1.5).width, 0.03);
        assertEquals("off its middle as well", 3.0, at(bridge(3), 0.5, 0.7).width, 0.03);

        VoidZone.Reading wide = at(bridge(6), 0.5, 3.0);
        assertFalse(wide.toString(), wide.within(DISTANCE, BRIDGE));

        assertTrue(at(bridge(4), 0.5, 2.0).within(1.0, BRIDGE));
        assertFalse("bridges off", at(bridge(4), 0.5, 2.0).within(1.0, 0.0));
    }

    @Test
    public void aRailingOrAWallMakesItSafe() {
        FlickPlan.Ground fenced = (x, y, z) -> x < 20 && y == 64 || x == 19 && y < 68 && y > 64;
        assertFalse(at(fenced, 18.0, 0.5).within(DISTANCE, BRIDGE));
    }

    @Test
    public void aStepDownIsNoDropButWhatComesBehindItIs() {
        FlickPlan.Ground step = (x, y, z) -> x < 18 && y == 64 || x == 18 && y == 63;
        assertEquals(2.0, at(step, 17.0, 0.5).edge, 0.02);
        FlickPlan.Ground low = (x, y, z) -> x < 18 && y == 64 || x >= 18 && y == 62;
        assertFalse("two blocks down is a hop", at(low, 17.0, 0.5).within(DISTANCE, BRIDGE));
    }

    @Test
    public void overTheVoidAlready() {
        assertEquals(0.0, at(ISLAND, 24.0, 0.5).edge, 0.0);
    }

    @Test
    public void itDoesNotFlickerOnTheRim() {
        VoidZone zone = new VoidZone();
        Object who = new Object();
        assertFalse(zone.on(who, at(ISLAND, 14.0, 0.5), 1, DISTANCE, BRIDGE));
        assertTrue(zone.on(who, at(ISLAND, 18.0, 0.5), 2, DISTANCE, BRIDGE));
        assertTrue("half a block back", zone.on(who, at(ISLAND, 17.0, 0.5), 30, DISTANCE, BRIDGE));
        assertTrue(zone.on(who, at(ISLAND, 18.0, 0.5), 31, DISTANCE, BRIDGE));
        assertTrue("far, but only just", zone.on(who, at(ISLAND, 10.0, 0.5), 35, DISTANCE, BRIDGE));
        assertFalse("far for a while", zone.on(who, at(ISLAND, 10.0, 0.5), 42, DISTANCE, BRIDGE));
        zone.on(who, at(ISLAND, 18.0, 0.5), 50, DISTANCE, BRIDGE);
        assertFalse("somebody else, in the middle", zone.on(new Object(), at(ISLAND, 10.0, 0.5), 51, DISTANCE, BRIDGE));
    }
}
