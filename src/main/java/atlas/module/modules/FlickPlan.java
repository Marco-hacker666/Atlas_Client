package atlas.module.modules;

import atlas.management.KnockbackModel;
import net.minecraft.util.MathHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

final class FlickPlan {
    static final double BASE = 0.4;

    static final double ALONG = 0.5;
    static final double MAX_LOOK = 80.0;

    static final double FAR_LOOK = 110.0;

    static final double MIN_LOOK = 4.0;

    static final double DROP = 4.0;
    private static final int STEP = 5;
    private static final int FLIGHT_TICKS = 24;

    private static final double[] ERRORS = {-12.0, 0.0, 12.0};

    static final double PACE = 0.25;

    private static final int SPREAD = 14;

    static final double UNLIKE = 2.5;

    interface Ground {
        boolean solid(int x, int y, int z);
    }

    static final class Kick {
        final KnockbackModel.Source source;

        private final double along;
        private final double scale;

        private final double across;
        private final double up;

        private Kick(KnockbackModel.Source source, double along, double scale, double across, double up) {
            this.source = source;
            this.along = along;
            this.scale = scale;
            this.across = across;
            this.up = up;
        }

        static Kick mixed(double along, double scale) {
            return new Kick(KnockbackModel.Source.MIXED, along, scale, 0.0, 0.0);
        }

        static Kick fixed(KnockbackModel.Source source, double across, double up) {
            return new Kick(source, 0.0, 1.0, across, up);
        }

        double push(double look) {
            return this.source == KnockbackModel.Source.MIXED ? pushOf(look, this.along)
                    : this.source == KnockbackModel.Source.LOOK ? look : 0.0;
        }

        double look(double push) {
            return this.source == KnockbackModel.Source.MIXED ? lookFor(push, this.along)
                    : this.source == KnockbackModel.Source.LOOK ? push : Double.NaN;
        }

        double across(double look) {
            double l = Math.toRadians(look);
            return this.source == KnockbackModel.Source.MIXED
                    ? Math.hypot(this.along * Math.sin(l), BASE + this.along * Math.cos(l)) * this.scale : this.across;
        }

        double up() {
            return this.source == KnockbackModel.Source.MIXED ? 0.4 * this.scale : this.up;
        }
    }

    static final class Scene {
        final Ground ground;
        final float straight;
        final double x;
        final double y;
        final double z;
        final double motionX;
        final double motionZ;
        final double half;
        final Kick kick;

        final double floor;

        Scene(Ground ground, double px, double pz, double x, double y, double z, double motionX, double motionZ, double half,
              Kick kick) {
            this.ground = ground;
            this.straight = straight(px, pz, x, z);
            this.x = x;
            this.y = y;
            this.z = z;
            this.motionX = motionX;
            this.motionZ = motionZ;
            this.half = half;
            this.kick = kick;
            double under = floor(ground, x, y, z, half);
            this.floor = Double.isNaN(under) ? y : under;
        }
    }

    static final class Choice {
        final float yaw;

        final double look;

        final double push;

        final int ticks;

        final double edge;

        Choice(float straight, double look, double push, int ticks) {
            this(straight, look, push, ticks, Double.NaN);
        }

        Choice(float straight, double look, double push, int ticks, double edge) {
            this.yaw = MathHelper.wrapAngleTo180_float((float) (straight + look));
            this.look = look;
            this.push = push;
            this.ticks = ticks;
            this.edge = edge;
        }

        boolean nearer() {
            return !Double.isNaN(this.edge);
        }

        boolean turns() {
            return Math.abs(this.look) >= MIN_LOOK;
        }
    }

    private FlickPlan() {
    }

    static float straight(double px, double pz, double tx, double tz) {
        return (float) (Math.toDegrees(Math.atan2(tz - pz, tx - px)) - 90.0);
    }

    static double lookFor(double push, double along) {
        return push + Math.toDegrees(Math.asin(BASE / along * Math.sin(Math.toRadians(push))));
    }

    static double pushOf(double look, double along) {
        double l = Math.toRadians(look);
        return Math.toDegrees(Math.atan2(along * Math.sin(l), BASE + along * Math.cos(l)));
    }

