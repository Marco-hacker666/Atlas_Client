package atlas.management;

final class CloseAimTrace {
    static final int IDLE_TICKS = 10;

    private boolean open;
    private int target;
    private String name = "";
    private int ticks;
    private int idle;
    private double nearest;
    private double height;
    private float steepest;
    private int leftYaw;
    private int leftPitch;
    private float maxYaw;
    private float maxPitch;
    private float sumYaw;
    private float sumPitch;
    private float maxViewYaw;
    private float maxViewPitch;

    private boolean pending;
    private float pendingYaw;
    private float pendingPitch;
    private boolean pendingLeftYaw;
    private boolean pendingLeftPitch;

    private float lastViewYaw = Float.NaN;
    private float lastViewPitch;
    private String finished;

    int times;
    float worstPitch;
    float worstYaw;

    void clear() {
        this.open = false;
        this.pending = false;
        this.finished = null;
        this.lastViewYaw = Float.NaN;
        this.times = 0;
        this.worstPitch = 0.0F;
        this.worstYaw = 0.0F;
    }

    void turn(int targetId, String targetName, double sideways, double higher, float yaw, float pitch, float wanted,
              boolean keptYaw, boolean keptPitch) {
        if (this.open && targetId != this.target) {
            this.finished = this.end();
        }
        if (!this.open) {
            this.open = true;
            this.target = targetId;
            this.name = targetName;
            this.ticks = 0;
            this.nearest = Double.MAX_VALUE;
            this.height = 0.0;
            this.steepest = 0.0F;
            this.leftYaw = 0;
            this.leftPitch = 0;
            this.maxYaw = 0.0F;
            this.maxPitch = 0.0F;
            this.sumYaw = 0.0F;
            this.sumPitch = 0.0F;
            this.maxViewYaw = 0.0F;
            this.maxViewPitch = 0.0F;
            this.pending = false;
            this.times++;
        }
        if (!this.pending) {
            this.pending = true;
            this.pendingYaw = 0.0F;
            this.pendingPitch = 0.0F;
            this.pendingLeftYaw = false;
            this.pendingLeftPitch = false;
        }
        this.pendingYaw += yaw;
        this.pendingPitch += pitch;
        this.pendingLeftYaw |= keptYaw;
        this.pendingLeftPitch |= keptPitch;
        if (sideways < this.nearest) {
            this.nearest = sideways;
        }
        if (Math.abs(higher) > Math.abs(this.height)) {
            this.height = higher;
        }
        if (Math.abs(wanted) > Math.abs(this.steepest)) {
            this.steepest = wanted;
        }
    }

    String tick(float viewYaw, float viewPitch) {
        float turnedYaw = Float.isNaN(this.lastViewYaw) ? 0.0F : Math.abs(wrap(viewYaw - this.lastViewYaw));
        float turnedPitch = Float.isNaN(this.lastViewYaw) ? 0.0F : Math.abs(viewPitch - this.lastViewPitch);
        this.lastViewYaw = viewYaw;
        this.lastViewPitch = viewPitch;
        String line = this.finished;
        this.finished = null;
        if (!this.open) {
            return line;
        }
        this.maxViewYaw = Math.max(this.maxViewYaw, turnedYaw);
        this.maxViewPitch = Math.max(this.maxViewPitch, turnedPitch);
        if (this.pending) {
            this.pending = false;
            this.idle = 0;
            this.ticks++;
            this.leftYaw += this.pendingLeftYaw ? 1 : 0;
            this.leftPitch += this.pendingLeftPitch ? 1 : 0;
            float yaw = Math.abs(this.pendingYaw);
            float pitch = Math.abs(this.pendingPitch);
            this.maxYaw = Math.max(this.maxYaw, yaw);
            this.maxPitch = Math.max(this.maxPitch, pitch);
            this.sumYaw += yaw;
            this.sumPitch += pitch;
        } else if (++this.idle >= IDLE_TICKS && line == null) {
            line = this.end();
        }
        return line;
    }

    String end() {
        if (!this.open) {
            return null;
        }
        this.open = false;
        this.idle = 0;
        this.worstYaw = Math.max(this.worstYaw, this.maxYaw);
        this.worstPitch = Math.max(this.worstPitch, this.maxPitch);
        return String.format("point-blank with %s | %dt | nearest %.2f, %.2f %s | assist turned at most %.1f yaw %.1f pitch"
                        + " a tick, %.0f / %.0f in all | view at most %.1f / %.1f a tick | steepest pitch asked %.0f"
                        + " | left alone: yaw %dt, pitch %dt",
                this.name, this.ticks, this.nearest, Math.abs(this.height), this.height < 0.0 ? "lower" : "higher",
                this.maxYaw, this.maxPitch, this.sumYaw, this.sumPitch, this.maxViewYaw, this.maxViewPitch, this.steepest,
                this.leftYaw, this.leftPitch);
    }

    private static float wrap(float angle) {
        float a = angle % 360.0F;
        return a >= 180.0F ? a - 360.0F : a < -180.0F ? a + 360.0F : a;
    }
}
