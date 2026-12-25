package atlas.module.modules;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PushResultTest {
    private static double[][] path(long hurt, long late, float yaw, boolean overVoid) {
        List<double[]> path = new ArrayList<double[]>();
        double x = 0.0;
        double y = 64.0;
        double z = 5.0;
        double vx = 0.0;
        double vy = 0.0;
        double vz = -0.25;
        boolean flying = false;
        for (long t = hurt - 500L; t < hurt + 2400L; t += 50L) {
            if (!flying && t >= hurt + late) {
                flying = true;
                vx = -Math.sin(Math.toRadians(yaw)) * 0.7;
                vz = Math.cos(Math.toRadians(yaw)) * 0.7;
                vy = 0.34;
            }
            x += vx;
            z += vz;
            if (flying) {
                y += vy;
                vy = (vy - 0.08) * 0.98;
                vx *= 0.91;
                vz *= 0.91;
                if (!overVoid && y <= 64.0) {
                    y = 64.0;
                    vy = 0.0;
                }
            }

            if ((t - hurt + 500L) / 50L % 2L == 0L) {
                path.add(new double[]{t, x, y, z});
            }
        }
        return path.toArray(new double[0][]);
    }

    @Test
    public void theRunBeforeThePushIsNotTakenForIt() {
        for (long late : new long[]{50L, 150L, 300L, 600L}) {
            PushResult result = PushResult.of(path(10000L, late, 40.0F, false), 10000L);
            assertTrue("after " + late, result.pushed);
            assertEquals("after " + late, 40.0, result.yaw, 12.0);
            assertFalse(result.fell);
            assertTrue(result.far > 1.5);
        }
    }

    @Test
    public void overTheEdge() {
        PushResult result = PushResult.of(path(10000L, 200L, -70.0F, true), 10000L);
        assertTrue(result.pushed);
        assertTrue(result.fell);
    }

    @Test
    public void nothingHappened() {
        assertFalse(PushResult.of(new double[0][], 10000L).pushed);
        assertFalse(PushResult.of(path(10000L, 5000L, 0.0F, false), 10000L).pushed);
    }
}