    static Choice toward(float straight, double push, Kick kick) {
        double look = Math.max(-MAX_LOOK, Math.min(MAX_LOOK, kick.look(push)));
        return new Choice(straight, look, kick.push(look), -1);
    }

    static Choice pull(float straight, Kick kick) {
        return new Choice(straight, 180.0, kick.push(180.0), -1);
    }

    static double offLine(Scene s) {
        double across = s.kick.across(0.0);
        for (int off = 0; off <= 80; off += STEP) {
            for (int side = off == 0 ? 1 : -1; side <= 1; side += 2) {
                int good = 0;
                for (double error : ERRORS) {
                    good += flight(s, off * side + error, across) >= 0 ? 1 : error == 0.0 ? -10 : 0;
                }
                if (good >= 2) {
                    return off * side;
                }
            }
        }
        return Double.NaN;
    }

    static int strafeFor(double offLine) {
        return Double.isNaN(offLine) || Math.abs(offLine) < STEP ? 0 : offLine > 0.0 ? 1 : -1;
    }

    static Choice drop(Scene s) {
        Choice best = null;
        double bestCost = Double.MAX_VALUE;
        for (int look = 0; look <= mostLook(s); look += STEP) {
            for (int side = look == 0 ? 1 : -1; side <= 1; side += 2) {
                int quality = quality(s, look * side);
                if (quality < 2) {
                    continue;
                }
                double push = s.kick.push(look * side);
                int ticks = flight(s, push, s.kick.across(look * side));
                double cost = (quality < 3 ? 100.0 : 0.0) + ticks + look / 8.0 + (look > MAX_LOOK ? 50.0 : 0.0);
                if (cost < bestCost) {
                    bestCost = cost;
                    best = new Choice(s.straight, look * side, push, ticks);
                }
            }
        }
        return best;
    }

    private static double mostLook(Scene s) {
        return s.kick.source == KnockbackModel.Source.LOOK ? FAR_LOOK : MAX_LOOK;
    }

    static Choice nearest(Scene s, double range) {
        Choice best = null;
        double bestCost = Double.MAX_VALUE;
        for (int look = 0; look <= mostLook(s); look += STEP) {
            for (int side = look == 0 ? 1 : -1; side <= 1; side += 2) {
                double push = s.kick.push(look * side);
                double edge = edge(s, push, range);
                if (Double.isNaN(edge)) {
                    continue;
                }
                int beside = beside(s, push, range);
                double cost = edge + look / 30.0 + (beside == 0 ? 3.0 : beside == 1 ? 1.0 : 0.0) + (look > MAX_LOOK ? 1.5 : 0.0);
                if (cost < bestCost) {
                    bestCost = cost;
                    best = new Choice(s.straight, look * side, push, -1, edge);
                }
            }
        }
        return best;
    }

    private static int beside(Scene s, double push, double range) {
        int good = 0;
        for (double error : ERRORS) {
            good += error != 0.0 && !Double.isNaN(edge(s, push + error, range + 1.0)) ? 1 : 0;
        }
        return good;
    }

    static double edge(Scene s, double way, double range) {
        double yaw = Math.toRadians(s.straight + way);
        double dx = -Math.sin(yaw);
        double dz = Math.cos(yaw);
        double feet = s.floor;
        for (int i = 0; i * PACE <= range + s.half + PACE; i++) {
            double x = s.x + dx * i * PACE;
            double z = s.z + dz * i * PACE;

            if (inWall(s.ground, x, feet + 0.4, z, s.half)) {
                return Double.NaN;
            }
            double under = floor(s.ground, x, feet, z, s.half);
            if (Double.isNaN(under)) {
                return Math.max(0.0, i * PACE - s.half);
            }
            feet = under;
        }
        return Double.NaN;
    }

    static double offEdge(Scene s, double range) {
        double best = Double.NaN;
        double bestCost = Double.MAX_VALUE;
        for (int off = 0; off <= 80; off += STEP) {
            for (int side = off == 0 ? 1 : -1; side <= 1; side += 2) {
                double edge = edge(s, off * side, range);
                if (!Double.isNaN(edge) && edge + off / 30.0 < bestCost) {
                    bestCost = edge + off / 30.0;
                    best = off * side;
                }
            }
        }
        return best;
    }

