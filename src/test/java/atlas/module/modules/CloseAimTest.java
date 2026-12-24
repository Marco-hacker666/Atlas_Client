package atlas.module.modules;

import atlas.util.RotationEngine;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public class CloseAimTest {
    private static AxisAlignedBB hitbox(double x, double z) {
        return new AxisAlignedBB(x - 0.4, -0.1, z - 0.4, x + 0.4, 1.9, z + 0.4);
    }

    private static float[] wanted(double x, double z, double rise, float pitch) {
        AxisAlignedBB box = hitbox(x, z);
        Vec3 eyes = new Vec3(0.0, rise + 1.62, 0.0);
        Vec3 point = RotationEngine.nearestOnBox(CloseAim.aimBox(box, eyes), eyes, 0.0F, pitch);
        float want = CloseAim.pitchTo(eyes, point);
        float yaw = (float) Math.toDegrees(Math.atan2(point.zCoord - eyes.zCoord, point.xCoord - eyes.xCoord)) - 90.0F;
        return new float[]{CloseAim.leavesYaw(box, eyes) ? 0.0F : yaw,
                CloseAim.leavesPitch(box, eyes, want, pitch) ? pitch : want};
    }

    @Test
    public void overlappingAnEnemyDoesNotThrowTheViewDown() {
        for (double rise = 0.3; rise <= 1.5; rise += 0.1) {
            for (double x = -0.45; x <= 0.45; x += 0.05) {
                for (double z = -0.45; z <= 0.45; z += 0.05) {
                    if (Math.hypot(x, z) >= CloseAim.NEAR) {
                        continue;
                    }
                    float[] turn = wanted(x, z, rise, 10.0F);
                    assertTrue(rise + " " + x + " " + z + ": " + turn[1], turn[1] <= CloseAim.MAX_PITCH + 0.01F);
                    if (Math.abs(x) < 0.39 && Math.abs(z) < 0.39) {
                        assertEquals("yaw over the enemy", 0.0F, turn[0], 0.0F);
                    }
                }
            }
        }
    }

    @Test
    public void aViewAlreadySteeperMayStillComeBack() {
        AxisAlignedBB box = hitbox(0.0, 0.2);
        Vec3 eyes = new Vec3(0.0, 2.4, 0.0);
        assertTrue(CloseAim.leavesPitch(box, eyes, 60.0F, 10.0F));
        assertTrue(CloseAim.leavesPitch(box, eyes, -60.0F, 10.0F));
        assertFalse(CloseAim.leavesPitch(box, eyes, 60.0F, 80.0F));
        assertFalse(CloseAim.leavesPitch(box, eyes, 40.0F, 10.0F));
    }

    @Test
    public void fartherOffNothingChanges() {
        Vec3 eyes = new Vec3(0.0, 2.12, 0.0);
        AxisAlignedBB far = hitbox(0.0, 1.3);
        AxisAlignedBB usual = RotationEngine.aimBox(far, 0.15, 0.05, 0.85);
        AxisAlignedBB now = CloseAim.aimBox(far, eyes);
        assertEquals(usual.minX, now.minX, 1.0E-9);
        assertEquals(usual.minY, now.minY, 1.0E-9);
        assertEquals(usual.maxY, now.maxY, 1.0E-9);
        assertEquals(usual.maxZ, now.maxZ, 1.0E-9);
        assertFalse(CloseAim.leavesYaw(far, eyes));
        assertFalse(CloseAim.leavesPitch(far, eyes, 70.0F, 0.0F));
    }

    @Test
    public void theAimBoxStaysInsideTheHitbox() {
        Vec3 eyes = new Vec3(0.0, 2.12, 0.0);
        for (double z = 0.0; z < 2.0; z += 0.1) {
            AxisAlignedBB box = hitbox(0.0, z);
            AxisAlignedBB aim = CloseAim.aimBox(box, eyes);
            assertTrue(aim.minX > box.minX && aim.maxX < box.maxX && aim.minY > box.minY && aim.maxY < box.maxY
                    && aim.minZ > box.minZ && aim.maxZ < box.maxZ);
        }
    }

    @Test
    public void withoutMultipointTheMiddleIsAimedAt() {
        AxisAlignedBB box = hitbox(1.0, 2.0);
        Vec3 level = CloseAim.middle(box, new Vec3(0.0, 1.0, 0.0));
        assertEquals(1.0, level.xCoord, 1.0E-9);
        assertEquals(1.0, level.yCoord, 1.0E-9);
        assertEquals(2.0, level.zCoord, 1.0E-9);
        assertEquals(1.4, CloseAim.middle(box, new Vec3(0.0, 5.0, 0.0)).yCoord, 1.0E-9);
        assertEquals(0.0, CloseAim.middle(box, new Vec3(0.0, -5.0, 0.0)).yCoord, 1.0E-9);
    }

    @Test
    public void behindAWallTheHeadIsAimedAt() {
        Vec3 eyes = new Vec3(0.0, 1.62, 0.0);

        Vec3 seen = CloseAim.visiblePoint(eyes, 0.0, 0.0, 3.0, hitbox(0.0, 3.0), 0.0F, 30.0F, (from, to) -> to.yCoord > 1.5);
        assertNotNull(seen);
        assertEquals(1.62, seen.yCoord, 1.0E-9);
        assertNull(CloseAim.visiblePoint(eyes, 0.0, 0.0, 3.0, hitbox(0.0, 3.0), 0.0F, 0.0F, (from, to) -> false));
    }

    @Test
    public void theVisiblePointIsTheLeastTurnAndStaysPicked() {
        Vec3 eyes = new Vec3(0.0, 1.62, 0.0);
        Vec3 right = CloseAim.visiblePoint(eyes, 0.0, 0.0, 3.0, hitbox(0.0, 3.0), 10.0F, 0.0F, (from, to) -> true);
        Vec3 left = CloseAim.visiblePoint(eyes, 0.0, 0.0, 3.0, hitbox(0.0, 3.0), -10.0F, 0.0F, (from, to) -> true);

        assertTrue(right.xCoord < 0.0);
        assertTrue(left.xCoord > 0.0);
        float turned = (float) Math.toDegrees(Math.atan2(right.zCoord, right.xCoord)) - 90.0F;
        Vec3 again = CloseAim.visiblePoint(eyes, 0.0, 0.0, 3.0, hitbox(0.0, 3.0), turned, 0.0F, (from, to) -> true);
        assertEquals(right.xCoord, again.xCoord, 0.0);
        assertEquals(right.zCoord, again.zCoord, 0.0);
    }

    @Test
    public void aSneakingPlayersHeadIsNotAimedOver() {
        AxisAlignedBB low = new AxisAlignedBB(-0.4, -0.1, 2.6, 0.4, 1.3, 3.4);
        Vec3 seen = CloseAim.visiblePoint(new Vec3(0.0, 1.62, 0.0), 0.0, 0.0, 3.0, low, 0.0F, -10.0F, (from, to) -> true);
        assertTrue(seen.yCoord <= 1.3);
    }
}
