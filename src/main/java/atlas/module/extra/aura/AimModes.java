package atlas.module.extra.aura;

import atlas.property.Property;
import atlas.property.PropertyGroup;
import atlas.property.properties.BooleanProperty;
import atlas.property.properties.FloatProperty;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BooleanSupplier;

public final class AimModes {
    private AimModes() {
    }

    static final class Context {
        Vec3 eyes;
        Vec3 targetFeet;
        AxisAlignedBB box;
        Vec3 closest;
        double[] expanded;
        double[] exact;
        double current;
        double lastGoal;
        boolean vertical;
        double futurePitch;
        double[] futurePitchBounds;
    }

    abstract static class Mode implements PropertyGroup {
        final String name;
        final boolean vertical;
        final NoiseSetting strength;

        Mode(String key, String name, boolean vertical, float defaultStrength, BooleanSupplier visible) {
            this.name = name;
            this.vertical = vertical;
            this.strength = NoiseSetting.quietInterval(key, defaultStrength, defaultStrength, 0.0F, 100.0F, visible);
        }

        abstract double angle(Context c);

        double weight(Context c) {
            this.strength.step();
            return this.strength.sample();
        }

        void step() {
        }

        void reset() {
        }

        @Override
        public List<Property<?>> properties() {
            return this.strength.properties();
        }
    }

    static final class BestVec extends Mode {
        private final BooleanProperty notCorner;

        BestVec(String key, boolean vertical, float strength, BooleanSupplier visible) {
            super(key + "bestvec", "BestVec", vertical, strength, visible);
            this.notCorner = new BooleanProperty(key + "bestvec-not-corner", false, visible);
        }

        @Override
        double weight(Context c) {
            double w = super.weight(c);
            return Double.isNaN(this.angle(c)) ? 0.0 : w;
        }

        @Override
        double angle(Context c) {
            if (c.vertical) {
                double p = Angles.pitchTo(c.eyes, c.closest);
                return this.notCorner.getValue() && p != 0.0 ? Double.NaN : p;
            }
            double y = Angles.yawTo(c.eyes, c.closest);
            if (this.notCorner.getValue()) {
                double m = ((y - 90.0) % 360.0 + 360.0) % 360.0;
                return Math.min(m, 360.0 - m) > 1.0E-4 ? y : Double.NaN;
            }
            return y;
        }

        @Override
        public List<Property<?>> properties() {
            List<Property<?>> out = new ArrayList<Property<?>>(super.properties());
            out.add(this.notCorner);
            return out;
        }
    }

    static final class Mid extends Mode {
        Mid(String key, boolean vertical, float strength, BooleanSupplier visible) {
            super(key + "mid", "Mid", vertical, strength, visible);
        }

        @Override
        double angle(Context c) {
            return Angles.lerp(c.expanded, 0.5);
        }
    }

    static final class Future extends Mode {
        final Drawn delay;

        Future(String key, BooleanSupplier visible) {
            super(key + "future", "Future", true, 0.0F, visible);
            this.delay = new Drawn(key + "future-delay", 0.0F, 0.0F, 0.0F, 3.0F, visible);
        }

        @Override
        double angle(Context c) {
            return c.futurePitch;
        }

        @Override
        public List<Property<?>> properties() {
            List<Property<?>> out = new ArrayList<Property<?>>(super.properties());
            out.addAll(this.delay.properties());
            return out;
        }
    }

    static final class FutureInterval extends Mode {
        final Drawn delay;
        private final NoiseSetting noise;

        FutureInterval(String key, BooleanSupplier visible) {
            super(key + "future-interval", "FutureInterval", true, 0.0F, visible);
            this.delay = new Drawn(key + "future-interval-delay", 0.0F, 0.0F, 0.0F, 3.0F, visible);
            this.noise = NoiseSetting.variance(key + "future-interval-noise", 100.0F, 0.0F, 100.0F, 50.0F, visible);
        }

        @Override
        double angle(Context c) {
            return Angles.lerp(c.futurePitchBounds, this.noise.sampleWithVariance(0.5, 0.5));
        }

        @Override
        void step() {
            this.noise.step();
        }

        @Override
        public List<Property<?>> properties() {
            List<Property<?>> out = new ArrayList<Property<?>>(super.properties());
            out.addAll(this.delay.properties());
            out.addAll(this.noise.properties());
            return out;
        }
    }

    static final class Circle extends Mode {
        private static final long SEED = ThreadLocalRandom.current().nextLong();
        private static final List<Circle> ALL = new ArrayList<Circle>();
        private final NoiseSetting radius;
        private final NoiseSetting angleChange;
        private final NoiseSetting centre;
        private double phase;

        Circle(String key, boolean vertical, BooleanSupplier visible) {
            super(key + "circle", "Circle", vertical, 0.0F, visible);
            this.radius = NoiseSetting.quietInterval(key + "circle-radius", 0.15F, 0.4F, 0.01F, 0.5F, visible);
            this.angleChange = NoiseSetting.quietInterval(key + "circle-turn", 0.2F, 0.4F, 0.01F, 180.0F, visible);
            this.centre = NoiseSetting.variance(key + "circle-centre", 0.0F, 0.0F, 100.0F, 50.0F, visible);
            Random random = new Random(SEED);
            this.radius.setPhaseOffset(random.nextFloat() * 200.0F - 100.0F);
            this.angleChange.setPhaseOffset(random.nextFloat() * 200.0F - 100.0F);
            this.centre.setPhaseOffset(random.nextFloat() * 200.0F - 100.0F);
            ALL.add(this);
        }

