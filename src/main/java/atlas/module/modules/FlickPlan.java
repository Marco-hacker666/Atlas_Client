package atlas.module.modules;

import net.minecraft.util.MathHelper;

final class FlickPlan {
    static final double BASE = 0.4;
    static final double ALONG = 0.5;

    static final double MAX_PUSH = 80.0;

    static final double DROP = 4.0;
    private static final int STEP = 10;
    private static final int FLIGHT_TICKS = 24;

    private static final double[] ERRORS = {-12.0, 0.0, 12.0};

    interface Ground {
        boolean solid(int x, int y, int z);
    }

    static final class Choice {
        final float yaw;

        final double push;

        final int ticks;

        Choice(float yaw, double push, int ticks) {
            this.yaw = yaw;
            this.push = push;
            this.ticks = ticks;
        }
    }

    private FlickPlan() {
    }

    static float straight(double px, double pz, double tx, double tz) {
        return (float) (Math.toDegrees(Math.atan2(tz - pz, tx - px)) - 90.0);
    }

    static double lookFor(double push) {
        double p = Math.toRadians(push);
        return push + Math.toDegrees(Math.asin(BASE / ALONG * Math.sin(p)));
    }

    static double pushOf(double look) {
        double l = Math.toRadians(look);
        return Math.toDegrees(Math.atan2(ALONG * Math.sin(l), BASE + ALONG * Math.cos(l)));
    }

    static Choice toward(float straight, double push) {
        double p = Math.max(-MAX_PUSH, Math.min(MAX_PUSH, push));
        return new Choice(MathHelper.wrapAngleTo180_float((float) (straight + lookFor(p))), p, -1);
    }

    static Choice pull(float straight) {
        return new Choice(MathHelper.wrapAngleTo180_float(straight + 180.0F), 180.0, -1);
    }

    static Choice drop(Ground ground, double px, double pz, double tx, double ty, double tz,
                       double motionX, double motionZ, double half) {
        float straight = straight(px, pz, tx, tz);
        Choice best = null;
        double bestCost = Double.MAX_VALUE;
        for (int push = 0; push <= MAX_PUSH; push += STEP) {
            for (int side = push == 0 ? 1 : -1; side <= 1; side += 2) {
                double way = push * side;
                int good = 0;
                int ticks = 0;
                for (double error : ERRORS) {
                    int t = flight(ground, straight, way + error, way, tx, ty, tz, motionX, motionZ, half);
                    if (t >= 0) {
                        good++;
                        ticks = Math.max(ticks, t);
                    } else if (error == 0.0) {
                        good = -10;
                    }
                }
                if (good < 2) {
                    continue;
                }
                double cost = (good < 3 ? 100.0 : 0.0) + ticks + push / 12.0;
                if (cost < bestCost) {
                    bestCost = cost;
                    best = new Choice(MathHelper.wrapAngleTo180_float((float) (straight + lookFor(way))), way, ticks);
                }
            }
        }
        return best;
    }

    private static int flight(Ground ground, float straight, double way, double aimed, double tx, double ty,
                              double tz, double motionX, double motionZ, double half) {
        double look = Math.toRadians(lookFor(Math.min(MAX_PUSH, Math.max(-MAX_PUSH, aimed))));
        double strength = Math.hypot(ALONG * Math.sin(look), BASE + ALONG * Math.cos(look));
        double yaw = Math.toRadians(straight + way);
        double vx = motionX / 2.0 - Math.sin(yaw) * strength;
        double vz = motionZ / 2.0 + Math.cos(yaw) * strength;
        double vy = 0.4;
        double x = tx;
        double y = ty;
        double z = tz;
        int over = -1;
        for (int t = 1; t <= FLIGHT_TICKS; t++) {
            x += vx;
            y += vy;
            z += vz;
            if (inWall(ground, x, Math.max(y, ty), z, half)) {
                return -1;
            }
            boolean deep = deep(ground, x, ty, z, half);
            if (deep && over < 0) {
                over = t;
            } else if (!deep) {
                over = -1;
                if (vy < 0.0 && y <= ty) {
                    return -1;
                }
            }
            if (ty - y > 1.0 && over >= 0) {
                return over;
            }
            vy = (vy - 0.08) * 0.98;
            vx *= 0.91;
            vz *= 0.91;
        }
        return over;
    }

    static boolean deep(Ground ground, double x, double feet, double z, double half) {
        int top = (int) Math.floor(feet - 0.01);
        int bottom = (int) Math.floor(feet - DROP);
        for (int bx = (int) Math.floor(x - half); bx <= (int) Math.floor(x + half); bx++) {
            for (int bz = (int) Math.floor(z - half); bz <= (int) Math.floor(z + half); bz++) {
                for (int by = top; by >= bottom && by >= 0; by--) {
                    if (ground.solid(bx, by, bz)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    private static boolean inWall(Ground ground, double x, double y, double z, double half) {
        for (int bx = (int) Math.floor(x - half + 0.05); bx <= (int) Math.floor(x + half - 0.05); bx++) {
            for (int bz = (int) Math.floor(z - half + 0.05); bz <= (int) Math.floor(z + half - 0.05); bz++) {
                if (ground.solid(bx, (int) Math.floor(y + 0.1), bz) || ground.solid(bx, (int) Math.floor(y + 1.7), bz)) {
                    return true;
                }
            }
        }
        return false;
    }
}
