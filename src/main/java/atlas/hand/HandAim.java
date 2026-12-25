package atlas.hand;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

public final class HandAim {
    private static final int KEEP = 16;

    private static final double GAP = 2.0;

    private static final double WANDER_TICKS = 25.0;

    private static final double FOLLOW_MAX = 25.0;

    private static final double SPEED_MAX = 0.9;

    private static final double SKEW = 0.85;

    private static final class Move {
        double yaw;
        double pitch;

        double bow;
        double length;

        double age;

        double missYaw;
        double missPitch;
        double seenAt;

        double left() {
            return 1.0 - progress(this.age / this.length);
        }
    }

    private final Random random;
    private Hand hand;

    private final double[][] seen = new double[KEEP][];
    private int seenCount;
    private int target = Integer.MIN_VALUE;

    private double unnoticed;

    private final List<Move> moves = new ArrayList<Move>();
    private double sincePlan = 100.0;
    private double nextGap = GAP;
    private double looseness = 1.0;

    private double followYaw;
    private double followPitch;
    private double spotYaw;
    private double spotPitch;
    private double drift;
    private double unevenYaw;
    private double unevenPitch;
    private double unevenCross;
    private double restYaw;
    private double restPitch;

    private boolean hasLast;
    private float lastYaw;
    private float lastPitch;
    private double lastEyeX;
    private double lastEyeY;
    private double lastEyeZ;
    private boolean hasEye;

    private boolean hasGoal;
    private float goalYaw;
    private float goalPitch;

    public HandAim(Hand hand) {
        this(hand, new Random());
    }

    public HandAim(Hand hand, Random random) {
        this.hand = hand;
        this.random = random;
        this.newSpot();
    }

    public void setHand(Hand hand) {
        this.hand = hand;
    }

    public void reset() {
        this.target = Integer.MIN_VALUE;
        this.seenCount = 0;
        this.moves.clear();
        this.followYaw = 0.0;
        this.followPitch = 0.0;
        this.restYaw = 0.0;
        this.restPitch = 0.0;
        this.hasLast = false;
        this.hasEye = false;
        this.hasGoal = false;
        this.sincePlan = 100.0;
    }

    public boolean noticed() {
        return this.target != Integer.MIN_VALUE && this.unnoticed <= 0.0;
    }

    void watch(int id) {
        this.target = id;
        this.seenCount = 0;
        this.unnoticed = 0.0;
    }

    static double progress(double t) {
        if (t <= 0.0) {
            return 0.0;
        }
        if (t >= 1.0) {
            return 1.0;
        }
        double w = Math.pow(t, SKEW);
        return w * w * w * (10.0 + w * (-15.0 + 6.0 * w));
    }

    public float[] tick(int id, Body body, double eyeX, double eyeY, double eyeZ, float lookYaw, float lookPitch, double count) {
        if (id != this.target) {
            boolean first = this.target == Integer.MIN_VALUE;
            this.target = id;
            this.seenCount = 0;

            this.unnoticed = this.hand.react * (first ? 1.0 : 0.85) * Math.exp(0.18 * this.random.nextGaussian());
        }
        this.hasGoal = false;
        this.takenOver(lookYaw, lookPitch);
        System.arraycopy(this.seen, 0, this.seen, 1, KEEP - 1);
        this.seen[0] = new double[]{body.x, body.y, body.z};
        this.seenCount = Math.min(KEEP, this.seenCount + 1);
        this.wander();

        if (this.unnoticed > 0.0) {
            this.unnoticed -= 1.0;
            this.followYaw *= 0.5;
            this.followPitch *= 0.5;
            this.rememberEye(eyeX, eyeY, eyeZ);
            return this.move(lookYaw, lookPitch, count);
        }

        double late = Math.max(0.0, Math.min(KEEP - 4, this.hand.delay + 0.35 * this.drift));
        double[] then = this.at(late);
        double[] before = this.at(late + 2.0);
        double span = Math.min(late + 2.0, this.seenCount - 1) - Math.min(late, this.seenCount - 1);
        double speedX = span < 0.5 ? 0.0 : (then[0] - before[0]) / span;
        double speedZ = span < 0.5 ? 0.0 : (then[2] - before[2]) / span;
        double speed = Math.hypot(speedX, speedZ);
        if (speed > SPEED_MAX) {
            speedX = 0.0;
            speedZ = 0.0;
        }

        double ahead = Math.min(late, this.seenCount - 1) * this.hand.foresight;
        double x = then[0] + speedX * ahead;
        double y = then[1];
        double z = then[2] + speedZ * ahead;
        Body guess = new Body(x, y, z, body.half, body.height);
        Sight sight = Sight.of(guess, eyeX, eyeY, eyeZ, this.hand.height + this.spotPitch * this.hand.wanderPitch * 0.5);

        double rateYaw = 0.0;
        double ratePitch = 0.0;
        if (this.hasEye) {
            Sight was = Sight.of(new Body(x - speedX, y, z - speedZ, body.half, body.height), this.lastEyeX, this.lastEyeY,
                    this.lastEyeZ, this.hand.height + this.spotPitch * this.hand.wanderPitch * 0.5);
            rateYaw = Sight.wrap(sight.yaw - was.yaw);
            ratePitch = sight.pitch - was.pitch;
        }
        this.rememberEye(eyeX, eyeY, eyeZ);
        if (Math.abs(rateYaw) > FOLLOW_MAX) {
            rateYaw = 0.0;
        }
        this.followYaw += (this.hand.follow * rateYaw - this.followYaw) * 0.6;
        this.followPitch += (0.5 * this.hand.follow * ratePitch - this.followPitch) * 0.4;

        double goalYaw = sight.yaw + this.spotYaw * this.hand.wanderYaw * sight.halfYaw;
        this.plan(Sight.wrap(goalYaw - lookYaw), sight.pitch - lookPitch, this.hand.looseYaw * sight.halfYaw,
                this.hand.loosePitch * sight.halfPitch, 2.0 * sight.halfYaw, this.hand.delay * 0.6);
        return this.move(lookYaw, lookPitch, count);
    }

