package atlas.module.extra;

import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.enchantment.EnchantmentHelper;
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
        boolean flying = p.capabilities.isFlying;
        for (int i = 0; i < forward.length; i++) {
            AxisAlignedBB box = new AxisAlignedBB(x - half, y, z - half, x + half, y + p.height, z + half);
            // as EntityLivingBase.moveEntityWithHeading: water first, then lava, else the ground and air branch.
            // (The push of flowing water is left out: it is small and the reach checks only look a few ticks on.)
            Liquid liquid = flying ? null : liquidAt(mc, box);
            float f = forward[i] * 0.98F;
            float s = strafe[i] * 0.98F;
            float slip = 0.91F;
            // in water 0.8 (less with depth strider), in lava 0.5; vertically 0.8 and 0.5
            float drag = 0.5F;
            float vertical = 0.5F;
            if (liquid != null) {
                float speed = 0.02F;
                if (liquid == Liquid.WATER) {
                    drag = 0.8F;
                    vertical = 0.8F;
                    float strider = Math.min(3.0F, (float) EnchantmentHelper.getDepthStriderModifier(p));
                    if (!ground) {
                        strider *= 0.5F;
                    }
                    if (strider > 0.0F) {
                        drag += (0.54600006F - drag) * strider / 3.0F;
                        speed += (p.getAIMoveSpeed() - speed) * strider / 3.0F;
                    }
                }
                double[] m = accelerate(mx, mz, f, s, speed, yaw);
                mx = m[0];
                mz = m[1];
            } else {
                if (ground) {
                    slip = mc.theWorld.getBlockState(new BlockPos(MathHelper.floor_double(x), MathHelper.floor_double(y) - 1,
                            MathHelper.floor_double(z))).getBlock().slipperiness * 0.91F;
                }
                float speed = ground ? p.getAIMoveSpeed() * (0.16277136F / (slip * slip * slip)) : p.jumpMovementFactor;
                double[] m = accelerate(mx, mz, f, s, speed, yaw);
                mx = m[0];
                mz = m[1];
            }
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
            boolean horizontal = dx != mx || dz != mz;
            double yBefore = y;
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
            if (liquid != null) {
                mx *= drag;
                my *= vertical;
                mz *= drag;
                my -= 0.02;
                // against a wall with free air above the liquid's surface the game lifts the player out
                if (horizontal) {
                    AxisAlignedBB lifted = box.offset(mx, my + 0.6000000238418579 - y + yBefore, dz + mz);
                    if (mc.theWorld.getCollidingBoundingBoxes(p, lifted).isEmpty() && !mc.theWorld.isAnyLiquid(lifted)) {
                        my = 0.3;
                    }
                }
            } else {
                my = (my - 0.08) * 0.98;
                mx *= slip;
                mz *= slip;
            }
            out.add(new Vec3(x, y, z));
        }
        return out;
    }

    private enum Liquid { WATER, LAVA }

    /** Where the game finds the player in water (handleWaterMovement) or lava (isInLava), from the box at tick start. */
    private static Liquid liquidAt(Minecraft mc, AxisAlignedBB box) {
        if (mc.theWorld.isMaterialInBB(box.expand(0.0, -0.4000000059604645, 0.0).contract(0.001, 0.001, 0.001),
                Material.water)) {
            return Liquid.WATER;
        }
        if (mc.theWorld.isMaterialInBB(box.expand(-0.10000000149011612, -0.4000000059604645, -0.10000000149011612),
                Material.lava)) {
            return Liquid.LAVA;
        }
        return null;
    }

    /** moveFlying: the input turned to the yaw and scaled to the speed, added to the motion. */
    private static double[] accelerate(double mx, double mz, float f, float s, float speed, float yaw) {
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
        return new double[]{mx, mz};
    }

    public static List<Vec3> toward(EntityPlayerSP p, double tx, double tz, int ticks) {
        float yaw = (float) (Math.toDegrees(Math.atan2(tz - p.posZ, tx - p.posX)) - 90.0);
        float[] forward = new float[Math.max(0, ticks)];
        float[] strafe = new float[forward.length];
        java.util.Arrays.fill(forward, 1.0F);
        return simulate(p, yaw, forward, strafe);
    }
}
