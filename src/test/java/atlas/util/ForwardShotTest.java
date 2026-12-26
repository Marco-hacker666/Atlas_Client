package atlas.util;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class ForwardShotTest {
    private static final int DRAW = 4;

    private static double[] motion(double speed, double up, float yaw) {
        return new double[]{-Math.sin(Math.toRadians(yaw)) * speed, up, Math.cos(Math.toRadians(yaw)) * speed};
    }

    private static ForwardShot plan(double[] v, float yaw, float wanted) {
        return ForwardShot.plan(v[0], v[1], v[2], yaw, 0.0, HoverClock.ticksToStop(0.0, v[1], 0.0, false), DRAW, wanted, 25.0F);
    }

    @Test
    public void meetsTheFlightOfEveryUsualPush() {
        int slowest = 0;
        int dear = 0;
        int all = 0;
        for (double speed = 0.9; speed <= 1.9; speed += 0.05) {
            for (double up = 0.25; up <= 0.51; up += 0.02) {
                for (float yaw = -180.0F; yaw < 180.0F; yaw += 45.0F) {
                    double[] v = motion(speed, up, yaw);
                    ForwardShot shot = plan(v, yaw, yaw);
                    assertNotNull(speed + " " + up + " " + yaw, shot);
                    assertTrue(shot.hit >= ForwardShot.FIRST_TICK && shot.release >= DRAW);
                    slowest = Math.max(slowest, shot.hit);
                    dear += shot.cost(ForwardShot.speed(DRAW)) > 1 ? 1 : 0;
                    all++;
                    int steps = HoverClock.ticksToStop(0.0, up, 0.0, false);
                    double[] whole = ForwardShot.ahead(v[0], v[1], v[2], yaw, 0.0, steps);
                    double[] before = ForwardShot.ahead(v[0], v[1], v[2], yaw, 0.0, shot.release);
                    double[] at = {whole[0] - before[0], whole[1] - before[1], whole[2] - before[2]};

                    for (float d = -1.0F; d <= 1.0F; d += 1.0F) {
                        assertTrue(ForwardShot.meets(at, shot.yaw + d, shot.pitch, ForwardShot.speed(DRAW), 0.05) > 0);
                        assertTrue(ForwardShot.meets(at, shot.yaw, shot.pitch + d, ForwardShot.speed(DRAW), 0.05) > 0);
                    }
                }
            }
        }
        assertTrue("half a heart as a rule, " + dear + " of " + all + " cost more", dear * 10 < all);
        assertTrue("soon after the first tick it can hit: " + slowest, slowest <= 8);
    }

    @Test
    public void turnsTheFlightBack() {
        for (float off = -20.0F; off <= 20.0F; off += 5.0F) {
            ForwardShot shot = plan(motion(1.4, 0.35, 0.0F), 0.0F, off);
            assertNotNull("off " + off, shot);
            float turned = shot.yaw * Math.signum(off == 0.0F ? 1.0F : off);
            assertTrue(off + " turned " + shot.yaw, turned >= Math.min(Math.abs(off), 8.0F) - 0.6F && turned <= Math.abs(off) + 0.6F);
        }
        assertNull("too far round for a shot ahead", plan(motion(1.4, 0.35, 0.0F), 0.0F, 90.0F));
    }

    @Test
    public void goesByTheGamesOwnStep() {
        double[] at = ForwardShot.ahead(0.0, 0.42, 1.0, 0.0F, 0.0, 2);
        assertEquals(1.0 + 0.91, at[2], 1.0E-6);
        assertEquals(0.42 + (0.42 - 0.08) * 0.98, at[1], 1.0E-6);
        assertEquals(0.44, ForwardShot.speed(4), 1.0E-9);
    }
}
