package atlas.module.modules;

import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.*;

public class VelocityPortsTest {
    @Test
    public void theNewModesFollowPolarAndKeepTheirIndices() {
        Velocity velocity = new Velocity();
        for (int i = 0; i < VelocityPorts.NAMES.length; i++) {
            assertTrue(VelocityPorts.NAMES[i], velocity.mode.parseString(VelocityPorts.NAMES[i]));
            assertEquals(VelocityPorts.BASIC + i, (int) velocity.mode.getValue());
            assertEquals(VelocityPorts.NAMES[i], velocity.mode.getModeString());
        }
        assertEquals(VelocityPorts.FENCE, VelocityPorts.BASIC + VelocityPorts.NAMES.length - 1);
        assertTrue(velocity.mode.parseString("Polar"));
        assertEquals(23, (int) velocity.mode.getValue());
    }

    @Test
    public void intervalsLeaveAllButEveryNth() {
        assertFalse(VelocityPorts.skippedByInterval(false, 1, 3));
        assertTrue(VelocityPorts.skippedByInterval(true, 1, 3));
        assertTrue(VelocityPorts.skippedByInterval(true, 2, 3));
        assertFalse(VelocityPorts.skippedByInterval(true, 3, 3));
    }

    @Test
    public void scalingTruncatesLikeTheIntPacket() {
        assertEquals(0, VelocityPorts.scaled(8000, 0));
        assertEquals(-4000, VelocityPorts.scaled(-8000, 50));
        assertEquals(333, VelocityPorts.scaled(1000, 33.3));
    }

    @Test
    public void reverseTakesYFromTheScaledX() {
        assertArrayEquals(new int[]{-1000, -500, 2000}, VelocityPorts.reversePacket(1000, 4000, -2000, -100, 50));
    }

    @Test
    public void windowsAreOrderFree() {
        assertTrue(VelocityPorts.inWindow(5, 9, 2));
        assertTrue(VelocityPorts.inWindow(2, 2, 9));
        assertFalse(VelocityPorts.inWindow(10, 2, 9));
        assertFalse(VelocityPorts.inBoxWindow(0, 10, 0));
        assertTrue(VelocityPorts.inBoxWindow(1, 10, 0));
        assertTrue(VelocityPorts.inBoxWindow(10, 0, 10));
        assertFalse(VelocityPorts.inBoxWindow(11, 0, 10));
    }

    @Test
    public void sinusChanceStaysBetweenTheSettings() {
        assertEquals(68.0, VelocityPorts.sinusChance(0.0F, 0.0F, 67, 69), 1e-9);
        assertEquals(69.0, VelocityPorts.sinusChance(0.25F, 0.0F, 67, 69), 1e-6);
        assertEquals(67.0, VelocityPorts.sinusChance(0.75F, 0.0F, 67, 69), 1e-6);
    }

    @Test
    public void fenceStartMovesNearAnEdge() {
        BlockPos pos = new BlockPos(0, 64, 0);
        assertEquals(pos, VelocityPorts.fenceStart(pos, 0.5, 0.5, 0.1, 0.1, 0.075));
        assertEquals(pos.west(), VelocityPorts.fenceStart(pos, 0.05, 0.5, 0.1, 0.1, 0.075));
        assertEquals(pos.south(), VelocityPorts.fenceStart(pos, 0.5, 0.95, -0.1, -0.1, 0.075));
    }

    @Test
    public void fencePositionsAreThreeHighDiagonalFirst() {
        BlockPos pos = new BlockPos(0, 64, 0);
        List<BlockPos> cells = VelocityPorts.fencePositions(pos, 0.4, 0.0, 0.4, p -> true, null);
        assertEquals(9, cells.size());
        assertEquals(new BlockPos(1, 64, 1), cells.get(0));
        assertEquals(new BlockPos(1, 64, 0), cells.get(3));
        assertEquals(new BlockPos(0, 64, 1), cells.get(6));
        assertTrue(VelocityPorts.fencePositions(pos, 0.0, 0.4, 0.0, p -> true, null).isEmpty());
        List<BlockPos> withTop = VelocityPorts.fencePositions(pos, 0.4, 0.0, 0.0, p -> p.getY() != 65, pos.up(2));
        assertEquals(Arrays.asList(new BlockPos(1, 64, 0), new BlockPos(1, 66, 0), new BlockPos(0, 66, 0)), withTop);
    }

    @Test
    public void fenceBoxLetsTheLaterShapeWin() {
        BlockPos pos = new BlockPos(0, 64, 0);
        AxisAlignedBB post = VelocityPorts.fenceBox(pos, Arrays.asList(pos));
        assertEquals(0.375, post.minX, 1e-9);
        assertEquals(0.625, post.maxZ, 1e-9);
        assertEquals(65.5, post.maxY, 1e-9);
        AxisAlignedBB both = VelocityPorts.fenceBox(pos, Arrays.asList(pos.north(), pos.east()));
        assertEquals(1.0, both.maxX, 1e-9);
        assertEquals(0.375, both.minZ, 1e-9);
    }

    @Test
    public void sneakingEdgeStepsTowardZeroByFiveHundredths() {
        assertEquals(0.0, VelocityPorts.edgeStep(0.04), 0.0);
        assertEquals(0.0, VelocityPorts.edgeStep(-0.05), 0.0);
        assertEquals(0.07, VelocityPorts.edgeStep(0.12), 1e-12);
        assertEquals(-0.07, VelocityPorts.edgeStep(-0.12), 1e-12);
    }
}