        static void randomizeAll() {
            float at = (float) ThreadLocalRandom.current().nextDouble(-5.0, 5.0);
            double angle = ThreadLocalRandom.current().nextDouble(-Math.PI, Math.PI);
            for (Circle c : ALL) {
                c.radius.setPhase(at);
                c.angleChange.setPhase(at);
                c.centre.setPhase(at);
                c.phase = angle;
            }
        }

        @Override
        void step() {
            this.radius.step();
            this.angleChange.step();
            this.centre.step();
            this.phase += Math.toRadians(this.angleChange.sample());
        }

        @Override
        double angle(Context c) {
            double r = this.radius.sample();
            double shift = this.centre.sampleWithVariance(0.0, 0.5);
            double wave = c.vertical ? Math.sin(this.phase) : Math.cos(this.phase);
            double t = (0.5 - r) + (2.0 * r) * (wave * 0.5 + 0.5) - shift;
            return Angles.lerp(c.expanded, t);
        }

        @Override
        public List<Property<?>> properties() {
            List<Property<?>> out = new ArrayList<Property<?>>(super.properties());
            out.addAll(this.radius.properties());
            out.addAll(this.angleChange.properties());
            out.addAll(this.centre.properties());
            return out;
        }
    }

    static final class Esound extends Mode {
        private final FloatProperty lockTolerance;
        private final Axis state = new Axis();

        private static final class Axis {
            int sinceRetarget;
            int retargetAfter = 1003;
            double target;
            int step;
            double start;
            double offset = 0.5;
            boolean locked;
            int duration = 6;
        }

        Esound(String key, boolean vertical, BooleanSupplier visible) {
            super(key + "esound", "Esound", vertical, 0.0F, visible);
            this.lockTolerance = new FloatProperty(key + "esound-lock", 1.5F, 0.5F, 3.0F, visible);
        }

        @Override
        double angle(Context c) {
            Axis s = this.state;
            double[] bounds = c.expanded;
            double pos = c.vertical ? Angles.inverseLerp(bounds, c.current) : Angles.yawPosition(bounds[0], bounds[1], c.current);
            boolean outside = pos < 0.0 || pos > 1.0;
            s.sinceRetarget++;
            if (outside && s.locked || s.sinceRetarget > s.retargetAfter) {
                s.offset = this.sampleOffset(c, pos);
                s.locked = false;
                s.start = c.current;
                s.step = 0;
                s.sinceRetarget = 0;
                s.retargetAfter = 1003 + ThreadLocalRandom.current().nextInt(3);
                s.duration = 4 + ThreadLocalRandom.current().nextInt(4);
            }
            if (!s.locked) {
                if (c.vertical) {
                    double base = Angles.pitchTo(c.eyes, c.closest);
                    s.target = Angles.lerp(bounds, Angles.inverseLerp(bounds, base) + s.offset);
                } else {
                    s.target = Angles.lerp(bounds, s.offset);
                }
                if (!this.withinLock(c, s.offset) && s.sinceRetarget <= s.duration + 2) {
                    if (s.step < s.duration) {
                        return this.interpolate(s, c.vertical);
                    }
                    return s.target;
                }
                s.locked = true;
                s.sinceRetarget = 1000;
            }
            return c.current;
        }

        private double interpolate(Axis s, boolean vertical) {
            double t = (s.step + 1) / (double) s.duration;
            double out;
            if (vertical) {
                out = s.start + (s.target - s.start) * t;
            } else {
                double from = MathHelper.wrapAngleTo180_double(s.start);
                double d = MathHelper.wrapAngleTo180_double(s.target) - from;
                if (d > 180.0) {
                    d -= 360.0;
                } else if (d < -180.0) {
                    d += 360.0;
                }
                out = MathHelper.wrapAngleTo180_double(from + d * t);
            }
            s.step++;
            return out;
        }

        private boolean withinLock(Context c, double offset) {
            double at = Angles.lerp(c.expanded, offset);
            double d = c.vertical ? Math.abs(c.current - at) : Angles.distance(c.current, at);
            return d <= this.lockTolerance.getValue();
        }

        private double sampleOffset(Context c, double pos) {
            ThreadLocalRandom r = ThreadLocalRandom.current();
            if (c.vertical) {
                return r.nextDouble(-0.1, 0.1);
            }
            if (pos < 0.1) {
                return 0.7 + r.nextDouble(0.0, 0.15);
            }
            if (pos > 0.9) {
                return 0.15 + r.nextDouble(0.0, 0.15);
            }
            return 0.5 + r.nextDouble(-0.35, 0.35);
        }

        @Override
        public List<Property<?>> properties() {
            List<Property<?>> out = new ArrayList<Property<?>>(super.properties());
            out.add(this.lockTolerance);
            return out;
        }
    }

    static final class Group implements PropertyGroup {
        final List<Mode> modes;

        Group(Mode... modes) {
            this.modes = new ArrayList<Mode>(Arrays.asList(modes));
        }

        @Override
        public List<Property<?>> properties() {
            List<Property<?>> out = new ArrayList<Property<?>>();
            for (Mode m : this.modes) {
                out.addAll(m.properties());
            }
            return out;
        }

        void evaluate(Context c, List<double[]> into) {
            for (Mode m : this.modes) {
                double w = m.weight(c);
                if (w != 0.0) {
                    m.step();
                    double a = m.angle(c);
                    if (!c.vertical) {
                        a = MathHelper.wrapAngleTo180_double(a);
                    }
                    if (!Double.isNaN(a)) {
                        into.add(new double[]{a, w});
                    }
                }
            }
        }
    }
}
