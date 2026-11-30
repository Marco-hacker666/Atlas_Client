package atlas.module.extra.aura;

import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;

public final class Angles {
    private Angles() {
    }

    public static double[] pitchRange(Vec3 from, AxisAlignedBB box) {
        double min = 1000.0;
        double max = -1000.0;
        double[] xs = {box.minX, box.maxX};
        double[] ys = {box.minY, box.maxY};
        double[] zs = {box.minZ, box.maxZ};
        for (double x : xs) {
            for (double y : ys) {
                for (double z : zs) {
                    double dx = x - from.xCoord;
                    double dy = y - from.yCoord;
                    double dz = z - from.zCoord;
                    double p = MathHelper.clamp_double(-Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz))),
                            -90.0, 90.0);
                    min = Math.min(min, p);
                    max = Math.max(max, p);
                }
            }
        }
        return new double[]{min, max};
    }

    public static double[] yawRange(Vec3 from, AxisAlignedBB box) {
        double[][] corners = {{box.minX, box.minZ}, {box.minX, box.maxZ}, {box.maxX, box.maxZ}, {box.maxX, box.minZ}};
        double[] yaw = new double[4];
        for (int i = 0; i < 4; i++) {
            yaw[i] = Math.toDegrees(Math.atan2(corners[i][1] - from.zCoord, corners[i][0] - from.xCoord));
        }
        double widest = 0.0;
        double a = Double.NaN;
        double b = Double.NaN;
        for (int i = 0; i < 4; i++) {
            for (int j = 0; j < 4; j++) {
                if (i == j) {
                    continue;
                }
                double diff = Math.abs(yaw[i] - yaw[j]);
                double d = Math.min(diff, 360.0 - diff);
                if (d > widest) {
                    widest = d;
                    a = yaw[i];
                    b = yaw[j];
                }
            }
        }
        if (Double.isNaN(a)) {
            a = b = yaw[0];
        }
        return interval(a - 90.0, b - 90.0);
    }

    public static double[] interval(double a, double b) {
        double x = norm360(a);
        double y = norm360(b);
        if (Math.abs(x - y) > 180.0) {
            if (x < y) {
                x += 360.0;
            } else {
                y += 360.0;
            }
        }
        return new double[]{Math.min(x, y), Math.max(x, y)};
    }

    public static double lerp(double[] range, double t) {
        return range[0] + (range[1] - range[0]) * t;
    }

    public static double inverseLerp(double[] range, double value) {
        return (value - range[0]) / (range[1] - range[0]);
    }

    public static double yawPosition(double min, double max, double yaw) {
        double at = norm360(yaw);
        double fromMin = distance(at, norm360(min));
        double width = distance(norm360(min), norm360(max));
        double fromMax = distance(norm360(max), at);
        double t = fromMin / (max - min);
        if (!(t == t) || Double.isInfinite(t)) {
            t = 0.5;
        }
        return fromMax > width ? -t : t;
    }

    public static boolean inside(double[] range, double angle, boolean vertical) {
        double t = vertical ? inverseLerp(range, angle) : yawPosition(range[0], range[1], angle);
        return t >= 0.0 && t <= 1.0;
    }

    public static double distance(double a, double b) {
        double d = Math.abs(a - b);
        return Math.min(d, 360.0 - d);
    }

    public static double signedDelta(double from, double to) {
        double d = distance(from, to);
        double plus = MathHelper.wrapAngleTo180_double(from + d);
        double minus = MathHelper.wrapAngleTo180_double(from - d);
        return distance(plus, to) > distance(minus, to) ? -d : d;
    }

    public static double norm360(double angle) {
        angle %= 360.0;
        if (angle >= 360.0) {
            angle -= 360.0;
        }
        if (angle < 0.0) {
            angle += 360.0;
        }
        return angle;
    }

    public static AxisAlignedBB boxAt(Entity entity, Vec3 feet, boolean border) {
        double grow = border ? entity.getCollisionBorderSize() : 0.0;
        double hw = entity.width / 2.0 + grow;
        return new AxisAlignedBB(feet.xCoord - hw, feet.yCoord - grow, feet.zCoord - hw,
                feet.xCoord + hw, feet.yCoord + entity.height + grow, feet.zCoord + hw);
    }

    public static Vec3 nearest(Vec3 from, AxisAlignedBB box) {
        return new Vec3(MathHelper.clamp_double(from.xCoord, box.minX, box.maxX),
                MathHelper.clamp_double(from.yCoord, box.minY, box.maxY),
                MathHelper.clamp_double(from.zCoord, box.minZ, box.maxZ));
    }

    public static double yawTo(Vec3 from, Vec3 to) {
        return Math.toDegrees(Math.atan2(to.zCoord - from.zCoord, to.xCoord - from.xCoord)) - 90.0;
    }

    public static double pitchTo(Vec3 from, Vec3 to) {
        double dx = to.xCoord - from.xCoord;
        double dz = to.zCoord - from.zCoord;
        return -Math.toDegrees(Math.atan2(to.yCoord - from.yCoord, Math.sqrt(dx * dx + dz * dz)));
    }

    public static double weightedMean(java.util.List<double[]> entries, boolean yaw) {
        double sum = 0.0;
        double weight = 0.0;
        double previous = Double.NaN;
        for (double[] e : entries) {
            double angle = e[0];
            if (yaw && !Double.isNaN(previous)) {
                while (angle - previous > 180.0) {
                    angle -= 360.0;
                }
                while (angle - previous < -180.0) {
                    angle += 360.0;
                }
            }
            sum += angle * e[1];
            weight += e[1];
            previous = angle;
        }
        return weight == 0.0 ? 0.0 : sum / weight;
    }
}
