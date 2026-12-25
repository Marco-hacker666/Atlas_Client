package atlas.module.modules;

import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class WalkOutTest {
    private static final double HALF = 0.3;

    private static final FlickPlan.Ground BRIDGE = (x, y, z) -> x == 0 && (y == 84 || y == 85 && z >= 0 && z < 3);

    @Test
    public void insideIsMoreThanATouch() {
        assertTrue(WalkOut.inside(BRIDGE, 0.5, 85.0156, 0.5, HALF));
        assertFalse("on top of it", WalkOut.inside(BRIDGE, 0.5, 86.0, 0.5, HALF));
        assertFalse("beside it", WalkOut.inside(BRIDGE, 0.5, 85.0, -0.31, HALF));
    }

    @Test
    public void backAlongTheBridgeAndNotOffIt() {
        assertArrayEquals("the sides are nearer, and void", new double[]{0.0, -1.0}, WalkOut.way(BRIDGE, 0.5, 85.0156, 0.4, HALF, 0.0, 1.0), 0.0);
        assertNull("no floor within reach anywhere", WalkOut.way(BRIDGE, 0.5, 85.0156, 1.5, HALF, 0.0, 1.0));
    }

    @Test
    public void onOpenGroundTheWayOneWalks() {
        FlickPlan.Ground open = (x, y, z) -> y == 84 || x == 0 && y == 85 && z == 0;
        assertArrayEquals(new double[]{0.0, 1.0}, WalkOut.way(open, 0.5, 85.0156, 0.5, HALF, 0.0, 1.0), 0.0);
        assertArrayEquals(new double[]{-1.0, 0.0}, WalkOut.way(open, 0.5, 85.0156, 0.5, HALF, -1.0, 0.0), 0.0);
    }

    @Test
    public void theKeysForAWay() {
        double[] south = {0.0, 1.0};
        assertArrayEquals("yaw 0 looks along +z", new float[]{1.0F, 0.0F}, WalkOut.keys(south, 0.0F), 0.0F);
        assertArrayEquals(new float[]{-1.0F, 0.0F}, WalkOut.keys(south, 180.0F), 0.0F);

        assertArrayEquals(new float[]{0.0F, 1.0F}, WalkOut.keys(south, 90.0F), 0.0F);
        assertArrayEquals(new float[]{0.0F, -1.0F}, WalkOut.keys(south, -90.0F), 0.0F);
        assertArrayEquals(new float[]{1.0F, -1.0F}, WalkOut.keys(south, -45.0F), 0.0F);
        assertArrayEquals("many turns of the camera", new float[]{1.0F, 0.0F}, WalkOut.keys(south, 720.0F), 0.0F);
    }
}
