package atlas.util;

public final class ForwardShot {
    public static final int FIRST_TICK = 5;
    private static final int LAST_TICK = 12;

    private static final double HALF = 0.3;
    private static final double TALL = 1.8;
    private static final double GROW = 0.3;

    public static final double INSIDE = 0.12;

    private static final double HAND = 1.52;
    private static final double ASIDE = 0.16;

    public final float pitch;
    public final float yaw;
    public final int hit;

    public final int release;

    public int cost(double speed) {
        return costs(this.pitch, speed, this.hit);
    }

    private ForwardShot(float yaw, float pitch, int hit, int release) {
        this.yaw = yaw;
        this.pitch = pitch;
        this.hit = hit;
        this.release = release;
    }

    public static ForwardShot plan(double vx, double vy, double vz, float yaw, double push, int steps, int draw, float wanted, float mostAside) {
        ForwardShot best = null;
        double least = Double.MAX_VALUE;
        for (int release = draw; release <= steps; release++) {
            double[] whole = ahead(vx, vy, vz, yaw, push, steps);
            double[] before = ahead(vx, vy, vz, yaw, push, release);
            double[] at = {whole[0] - before[0], whole[1] - before[1], whole[2] - before[2]};
            if (Math.hypot(at[0], at[2]) < 0.5) {
                break;
            }
            ForwardShot shot = find(at, wanted, speed(draw), mostAside);
            if (shot == null) {
                continue;
            }

            double worse = Math.abs(wrap(shot.yaw - wanted)) + (shot.cost(speed(draw)) - 1) * 8.0 + shot.hit * 2.0;
            if (worse < least) {
                least = worse;
                best = new ForwardShot(shot.yaw, shot.pitch, shot.hit, release);
            }
        }
        return best;
    }

    public static double speed(int drawTicks) {
        double f = drawTicks / 20.0;
        return Math.min(1.0, (f * f + f * 2.0) / 3.0) * 3.0;
    }

    public static int meets(double[] at, float yaw, float pitch, double speed, double inside) {
        double radYaw = Math.toRadians(yaw);
        double radPitch = Math.toRadians(pitch);
        double x = -Math.cos(radYaw) * ASIDE;
        double y = HAND;
        double z = -Math.sin(radYaw) * ASIDE;
        double vx = -Math.sin(radYaw) * Math.cos(radPitch) * speed;
        double vz = Math.cos(radYaw) * Math.cos(radPitch) * speed;
        double vy = -Math.sin(radPitch) * speed;
        double wide = HALF + GROW - inside;
        for (int t = 1; t <= LAST_TICK; t++) {
            if (t >= FIRST_TICK && crosses(x - at[0], y - at[1], z - at[2], vx, vy, vz, wide, inside)) {
                return t;
            }
            x += vx;
            y += vy;
            z += vz;
            vx *= 0.99F;
            vz *= 0.99F;
            vy = vy * 0.99F - 0.05F;
        }
        return 0;
    }

    static int costs(float pitch, double speed, int hit) {
        double across = Math.cos(Math.toRadians(pitch)) * speed;
        double down = -Math.sin(Math.toRadians(pitch)) * speed;
        for (int t = 1; t < hit; t++) {
            across *= 0.99F;
            down = down * 0.99F - 0.05F;
        }
        return (int) Math.ceil(Math.sqrt(across * across + down * down) * 2.0);
    }

    private static boolean crosses(double x, double y, double z, double vx, double vy, double vz, double wide, double inside) {
        double from = 0.0;
        double to = 1.0;
        double[] p = {x, y, z};
        double[] v = {vx, vy, vz};
        double[] low = {-wide, -GROW + inside, -wide};
        double[] high = {wide, TALL + GROW - inside, wide};
        for (int i = 0; i < 3; i++) {
            if (Math.abs(v[i]) < 1.0E-9) {
                if (p[i] < low[i] || p[i] > high[i]) {
                    return false;
                }
                continue;
            }
            double a = (low[i] - p[i]) / v[i];
            double b = (high[i] - p[i]) / v[i];
            from = Math.max(from, Math.min(a, b));
            to = Math.min(to, Math.max(a, b));
        }
        return from <= to;
    }

    public static ForwardShot find(double[] at, float wanted, double speed, float mostAside) {
        float along = (float) Math.toDegrees(Math.atan2(-at[0], at[2]));
        float off = wrap(wanted - along);
        if (Math.abs(off) > mostAside) {
            return null;
        }

        for (float part = 1.0F; part >= -0.01F; part -= 0.125F) {
            float yaw = along + off * part;

            for (int most = 1; most <= 3; most += 2) {
                float pitch = middle(at, yaw, speed, most);
                if (!Float.isNaN(pitch)) {
                    return new ForwardShot(yaw, pitch, meets(at, yaw, pitch, speed, 0.0), 0);
                }
            }
        }
        return null;
    }

    private static float middle(double[] at, float yaw, double speed, int most) {
        float first = Float.NaN;
        float last = Float.NaN;
        for (float pitch = -60.0F; pitch <= 60.0F; pitch += 1.0F) {
            int hit = meets(at, yaw, pitch, speed, INSIDE);
            if (hit > 0 && costs(pitch, speed, hit) <= most) {
                if (Float.isNaN(first)) {
                    first = pitch;
                }
                last = pitch;
            } else if (!Float.isNaN(first)) {
                break;
            }
        }
        return !Float.isNaN(first) && last - first >= 4.0F ? (first + last) / 2.0F : Float.NaN;
    }

    public static double[] ahead(double vx, double vy, double vz, float yaw, double push, int steps) {
        double ax = -Math.sin(Math.toRadians(yaw)) * push;
        double az = Math.cos(Math.toRadians(yaw)) * push;
        double x = 0.0;
        double y = 0.0;
        double z = 0.0;
        for (int t = 0; t < steps; t++) {
            vx += ax;
            vz += az;
            x += vx;
            y += vy;
            z += vz;
            vx *= 0.91F;
            vz *= 0.91F;
            vy = (vy - 0.08) * 0.98F;
        }
        return new double[]{x, y, z};
    }

    private static float wrap(float angle) {
        angle %= 360.0F;
        return angle >= 180.0F ? angle - 360.0F : angle < -180.0F ? angle + 360.0F : angle;
    }
}
