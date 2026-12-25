package atlas.hand;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public final class HandStats {
    public enum Measure {
        LAG(0.5, 400),

        TRAIL(0.4, 80),

        SPREAD(0.08, 400),

        ON(0.05, 400),

        HEIGHT(0.05, 400),
        HEIGHT_SPREAD(0.04, 400),

        STILL_YAW(0.04, 400),
        STILL_PITCH(0.06, 400),

        PEAK_SHORT(0.05, 15),
        PEAK_LONG(0.05, 10),

        COVER(0.05, 15),
        COVER_SPREAD(0.05, 25),

        ROUGH(0.05, 400);

        final double unit;

        final int needed;

        Measure(double unit, int needed) {
            this.unit = unit;
            this.needed = needed;
        }
    }

    private static final int LAGS = 12;

    private final double[] value = new double[Measure.values().length];
    private final int[] samples = new int[Measure.values().length];
    private int ticks;
    private int turns;

    public double get(Measure measure) {
        return this.samples[measure.ordinal()] >= measure.needed ? this.value[measure.ordinal()] : Double.NaN;
    }

    public int ticks() {
        return this.ticks;
    }

    public int turns() {
        return this.turns;
    }

    private void set(Measure measure, double value, int samples) {
        this.value[measure.ordinal()] = value;
        this.samples[measure.ordinal()] = Double.isNaN(value) ? 0 : samples;
    }

    public double unlike(HandStats other) {
        double sum = 0.0;
        int n = 0;
        for (Measure measure : Measure.values()) {
            double a = this.get(measure);
            double b = other.get(measure);
            if (!Double.isNaN(a) && !Double.isNaN(b)) {
                double d = Math.min(5.0, Math.abs(a - b) / measure.unit);
                sum += d * d;
                n++;
            }
        }
        return n == 0 ? Double.NaN : Math.sqrt(sum / n);
    }

    public static HandStats of(List<HandTrack.Span> spans) {
        HandStats out = new HandStats();
        Sample trail = new Sample();
        Sample off = new Sample();
        Sample height = new Sample();
        Sample peakShort = new Sample();
        Sample peakLong = new Sample();
        Sample cover = new Sample();
        double[] cross = new double[LAGS];
        double[] power = new double[LAGS];
        double lookPower = 0.0;
        int lagged = 0;
        int on = 0;
        int stillYaw = 0;
        int stillPitch = 0;
        int following = 0;
        double uneven = 0.0;
        double moved = 0.0;
        double trailTop = 0.0;
        double trailUnder = 0.0;
        for (HandTrack.Span span : spans) {
            HandTrack t = span.track;
            int n = span.length();
            out.ticks += n;
            double[] err = new double[n];
            double[] half = new double[n];
            double[] turnYaw = new double[n];
            double[] turnPitch = new double[n];

            double[] its = new double[n];
            double[] look = new double[n];
            for (int k = 0; k < n; k++) {
                int i = span.from + k;
                Sight s = t.sight(i, 0.5);
                err[k] = Sight.wrap(s.yaw - t.yaw[i]);
                half[k] = s.halfYaw;
                if (i == 0 || k == 0) {
                    continue;
                }
                turnYaw[k] = Sight.wrap(t.yaw[i] - t.yaw[i - 1]);
                turnPitch[k] = t.pitch[i] - t.pitch[i - 1];
                double stood = Sight.of(t.body[i - 1], t.eyeX[i], t.eyeY[i], t.eyeZ[i], 0.5).yaw;
                double was = Sight.of(t.body[i - 1], t.eyeX[i - 1], t.eyeY[i - 1], t.eyeZ[i - 1], 0.5).yaw;
                its[k] = clip(Sight.wrap(s.yaw - stood), 20.0);
                look[k] = clip(turnYaw[k] - Sight.wrap(stood - was), 40.0);
            }
            int start = Math.max(4, span.there - span.from + 4);
            for (int k = start; k < n - 1; k++) {
                if (Math.abs(err[k]) > 3.0 * half[k]) {
                    continue;
                }
                int i = span.from + k;
                following++;
                on += t.meets(i) ? 1 : 0;
                off.add(err[k] / half[k]);
                height.add(Math.max(-0.5, Math.min(1.5,
                        Sight.heightAt(t.body[i], t.eyeX[i], t.eyeY[i], t.eyeZ[i], t.pitch[i]))));
                stillYaw += Math.abs(turnYaw[k]) < t.count * 0.5 ? 1 : 0;
                stillPitch += Math.abs(turnPitch[k]) < t.count * 0.5 ? 1 : 0;
                uneven += Math.abs(turnYaw[k] - (turnYaw[k - 1] + turnYaw[k + 1]) / 2.0);
                moved += Math.abs(turnYaw[k]);
                double a = look[k] - look[k - 2];
                if (k >= LAGS + 3) {
                    lookPower += a * a;
                    lagged++;
                    for (int d = 0; d < LAGS; d++) {
                        double b = its[k - d] - its[k - d - 2];
                        cross[d] += a * b;
                        power[d] += b * b;
                    }
                }
                double steady = steady(its, k);
                if (!Double.isNaN(steady)) {
                    trailTop += err[k] * steady;
                    trailUnder += steady * steady;
                    trail.add(0.0);
                }
            }
            out.turns += turns(span, err, half, turnYaw, turnPitch, peakShort, peakLong, cover);
        }
        out.set(Measure.LAG, peakLag(cross, power, lookPower), lagged);
        out.set(Measure.TRAIL, trailUnder <= 0.0 ? Double.NaN : trailTop / trailUnder, trail.size());
        out.set(Measure.SPREAD, off.spread(), off.size());
        out.set(Measure.ON, following == 0 ? Double.NaN : on / (double) following, following);
        out.set(Measure.HEIGHT, height.middle(), height.size());
        out.set(Measure.HEIGHT_SPREAD, height.spread(), height.size());
        out.set(Measure.STILL_YAW, following == 0 ? Double.NaN : stillYaw / (double) following, following);
        out.set(Measure.STILL_PITCH, following == 0 ? Double.NaN : stillPitch / (double) following, following);
        out.set(Measure.PEAK_SHORT, peakShort.middle(), peakShort.size());
        out.set(Measure.PEAK_LONG, peakLong.middle(), peakLong.size());
        out.set(Measure.COVER, cover.middle(), cover.size());
        out.set(Measure.COVER_SPREAD, cover.spread(), cover.size());
        out.set(Measure.ROUGH, following == 0 ? Double.NaN : uneven / (moved + 0.3 * following), following);
        return out;
    }

    private static double clip(double v, double most) {
        return Math.max(-most, Math.min(most, v));
    }

    private static double steady(double[] its, int k) {
        double sum = 0.0;
        double low = Double.MAX_VALUE;
        double high = -Double.MAX_VALUE;
        for (int j = k - 5; j <= k; j++) {
            if (j < 1) {
                return Double.NaN;
            }
            sum += its[j];
            low = Math.min(low, its[j]);
            high = Math.max(high, its[j]);
        }
        double mean = sum / 6.0;
        return Math.abs(mean) < 1.0 || high - low > 0.8 * Math.abs(mean) ? Double.NaN : mean;
    }

    private static double peakLag(double[] cross, double[] power, double lookPower) {
        double[] like = new double[LAGS];
        int best = -1;
        for (int d = 0; d < LAGS; d++) {
            double under = Math.sqrt(power[d] * lookPower);
            like[d] = under <= 0.0 ? 0.0 : cross[d] / under;
            if (best < 0 || like[d] > like[best]) {
                best = d;
            }
        }
        if (like[best] < 0.05) {
            return Double.NaN;
        }
        if (best == 0 || best == LAGS - 1) {
            return best;
        }
        double a = like[best - 1];
        double b = like[best];
        double c = like[best + 1];
        double bend = a - 2.0 * b + c;
        return best + (bend >= 0.0 ? 0.0 : 0.5 * (a - c) / bend);
    }

    private static final double FAST = 4.0;
    private static final double SLOW = 1.5;

    private static int turns(HandTrack.Span span, double[] err, double[] half, double[] yaw, double[] pitch, Sample peakShort,
                             Sample peakLong, Sample cover) {
        int n = yaw.length;
        int found = 0;
        int k = 1;
        while (k < n) {
            if (Math.hypot(yaw[k], pitch[k]) < FAST) {
                k++;
                continue;
            }
            int first = k;
            int last = k;
            while (last + 1 < n && Math.hypot(yaw[last + 1], pitch[last + 1]) >= FAST) {
                last++;
            }
            k = last + 1;
            for (int more = 0; more < 2 && first > 1 && goesOn(yaw, pitch, first - 1, first); more++) {
                first--;
            }
            for (int more = 0; more < 2 && last + 1 < n && goesOn(yaw, pitch, last + 1, last); more++) {
                last++;
            }
            double sumYaw = 0.0;
            double sumPitch = 0.0;
            double path = 0.0;
            double top = 0.0;
            for (int j = first; j <= last; j++) {
                double step = Math.hypot(yaw[j], pitch[j]);
                sumYaw += yaw[j];
                sumPitch += pitch[j];
                path += step;
                top = Math.max(top, step);
            }
            double way = Math.hypot(sumYaw, sumPitch);
            if (way < 12.0 || way < 0.85 * path || last - first > 12) {
                continue;
            }
            found++;
            (way < 30.0 ? peakShort : peakLong).add(top / way);
            double whole = sumYaw + err[last];
            if (Math.abs(sumYaw) >= 10.0 && Math.abs(whole) >= 10.0 && Math.signum(whole) == Math.signum(sumYaw)
                    && Math.abs(err[last]) < 3.0 * half[last]) {
                cover.add(Math.max(0.3, Math.min(1.7, sumYaw / whole)));
            }
        }
        return found;
    }

    private static boolean goesOn(double[] yaw, double[] pitch, int at, int from) {
        return Math.hypot(yaw[at], pitch[at]) >= SLOW && yaw[at] * yaw[from] + pitch[at] * pitch[from] > 0.0;
    }

    public String line(Measure measure) {
        double v = this.get(measure);
        return String.format(Locale.ROOT, "%-13s %s (%d)", measure.name().toLowerCase(Locale.ROOT),
                Double.isNaN(v) ? "-" : String.format(Locale.ROOT, "%.3f", v), this.samples[measure.ordinal()]);
    }

    @Override
    public String toString() {
        StringBuilder out = new StringBuilder(this.ticks + " ticks, " + this.turns + " turns");
        for (Measure measure : Measure.values()) {
            out.append("; ").append(this.line(measure).replaceAll("\\s+", " "));
        }
        return out.toString();
    }

    private static final class Sample {
        private double[] values = new double[256];
        private int size;
        private boolean sorted;

        void add(double v) {
            if (this.size == this.values.length) {
                this.values = Arrays.copyOf(this.values, this.size * 2);
            }
            this.values[this.size++] = v;
            this.sorted = false;
        }

        int size() {
            return this.size;
        }

        private double at(double share) {
            if (this.size == 0) {
                return Double.NaN;
            }
            if (!this.sorted) {
                Arrays.sort(this.values, 0, this.size);
                this.sorted = true;
            }
            return this.values[(int) Math.min(this.size - 1, share * this.size)];
        }

        double middle() {
            return this.at(0.5);
        }

        double spread() {
            return (this.at(0.84) - this.at(0.16)) / 2.0;
        }
    }
}
