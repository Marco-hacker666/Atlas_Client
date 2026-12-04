package atlas.util;

import net.minecraft.util.MathHelper;

import java.util.concurrent.ThreadLocalRandom;

public final class KnockbackPath {
    static final int MAX_TICKS = 100;

    static final int MAX_DROP = 24;

    private KnockbackPath() {
    }

    public interface Ground {
        boolean solid(int x, int y, int z);
    }

    public static final class Flight {
        public final boolean offEdge;
        public final double x;
        public final double y;
        public final double z;

        public final double dropScore;

        Flight(boolean offEdge, double x, double y, double z, double dropScore) {
            this.offEdge = offEdge;
            this.x = x;
            this.y = y;
            this.z = z;
            this.dropScore = dropScore;
        }
    }

    public static Flight fly(Ground ground, double px, double pz, double tx, double ty, double tz,
                             double motionX, double motionY, double motionZ, float width, float yaw, int minFall) {
        double dx = tx - px;
        double dz = tz - pz;
        double length = Math.sqrt(dx * dx + dz * dz);
        if (length < 1.0E-4) {
            dx = 0.0;
            dz = 1.0;
            length = 1.0;
        }
        double vx = motionX / 2.0 + dx / length * 0.4;
        double vy = Math.min(motionY / 2.0 + 0.4, 0.4);
        double vz = motionZ / 2.0 + dz / length * 0.4;
        double radians = (double) yaw * Math.PI / 180.0;
        vx -= Math.sin(radians) * 0.5;
        vy += 0.1;
        vz += Math.cos(radians) * 0.5;
        double x = tx;
        double y = ty;
        double z = tz;
        double half = (double) width / 2.0;
        boolean landed = false;
        double drop = 0.0;
        for (int i = 0; i < MAX_TICKS; i++) {
            x += vx;
            y += vy;
            z += vz;
            if (vy < 0.0 && supported(ground, x, y, z, half)) {
                landed = true;
                vy = 0.0;
            }
            if (landed) {
                break;
            }
            vy -= 0.08;
            vy *= 0.98;
            vx *= 0.91;
            vz *= 0.91;
            drop += dropDepth(ground, x, y, z, half, MAX_DROP);
            if (ty - y > (double) minFall) {
                break;
            }
        }
        return new Flight(!supported(ground, x, y, z, half), x, y, z, drop);
    }

    public static float bestYaw(Ground ground, double px, double pz, double tx, double ty, double tz,
                                double motionX, double motionY, double motionZ, float width, int candidates,
                                int minFall) {
        float step = 360.0F / (float) candidates;
        double best = Double.NEGATIVE_INFINITY;
        float yaw = 0.0F;
        for (int i = 0; i < candidates; i++) {
            float candidate = (float) i * step;
            Flight flight = fly(ground, px, pz, tx, ty, tz, motionX, motionY, motionZ, width, candidate, minFall);
            if (flight.dropScore > best && flight.offEdge) {
                best = flight.dropScore;
                yaw = candidate;
            }
        }
        return best <= 0.0 ? Float.NaN : MathHelper.wrapAngleTo180_float(yaw);
    }

    public static float turnedBy(double px, double pz, double tx, double tz, float yaw) {
        double dx = tx - px;
        double dz = tz - pz;
        double length = Math.sqrt(dx * dx + dz * dz);
        if (length < 1.0E-4) {
            return 0.0F;
        }
        double facing = Math.atan2(-dx, dz);
        double turned = (double) yaw * Math.PI / 180.0;
        double straightX = dx / length * 0.4 - Math.sin(facing) * 0.5;
        double straightZ = dz / length * 0.4 + Math.cos(facing) * 0.5;
        double turnedX = dx / length * 0.4 - Math.sin(turned) * 0.5;
        double turnedZ = dz / length * 0.4 + Math.cos(turned) * 0.5;
        float straight = (float) Math.toDegrees(Math.atan2(straightX, straightZ));
        return Math.abs(MathHelper.wrapAngleTo180_float(((float) Math.toDegrees(Math.atan2(turnedX, turnedZ))) - straight));
    }

    static boolean supported(Ground ground, double x, double y, double z, double half) {
        int minX = (int) Math.floor(x - half);
        int minZ = (int) Math.floor(z - half);
        int maxX = (int) Math.floor(x + half);
        int maxZ = (int) Math.floor(z + half);
        int layer = (int) Math.floor(y - 0.05);
        for (int bx = minX; bx <= maxX; bx++) {
            for (int bz = minZ; bz <= maxZ; bz++) {
                if (ground.solid(bx, layer, bz)) {
                    return true;
                }
            }
        }
        return false;
    }

    static int dropDepth(Ground ground, double x, double y, double z, double half, int max) {
        for (int i = 0; i < max; i++) {
            if (supported(ground, x, y - (double) i, z, half)) {
                return i;
            }
        }
        return max;
    }

    public static int rollInt(int min, int max) {
        if (min == max) {
            return min;
        }
        int low = Math.min(min, max);
        int high = Math.max(min, max);
        return ThreadLocalRandom.current().nextInt(low, high + 1);
    }

    public static double rollDouble(double min, double max) {
        if (min == max) {
            return min;
        }
        return ThreadLocalRandom.current().nextDouble(Math.min(min, max), Math.max(min, max));
    }
}
