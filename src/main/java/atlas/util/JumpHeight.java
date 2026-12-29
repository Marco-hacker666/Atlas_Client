package atlas.util;

import atlas.sim.PlayerSim;
import net.minecraft.util.AxisAlignedBB;

public final class JumpHeight {
    public static final double ORDINARY = 0.42;
    private static final double GRAVITY = 0.08;
    private static final double DRAG = 0.98;
    private static final double MOST = 4.0;

    private static final double STILL = 0.005;

    private static final double TOO_HIGH = 1.2522;
    private static final int LONGEST = 40;

    private JumpHeight() {
    }

    public static double top(double first, double second) {
        double height = first;
        double up = after(first) + second;
        while (up >= STILL) {
            height += up;
            up = after(up);
        }
        return height;
    }

    public static double after(double up) {
        return (up - GRAVITY) * DRAG;
    }

    public static double first(double height) {
        double low = 0.0;
        double high = MOST;
        for (int i = 0; i < 40; i++) {
            double middle = (low + high) / 2.0;
            if (top(middle, 0.0) < height) {
                low = middle;
            } else {
                high = middle;
            }
        }
        return high;
    }

    public static final class Landing {
        public final double height;
        public final boolean hit;
        public final boolean along;

        private Landing(double height, boolean hit, boolean along) {
            this.height = height;
            this.hit = hit;
            this.along = along;
        }
    }

    public static Landing land(PlayerSim start, PlayerSim.World world, PlayerSim.Input in, double first, double second, double beside) {
        PlayerSim sim = start.copy();
        PlayerSim.Input keys = in.copy();
        keys.jump = true;
        sim.jumpTicks = 0;
        sim.jumpBoost = (float) (first - ORDINARY);
        double ground = sim.y();
        boolean hit = false;
        boolean along = false;
        for (int t = 0; t < LONGEST; t++) {
            sim.tick(world, keys);
            if (t == 0) {
                sim.motionY += second;
                sim.jumpBoost = 0.0F;
            } else if (sim.onGround) {
                return new Landing(sim.y() - ground, hit, along);
            }
            hit |= sim.collidedHorizontally;
            AxisAlignedBB body = sim.box;
            along |= sim.y() - ground > TOO_HIGH && !world.boxes(body.expand(beside, 0.0, beside)).isEmpty();
        }
        return new Landing(-1.0, hit, along);
    }

    public static boolean needed(Landing ordinary, Landing high) {
        return ordinary.hit && ordinary.height < 0.01 && high.height > TOO_HIGH;
    }
}