    public float[] tickTo(float goalYaw, float goalPitch, float lookYaw, float lookPitch, double count) {
        this.target = Integer.MIN_VALUE;
        this.seenCount = 0;
        this.hasEye = false;
        this.takenOver(lookYaw, lookPitch);
        this.wander();
        this.followYaw = this.hasGoal ? Sight.wrap(goalYaw - this.goalYaw) : 0.0;
        this.followPitch = this.hasGoal ? goalPitch - this.goalPitch : 0.0;
        this.goalYaw = goalYaw;
        this.goalPitch = goalPitch;
        this.hasGoal = true;
        this.plan(Sight.wrap(goalYaw - lookYaw), goalPitch - lookPitch, 0.7, 0.7, 8.0, 1.0);
        return this.move(lookYaw, lookPitch, count);
    }

    private void takenOver(float lookYaw, float lookPitch) {
        if (this.hasLast && (Math.abs(Sight.wrap(lookYaw - this.lastYaw)) > 0.02 || Math.abs(lookPitch - this.lastPitch) > 0.02)) {
            this.moves.clear();
            this.followYaw = 0.0;
            this.followPitch = 0.0;

            this.sincePlan = this.unnoticed > 0.0 ? 100.0 : 0.0;
        }
    }

    private void rememberEye(double x, double y, double z) {
        this.lastEyeX = x;
        this.lastEyeY = y;
        this.lastEyeZ = z;
        this.hasEye = true;
    }

    private double[] at(double ago) {
        double clamped = Math.max(0.0, Math.min(this.seenCount - 1, ago));
        int newer = (int) clamped;
        int older = Math.min(this.seenCount - 1, newer + 1);
        double part = clamped - newer;
        double[] a = this.seen[newer];
        double[] b = this.seen[older];
        return new double[]{a[0] + (b[0] - a[0]) * part, a[1] + (b[1] - a[1]) * part, a[2] + (b[2] - a[2]) * part};
    }

    private void newSpot() {
        this.spotYaw = this.random.nextGaussian();
        this.spotPitch = this.random.nextGaussian();
    }

    private void wander() {
        double keep = 1.0 - 1.0 / WANDER_TICKS;
        double add = Math.sqrt(1.0 - keep * keep);
        this.spotYaw = this.spotYaw * keep + add * this.random.nextGaussian();
        this.spotPitch = this.spotPitch * keep + add * this.random.nextGaussian();
        this.drift = this.drift * 0.97 + 0.243 * this.random.nextGaussian();
        this.unevenYaw = this.unevenYaw * 0.5 + 0.866 * this.random.nextGaussian();
        this.unevenPitch = this.unevenPitch * 0.5 + 0.866 * this.random.nextGaussian();
        this.unevenCross = this.unevenCross * 0.7 + 0.714 * this.random.nextGaussian();
    }

