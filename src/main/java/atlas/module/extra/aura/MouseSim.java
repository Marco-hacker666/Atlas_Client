package atlas.module.extra.aura;

import atlas.property.Property;
import atlas.property.PropertyGroup;
import atlas.property.properties.BooleanProperty;
import atlas.property.properties.FloatProperty;
import net.minecraft.util.MathHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BooleanSupplier;

public final class MouseSim implements PropertyGroup {
    static final double DEG_PER_COUNT = 0.15;

    static final class Step {
        final double velocity;
        final double position;

        Step(double velocity, double position) {
            this.velocity = velocity;
            this.position = position;
        }
    }

    static final class Plan {
        double distance;
        double velocity;
        double targetVelocity;
        double accel;
        double decel;
        double reverseDecel;

        Plan(double distance, double velocity, double targetVelocity, double decel, double accel, double reverseDecel) {
            this.distance = distance;
            this.velocity = velocity;
            this.targetVelocity = targetVelocity;
            this.decel = decel;
            this.accel = accel;
            this.reverseDecel = reverseDecel;
        }

        Plan copy() {
            return new Plan(this.distance, this.velocity, this.targetVelocity, this.decel, this.accel, this.reverseDecel);
        }
    }

    static final class Delta {
        double noisyX;
        double noisyY;
        double baseX;
        double baseY;
        boolean reached;
    }

    private final Overshoot horizontal;
    private final Overshoot vertical;
    private final NoiseSetting disturbance;
    private final Drawn resyncRate;
    private final BooleanProperty smoothing;
    private final Drawn horizontalSmoothing;
    private final Drawn verticalSmoothing;

    Runnable onGoalReached;
    Runnable onResync;
    double velocityX;
    double velocityY;
    double preDecel = 1.0;
    double postDecel = 1.0;
    double postHighSpeedDecel = 1.0;
    double highSpeedDeg = 10.0;
    boolean noNoiseNearTarget;
    int resyncAt = -1;

    private double baseAccel = 3.0;
    private double cappedAccel = 3.0;
    private boolean capped;
    private double resyncRateNow = 0.5;
    private double prevYawVelocity;
    private double lastYawVelocity;
    private double prevPitchVelocity;
    private double lastPitchVelocity;
    private final float verticalOffset = (float) ThreadLocalRandom.current().nextDouble(-200.0, 200.0);

    MouseSim(String p, BooleanSupplier visible) {
        // three equal layers averaged, as the original's disturbance is built
        this.disturbance = NoiseSetting.layeredVariance(p + "disturbance", 0.2F, 0.0F, 0.5F, 16.6F, 3, visible);
        this.horizontal = new Overshoot(p + "h-", visible);
        this.vertical = new Overshoot(p + "v-", visible);
        this.resyncRate = new Drawn(p + "resync-rate", 0.4F, 0.6F, 0.0F, 1.0F, visible);
        this.smoothing = new BooleanProperty(p + "extra-smoothing", false, visible);
        BooleanSupplier smooth = () -> visible.getAsBoolean() && this.smoothing.getValue();
        this.horizontalSmoothing = new Drawn(p + "h-smoothing", 50.0F, 50.0F, 0.0F, 100.0F, smooth);
        this.verticalSmoothing = new Drawn(p + "v-smoothing", 50.0F, 50.0F, 0.0F, 100.0F, smooth);
    }

    @Override
    public List<Property<?>> properties() {
        List<Property<?>> out = new ArrayList<Property<?>>();
        out.addAll(this.disturbance.properties());
        out.addAll(this.horizontal.properties());
        out.addAll(this.vertical.properties());
        out.addAll(this.resyncRate.properties());
        out.add(this.smoothing);
        out.addAll(this.horizontalSmoothing.properties());
        out.addAll(this.verticalSmoothing.properties());
        return out;
    }

    void setAcceleration(double value, boolean cap) {
        if (cap) {
            this.cappedAccel = value;
            this.capped = true;
        } else {
            this.baseAccel = value;
        }
    }

    void clearCap() {
        this.capped = false;
    }

    boolean isCapped() {
        return this.capped;
    }

    double effectiveAcceleration() {
        return this.capped ? Math.min(this.baseAccel, this.cappedAccel) : this.baseAccel;
    }

