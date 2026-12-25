package atlas.hand;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

public final class HandFit {
    public static final int LEAST_TICKS = 2400;
    public static final int LEAST_TURNS = 40;

    public static final int GOOD_TICKS = 12000;

    private static final int REPLAYED = 9000;
    private static final int ROUNDS = 5;

    public static final class Result {
        public final Hand hand;
        public final HandStats recorded;
        public final HandStats model;

        Result(Hand hand, HandStats recorded, HandStats model) {
            this.hand = hand;
            this.recorded = recorded;
            this.model = model;
        }
    }

    private HandFit() {
    }

    static List<HandTrack.Span> spans(List<HandTrack> tracks) {
        List<HandTrack.Span> out = new ArrayList<HandTrack.Span>();
        for (HandTrack track : tracks) {
            out.addAll(track.spans());
        }
        return out;
    }

    public static HandStats measure(List<HandTrack> tracks) {
        return HandStats.of(spans(tracks));
    }

    public static boolean enough(HandStats stats) {
        return stats.ticks() >= LEAST_TICKS && stats.turns() >= LEAST_TURNS;
    }

    public static Result fit(List<HandTrack> tracks) {
        List<HandTrack.Span> spans = spans(tracks);
        HandStats recorded = HandStats.of(spans);
        if (!enough(recorded)) {
            return null;
        }
        List<HandTrack.Span> some = some(spans);
        Hand best = Hand.average();
        double cost = cost(best, some, recorded);
        for (Hand start : new Hand[]{Hand.quick(), slow()}) {
            double other = cost(start, some, recorded);
            if (other < cost) {
                cost = other;
                best = start;
            }
        }
        double scale = 1.0;
        for (int round = 0; round < ROUNDS; round++) {
            for (Hand.Trait trait : Hand.Trait.values()) {
                double now = best.get(trait);
                for (int way = -1; way <= 1; way += 2) {
                    double step = way * scale * trait.step;
                    Hand tried = best.with(trait, now + step);
                    double other = cost(tried, some, recorded);
                    while (other < cost) {
                        cost = other;
                        best = tried;
                        tried = best.with(trait, best.get(trait) + step);
                        other = cost(tried, some, recorded);
                    }
                }
            }
            scale *= 0.6;
        }

        best = best.copy();
        best.react = Math.max(2.5, Math.min(8.0, best.delay * 1.1));
        return new Result(best, recorded, HandStats.of(replay(best, spans, 7L)));
    }

    private static Hand slow() {
        Hand hand = Hand.average();
        hand.delay = 4.8;
        hand.foresight = 0.6;
        hand.moveBase = 2.6;
        hand.movePerBit = 1.5;
        hand.reachSpread = 0.12;
        hand.looseYaw = 0.6;
        hand.wanderYaw = 0.35;
        return hand;
    }

    private static List<HandTrack.Span> some(List<HandTrack.Span> spans) {
        List<HandTrack.Span> mixed = new ArrayList<HandTrack.Span>(spans);
        Collections.shuffle(mixed, new Random(11L));
        List<HandTrack.Span> out = new ArrayList<HandTrack.Span>();
        int ticks = 0;
        for (HandTrack.Span span : mixed) {
            if (ticks >= REPLAYED) {
                break;
            }
            out.add(span);
            ticks += span.length();
        }
        return out;
    }

    private static double cost(Hand hand, List<HandTrack.Span> spans, HandStats recorded) {
        double unlike = HandStats.of(replay(hand, spans, 3L)).unlike(recorded);
        if (Double.isNaN(unlike)) {
            return Double.MAX_VALUE;
        }
        double strange = 0.0;
        Hand usual = Hand.average();
        for (Hand.Trait trait : Hand.Trait.values()) {
            double d = (hand.get(trait) - usual.get(trait)) / (3.0 * trait.step);
            strange += d * d;
        }
        return unlike * unlike + 0.004 * strange;
    }

    static List<HandTrack.Span> replay(Hand hand, List<HandTrack.Span> spans, long seed) {
        List<HandTrack.Span> out = new ArrayList<HandTrack.Span>();
        int number = 0;
        for (HandTrack.Span span : spans) {
            HandTrack t = span.track;
            float[] yaw = t.yaw.clone();
            float[] pitch = t.pitch.clone();
            HandAim aim = new HandAim(hand, new Random(seed * 1000003L + number++));
            aim.watch(1);
            float[] look = {t.yaw[span.from], t.pitch[span.from]};
            for (int i = span.from; i < span.to; i++) {
                look = aim.tick(1, t.body[i], t.eyeX[i], t.eyeY[i], t.eyeZ[i], look[0], look[1], t.count);
                yaw[i] = look[0];
                pitch[i] = look[1];
            }
            out.add(new HandTrack.Span(t.withLook(yaw, pitch), span.from, span.there, span.to));
        }
        return out;
    }
}
