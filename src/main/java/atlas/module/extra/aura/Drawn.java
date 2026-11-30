package atlas.module.extra.aura;

import atlas.property.FloatRange;
import atlas.property.Property;
import atlas.property.PropertyGroup;

import java.util.List;
import java.util.function.BooleanSupplier;

public final class Drawn implements PropertyGroup {
    private final FloatRange range;
    private double last;

    public Drawn(String key, float low, float high, float lowest, float highest, BooleanSupplier visible) {
        this.range = new FloatRange(key, low, high, lowest, highest, visible);
        this.last = (low + high) / 2.0;
    }

    @Override
    public List<Property<?>> properties() {
        return this.range.properties();
    }

    public double next() {
        return this.last = this.range.random();
    }

    public int nextInt() {
        double low = this.range.low();
        double high = this.range.high();
        this.last = Math.floor(low + Math.random() * (high - low + 1.0));
        if (this.last > high) {
            this.last = Math.floor(high);
        }
        return (int) this.last;
    }

    public double last() {
        return this.last;
    }

    public int lastInt() {
        return (int) this.last;
    }

    public void setLast(double value) {
        this.last = value;
    }

    public float low() {
        return this.range.low();
    }

    public float high() {
        return this.range.high();
    }
}
