package atlas.module.modules;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class FlickPlanTest {
    private static final double HALF = 0.3;

    private static double pushed(double px, double pz, double tx, double tz, float yaw) {
        double length = Math.hypot(tx - px, tz - pz);
        double x = (tx - px) / length * 0.4 - Math.sin(Math.toRadians(yaw)) * 0.5;
        double z = (tz - pz) / length * 0.4 + Math.cos(Math.toRadians(yaw)) * 0.5;
        double off = FlickPlan.straight(0.0, 0.0, x, z) - FlickPlan.straight(px, pz, tx, tz);
        while (off > 180.0) {
            off -= 360.0;
        }
        while (off < -180.0) {
            off += 360.0;
        }
        return off;
    }

    @Test
    public void theTargetGoesWhereItShould() {
        double[][] places = {{0, 0, 0, 3}, {1, 2, -1, 1}, {10, -4, 12.5, -5}, {0, 0, -2, 0.1}};
        for (double[] p : places) {
            float straight = FlickPlan.straight(p[0], p[1], p[2], p[3]);
            for (int push = -80; push <= 80; push += 10) {
                assertEquals(push, pushed(p[0], p[1], p[2], p[3], FlickPlan.toward(straight, push).yaw), 0.05);
            }
        }
    }

    @Test
    public void lookingStraightAtThePlaceOnlyGoesHalfWay() {
        assertEquals(25.1, FlickPlan.pushOf(45.0), 0.1);
        assertEquals(79.4, FlickPlan.lookFor(45.0), 0.1);
        assertEquals(51.3, FlickPlan.pushOf(90.0), 0.1);
    }

    @Test
    public void pullHardlyPushes() {
        float yaw = FlickPlan.pull(FlickPlan.straight(0, 0, 0, 3)).yaw;
        double along = 0.4 + Math.cos(Math.toRadians(yaw)) * 0.5;
        assertEquals(-0.1, along, 0.001);
    }

    @Test
    public void offTheSideOfABridge() {
        FlickPlan.Ground bridge = (x, y, z) -> y == 63 && x == 0;
        FlickPlan.Choice choice = FlickPlan.drop(bridge, 0.5, 0.5, 0.5, 64.0, 3.0, 0.0, 0.0, HALF);
        assertNotNull(choice);
        assertTrue("sideways: " + choice.push, Math.abs(choice.push) >= 20.0);
        assertTrue("soon: " + choice.ticks, choice.ticks >= 0 && choice.ticks <= 10);
        double push = pushed(0.5, 0.5, 0.5, 3.0, choice.yaw);
        assertEquals(choice.push, push, 0.05);
    }

    @Test
    public void straightBackOverTheEdgeNeedsNoTurn() {
        FlickPlan.Ground island = (x, y, z) -> y == 63 && z <= 3;
        FlickPlan.Choice choice = FlickPlan.drop(island, 0.5, 0.5, 0.5, 64.0, 3.0, 0.0, 0.0, HALF);
        assertNotNull(choice);
        assertEquals(0.0, choice.push, 0.0);
    }

    @Test
    public void theEdgeOnOneSideIsTheSideItGoes() {
        FlickPlan.Ground island = (x, y, z) -> y == 63 && x <= 1;
        FlickPlan.Choice choice = FlickPlan.drop(island, 0.5, 0.5, 0.5, 64.0, 3.0, 0.0, 0.0, HALF);
        assertNotNull(choice);
        double x = -Math.sin(Math.toRadians(FlickPlan.straight(0.5, 0.5, 0.5, 3.0) + choice.push));
        assertTrue("toward x = 2, went " + x, x > 0.3);
    }

    @Test
    public void nothingToPushOffOnOpenGroundOrBehindAWall() {
        assertNull(FlickPlan.drop((x, y, z) -> y <= 63, 0.5, 0.5, 0.5, 64.0, 3.0, 0.0, 0.0, HALF));
        assertNull("a step down is no drop",
                FlickPlan.drop((x, y, z) -> y <= 61 || y <= 63 && x == 0, 0.5, 0.5, 0.5, 64.0, 3.0, 0.0, 0.0, HALF));
        assertNull("walls on the bridge", FlickPlan.drop((x, y, z) -> y == 63 && x == 0 || Math.abs(x) == 1 && y >= 63 && y <= 66
                || y == 63 && x == 0, 0.5, 0.5, 0.5, 64.0, 3.0, 0.0, 0.0, HALF) != null
                ? sideOf((x, y, z) -> y == 63 && x == 0 || Math.abs(x) == 1 && y >= 63 && y <= 66) : null);
    }

    private static Object sideOf(FlickPlan.Ground ground) {
        FlickPlan.Choice choice = FlickPlan.drop(ground, 0.5, 0.5, 0.5, 64.0, 3.0, 0.0, 0.0, HALF);
        return choice == null || choice.push == 0.0 ? null : choice;
    }

    @Test
    public void theFlightTakesTheTargetsOwnMotionIn() {
        FlickPlan.Ground bridge = (x, y, z) -> y == 63 && x >= -1 && x <= 1;
        FlickPlan.Choice running = FlickPlan.drop(bridge, 0.5, 0.5, 0.5, 64.0, 3.0, 0.28, 0.0, HALF);
        assertNotNull(running);
        double x = -Math.sin(Math.toRadians(FlickPlan.straight(0.5, 0.5, 0.5, 3.0) + running.push));
        assertTrue("with its run, not against it: " + x, x > 0.0);
    }
}
