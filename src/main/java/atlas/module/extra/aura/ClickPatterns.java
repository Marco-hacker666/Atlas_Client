package atlas.module.extra.aura;

import atlas.property.IntRange;
import atlas.property.Property;
import atlas.property.PropertyGroup;
import atlas.property.properties.BooleanProperty;
import atlas.property.properties.FloatProperty;
import atlas.property.properties.ModeProperty;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BooleanSupplier;

public final class ClickPatterns implements PropertyGroup {
    public static final int SIMPLE = 0;
    public static final int SIMPLE_V2 = 1;
    public static final int DEVIATION = 2;

    public final ModeProperty pattern;
    private final IntRange simpleCps;
    private final IntRange simpleRecalc;
    private final Drawn dutyCycle;
    private final BooleanProperty doubleClicks;
    private final BooleanProperty extraDoubleClicks;
    private final IntRange startCps;
    private final IntRange defaultCps;
    private final IntRange startDuration;
    private final IntRange deviationCps;
    private final BooleanProperty deviationDouble;
    private final FloatProperty airMultiplier;

    private final Simulator simulator = new Simulator();
    private final SecureRandom secure = new SecureRandom();
    private int ticksSinceRecalc;
    private int recalcAfter = 5;
    private int cps = 14;
    private int startNow = 16;
    private int defaultNow = 11;
    private double durationNow = 17.5;
    private long combatStart = System.currentTimeMillis();
    private long lastOnTarget;
    private long nextClickAt;

    public boolean holding;

    public ClickPatterns(String p, BooleanSupplier visible) {
        this.pattern = new ModeProperty(p + "click-pattern", SIMPLE, new String[]{"SIMPLE", "SIMPLEV2", "DEVIATION"}, visible);
        BooleanSupplier simple = () -> visible.getAsBoolean() && this.pattern.getValue() == SIMPLE;
        BooleanSupplier v2 = () -> visible.getAsBoolean() && this.pattern.getValue() == SIMPLE_V2;
        BooleanSupplier simulated = () -> visible.getAsBoolean() && this.pattern.getValue() != DEVIATION;
        BooleanSupplier deviation = () -> visible.getAsBoolean() && this.pattern.getValue() == DEVIATION;
        this.simpleCps = new IntRange(p + "cps", 12, 16, 0, 40, simple);
        this.simpleRecalc = new IntRange(p + "cps-recalc", 3, 8, 0, 20, simulated);
        this.dutyCycle = new Drawn(p + "duty-cycle", 0.35F, 0.65F, 0.0F, 1.0F, simulated);
        this.doubleClicks = new BooleanProperty(p + "double-clicks", true, simulated);
        this.extraDoubleClicks = new BooleanProperty(p + "extra-double-clicks", false,
                () -> simulated.getAsBoolean() && this.doubleClicks.getValue());
        this.startCps = new IntRange(p + "start-cps", 15, 17, 0, 20, v2);
        this.defaultCps = new IntRange(p + "default-cps", 10, 12, 0, 20, v2);
        this.startDuration = new IntRange(p + "start-cps-ticks", 15, 20, 0, 40, v2);
        this.deviationCps = new IntRange(p + "deviation-cps", 13, 20, 0, 40, deviation);
        this.deviationDouble = new BooleanProperty(p + "deviation-double", true, deviation);
        this.airMultiplier = new FloatProperty(p + "air-multiplier", 0.4F, 0.0F, 1.0F, deviation);
    }

    @Override
    public List<Property<?>> properties() {
        List<Property<?>> out = new ArrayList<Property<?>>();
        out.add(this.pattern);
        out.addAll(this.simpleCps.properties());
        out.addAll(this.simpleRecalc.properties());
        out.addAll(this.dutyCycle.properties());
        out.add(this.doubleClicks);
        out.add(this.extraDoubleClicks);
        out.addAll(this.startCps.properties());
        out.addAll(this.defaultCps.properties());
        out.addAll(this.startDuration.properties());
        out.addAll(this.deviationCps.properties());
        out.add(this.deviationDouble);
        out.add(this.airMultiplier);
        return out;
    }

    public void reset() {
        this.simulator.reset();
        this.nextClickAt = System.currentTimeMillis() - ThreadLocalRandom.current().nextInt(45);
        this.holding = false;
    }