    List<Step> simulate(Plan plan) {
        List<Step> out = new ArrayList<Step>();
        double moved = 0.0;
        double left = plan.distance;
        double velocity = plan.velocity;
        for (int i = 0; i < 1000 && left != 0.0; i++) {
            double wanted = (plan.targetVelocity + Math.sqrt(2.0 * plan.decel * this.preDecel * Math.abs(left)))
                    * Math.signum(left) - velocity;
            double limit = plan.accel;
            if (Math.signum(left) != Math.signum(velocity)) {
                double factor = Math.abs(velocity) > this.highSpeedDeg / DEG_PER_COUNT / 3.0
                        ? this.postHighSpeedDecel : this.postDecel;
                limit = plan.reverseDecel * factor;
            } else if (Math.signum(wanted) != Math.signum(left)) {
                limit = Double.POSITIVE_INFINITY;
            }
            double accel = MathHelper.clamp_double(wanted, -limit, limit);
            velocity += accel;
            left -= velocity;
            moved += velocity;
            if (Math.signum(left) != Math.signum(plan.distance)) {
                velocity = plan.targetVelocity * Math.signum(plan.distance);
                left = 0.0;
                moved = plan.distance;
            }
            out.add(new Step(velocity, moved));
            double half = 180.0 / DEG_PER_COUNT;
            if (Math.abs(left) > half) {
                left = (Math.abs(left) - half) * -Math.signum(left);
            }
        }
        return out;
    }

    Plan solveForSteps(int steps, Plan plan) {
        double low = 0.001;
        double high = plan.accel;
        for (int i = 0; i < 100; i++) {
            double mid = 0.5 * (low + high);
            Plan trial = plan.copy();
            trial.accel = trial.decel = mid;
            int size = this.simulate(trial).size();
            if (size < steps) {
                high = mid;
            } else {
                if (size <= steps) {
                    return trial;
                }
                low = mid;
            }
            if (Math.abs(high - low) < 1.0E-9) {
                break;
            }
        }
        Plan out = plan.copy();
        out.accel = out.decel = 0.5 * (low + high);
        return out;
    }

    private static Step at(List<Step> steps, Step fallback) {
        return steps.isEmpty() ? fallback : steps.get(0);
    }

    private Delta subStep(double yawCounts, double pitchCounts, double targetYawVelocity, int remaining) {
        double tv = Math.signum(targetYawVelocity) != Math.signum(yawCounts) && yawCounts != 0.0
                ? 0.0 : Math.abs(targetYawVelocity);
        double a = this.baseAccel;
        List<Step> pitchPath = this.simulate(new Plan(pitchCounts, this.velocityY, 0.0, a, a, a));
        int size = pitchPath.size();
        Step none = new Step(0.0, 0.0);
        Plan yawPlan = this.solveForSteps(size, new Plan(yawCounts, this.velocityX, tv, a, a, a));
        List<Step> yawPath = this.simulate(yawPlan);
        if (yawPath.size() > size || yawPlan.accel > a) {
            yawPath = this.simulate(new Plan(yawCounts, this.velocityX, tv, a, a, a));
            pitchPath = this.simulate(this.solveForSteps(yawPath.size(), new Plan(pitchCounts, this.velocityY, 0.0, a, a, a)));
        }
        if (this.resyncAt >= yawPath.size() || this.resyncAt >= pitchPath.size()) {
            if (this.onResync != null) {
                this.onResync.run();
            }
            this.resyncAt = -1;
        }
        if (this.resyncAt == -1) {
            this.resyncAt = (int) (Math.max(yawPath.size(), pitchPath.size()) * this.resyncRateNow);
            this.resyncRateNow = this.resyncRate.next();
        }
        double vx = at(yawPath, none).velocity;
        double vy = at(pitchPath, none).velocity;
        if (this.smoothing.getValue()) {
            if (Math.abs(this.prevYawVelocity) > Math.abs(this.lastYawVelocity) && Math.abs(vx) > Math.abs(this.lastYawVelocity)
                    && Math.signum(this.prevYawVelocity) == Math.signum(this.lastYawVelocity)
                    && Math.signum(this.lastYawVelocity) == Math.signum(vx)) {
                vx = this.lastYawVelocity + (vx - this.lastYawVelocity) * (1.0 - this.horizontalSmoothing.next() / 100.0);
            }
            if (Math.abs(this.prevPitchVelocity) > Math.abs(this.lastPitchVelocity) && Math.abs(vy) > Math.abs(this.lastPitchVelocity)
                    && Math.signum(this.prevPitchVelocity) == Math.signum(this.lastPitchVelocity)
                    && Math.signum(this.lastPitchVelocity) == Math.signum(vy)) {
                vy = this.lastPitchVelocity + (vy - this.lastPitchVelocity) * (1.0 - this.verticalSmoothing.next() / 100.0);
            }
        }
        this.prevYawVelocity = this.lastYawVelocity;
        this.prevPitchVelocity = this.lastPitchVelocity;
        this.lastYawVelocity = vx;
        this.lastPitchVelocity = vy;
        this.disturbance.step();
        double sideX = this.disturbance.sample();
        double sideY = this.disturbance.sample(this.verticalOffset);
        double px = at(yawPath, none).position;
        double py = at(pitchPath, none).position;
        double mx = this.horizontal.multiplier(px);
        double my = this.vertical.multiplier(py);
        if (this.horizontal.toSpeed()) {
            vx = (vx - this.velocityX) * mx + this.velocityX;
        }
        if (this.vertical.toSpeed()) {
            vy = (vy - this.velocityY) * my + this.velocityY;
        }
        boolean reached = yawPath.size() < 2 && pitchPath.size() < 2;
        if (remaining >= yawPath.size() && remaining >= pitchPath.size() && this.noNoiseNearTarget) {
            sideX = 0.0;
            sideY = 0.0;
            mx = 1.0;
            my = 1.0;
        }
        Delta d = new Delta();
        d.noisyX = px * mx + py * sideX;
        d.noisyY = py * my + px * sideY;
        d.baseX = px;
        d.baseY = py;
        d.reached = reached;
        this.velocityX = vx;
        this.velocityY = vy;
        return d;
    }

