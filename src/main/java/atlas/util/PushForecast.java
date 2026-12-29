package atlas.util;

import java.util.List;

/** Where the kept pushes would take a player who holds forward and sprint: the first is used on the ground, each of the others when he is back at the height he started from. */
public final class PushForecast {
    public final double blocks;
    /** Health points on a plain server, which adds up every fall of the flight. */
    public final double damage;
    public final double highest;
    public final int ticks;

    private PushForecast(double blocks, double damage, double highest, int ticks) {
        this.blocks = blocks;
        this.damage = damage;
        this.highest = highest;
        this.ticks = ticks;
    }

    /** @param pushes entries of arrival, x, y, z, oldest first */
    public static PushForecast of(List<double[]> pushes, float yaw) {
        double fx = -Math.sin(Math.toRadians(yaw));
        double fz = Math.cos(Math.toRadians(yaw));
        double x = 0;
        double y = 0;
        double z = 0;
        double vx = 0;
        double vy = 0;
        double vz = 0;
        double fallen = 0;
        double highest = 0;
        int ticks = 0;
        for (int i = 0; i < pushes.size(); i++) {
            double[] push = pushes.get(i);
            vx = push[1];
            vy = push[2];
            vz = push[3];
            boolean ground = i == 0;
            do {
                double gain = ground ? 0.13 * 0.98 : 0.026 * 0.98;
                vx += fx * gain;
                vz += fz * gain;
                x += vx;
                y += vy;
                z += vz;
                if (vy < 0) {
                    fallen -= vy;
                }
                highest = Math.max(highest, y);
                double drag = ground ? 0.546 : 0.91;
                vx *= drag;
                vz *= drag;
                vy = (vy - 0.08) * 0.9800000190734863;
                ground = false;
                ticks++;
            } while (!(vy < 0 && y + vy < 0) && ticks < 600);
        }
        return new PushForecast(x * fx + z * fz, Math.max(0, fallen + Math.max(0, y) - 3), highest, ticks);
    }
}
