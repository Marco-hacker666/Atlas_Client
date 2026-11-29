package atlas.module.extra.aura;

import atlas.property.FloatRange;
import atlas.property.Property;
import atlas.property.PropertyGroup;
import atlas.property.properties.FloatProperty;
import atlas.property.properties.ModeProperty;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BooleanSupplier;

public final class NoiseSetting implements PropertyGroup {
    private static final int SINUS = 0;

    private final FloatRange interval;
    private final FloatProperty strength;
    private final ModeProperty wave;
    private final FloatProperty rate;
    private final boolean normalized;
    private final float stepMs;
    private float phaseOffset = (float) ThreadLocalRandom.current().nextDouble();
    /** Phase offsets of further equal layers averaged in with the first (none for a single wave). */
    private float[] moreOffsets = new float[0];
    private float phase;

    private NoiseSetting(FloatRange interval, FloatProperty strength, ModeProperty wave, FloatProperty rate,
                         boolean normalized, float stepMs) {
        this.interval = interval;
        this.strength = strength;
        this.wave = wave;
        this.rate = rate;
        this.normalized = normalized;
        this.stepMs = stepMs;
    }

    public static NoiseSetting interval(String key, float low, float high, float lowest, float highest,
                                        boolean normalized, BooleanSupplier visible) {
        return new NoiseSetting(new FloatRange(key, low, high, lowest, highest, visible), null,
                new ModeProperty(key + "-wave", SINUS, new String[]{"SINUS", "NOISE"}, visible),
                new FloatProperty(key + "-rate", 1.0F, 0.1F, 25.0F, visible), normalized, 50.0F);
    }

    public static NoiseSetting quietInterval(String key, float low, float high, float lowest, float highest,
                                             BooleanSupplier visible) {
        return new NoiseSetting(new FloatRange(key, low, high, lowest, highest, visible), null, null, null, false, 50.0F);
    }

    /**
     * A variance made of {@code layers} equal waves (same rate, each with its own random phase) averaged, as a
     * noise setting with that many layers of the same weight: the sum keeps the rate but its swing is a random
     * fraction of one wave's.
     */
    public static NoiseSetting layeredVariance(String key, float value, float lowest, float highest, float stepMs,
                                               int layers, BooleanSupplier visible) {
        NoiseSetting out = variance(key, value, lowest, highest, stepMs, visible);
        out.moreOffsets = new float[Math.max(0, layers - 1)];
        for (int i = 0; i < out.moreOffsets.length; i++) {
            out.moreOffsets[i] = (float) ThreadLocalRandom.current().nextDouble();
        }
        return out;
    }

    public static NoiseSetting variance(String key, float value, float lowest, float highest, float stepMs,
                                        BooleanSupplier visible) {
        return new NoiseSetting(null, new FloatProperty(key, value, lowest, highest, visible),
                new ModeProperty(key + "-wave", SINUS, new String[]{"SINUS", "NOISE"}, visible),
                new FloatProperty(key + "-rate", 1.0F, 0.1F, 25.0F, visible), false, stepMs);
    }

    @Override
    public List<Property<?>> properties() {
        List<Property<?>> out = new ArrayList<Property<?>>();
        if (this.interval != null) {
            out.addAll(this.interval.properties());
        }
        if (this.strength != null) {
            out.add(this.strength);
        }
        if (this.wave != null) {
            out.add(this.wave);
            out.add(this.rate);
        }
        return out;
    }

    private boolean noiseWave() {
        return this.wave != null && this.wave.getValue() != SINUS;
    }

    private float rateValue() {
        return this.rate == null ? 1.0F : this.rate.getValue();
    }

    public void step() {
        if (this.noiseWave()) {
            this.phase += this.rateValue() * this.stepMs / 4000.0F;
        } else {
            this.phase += this.rateValue() * (this.stepMs / 1000.0F);
            this.phase %= 1.0F;
        }
    }

    public void setPhase(float phase) {
        this.phase = phase;
    }

    public void setPhaseOffset(float offset) {
        this.phaseOffset = offset;
    }

    public double wave(float offset) {
        double sum = this.layer(this.phaseOffset + offset);
        for (float more : this.moreOffsets) {
            sum += this.layer(more + offset);
        }
        return sum / (1 + this.moreOffsets.length);
    }

    private double layer(float at) {
        return this.noiseWave() ? Simplex.noise(this.phase, at) : Math.sin(this.phase * 2.0 * Math.PI + at);
    }

    public double sample() {
        return this.sample(0.0F);
    }

    public double sample(float offset) {
        double w = this.wave(offset);
        if (this.interval == null) {
            return w * (this.strength == null ? 1.0 : this.strength.getValue());
        }
        double t = w * 0.5 + 0.5;
        double value = this.interval.low() + (this.interval.high() - this.interval.low()) * t;
        return this.normalized ? value / this.interval.maxProperty().getMaximum() : value;
    }

    public double sampleWithVariance(double centre, double spread) {
        float max = this.strength == null ? 1.0F : this.strength.getMaximum();
        float value = this.strength == null ? 1.0F : this.strength.getValue();
        return this.wave(0.0F) * spread * value / max + centre;
    }

    public float low() {
        return this.interval == null ? 0.0F : this.interval.low();
    }

    public float high() {
        return this.interval == null ? 0.0F : this.interval.high();
    }
}
