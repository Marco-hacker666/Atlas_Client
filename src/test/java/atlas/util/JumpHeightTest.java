package atlas.util;

import atlas.sim.PlayerSim;
import net.minecraft.util.AxisAlignedBB;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class JumpHeightTest {
    private static final double FIRST = 0.53;
    private static final double SECOND = 0.025;
    private static final double BESIDE = 0.05;

    private static PlayerSim.World world(final AxisAlignedBB... blocks) {
        return new PlayerSim.World() {
            @Override
            public List<AxisAlignedBB> boxes(AxisAlignedBB area) {
                List<AxisAlignedBB> hit = new ArrayList<AxisAlignedBB>();
                AxisAlignedBB ground = new AxisAlignedBB(-50.0, -1.0, -50.0, 50.0, 0.0, 50.0);
                if (ground.intersectsWith(area)) {
                    hit.add(ground);
                }
                for (AxisAlignedBB block : blocks) {
                    if (block.intersectsWith(area)) {
                        hit.add(block);
                    }
                }
                return hit;
            }

            @Override
            public float slipperiness(int x, int y, int z) {
                return 0.6F;
            }
        };
    }

    private static AxisAlignedBB wall(double from, double to) {
        return new AxisAlignedBB(-5.0, from, 0.0, 5.0, to, 20.0);
    }

    private static JumpHeight.Landing jump(PlayerSim.World world, double away, double speed, double first, double second) {
        PlayerSim sim = new PlayerSim();
        sim.box = new AxisAlignedBB(-0.3, 0.0, -away - 0.6, 0.3, 1.8, -away);
        sim.onGround = true;
        sim.motionY = -0.0784;
        sim.motionZ = speed;
        sim.sprinting = speed > 0.1;
        sim.stage = PlayerSim.Stage.MOVE;
        PlayerSim.Input in = new PlayerSim.Input();
        in.forward = 1.0F;
        in.sprint = true;
        return JumpHeight.land(sim, world, in, first, second, BESIDE);
    }

    @Test
    public void anOrdinaryJumpIsABlockAndAQuarter() {
        assertEquals(1.2492, JumpHeight.top(JumpHeight.ORDINARY, 0.0), 1.0E-3);
        assertEquals(0.0, JumpHeight.top(0.0, 0.0), 0.0);
    }

    @Test
    public void twoBlocksTakeAnEighthMore() {
        double first = JumpHeight.first(2.0);
        assertEquals(0.545, first, 1.0E-3);
        assertTrue(JumpHeight.top(first, 0.0) >= 2.0);
        assertTrue(JumpHeight.top(first - 1.0E-3, 0.0) < 2.0);
    }

    @Test
    public void theExcessCanBeSplit() {
        assertTrue(JumpHeight.top(FIRST, 0.0) < 2.0);
        assertTrue(JumpHeight.top(FIRST, SECOND) > 2.0);
        assertTrue(FIRST - JumpHeight.ORDINARY < 0.12);
    }

    @Test
    public void getsOntoAWallOfTwo() {
        PlayerSim.World two = world(wall(0.0, 2.0));
        JumpHeight.Landing ordinary = jump(two, 0.0, 0.0, JumpHeight.ORDINARY, 0.0);
        JumpHeight.Landing high = jump(two, 0.0, 0.0, FIRST, SECOND);
        assertEquals(0.0, ordinary.height, 1.0E-6);
        assertEquals(2.0, high.height, 1.0E-6);
        assertTrue(high.along);
        assertTrue(JumpHeight.needed(ordinary, high));
    }

    @Test
    public void aFenceTakesLess() {
        PlayerSim.World fence = world(wall(0.0, 1.5));
        assertEquals(1.5, jump(fence, 0.0, 0.0, JumpHeight.first(1.503), 0.0).height, 1.0E-6);
        assertTrue(JumpHeight.first(1.503) < FIRST);
    }

    @Test
    public void jumpsAsUsualWhereItIsNoUse() {
        for (PlayerSim.World world : new PlayerSim.World[]{world(), world(wall(0.0, 1.0)), world(wall(0.0, 3.0)), world(wall(0.0, 2.0), wall(3.0, 4.0))}) {
            assertFalse(JumpHeight.needed(jump(world, 0.0, 0.0, JumpHeight.ORDINARY, 0.0), jump(world, 0.0, 0.0, FIRST, SECOND)));
        }
    }

    @Test
    public void arrivesAboveTheWallWithARunUp() {
        PlayerSim.World two = world(wall(0.0, 2.0));
        boolean clear = false;
        for (double away = 0.0; away < 4.0; away += 0.1) {
            JumpHeight.Landing high = jump(two, away, 0.28, 0.57, 0.0);
            clear |= high.height > 1.9 && !high.along && !high.hit;
        }
        assertTrue(clear);
        assertTrue(jump(two, 0.3, 0.28, 0.57, 0.0).along);
    }
}
