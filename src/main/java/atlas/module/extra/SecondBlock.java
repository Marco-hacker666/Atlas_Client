package atlas.module.extra;

import atlas.util.RotationUtil;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;

/** Picks the block to mine next to the one under the crosshair, and the smallest turn that really hits it. */
public final class SecondBlock {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final double EDGE = 0.15, REACH = 4.4;

    /** PATH: only what stands in the way of walking to the crosshair block. TOUCHING: any block next to it. */
    public enum Shape {
        PATH,
        TOUCHING
    }

    public FastMine.Target target;
    public float yaw, pitch;

    /** itself = aim at main, otherwise at a neighbour; kind = only this block, null = any. lastYaw / lastPitch = what the server last heard; the turn is measured from there. */
    public static SecondBlock pick(
            BlockPos main,
            java.util.Set<BlockPos> skip,
            boolean itself,
            Shape shape,
            Block kind,
            float maxTurn,
            float lastYaw,
            float lastPitch) {
        SecondBlock best = null;
        double bestTurn = Double.MAX_VALUE;
        int feet = MathHelper.floor_double(mc.thePlayer.posY + 0.01);
        for (int dx = -1; dx <= 1; dx++)
            for (int dy = -1; dy <= 1; dy++)
                for (int dz = -1; dz <= 1; dz++) {
                    BlockPos p = main.add(dx, dy, dz);
                    if (p.equals(main) != itself
                            || skip != null && skip.contains(p)
                            || p.getY() < feet && !itself) continue; // never the floor
                    Block block = mc.theWorld.getBlockState(p).getBlock();
                    if (block.getMaterial() == Material.air
                            || block.getMaterial().isLiquid()
                            || kind != null && block != kind) continue;
                    if (!itself && shape == Shape.PATH && !inPath(p)) continue;
                    for (EnumFacing side : EnumFacing.values()) {
                        if (mc.theWorld.getBlockState(p.offset(side)).getBlock().isFullBlock())
                            continue;
                        float[] look = aim(p, side);
                        float
                                turnYaw =
                                        Math.abs(
                                                MathHelper.wrapAngleTo180_float(look[0] - lastYaw)),
                                turn = turnYaw + Math.abs(look[1] - lastPitch) * 0.5F;
                        if (turnYaw > maxTurn || turn >= bestTurn) continue;
                        look = RotationUtil.gcd(look, new float[]{lastYaw, lastPitch});
                        if (!hits(look, p, side, 0) || !hits(look, p, side, 1)) continue;
                        best = new SecondBlock();
                        best.target = new FastMine.Target(p, side);
                        best.yaw = look[0];
                        best.pitch = look[1];
                        bestTurn = turn;
                    }
                }
        return best;
    }

    /** Would the player bump into it walking straight on (feet or head height, same row)? */
    public static boolean inPath(BlockPos p) {
        int feet = MathHelper.floor_double(mc.thePlayer.posY + 0.01),
                px = MathHelper.floor_double(mc.thePlayer.posX),
                pz = MathHelper.floor_double(mc.thePlayer.posZ);
        boolean alongZ = mc.thePlayer.getHorizontalFacing().getAxis() == EnumFacing.Axis.Z;
        return (p.getY() == feet || p.getY() == feet + 1)
                && (alongZ ? p.getX() == px : p.getZ() == pz);
    }

    /** The point of that face closest to where the player already looks, a little away from the edge. */
    private static float[] aim(BlockPos p, EnumFacing side) {
        Vec3 eye = mc.thePlayer.getPositionEyes(1), dir = mc.thePlayer.getLook(1);
        double[] min = {p.getX(), p.getY(), p.getZ()},
                e = {eye.xCoord, eye.yCoord, eye.zCoord},
                l = {dir.xCoord, dir.yCoord, dir.zCoord},
                out = new double[3];
        int axis = side.getAxis().ordinal();
        double
                plane =
                        min[axis]
                                + (side.getAxisDirection() == EnumFacing.AxisDirection.POSITIVE
                                        ? 1
                                        : 0),
                t = Math.abs(l[axis]) < 1e-3 ? 0 : (plane - e[axis]) / l[axis];
        for (int i = 0; i < 3; i++)
            out[i] =
                    i == axis
                            ? plane
                            : t > 0 && t < 8
                                    ? Math.max(
                                            min[i] + EDGE,
                                            Math.min(min[i] + 1 - EDGE, e[i] + l[i] * t))
                                    : min[i] + 0.5;
        double x = out[0] - e[0], y = out[1] - e[1], z = out[2] - e[2];
        return new float[]{
            mc.thePlayer.rotationYaw
                    + MathHelper.wrapAngleTo180_float(
                            (float) Math.toDegrees(Math.atan2(-x, z)) - mc.thePlayer.rotationYaw),
            (float) -Math.toDegrees(Math.atan2(y, Math.hypot(x, z)))
        };
    }

    /** From the position the server has (0) and from the one this tick's movement leads to (1). */
    private static boolean hits(float[] look, BlockPos p, EnumFacing side, int move) {
        double y = Math.toRadians(look[0]), q = Math.toRadians(look[1]), c = Math.cos(q);
        Vec3 eye =
                mc.thePlayer
                        .getPositionEyes(1)
                        .addVector(mc.thePlayer.motionX * move, 0, mc.thePlayer.motionZ * move);
        MovingObjectPosition hit =
                mc.theWorld.rayTraceBlocks(
                        eye,
                        eye.addVector(
                                -Math.sin(y) * c * REACH,
                                -Math.sin(q) * REACH,
                                Math.cos(y) * c * REACH),
                        false,
                        false,
                        true);
        return hit != null
                && hit.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK
                && hit.getBlockPos().equals(p)
                && hit.sideHit == side;
    }
}
