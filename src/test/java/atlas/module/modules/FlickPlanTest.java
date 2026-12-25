package atlas.module.modules;

import atlas.management.KnockbackModel;
import org.junit.Test;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class FlickPlanTest {
    private static final double HALF = 0.3;
    private static final double SPRINT = 0.5;

    private static FlickPlan.Scene scene(FlickPlan.Ground ground, double motionX, double along, double scale) {
        return new FlickPlan.Scene(ground, 0.5, 0.5, 0.5, 64.0, 3.0, motionX, 0.0, HALF, FlickPlan.Kick.mixed(along, scale));
    }

    private static FlickPlan.Scene lined(FlickPlan.Ground ground, double px, double pz) {
        return new FlickPlan.Scene(ground, px, pz, 0.5, 64.0, 3.0, 0.0, 0.0, HALF,
                FlickPlan.Kick.fixed(KnockbackModel.Source.LINE, 0.72, 0.32));
    }

    private static FlickPlan.Choice drop(FlickPlan.Ground ground) {
        return FlickPlan.drop(scene(ground, 0.0, SPRINT, 0.85));
    }

    private static double pushed(double px, double pz, double tx, double tz, float yaw, double along) {
        double length = Math.hypot(tx - px, tz - pz);
        double x = (tx - px) / length * 0.4 - Math.sin(Math.toRadians(yaw)) * along;
        double z = (tz - pz) / length * 0.4 + Math.cos(Math.toRadians(yaw)) * along;
        double off = FlickPlan.straight(0.0, 0.0, x, z) - FlickPlan.straight(px, pz, tx, tz);
        while (off > 180.0) {
            off -= 360.0;
        }
        while (off < -180.0) {
            off += 360.0;
        }
        return off;
    }

    private static boolean falls(FlickPlan.Ground ground, float yaw, double along, double scale) {
        double vx = -Math.sin(Math.toRadians(yaw)) * along * scale;
        double vz = (0.4 + Math.cos(Math.toRadians(yaw)) * along) * scale;
        double vy = 0.4 * scale;
        double x = 0.5;
        double y = 64.0;
        double z = 3.0;
        for (int t = 0; t < 60; t++) {
            x += vx;
            z += vz;
            double next = y + vy;
            for (int cell = (int) Math.floor(y - 1.0E-6); vy < 0.0 && cell >= (int) Math.floor(next); cell--) {
                for (double bx = x - HALF; bx <= x + HALF; bx += HALF) {
                    for (double bz = z - HALF; bz <= z + HALF; bz += HALF) {
                        if (ground.solid((int) Math.floor(bx), cell, (int) Math.floor(bz))) {
                            return false;
                        }
                    }
                }
            }
            y = next;
            vy = (vy - 0.08) * 0.98;
            vx *= t == 0 ? 0.546 : 0.91;
            vz *= t == 0 ? 0.546 : 0.91;
            if (y < 58.0) {
                return true;
            }
        }
        return false;
    }

    @Test
    public void theTargetGoesWhereItShould() {
        double[][] places = {{0, 0, 0, 3}, {1, 2, -1, 1}, {10, -4, 12.5, -5}, {0, 0, -2, 0.1}};
        for (double[] p : places) {
            float straight = FlickPlan.straight(p[0], p[1], p[2], p[3]);
            for (double along : new double[]{0.5, 1.0, 1.5}) {
                for (int push = -40; push <= 40; push += 10) {
                    FlickPlan.Choice choice = FlickPlan.toward(straight, push, FlickPlan.Kick.mixed(along, 1.0));
                    assertEquals(push, pushed(p[0], p[1], p[2], p[3], choice.yaw, along), 0.05);
                    assertEquals(push, choice.push, 0.05);
                }
            }
        }
    }

    @Test
    public void lookingStraightAtThePlaceOnlyGoesHalfWay() {
        assertEquals(25.1, FlickPlan.pushOf(45.0, SPRINT), 0.1);
        assertEquals(79.4, FlickPlan.lookFor(45.0, SPRINT), 0.1);
        assertTrue("Knockback takes less turning", FlickPlan.lookFor(45.0, 1.0) < 62.0);
    }

    @Test
    public void neverFurtherThanTheHitsThatLand() {
        assertEquals(FlickPlan.MAX_LOOK, FlickPlan.toward(0.0F, 80.0, FlickPlan.Kick.mixed(SPRINT, 1.0)).look, 0.0);
        FlickPlan.Ground bridge = (x, y, z) -> y == 63 && x == 0;
        FlickPlan.Choice choice = drop(bridge);
        assertNotNull(choice);
        assertTrue(Math.abs(choice.look) <= FlickPlan.MAX_LOOK);
    }

    @Test
    public void pullHardlyPushes() {
        float yaw = FlickPlan.pull(FlickPlan.straight(0, 0, 0, 3), FlickPlan.Kick.mixed(SPRINT, 1.0)).yaw;
        assertEquals(-0.1, 0.4 + Math.cos(Math.toRadians(yaw)) * 0.5, 0.001);
    }

    @Test
    public void offTheSideOfABridge() {
        FlickPlan.Ground bridge = (x, y, z) -> y == 63 && x == 0;
        FlickPlan.Choice choice = drop(bridge);
        assertNotNull(choice);
        assertTrue(choice.turns());
        assertTrue("soon: " + choice.ticks, choice.ticks >= 0 && choice.ticks <= 10);
        assertTrue("and it does fall", falls(bridge, choice.yaw, SPRINT, 0.85));
    }

    @Test
    public void straightBackOverTheEdgeNeedsNoTurn() {
        FlickPlan.Choice choice = drop((x, y, z) -> y == 63 && z <= 3);
        assertNotNull(choice);
        assertFalse(choice.turns());
    }

    @Test
    public void theEdgeOnOneSideIsTheSideItGoes() {
        FlickPlan.Ground island = (x, y, z) -> y == 63 && x <= 1;
        FlickPlan.Choice choice = drop(island);
        assertNotNull(choice);
        double x = -Math.sin(Math.toRadians(FlickPlan.straight(0.5, 0.5, 0.5, 3.0) + choice.push));
        assertTrue("toward x = 2, went " + x, x > 0.3);
        assertTrue(falls(island, choice.yaw, SPRINT, 0.85));
    }

    @Test
    public void noTurnForNothing() {
        assertNull("open ground", drop((x, y, z) -> y <= 63));
        assertNull("a step down is no drop", drop((x, y, z) -> y <= 61 || y <= 63 && x == 0));
        assertNull("too far to be thrown", drop((x, y, z) -> y == 63 && Math.abs(x) <= 6 && z <= 14));
        FlickPlan.Ground walled = (x, y, z) -> y == 63 && x == 0 || Math.abs(x) == 1 && y >= 63 && y <= 66;
        FlickPlan.Choice choice = drop(walled);
        assertTrue("between walls only straight on is left", choice == null || !choice.turns());
    }

    @Test
    public void aWeakerServerReachesLess() {
        FlickPlan.Ground wide = (x, y, z) -> y == 63 && x <= 2 && x >= -30;
        assertNotNull(FlickPlan.drop(scene(wide, 0.0, 1.0, 1.0)));
        assertNull("half the push does not get there", FlickPlan.drop(scene(wide, 0.0, SPRINT, 0.4)));
    }

    @Test
    public void theFlightTakesTheTargetsOwnMotionIn() {
        FlickPlan.Choice running = FlickPlan.drop(scene((x, y, z) -> y == 63 && x >= -1 && x <= 1, 0.28, SPRINT, 0.85));
        assertNotNull(running);
        double x = -Math.sin(Math.toRadians(FlickPlan.straight(0.5, 0.5, 0.5, 3.0) + running.push));
        assertTrue("with its run, not against it: " + x, x > 0.0);
    }

    @Test
    public void everyTurnIsAnotherAndStillWorks() {
        FlickPlan.Ground[] grounds = {(x, y, z) -> y == 63 && x == 0, (x, y, z) -> y == 63 && x <= 1};
        Random random = new Random(11L);
        for (FlickPlan.Ground ground : grounds) {
            FlickPlan.Scene scene = scene(ground, 0.0, SPRINT, 0.85);
            FlickPlan.Choice best = FlickPlan.drop(scene);
            Set<Integer> looks = new HashSet<Integer>();
            double last = 0.0;
            int close = 0;
            for (int i = 0; i < 200; i++) {
                FlickPlan.Choice choice = FlickPlan.varied(scene, best, random, last);
                assertTrue("still over the edge at " + choice.look, falls(ground, choice.yaw, SPRINT, 0.85));
                assertTrue(Math.abs(choice.look) <= FlickPlan.MAX_LOOK + 3.0);
                close += Math.abs(choice.look - last) < FlickPlan.UNLIKE ? 1 : 0;
                last = choice.look;
                looks.add((int) Math.round(choice.look * 10.0));
            }
            assertEquals("none like the one before", 0, close);
            assertTrue("only " + looks.size() + " different", looks.size() > 60);
        }
    }

    @Test
    public void thePitchMovesToo() {
        Random random = new Random(3L);
        float last = 0.0F;
        for (int i = 0; i < 200; i++) {
            float now = FlickPlan.nudge(random, 9.0F, last);
            assertTrue(Math.abs(now) <= 9.0F && Math.abs(now - last) >= 1.5F);
            last = now;
        }
    }

    @Test
    public void noTurnWhereTheLookDoesNotCount() {
        FlickPlan.Choice choice = FlickPlan.drop(lined((x, y, z) -> y == 63 && x == 0, 0.5, 0.5));
        assertTrue(choice == null || !choice.turns());
        FlickPlan.Kick kick = FlickPlan.Kick.fixed(KnockbackModel.Source.LINE, 0.72, 0.32);
        for (double look = -80.0; look <= 80.0; look += 20.0) {
            assertEquals(0.0, kick.push(look), 0.0);
        }
    }

    @Test
    public void whereTheKnockbackIsTheLookTheTurnIsThePush() {
        FlickPlan.Kick kick = FlickPlan.Kick.fixed(KnockbackModel.Source.LOOK, 0.72, 0.32);
        assertEquals(40.0, FlickPlan.toward(10.0F, 40.0, kick).push, 0.0);
        assertEquals(50.0, FlickPlan.toward(10.0F, 40.0, kick).yaw, 0.001);
    }

    @Test
    public void strafingLinesItUp() {
        FlickPlan.Ground[] grounds = {(x, y, z) -> y == 63 && x <= 1, (x, y, z) -> y == 63 && x >= -1,
                (x, y, z) -> y == 63 && (x == 0 || z <= 2)};
        for (FlickPlan.Ground ground : grounds) {
            double px = 0.5;
            double pz = 0.5;
            double off = FlickPlan.offLine(lined(ground, px, pz));
            int steps = 0;
            while (!Double.isNaN(off) && FlickPlan.strafeFor(off) != 0 && steps < 40) {
                double left = Math.toRadians(FlickPlan.straight(px, pz, 0.5, 3.0) - 90.0 * FlickPlan.strafeFor(off));
                px -= Math.sin(left) * 0.2;
                pz += Math.cos(left) * 0.2;
                off = FlickPlan.offLine(lined(ground, px, pz));
                steps++;
            }
            assertEquals("lined up after " + steps, 0.0, off, 0.0);
            assertTrue("within a second and a half", steps > 0 && steps <= 25);
            double yaw = Math.toRadians(FlickPlan.straight(px, pz, 0.5, 3.0));
            assertTrue("and it falls", fallsAlong(ground, -Math.sin(yaw) * 0.72, Math.cos(yaw) * 0.72, 0.32));
        }
    }

    private static boolean fallsAlong(FlickPlan.Ground ground, double vx, double vz, double vy) {
        double x = 0.5;
        double y = 64.0;
        double z = 3.0;
        for (int t = 0; t < 60; t++) {
            x += vx;
            z += vz;
            double next = y + vy;
            for (int cell = (int) Math.floor(y - 1.0E-6); vy < 0.0 && cell >= (int) Math.floor(next); cell--) {
                for (double bx = x - HALF; bx <= x + HALF; bx += HALF) {
                    for (double bz = z - HALF; bz <= z + HALF; bz += HALF) {
                        if (ground.solid((int) Math.floor(bx), cell, (int) Math.floor(bz))) {
                            return false;
                        }
                    }
                }
            }
            y = next;
            vy = (vy - 0.08) * 0.98;
            vx *= t == 0 ? 0.546 : 0.91;
            vz *= t == 0 ? 0.546 : 0.91;
            if (y < 58.0) {
                return true;
            }
        }
        return false;
    }

    @Test
    public void noLineMeansNoStrafe() {
        double off = FlickPlan.offLine(lined((x, y, z) -> y <= 63, 0.5, 0.5));
        assertTrue(Double.isNaN(off));
        assertEquals(0, FlickPlan.strafeFor(off));
        assertEquals(0, FlickPlan.strafeFor(0.0));
        assertEquals(1, FlickPlan.strafeFor(30.0));
        assertEquals(-1, FlickPlan.strafeFor(-30.0));
    }

    private static FlickPlan.Scene look(FlickPlan.Ground ground, double x, double y, double z) {
        return new FlickPlan.Scene(ground, x, z - 2.5, x, y, z, 0.0, 0.0, HALF, FlickPlan.Kick.fixed(KnockbackModel.Source.LOOK, 0.72, 0.32));
    }

    private static double toX(FlickPlan.Scene scene, FlickPlan.Choice choice) {
        return -Math.sin(Math.toRadians(scene.straight + choice.push));
    }

    @Test
    public void fiveBlocksFromTheEdgeCounts() {
        FlickPlan.Ground plain = (x, y, z) -> y == 63 && x <= 5;
        FlickPlan.Scene scene = look(plain, 1.0, 64.0, 3.5);
        assertNull("no single hit gets there", FlickPlan.drop(scene));
        FlickPlan.Choice choice = FlickPlan.nearest(scene, 5.0);
        assertNotNull(choice);
        assertTrue(choice.nearer());
        assertTrue("toward it: " + toX(scene, choice), toX(scene, choice) > 0.9);
        assertEquals(5.0, choice.edge, 0.8);
        assertNull("eight blocks off with a range of five", FlickPlan.nearest(look(plain, -2.0, 64.0, 3.5), 5.0));
        assertNotNull(FlickPlan.nearest(look(plain, -2.0, 64.0, 3.5), 8.0));
    }

    @Test
    public void onWhicheverSideItIs() {
        FlickPlan.Ground left = (x, y, z) -> y == 63 && x >= -4;
        FlickPlan.Ground right = (x, y, z) -> y == 63 && x <= 4;
        FlickPlan.Ground behind = (x, y, z) -> y == 63 && z <= 7;
        FlickPlan.Scene scene = look(left, 0.5, 64.0, 3.5);
        assertTrue(toX(scene, FlickPlan.nearest(scene, 5.0)) < -0.9);
        scene = look(right, 0.5, 64.0, 3.5);
        assertTrue(toX(scene, FlickPlan.nearest(scene, 5.0)) > 0.9);
        assertFalse("behind it: no turn", FlickPlan.nearest(look(behind, 0.5, 64.0, 3.5), 5.0).turns());
        assertNull(FlickPlan.nearest(look((x, y, z) -> y <= 63, 0.5, 64.0, 3.5), 8.0));
    }

    @Test
    public void theNearerOfTwo() {
        FlickPlan.Scene scene = look((x, y, z) -> y == 63 && x >= -2 && x <= 5, 1.5, 64.0, 3.5);
        FlickPlan.Choice choice = FlickPlan.nearest(scene, 5.0);
        assertTrue("3.5 blocks one way, 4.5 the other", toX(scene, choice) < 0.0);
    }

    @Test
    public void notThroughAWall() {
        FlickPlan.Ground fenced = (x, y, z) -> y == 63 && x >= -4 && x <= 3 || x == 3 && y >= 63 && y <= 66;
        FlickPlan.Scene scene = look(fenced, 0.5, 64.0, 3.5);
        assertTrue("the other side", toX(scene, FlickPlan.nearest(scene, 5.0)) < 0.0);
        FlickPlan.Ground room = (x, y, z) -> y == 63 || Math.max(Math.abs(x), Math.abs(z - 3)) == 3 && y >= 63 && y <= 66;
        assertNull(FlickPlan.nearest(look(room, 0.5, 64.0, 3.5), 8.0));
    }

    @Test
    public void downAStepAndOnASlab() {
        FlickPlan.Ground steps = (x, y, z) -> y == 63 && x <= 1 || y == 61 && x == 2 || y == 60 && x == 3;
        FlickPlan.Scene scene = look(steps, 0.0, 64.0, 3.5);
        assertTrue(toX(scene, FlickPlan.nearest(scene, 5.0)) > 0.7);
        FlickPlan.Choice slab = FlickPlan.nearest(look((x, y, z) -> y == 63 && x <= 4, 0.5, 63.5, 3.5), 5.0);
        assertNotNull("the floor is half a block", slab);
    }

    @Test
    public void hitInTheAirItGetsFurther() {
        FlickPlan.Ground island = (x, y, z) -> y == 63 && x <= 3;
        assertNull("from the ground it does not get there", FlickPlan.drop(look(island, 0.4, 64.0, 3.5)));
        assertNotNull(FlickPlan.drop(look(island, 0.4, 65.0, 3.5)));
    }

    @Test
    public void hitAfterHitItGoesOver() {
        FlickPlan.Ground platform = (x, y, z) -> y == 63 && Math.abs(x) <= 5 && Math.abs(z) <= 5;
        Random random = new Random(5L);
        int most = 0;
        for (int fight = 0; fight < 200; fight++) {
            double x = 0.5 + (random.nextDouble() - 0.5) * 2.0;
            double z = 0.5 + (random.nextDouble() - 0.5) * 2.0;
            double from = random.nextDouble() * Math.PI * 2.0;
            double px = x + Math.cos(from) * 2.6;
            double pz = z + Math.sin(from) * 2.6;
            double last = 0.0;
            int hits = 0;
            boolean fell = false;
            while (!fell && hits < 12) {
                FlickPlan.Scene scene = new FlickPlan.Scene(platform, px, pz, x, 64.0, z, 0.0, 0.0, HALF,
                        FlickPlan.Kick.fixed(KnockbackModel.Source.LOOK, 0.72, 0.32));
                FlickPlan.Choice choice = FlickPlan.drop(scene);
                if (choice == null) {
                    choice = FlickPlan.nearest(scene, 5.0);
                }
                double yaw = Math.toRadians(scene.straight);
                if (choice != null) {
                    choice = FlickPlan.varied(scene, choice, random, last);
                    last = choice.look;
                    yaw = Math.toRadians(scene.straight + choice.push);
                }
                hits++;
                double vx = -Math.sin(yaw) * 0.72;
                double vz = Math.cos(yaw) * 0.72;
                for (int t = 0; t < 10; t++) {
                    x += vx;
                    z += vz;
                    vx *= t == 0 ? 0.546 : 0.91;
                    vz *= t == 0 ? 0.546 : 0.91;

                    double back = Math.hypot(px - x, pz - z);
                    vx += (px - x) / back * 0.026;
                    vz += (pz - z) / back * 0.026;
                }
                fell = FlickPlan.deep(platform, x, 64.0, z, HALF);
                double gap = Math.hypot(px - x, pz - z);
                px = x + (px - x) / gap * 2.6;
                pz = z + (pz - z) / gap * 2.6;
            }
            assertTrue("after 12 hits still on it", fell);
            most = Math.max(most, hits);
        }
        assertTrue("at most " + most, most <= 5);
    }

    @Test
    public void everyTurnTowardItIsAnother() {
        FlickPlan.Ground plain = (x, y, z) -> y == 63 && x <= 5;
        FlickPlan.Scene scene = look(plain, 1.0, 64.0, 3.5);
        FlickPlan.Choice best = FlickPlan.nearest(scene, 5.0);
        Random random = new Random(8L);
        Set<Integer> looks = new HashSet<Integer>();
        double last = 0.0;
        for (int i = 0; i < 200; i++) {
            FlickPlan.Choice choice = FlickPlan.varied(scene, best, random, last);
            assertTrue("no further than a block more: " + choice.edge, choice.edge <= best.edge + 1.3);
            assertTrue(Math.abs(choice.look - last) >= FlickPlan.UNLIKE);
            last = choice.look;
            looks.add((int) Math.round(choice.look * 10.0));
        }
        assertTrue("only " + looks.size() + " different", looks.size() > 60);
    }

    @Test
    public void whereTheLookDoesNotCountTheLineIsBroughtRound() {
        FlickPlan.Ground right = (x, y, z) -> y == 63 && x <= 4;
        FlickPlan.Scene scene = lined(right, 0.5, 0.5);
        assertNull(FlickPlan.nearest(scene, 5.0));
        double off = FlickPlan.offEdge(scene, 5.0);
        assertTrue(Math.abs(off) >= 40.0);
        assertEquals(off > 0.0 ? 1 : -1, FlickPlan.strafeFor(off));
        assertTrue(Double.isNaN(FlickPlan.offEdge(lined((x, y, z) -> y <= 63, 0.5, 0.5), 5.0)));
    }
}
