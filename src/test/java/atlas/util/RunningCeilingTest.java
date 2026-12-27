package atlas.util;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class RunningCeilingTest {
    private static final class Flat implements RunningCeiling.World {
        final Set<String> placed = new HashSet<String>();
        double x;
        double z;

        @Override
        public boolean solid(int x, int y, int z) {
            return y == 4 || this.placed.contains(x + " " + y + " " + z);
        }

        @Override
        public double[][] ahead(float yaw, int ticks, boolean jumpFirst) {
            double[][] path = new double[ticks][];
            double y = 5.0;
            double up = jumpFirst ? 0.42 : 0.0;
            double at = this.z;
            for (int i = 0; i < ticks; i++) {
                y = Math.max(5.0, y + up);
                up = (up - 0.08) * 0.98;
                at += 0.33;
                path[i] = new double[]{this.x, y, at, y == 5.0 ? 1.0 : 0.0, 0.0};
            }
            return path;
        }
    }

    private static void put(Flat world, RunningCeiling.Out out) {
        int[][] step = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};
        int[] s = step[out.face];
        assertTrue("against something that is there", world.solid(out.click[0], out.click[1], out.click[2]));
        String cell = (out.click[0] + s[0]) + " " + (out.click[1] + s[1]) + " " + (out.click[2] + s[2]);
        assertTrue("into an empty cell", world.placed.add(cell));
    }

    @Test
    public void aPostAndARoofGoUpDuringOneJump() {
        Flat world = new Flat();
        world.x = 0.5;
        world.z = 0.05;
        RunningCeiling run = new RunningCeiling();
        RunningCeiling.Out out = run.tick(world, world.x, 5.0, world.z, true, true, 0.0F, 0.0, 64);
        assertTrue(out.jump);
        double[][] path = world.ahead(0.0F, 14, true);
        int clicks = 0;
        for (int i = 0; i < 12 && clicks < 4; i++) {
            world.x = path[i][0];
            world.z = path[i][2];
            Flat before = world;
            out = run.tick(before, path[i][0], path[i][1], path[i][2], path[i][3] != 0.0, true, 0.0F, 0.0, 64);
            if (out.click != null) {
                put(world, out);
                clicks++;
            }
        }
        assertEquals(4, clicks);
        assertEquals(1, run.starts);
        int roof = 0;
        for (String cell : world.placed) {
            roof += cell.split(" ")[1].equals("7") ? 1 : 0;
        }
        assertEquals("the top of the post and the first of the roof", 2, roof);
    }

    @Test
    public void withoutBlocksItIsASprintJump() {
        Flat world = new Flat();
        RunningCeiling run = new RunningCeiling();
        for (int i = 0; i < 20; i++) {
            RunningCeiling.Out out = run.tick(world, 0.5, 5.0, 0.5, true, true, 0.0F, 0.0, 0);
            assertNotNull(out);
            assertTrue(out.jump);
            assertEquals(null, out.click);
        }
    }

    @Test
    public void aMissedClickIsMadeAgain() {
        Flat world = new Flat();
        world.x = 0.5;
        world.z = 0.05;
        RunningCeiling run = new RunningCeiling();
        run.tick(world, 0.5, 5.0, 0.05, true, true, 0.0F, 0.0, 64);
        double[][] path = world.ahead(0.0F, 14, true);
        int[] missed = null;
        for (int i = 0; i < 10; i++) {
            RunningCeiling.Out out = run.tick(world, path[i][0], path[i][1], path[i][2], false, true, 0.0F, 0.0, 64);
            if (out.click != null) {
                if (missed == null) {
                    missed = out.click;
                    run.missed();
                    assertEquals(0, run.placed);
                    continue;
                }
                assertEquals(missed[1], out.click[1]);
                assertFalse(run.placed == 0);
                return;
            }
        }
        throw new AssertionError("no second try");
    }
}
