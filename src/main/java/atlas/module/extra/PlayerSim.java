package atlas.module.extra;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;

import java.util.ArrayList;
import java.util.List;

public final class PlayerSim {
    private PlayerSim() {
    }

    public static List<Vec3> simulate(EntityPlayerSP p, float yaw, float[] forward, float[] strafe) {
        Minecraft mc = Minecraft.getMinecraft();
        List<Vec3> out = new ArrayList<Vec3>();
        double x = p.posX;
        double y = p.posY;
        double z = p.posZ;
        double mx = p.motionX;
        double my = p.motionY;
        double mz = p.motionZ;
        boolean ground = p.onGround;
        float half = p.width / 2.0F;
        for (int i = 0; i < forward.length; i++) {
            float slip = 0.91F;
            if (ground) {
                slip = mc.theWorld.getBlockState(new BlockPos(MathHelper.floor_double(x), MathHelper.floor_double(y) - 1,
                        MathHelper.floor_double(z))).getBlock().slipperiness * 0.91F;
            }
            float speed = ground ? p.getAIMoveSpeed() * (0.16277136F / (slip * slip * slip)) : p.jumpMovementFactor;
            float f = forward[i] * 0.98F;
            float s = strafe[i] * 0.98F;
            float len = f * f + s * s;
            if (len >= 1.0E-4F) {
                len = Math.max(1.0F, MathHelper.sqrt_float(len));
                len = speed / len;
                f *= len;
                s *= len;
                float sin = MathHelper.sin(yaw * (float) Math.PI / 180.0F);
                float cos = MathHelper.cos(yaw * (float) Math.PI / 180.0F);
                mx += s * cos - f * sin;
                mz += f * cos + s * sin;
            }
            AxisAlignedBB box = new AxisAlignedBB(x - half, y, z - half, x + half, y + p.height, z + half);
            double dx = mx;
            double dy = my;
            double dz = mz;
            List<AxisAlignedBB> blocks = mc.theWorld.getCollidingBoundingBoxes(p, box.addCoord(dx, dy, dz));
            for (AxisAlignedBB b : blocks) {
                dy = b.calculateYOffset(box, dy);
            }
            box = box.offset(0.0, dy, 0.0);
            for (AxisAlignedBB b : blocks) {
                dx = b.calculateXOffset(box, dx);
            }
            box = box.offset(dx, 0.0, 0.0);
            for (AxisAlignedBB b : blocks) {
                dz = b.calculateZOffset(box, dz);
            }
            ground = my != dy && my < 0.0;
            x += dx;
            y += dy;
            z += dz;
            if (dx != mx) {
                mx = 0.0;
            }
            if (dz != mz) {
                mz = 0.0;
            }
            // as the game: a vertical collision stops the fall, then gravity applies every tick, so a player on
            // the ground keeps pressing into it (-0.0784) and the next tick still finds the floor
            if (dy != my) {
                my = 0.0;
            }
            my = (my - 0.08) * 0.98;
            mx *= slip;
            mz *= slip;
            out.add(new Vec3(x, y, z));
        }
        return out;
    }

    public static List<Vec3> toward(EntityPlayerSP p, double tx, double tz, int ticks) {
        float yaw = (float) (Math.toDegrees(Math.atan2(tz - p.posZ, tx - p.posX)) - 90.0);
        float[] forward = new float[Math.max(0, ticks)];
        float[] strafe = new float[forward.length];
        java.util.Arrays.fill(forward, 1.0F);
        return simulate(p, yaw, forward, strafe);
    }
}
