package atlas.module.modules;

final class PushResult {
    static final long LATEST_MS = 900L;

    private static final long READ_MS = 260L;
    private static final double RISE = 0.12;
    static final double FALLEN = 4.0;

    final boolean pushed;

    final float yaw;
    final double far;

    final boolean fell;

    private PushResult(boolean pushed, float yaw, double far, boolean fell) {
        this.pushed = pushed;
        this.yaw = yaw;
        this.far = far;
        this.fell = fell;
    }

    static PushResult of(double[][] path, long hurt) {
        double ground = Double.NaN;
        boolean fell = false;
        int start = -1;
        for (int i = 0; i < path.length; i++) {
            if (path[i][0] <= hurt || Double.isNaN(ground)) {
                ground = path[i][2];
            }
            fell |= ground - path[i][2] >= FALLEN;
            if (start < 0 && i > 0 && path[i][0] > hurt && path[i][0] - hurt <= LATEST_MS && path[i][2] - path[i - 1][2] >= RISE) {
                start = i - 1;
            }
        }
        if (start < 0) {
            return new PushResult(false, 0.0F, 0.0, fell);
        }
        int end = start + 1;
        while (end + 1 < path.length && path[end][0] - path[start + 1][0] < READ_MS) {
            end++;
        }
        double dx = path[end][1] - path[start][1];
        double dz = path[end][3] - path[start][3];
        return new PushResult(true, FlickPlan.straight(0.0, 0.0, dx, dz), Math.hypot(dx, dz), fell);
    }
}
