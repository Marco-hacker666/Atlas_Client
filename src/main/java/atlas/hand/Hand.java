package atlas.hand;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class Hand implements Cloneable {
    public double delay = 3.4;

    public double foresight = 0.80;

    public double follow = 0.90;

    public double moveBase = 1.9;
    public double movePerBit = 1.15;

    public double reach = 0.95;
    public double reachSpread = 0.07;

    public double looseYaw = 0.42;
    public double loosePitch = 0.50;

    public double height = 0.68;

    public double wanderYaw = 0.20;
    public double wanderPitch = 0.16;

    public double shake = 0.12;

    public double react = 4.2;

    enum Trait {
        DELAY(1.5, 8.0, 0.8), FORESIGHT(0.0, 1.15, 0.15), FOLLOW(0.3, 1.1, 0.12), MOVE_BASE(0.8, 5.0, 0.5),
        MOVE_PER_BIT(0.2, 3.0, 0.35), REACH(0.75, 1.10, 0.04), REACH_SPREAD(0.01, 0.30, 0.03), LOOSE_YAW(0.10, 1.2, 0.12),
        LOOSE_PITCH(0.10, 1.4, 0.15), HEIGHT(0.25, 0.95, 0.06), WANDER_YAW(0.02, 0.8, 0.08), WANDER_PITCH(0.02, 0.7, 0.07),
        SHAKE(0.0, 0.5, 0.05);

        final double low;
        final double high;
        final double step;

        Trait(double low, double high, double step) {
            this.low = low;
            this.high = high;
            this.step = step;
        }
    }

    double get(Trait trait) {
        switch (trait) {
            case DELAY: return this.delay;
            case FORESIGHT: return this.foresight;
            case FOLLOW: return this.follow;
            case MOVE_BASE: return this.moveBase;
            case MOVE_PER_BIT: return this.movePerBit;
            case REACH: return this.reach;
            case REACH_SPREAD: return this.reachSpread;
            case LOOSE_YAW: return this.looseYaw;
            case LOOSE_PITCH: return this.loosePitch;
            case HEIGHT: return this.height;
            case WANDER_YAW: return this.wanderYaw;
            case WANDER_PITCH: return this.wanderPitch;
            default: return this.shake;
        }
    }

    Hand with(Trait trait, double value) {
        double v = Math.max(trait.low, Math.min(trait.high, value));
        Hand out = this.copy();
        switch (trait) {
            case DELAY: out.delay = v; break;
            case FORESIGHT: out.foresight = v; break;
            case FOLLOW: out.follow = v; break;
            case MOVE_BASE: out.moveBase = v; break;
            case MOVE_PER_BIT: out.movePerBit = v; break;
            case REACH: out.reach = v; break;
            case REACH_SPREAD: out.reachSpread = v; break;
            case LOOSE_YAW: out.looseYaw = v; break;
            case LOOSE_PITCH: out.loosePitch = v; break;
            case HEIGHT: out.height = v; break;
            case WANDER_YAW: out.wanderYaw = v; break;
            case WANDER_PITCH: out.wanderPitch = v; break;
            default: out.shake = v;
        }
        return out;
    }

    public static Hand average() {
        return new Hand();
    }

    public static Hand quick() {
        Hand hand = new Hand();
        hand.delay = 2.4;
        hand.foresight = 0.90;
        hand.follow = 0.96;
        hand.moveBase = 1.5;
        hand.movePerBit = 0.95;
        hand.reach = 0.97;
        hand.reachSpread = 0.045;
        hand.looseYaw = 0.32;
        hand.loosePitch = 0.42;
        hand.wanderYaw = 0.15;
        hand.wanderPitch = 0.12;
        hand.shake = 0.09;
        hand.react = 3.2;
        return hand;
    }

    public static Hand fast() {
        Hand hand = quick();
        hand.delay = 1.6;
        hand.foresight = 0.95;
        hand.follow = 0.98;
        hand.moveBase = 1.2;
        hand.movePerBit = 0.75;
        hand.reach = 0.98;
        hand.reachSpread = 0.04;
        hand.looseYaw = 0.30;
        hand.wanderYaw = 0.22;
        hand.wanderPitch = 0.14;
        hand.react = 2.2;
        return hand;
    }

    public Hand copy() {
        try {
            return (Hand) super.clone();
        } catch (CloneNotSupportedException e) {
            throw new IllegalStateException(e);
        }
    }

    List<String> lines() {
        List<String> out = new ArrayList<String>();
        for (Trait trait : Trait.values()) {
            out.add(String.format(Locale.ROOT, "%s %.4f", trait.name().toLowerCase(Locale.ROOT), this.get(trait)));
        }
        out.add(String.format(Locale.ROOT, "react %.4f", this.react));
        return out;
    }

    static Hand read(List<String> lines) {
        Hand hand = new Hand();
        int found = 0;
        for (String line : lines) {
            String[] parts = line.trim().split("\\s+");
            if (parts.length != 2 || line.startsWith("#")) {
                continue;
            }
            double value;
            try {
                value = Double.parseDouble(parts[1]);
            } catch (NumberFormatException e) {
                return null;
            }
            if (Double.isNaN(value) || Double.isInfinite(value)) {
                return null;
            }
            if ("react".equals(parts[0])) {
                hand.react = Math.max(1.0, Math.min(12.0, value));
                found++;
                continue;
            }
            for (Trait trait : Trait.values()) {
                if (trait.name().toLowerCase(Locale.ROOT).equals(parts[0])) {
                    hand = hand.with(trait, value);
                    found++;
                }
            }
        }
        return found == Trait.values().length + 1 ? hand : null;
    }

    @Override
    public String toString() {
        return this.lines().toString();
    }
}
