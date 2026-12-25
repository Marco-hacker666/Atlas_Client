package atlas.hand;

public final class Sight {
    private static final double NEAREST = 0.35;

    public final double yaw;

    public final double pitch;
    public final double halfYaw;
    public final double halfPitch;

    private Sight(double yaw, double pitch, double halfYaw, double halfPitch) {
        this.yaw = yaw;
        this.pitch = pitch;
        this.halfYaw = halfYaw;
        this.halfPitch = halfPitch;
    }

    public static Sight of(Body body, double eyeX, double eyeY, double eyeZ, double height) {
        double dx = body.x - eyeX;
        double dz = body.z - eyeZ;
        double across = Math.hypot(dx, dz);
        double yaw = across < 1.0E-4 ? 0.0 : Math.toDegrees(Math.atan2(dz, dx)) - 90.0;

        double near = Math.max(NEAREST, across - body.half);
        double part = Math.max(0.05, Math.min(0.97, height));
        double pitch = pitchTo(body.y + part * body.height - eyeY, near);
        double top = pitchTo(body.y + body.height - eyeY, near);
        double bottom = pitchTo(body.y - eyeY, near);
        return new Sight(wrap(yaw), pitch, Math.toDegrees(Math.atan2(body.half, near)), Math.max(1.0, (bottom - top) / 2.0));
    }

    public static double heightAt(Body body, double eyeX, double eyeY, double eyeZ, double pitch) {
        double near = Math.max(NEAREST, Math.hypot(body.x - eyeX, body.z - eyeZ) - body.half);
        double limited = Math.max(-89.0, Math.min(89.0, pitch));
        return (eyeY - Math.tan(Math.toRadians(limited)) * near - body.y) / body.height;
    }

    private static double pitchTo(double up, double across) {
        return -Math.toDegrees(Math.atan2(up, across));
    }

    public static double wrap(double degrees) {
        double d = degrees % 360.0;
        if (d >= 180.0) {
            d -= 360.0;
        }
        if (d < -180.0) {
            d += 360.0;
        }
        return d;
    }
}
