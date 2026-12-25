package atlas.module.modules;

final class WalkOut {
    private static final double STEP = 0.05;
    private static final double FAR = 1.0;
    private static final double TALL = 1.8;

    private static final double DOWN = 1.2;

    private static final double TOUCH = 0.02;

    private WalkOut() {
    }

    static boolean inside(FlickPlan.Ground ground, double x, double y, double z, double half) {
        double in = half - TOUCH;
        for (int bx = (int) Math.floor(x - in); bx <= (int) Math.floor(x + in); bx++) {
            for (int bz = (int) Math.floor(z - in); bz <= (int) Math.floor(z + in); bz++) {
                for (int by = (int) Math.floor(y + TOUCH); by <= (int) Math.floor(y + TALL - TOUCH); by++) {
                    if (ground.solid(bx, by, bz)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    static double[] way(FlickPlan.Ground ground, double x, double y, double z, double half, double wx, double wz) {
        double[] best = null;
        double least = Double.MAX_VALUE;
        for (int side = 0; side < 4; side++) {
            double dx = side == 0 ? 1.0 : side == 1 ? -1.0 : 0.0;
            double dz = side == 2 ? 1.0 : side == 3 ? -1.0 : 0.0;
            for (double far = STEP; far <= FAR; far += STEP) {
                if (inside(ground, x + dx * far, y, z + dz * far, half)) {
                    continue;
                }
                double floor = FlickPlan.floor(ground, x + dx * far, y + TOUCH, z + dz * far, half);
                double cost = far - 0.1 * (dx * wx + dz * wz);
                if (!Double.isNaN(floor) && y - floor <= DOWN && cost < least) {
                    least = cost;
                    best = new double[]{dx, dz};
                }
                break;
            }
        }
        return best;
    }

    static float[] keys(double[] way, float yaw) {
        double want = Math.toDegrees(Math.atan2(way[1], way[0])) - 90.0 - yaw;
        int eighth = (int) Math.floorMod(Math.round(want / 45.0), 8L);
        float forward = eighth == 0 || eighth == 1 || eighth == 7 ? 1.0F : eighth >= 3 && eighth <= 5 ? -1.0F : 0.0F;

        float strafe = eighth >= 1 && eighth <= 3 ? -1.0F : eighth >= 5 ? 1.0F : 0.0F;
        return new float[]{forward, strafe};
    }
}