    interface StepListener {
        void onStep(int index);
    }

    Delta tick(double[] yawPitchDeg, double targetYawVelocity, int substeps, StepListener listener) {
        Delta total = new Delta();
        boolean reached = false;
        for (int i = 0; i < substeps; i++) {
            Delta d = this.subStep(yawPitchDeg[0] / DEG_PER_COUNT - total.baseX,
                    yawPitchDeg[1] / DEG_PER_COUNT - total.baseY, targetYawVelocity, substeps - i);
            total.noisyX += d.noisyX;
            total.noisyY += d.noisyY;
            total.baseX += d.baseX;
            total.baseY += d.baseY;
            reached |= d.reached;
            listener.onStep(i);
        }
        if (reached && this.onGoalReached != null) {
            this.onGoalReached.run();
            this.resyncAt = -1;
        }
        return total;
    }

    static final class Overshoot implements PropertyGroup {
        private final NoiseSetting missStrength;
        private final FloatProperty bufferSize;
        private final Drawn maxMiss;
        private final Drawn suppression;
        private final BooleanProperty absoluteMiss;
        private final BooleanProperty applyToSpeed;
        private final java.util.ArrayDeque<Double> buffer = new java.util.ArrayDeque<Double>();
        private double bufferSum;
        private int suppressed;

        Overshoot(String p, BooleanSupplier visible) {
            this.missStrength = NoiseSetting.interval(p + "miss-strength", 0.0F, 0.0F, -1.0F, 1.0F, false, visible);
            this.bufferSize = new FloatProperty(p + "miss-buffer", 10.0F, 2.0F, 30.0F, visible);
            this.maxMiss = new Drawn(p + "max-miss", 5.0F, 6.0F, 0.1F, 30.0F, visible);
            this.suppression = new Drawn(p + "miss-suppression", 0.0F, 0.0F, 0.0F, 40.0F, visible);
            this.absoluteMiss = new BooleanProperty(p + "miss-absolute", false, visible);
            this.applyToSpeed = new BooleanProperty(p + "miss-to-speed", false, visible);
        }

        @Override
        public List<Property<?>> properties() {
            List<Property<?>> out = new ArrayList<Property<?>>(this.missStrength.properties());
            out.add(this.bufferSize);
            out.addAll(this.maxMiss.properties());
            out.addAll(this.suppression.properties());
            out.add(this.absoluteMiss);
            out.add(this.applyToSpeed);
            return out;
        }

        boolean toSpeed() {
            return this.applyToSpeed.getValue();
        }

        double multiplier(double counts) {
            this.missStrength.step();
            int size = (int) (float) this.bufferSize.getValue();
            while (this.buffer.size() > size) {
                this.bufferSum -= this.buffer.removeFirst();
            }
            if (this.suppressed > 0) {
                this.suppressed--;
                return 1.0;
            }
            double factor = this.missStrength.sample() + 1.0;
            double missed = (counts - factor * counts) * DEG_PER_COUNT;
            this.buffer.addLast(missed);
            this.bufferSum += missed;
            while (this.buffer.size() > size) {
                this.bufferSum -= this.buffer.removeFirst();
            }
            double sum = this.absoluteMiss.getValue() ? Math.abs(this.bufferSum) : this.bufferSum;
            if (sum >= this.maxMiss.last()) {
                this.buffer.clear();
                this.bufferSum = 0.0;
                this.maxMiss.next();
                this.suppressed = this.suppression.nextInt();
                if (this.suppressed > 0) {
                    return 1.0;
                }
            }
            return factor;
        }
    }
}