    public void tick(boolean onTarget) {
        this.ticksSinceRecalc++;
        long now = System.currentTimeMillis();
        if (onTarget) {
            this.lastOnTarget = now;
        }
        if (now - this.lastOnTarget >= 175L) {
            this.combatStart = now;
        }
    }

    public int clicks(boolean onTarget) {
        switch (this.pattern.getValue()) {
            case SIMPLE_V2:
                return this.simpleV2();
            case DEVIATION:
                return this.deviation(onTarget);
            default:
                return this.simple();
        }
    }

    private boolean doublesAllowed(int low, int high) {
        return this.doubleClicks.getValue() && high <= 16 && low >= 10;
    }

    private int simple() {
        if (this.ticksSinceRecalc >= this.recalcAfter) {
            this.recalcAfter = this.simpleRecalc.random();
            this.cps = this.simpleCps.random();
            this.ticksSinceRecalc = 0;
        }
        return this.simulate(this.cps, this.doublesAllowed(this.simpleCps.low(), this.simpleCps.high()));
    }

    private int simpleV2() {
        if (this.ticksSinceRecalc >= this.recalcAfter) {
            this.recalcAfter = this.simpleRecalc.random();
            this.startNow = this.startCps.random();
            this.defaultNow = this.defaultCps.random();
            this.durationNow = this.startDuration.random();
            this.ticksSinceRecalc = 0;
        }
        long inFight = System.currentTimeMillis() - this.combatStart;
        int now = (int) Math.round(this.defaultNow + (this.startNow - this.defaultNow)
                * Math.exp(-inFight / Math.max(1.0, this.durationNow * 50.0)));
        now = Math.max(0, Math.min(40, now));
        boolean doubles = this.doublesAllowed(this.startCps.low(), this.startCps.high())
                && this.doublesAllowed(this.defaultCps.low(), this.defaultCps.high());
        return this.simulate(now, doubles);
    }

    private int simulate(int cps, boolean doubles) {
        this.dutyCycle.next();
        int[] out = this.simulator.tick(cps, this.dutyCycle.low(), this.dutyCycle.high(), doubles,
                this.extraDoubleClicks.getValue(), 0.76);
        this.holding = out[1] != 0;
        return out[0];
    }

    private int deviation(boolean onTarget) {
        float low = this.deviationCps.low();
        float high = this.deviationCps.high();
        float mean = (low + high) / 2.0F;
        float spread = (high - low) / 6.0F;
        long now = System.currentTimeMillis();
        int clicks = 0;
        while (this.nextClickAt < now) {
            double gap = (int) (1000.0F / (float) (mean + spread * this.secure.nextGaussian()));
            if (!onTarget && this.airMultiplier.getValue() > 0.0F) {
                gap /= this.airMultiplier.getValue();
            }
            this.nextClickAt += Math.max(1L, Math.min((long) gap, 1000L));
            clicks++;
        }
        if (!this.deviationDouble.getValue() && clicks > 1) {
            clicks = 1;
        }
        this.holding = false;
        return clicks;
    }

    private static final class Simulator {
        private long next = 20L;
        private long release;
        private long time;
        private int doubleCount;

        void reset() {
            this.next = 20L;
            this.release = 0L;
            this.time = 0L;
            this.doubleCount = 0;
        }

        int[] tick(int cps, double dutyLow, double dutyHigh, boolean doubles, boolean extra, double extraFactor) {
            if (cps <= 0) {
                return new int[]{0, 0};
            }
            int gap = 1000 / cps;
            int half = gap / 2;
            int clicks = 0;
            ThreadLocalRandom r = ThreadLocalRandom.current();
            while (this.time >= this.next) {
                if (doubles) {
                    int late = (int) (this.time - this.next);
                    if (late > half) {
                        gap = (int) (late - late / r.nextDouble(6.0, 7.0));
                        this.doubleCount++;
                    } else if (extra && this.doubleCount % 4 == 0) {
                        gap = (int) (gap * extraFactor);
                    }
                }
                int press = (int) (gap * (dutyLow >= dutyHigh ? dutyLow : r.nextDouble(dutyLow, dutyHigh)));
                clicks++;
                this.release = this.next + press;
                this.next += Math.max(1, gap);
            }
            boolean held = this.release > this.time;
            this.time += 50L;
            return new int[]{clicks, held ? 1 : 0};
        }
    }
}