    private void plan(double offYaw, double offPitch, double looseYaw, double loosePitch, double width, double feedback) {
        this.sincePlan += 1.0;

        double yaw = offYaw - this.restYaw - this.followYaw;
        double pitch = offPitch - this.restPitch - this.followPitch;
        for (Move m : this.moves) {
            yaw -= m.yaw * m.left();
            pitch -= m.pitch * m.left();
            if (m.age < m.seenAt) {
                yaw += m.missYaw;
                pitch += m.missPitch;
            }
        }
        if (this.sincePlan < this.nextGap) {
            return;
        }
        boolean farYaw = Math.abs(yaw) > looseYaw * this.looseness;
        boolean farPitch = Math.abs(pitch) > loosePitch * this.looseness;
        if (!farYaw && !farPitch) {
            return;
        }
        double way = Math.hypot(yaw, pitch);
        if (way < 10.0) {
            yaw *= farYaw ? 1.0 : 0.4;
            pitch *= farPitch ? 1.0 : 0.4;
            way = Math.hypot(yaw, pitch);
        } else if (way > 25.0) {
            this.newSpot();
        }
        Move m = new Move();
        double spread = this.hand.reachSpread + 0.08 * Math.exp(-way / 6.0);
        double gain = this.hand.reach + spread * this.random.nextGaussian();
        double wide = 0.35 * this.hand.reachSpread * this.random.nextGaussian();
        m.missYaw = yaw * (gain - 1.0) - pitch * wide;
        m.missPitch = pitch * (gain - 1.0) + yaw * wide;
        m.yaw = yaw + m.missYaw;
        m.pitch = pitch + m.missPitch;
        m.bow = way > 6.0 ? 0.03 * this.random.nextGaussian() : 0.0;
        m.length = Math.max(1.2, (this.hand.moveBase + this.hand.movePerBit * log2(1.0 + way / Math.max(2.0, width)))
                * Math.exp(0.12 * this.random.nextGaussian()));
        m.age = -this.random.nextDouble();
        m.seenAt = m.length + feedback;
        this.moves.add(m);
        this.sincePlan = 0.0;
        this.nextGap = GAP + 1.5 * this.random.nextDouble();
        this.looseness = 0.8 + 0.4 * this.random.nextDouble();
    }

    private static double log2(double v) {
        return Math.log(v) / Math.log(2.0);
    }

    private float[] move(float lookYaw, float lookPitch, double count) {
        double yaw = Math.abs(this.followYaw) < 0.12 ? 0.0 : this.followYaw;
        double pitch = Math.abs(this.followPitch) < 0.12 ? 0.0 : this.followPitch;
        for (Iterator<Move> it = this.moves.iterator(); it.hasNext(); ) {
            Move m = it.next();
            double from = m.age / m.length;
            m.age += 1.0;
            double to = m.age / m.length;
            double share = progress(to) - progress(from);
            double bulge = m.bow * (bulge(to) - bulge(from));
            yaw += m.yaw * share - m.pitch * bulge;
            pitch += m.pitch * share + m.yaw * bulge;
            if (m.age > m.seenAt && m.age > m.length) {
                it.remove();
            }
        }
        double shake = this.hand.shake;
        double turnYaw = yaw * (1.0 + shake * this.unevenYaw) + pitch * 0.25 * shake * this.unevenCross;
        double turnPitch = pitch * (1.0 + shake * this.unevenPitch) + yaw * 0.25 * shake * this.unevenCross;
        turnYaw += this.restYaw;
        turnPitch += this.restPitch;
        long countsYaw = Math.round(turnYaw / count);
        long countsPitch = Math.round(turnPitch / count);
        this.restYaw = turnYaw - countsYaw * count;
        this.restPitch = turnPitch - countsPitch * count;
        this.lastYaw = (float) (lookYaw + countsYaw * count);
        this.lastPitch = (float) Math.max(-90.0, Math.min(90.0, lookPitch + countsPitch * count));
        this.hasLast = true;
        return new float[]{this.lastYaw, this.lastPitch};
    }

    private static double bulge(double t) {
        return Math.sin(Math.PI * progress(t));
    }

    public void sent(float yaw, float pitch) {
        if (this.hasLast && Math.abs(Sight.wrap(yaw - this.lastYaw)) <= 1.0 && Math.abs(pitch - this.lastPitch) <= 1.0) {
            this.lastYaw = yaw;
            this.lastPitch = pitch;
        }
    }
}
