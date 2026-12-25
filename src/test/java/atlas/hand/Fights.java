package atlas.hand;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

final class Fights {
    static final double COUNT = HandTrack.count(0.5);

    private Fights() {
    }

    static List<HandTrack> of(Hand hand, int ticks, long seed) {
        List<HandTrack> out = new ArrayList<HandTrack>();
        Random random = new Random(seed);
        HandAim aim = new HandAim(hand, new Random(seed + 1));
        float[] look = {0.0F, 10.0F};
        int id = 0;
        for (int done = 0; done < ticks; ) {
            int n = 200 + random.nextInt(300);
            HandTrack track = fight(aim, random, ++id, n, look);
            look = new float[]{track.yaw[n - 1], track.pitch[n - 1]};
            out.add(track);
            done += n;
        }
        return out;
    }

    private static HandTrack fight(HandAim aim, Random random, int id, int n, float[] look) {
        Body[] body = new Body[n];
        double[] ex = new double[n];
        double[] ey = new double[n];
        double[] ez = new double[n];
        float[] yaw = new float[n];
        float[] pitch = new float[n];
        double from = Math.toRadians(look[0] + 90.0 + (random.nextDouble() - 0.5) * 240.0);
        double[] me = {0.0, 0.0};
        double[] it = {Math.cos(from) * 5.0, Math.sin(from) * 5.0};
        double[] itsMotion = new double[2];
        double[] myMotion = new double[2];
        double itsSide = 1.0;
        double mySide = 0.0;
        double up = 0.0;
        double upMotion = 0.0;
        int turnIn = 10;
        int hitIn = 25;
        for (int i = 0; i < n; i++) {
            body[i] = new Body(it[0], up, it[1], 0.4, 2.0);
            ex[i] = me[0];
            ey[i] = 1.62;
            ez[i] = me[1];
            look = aim.tick(id, body[i], ex[i], ey[i], ez[i], look[0], look[1], COUNT);
            yaw[i] = look[0];
            pitch[i] = look[1];

            if (--turnIn <= 0) {
                itsSide = random.nextInt(5) == 0 ? 0.0 : -Math.signum(itsSide == 0.0 ? random.nextDouble() - 0.5 : itsSide);
                mySide = random.nextInt(3) - 1;
                turnIn = 6 + random.nextInt(22);
            }
            double dx = it[0] - me[0];
            double dz = it[1] - me[1];
            double far = Math.max(0.2, Math.hypot(dx, dz));
            dx /= far;
            dz /= far;
            if (up == 0.0 && random.nextInt(35) == 0) {
                upMotion = 0.42;
            }
            if (--hitIn <= 0) {
                boolean mine = random.nextInt(3) > 0;
                double[] hit = mine ? itsMotion : myMotion;
                double way = mine ? 1.0 : -1.0;
                hit[0] = dx * way * 0.55;
                hit[1] = dz * way * 0.55;
                if (mine) {
                    upMotion = 0.36;
                }
                hitIn = 11 + random.nextInt(25);
            }
            double toMe = far > 2.6 ? 0.12 : -0.02;
            step(itsMotion, -dx * toMe - dz * itsSide * 0.07, -dz * toMe + dx * itsSide * 0.07);
            double toIt = far > 3.0 ? 0.13 : far < 2.0 ? -0.05 : 0.04;
            step(myMotion, dx * toIt - dz * mySide * 0.045, dz * toIt + dx * mySide * 0.045);
            it[0] += itsMotion[0];
            it[1] += itsMotion[1];
            me[0] += myMotion[0];
            me[1] += myMotion[1];
            up += upMotion;
            upMotion = (upMotion - 0.08) * 0.98;
            if (up <= 0.0) {
                up = 0.0;
                upMotion = 0.0;
            }
        }
        return new HandTrack(body, ex, ey, ez, yaw, pitch, COUNT);
    }

    private static void step(double[] motion, double x, double z) {
        motion[0] = motion[0] * 0.55 + x;
        motion[1] = motion[1] * 0.55 + z;
    }
}
