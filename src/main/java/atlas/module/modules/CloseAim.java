package atlas.module.modules;

import atlas.util.RotationEngine;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.Vec3;

final class CloseAim {
    static final double FAR = 1.2;

    static final double NEAR = 0.5;

    static final float MAX_PITCH = 45.0F;

    private static final double SIDE = 0.2;
    private static final double[] HEIGHTS = {1.62, 0.9, 0.1};

    interface Sight {
        boolean clear(Vec3 from, Vec3 to);
    }

    private CloseAim() {
    }

    private static double sideways(AxisAlignedBB box, Vec3 eyes) {
        return Math.hypot((box.minX + box.maxX) / 2.0 - eyes.xCoord, (box.minZ + box.maxZ) / 2.0 - eyes.zCoord);
    }

    static double closeness(AxisAlignedBB box, Vec3 eyes) {
        return Math.max(0.0, Math.min(1.0, (FAR - sideways(box, eyes)) / (FAR - NEAR)));
    }

    static AxisAlignedBB aimBox(AxisAlignedBB hitbox, Vec3 eyes) {
        double close = closeness(hitbox, eyes);
        return RotationEngine.aimBox(hitbox, 0.15 - 0.10 * close, 0.05, 0.85 + 0.12 * close);
    }

    static Vec3 middle(AxisAlignedBB box, Vec3 eyes) {
        double height = box.maxY - box.minY;
        double y = Math.max(box.minY + 0.05 * height, Math.min(box.minY + 0.75 * height, eyes.yCoord));
        return new Vec3((box.minX + box.maxX) / 2.0, y, (box.minZ + box.maxZ) / 2.0);
    }

    static boolean leavesYaw(AxisAlignedBB hitbox, Vec3 eyes) {
        return eyes.xCoord > hitbox.minX && eyes.xCoord < hitbox.maxX
                && eyes.zCoord > hitbox.minZ && eyes.zCoord < hitbox.maxZ;
    }

    static boolean leavesPitch(AxisAlignedBB hitbox, Vec3 eyes, float wanted, float current) {
        return sideways(hitbox, eyes) < NEAR && Math.abs(wanted) > MAX_PITCH && Math.abs(wanted) > Math.abs(current);
    }

    static float pitchTo(Vec3 eyes, Vec3 point) {
        return (float) -Math.toDegrees(Math.atan2(point.yCoord - eyes.yCoord,
                Math.hypot(point.xCoord - eyes.xCoord, point.zCoord - eyes.zCoord)));
    }

    private static float yawTo(Vec3 eyes, Vec3 point) {
        return (float) Math.toDegrees(Math.atan2(point.zCoord - eyes.zCoord, point.xCoord - eyes.xCoord)) - 90.0F;
    }

    static Vec3 visiblePoint(Vec3 eyes, double x, double feet, double z, AxisAlignedBB hitbox, float yaw, float pitch,
                             Sight sight) {
        Vec3 best = null;
        double least = Double.MAX_VALUE;
        for (double height : HEIGHTS) {
            for (int corner = 0; corner < 4; corner++) {
                double px = x + ((corner & 1) == 0 ? SIDE : -SIDE);
                double pz = z + ((corner & 2) == 0 ? SIDE : -SIDE);

                double py = Math.max(hitbox.minY, Math.min(hitbox.maxY, feet + height));
                Vec3 point = new Vec3(px, py, pz);
                double turn = Math.hypot(net.minecraft.util.MathHelper.wrapAngleTo180_float(yawTo(eyes, point) - yaw),
                        pitchTo(eyes, point) - pitch);
                if (turn < least && sight.clear(eyes, point)) {
                    least = turn;
                    best = point;
                }
            }
        }
        return best;
    }
}