    private static int quality(Scene s, double look) {
        double push = s.kick.push(look);
        double across = s.kick.across(look);
        int good = 0;
        for (double error : ERRORS) {
            if (flight(s, push + error, across) >= 0) {
                good++;
            } else if (error == 0.0) {
                return 0;
            }
        }
        return good;
    }

    static Choice varied(Scene s, Choice best, Random random, double last) {
        if (!best.turns()) {
            return best;
        }
        int wanted = best.ticks < 0 ? 0 : quality(s, best.look);
        List<Double> looks = new ArrayList<Double>();
        List<Double> unlike = new ArrayList<Double>();
        for (int i = -SPREAD; i <= SPREAD; i++) {
            double look = best.look + i + random.nextDouble() - 0.5;
            if (Math.abs(look) > MAX_LOOK + 3.0 && Math.abs(best.look) <= MAX_LOOK || Math.abs(look) < MIN_LOOK
                    || Math.signum(look) != Math.signum(best.look) || best.ticks >= 0 && quality(s, look) < wanted
                    || best.nearer() && Double.isNaN(edge(s, s.kick.push(look), best.edge + 1.0))) {
                continue;
            }
            looks.add(look);
            if (Math.abs(look - last) >= UNLIKE) {
                unlike.add(look);
            }
        }
        List<Double> from = unlike.isEmpty() ? looks : unlike;
        if (from.isEmpty()) {
            return best;
        }
        double look = from.get(random.nextInt(from.size()));
        double push = s.kick.push(look);
        return new Choice(s.straight, look, push, best.ticks < 0 ? -1 : flight(s, push, s.kick.across(look)),
                best.nearer() ? edge(s, push, best.edge + 1.0) : Double.NaN);
    }

    static float nudge(Random random, float most, float last) {
        float now = 0.0F;
        for (int i = 0; i < 8; i++) {
            now = (random.nextFloat() * 2.0F - 1.0F) * most;
            if (Math.abs(now - last) >= 1.5F) {
                break;
            }
        }
        return now;
    }

    private static int flight(Scene s, double way, double across) {
        double yaw = Math.toRadians(s.straight + way);
        double vx = s.motionX / 2.0 - Math.sin(yaw) * across;
        double vz = s.motionZ / 2.0 + Math.cos(yaw) * across;
        double vy = s.kick.up();
        double x = s.x;
        double y = s.y;
        double z = s.z;
        int over = -1;
        for (int t = 1; t <= FLIGHT_TICKS; t++) {
            x += vx;
            y += vy;
            z += vz;
            if (inWall(s.ground, x, Math.max(y, s.floor), z, s.half)) {
                return -1;
            }
            boolean deep = deep(s.ground, x, s.floor, z, s.half);
            if (deep && over < 0) {
                over = t;
            } else if (!deep) {
                over = -1;
                if (vy < 0.0 && y <= s.floor) {
                    return -1;
                }
            }
            if (s.floor - y > 1.0 && over >= 0) {
                return over;
            }
            vy = (vy - 0.08) * 0.98;

            double drag = t == 1 && s.y - s.floor < 0.05 ? 0.546 : 0.91;
            vx *= drag;
            vz *= drag;
        }
        return over;
    }

    static boolean deep(Ground ground, double x, double feet, double z, double half) {
        return Double.isNaN(floor(ground, x, feet, z, half));
    }

    static double floor(Ground ground, double x, double feet, double z, double half) {
        int bottom = (int) Math.floor(feet - DROP);
        for (int by = (int) Math.floor(feet - 0.01); by >= bottom && by >= 0; by--) {
            for (int bx = (int) Math.floor(x - half); bx <= (int) Math.floor(x + half); bx++) {
                for (int bz = (int) Math.floor(z - half); bz <= (int) Math.floor(z + half); bz++) {
                    if (ground.solid(bx, by, bz)) {
                        return Math.min(feet, by + 1.0);
                    }
                }
            }
        }
        return Double.NaN;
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
