package atlas.sim;

import atlas.management.KnockbackModel;

import java.util.ArrayList;
import java.util.List;

final class DealtHits {
    private static final int KEEP = 16;

    static final int LATE = 3;

    private final int[] ticks = new int[KEEP];
    private final double[][][] motions = new double[KEEP][][];
    private int count;

    static double[][] could(KnockbackModel.Source source, double[] sprinting, double[] standing, double fromX, double fromZ,
                            float attackerYaw, int levels) {
        if (sprinting == null || standing == null) {
            return null;
        }
        List<double[]> out = new ArrayList<double[]>();
        double length = Math.sqrt(fromX * fromX + fromZ * fromZ);
        if (source == KnockbackModel.Source.MIXED || source == KnockbackModel.Source.UNKNOWN && games(sprinting, standing)) {
            double scale = Math.abs(sprinting[0] / SPRINTING - 1.0) < 0.03 ? 1.0 : sprinting[0] / SPRINTING;
            for (int extra = 1; extra >= 0; extra--) {
                double[] hit = TargetTrack.vanillaHit(fromX, fromZ, attackerYaw, levels + extra);
                double up = scale == 1.0 ? hit[1] : extra == 1 ? sprinting[1] : standing[1];
                out.add(new double[]{hit[0] * scale, up, hit[2] * scale});
            }
        } else if (source != KnockbackModel.Source.UNKNOWN && length > 0.0) {
            boolean line = source == KnockbackModel.Source.LINE;
            double alongX = line ? -fromX / length : -Math.sin(Math.toRadians(attackerYaw));
            double alongZ = line ? -fromZ / length : Math.cos(Math.toRadians(attackerYaw));
            out.add(new double[]{alongX * sprinting[0], sprinting[1], alongZ * sprinting[0]});
            if (Math.abs(sprinting[0] - standing[0]) > 0.01) {
                out.add(new double[]{alongX * standing[0], standing[1], alongZ * standing[0]});
            }
        }
        return out.isEmpty() ? null : out.toArray(new double[0][]);
    }

    private static final double SPRINTING = 0.9;

    private static boolean games(double[] sprinting, double[] standing) {
        return near(sprinting, SPRINTING, 0.4608) && (near(standing, SPRINTING, 0.4608) || near(standing, 0.4, 0.3608));
    }

    private static boolean near(double[] force, double across, double up) {
        return Math.abs(force[0] - across) < 0.03 && Math.abs(force[1] - up) < 0.02;
    }

    void sent(int tick, double[][] could) {
        if (this.count == KEEP) {
            System.arraycopy(this.ticks, 1, this.ticks, 0, KEEP - 1);
            System.arraycopy(this.motions, 1, this.motions, 0, KEEP - 1);
            this.count--;
        }
        this.ticks[this.count] = tick;
        this.motions[this.count++] = could;
    }

    int hurt(int tick, int roundTrip) {
        int best = -1;
        for (int i = 0; i < this.count; i++) {
            int off = Math.abs(tick - this.ticks[i] - roundTrip);
            if (off <= LATE && (best < 0 || off < Math.abs(tick - this.ticks[best] - roundTrip))) {
                best = i;
            }
        }
        return best;
    }

    double[][] could(int attack) {
        return this.motions[attack];
    }
}
