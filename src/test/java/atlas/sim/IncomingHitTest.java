package atlas.sim;

import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.PriorityQueue;
import java.util.Random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class IncomingHitTest {
    private static final class Flat implements PlayerSim.World {
        private static final AxisAlignedBB GROUND = new AxisAlignedBB(-900, -1, -900, 900, 0, 900);

        @Override
        public List<AxisAlignedBB> boxes(AxisAlignedBB area) {
            return GROUND.intersectsWith(area) ? Collections.singletonList(GROUND) : Collections.<AxisAlignedBB>emptyList();
        }

        @Override
        public float slipperiness(int x, int y, int z) {
            return 0.6F;
        }
    }

    private static final PlayerSim.World WORLD = new Flat();

    private enum Own { RUNS_AT_IT, STANDS, CIRCLES, BACKS_OFF }

    private enum Enemy { STRAIGHT, JUMPS, WEAVES, COMES_AND_GOES }

    private static PlayerSim at(double x, double z) {
        PlayerSim sim = new PlayerSim();
        double half = (double) (sim.width / 2.0F);
        sim.box = new AxisAlignedBB(x - half, 0.0, z - half, x + half, sim.height, z + half);
        sim.onGround = true;
        sim.motionY = -0.0784000015258789;
        sim.walkSpeed = (double) 0.1F;
        sim.airSpeed = 0.02F;
        return sim;
    }

    private static final class Mail {
        final double due;
        final int order;
        final int kind;
        final double[] says;

        Mail(double due, int order, int kind, double... says) {
            this.due = due;
            this.order = order;
            this.kind = kind;
            this.says = says;
        }
    }

    private static final int MOVE = 0;
    private static final int UP = 1;
    private static final int DOWN = 2;
    private static final int ATTACK = 3;

    private static PriorityQueue<Mail> box() {
        return new PriorityQueue<Mail>(64, new Comparator<Mail>() {
            @Override
            public int compare(Mail a, Mail b) {
                return a.due != b.due ? Double.compare(a.due, b.due) : Integer.compare(a.order, b.order);
            }
        });
    }

    private static final class Result {
        int fights;
        int blocked;
        int presses;
        int early;
        int late;
        int never;

        int mine;
        int mineLate;
        int mineFirst;

        int replies;
        int replyLate;

        double share() {
            return 100.0 * this.blocked / Math.max(1, this.fights);
        }
    }

    private static final class Tracker {
        int x = Integer.MIN_VALUE;
        int y;
        int z;

        boolean moved(double[] at) {
            int nx = MathHelper.floor_double(at[0] * 32.0);
            int ny = MathHelper.floor_double(at[1] * 32.0);
            int nz = MathHelper.floor_double(at[2] * 32.0);
            if (this.x != Integer.MIN_VALUE && Math.abs(nx - this.x) < 4 && Math.abs(ny - this.y) < 4 && Math.abs(nz - this.z) < 4) {
                return false;
            }
            this.x = nx;
            this.y = ny;
            this.z = nz;
            return true;
        }
    }

    private static void fight(Result out, Random random, Own own, Enemy enemy, double ping, double theirPing, double knownTheirs, int hold,
                              int early, double reach, Order rule) {
        PlayerSim a = at(0.0, 0.0);
        PlayerSim b = at(0.0, 13.0 + random.nextDouble() * 3.0);
        double phaseA = random.nextDouble() * 50.0;
        double phaseB = random.nextDouble() * 50.0;
        double phaseS = random.nextDouble() * 50.0;
        PriorityQueue<Mail> toServer = box();
        PriorityQueue<Mail> toA = box();
        PriorityQueue<Mail> toB = box();
        int order = 0;
        double[] serverA = {a.x(), a.y(), a.z(), 0.0};
        double[] serverB = {b.x(), b.y(), b.z(), 1.0, 180.0, 1.0};
        Tracker trackA = new Tracker();
        Tracker trackB = new Tracker();
        boolean up = false;
        boolean wasUp = false;
        TargetTrack track = new TargetTrack();
        boolean known = false;
        int sinceSeen = 0;
        IncomingHit.Trail trail = new IncomingHit.Trail();
        IncomingHit.FirstOf first = new IncomingHit.FirstOf(10);
        int holding = 0;
        int cooldown = 0;

        double[] mineDrawn = {b.x(), b.y(), b.z()};
        double[] mineTo = mineDrawn.clone();
        int mineSteps = 0;
        double mineNext = 0.0;
        int hitAt = -1000;
        int couldAt = -1000;
        double mineThere = Double.MAX_VALUE;
        boolean over = false;
        int overAt = 0;

        double[] drawn = {a.x(), a.y(), a.z()};
        double[] drawnTo = drawn.clone();
        int drawnSteps = 0;
        double nextClick = 0.0;
        double cps = 8.0 + random.nextDouble() * 5.0;
        double weave = random.nextDouble() * 6.0;
        double turnBack = 3.4 + random.nextDouble();
        int backFor = 0;
        int backs = 1 + random.nextInt(2);
        int serverTick = 0;
        for (int tick = 0; tick < 260; tick++) {
            if (over && tick - overAt > 25) {
                return;
            }
            double now = tick * 50.0;
            double[] turns = {now + phaseA, now + phaseB, now + phaseS};
            int[] who = {0, 1, 2};
            for (int i = 0; i < 3; i++) {
                for (int j = i + 1; j < 3; j++) {
                    if (turns[who[j]] < turns[who[i]]) {
                        int swap = who[i];
                        who[i] = who[j];
                        who[j] = swap;
                    }
                }
            }
            for (int turn : who) {
                double time = turns[turn];
                if (turn == 0) {
                    sinceSeen++;
                    while (!toA.isEmpty() && toA.peek().due <= time) {
                        double[] says = toA.poll().says;
                        TargetFit.Seen seen = new TargetFit.Seen();
                        seen.x = (int) says[0];
                        seen.y = (int) says[1];
                        seen.z = (int) says[2];
                        seen.onGround = says[3] != 0.0;
                        seen.yaw = (float) ((int) Math.floor(says[4] * 256.0 / 360.0) * 360) / 256.0F;
                        seen.sprinting = says[5] != 0.0;
                        track.observe(seen, WORLD, known ? (double) sinceSeen : 0.0);
                        known = true;
                        sinceSeen = 0;
                        mineTo = new double[]{says[0] / 32.0, says[1] / 32.0, says[2] / 32.0};
                        mineSteps = 3;
                    }
                    if (mineSteps > 0) {
                        for (int i = 0; i < 3; i++) {
                            mineDrawn[i] += (mineTo[i] - mineDrawn[i]) / mineSteps;
                        }
                        mineSteps--;
                    }
                    double apart = IncomingHit.distance(a.x(), a.y(), a.z(), mineDrawn);
                    trail.add(a.x(), a.y(), a.z());
                    if (cooldown > 0) {
                        cooldown--;
                    }
                    int due = -1;
                    if (known && sinceSeen <= 6) {
                        int trip = (int) Math.ceil(ping / 50.0);
                        due = IncomingHit.due(track.forecast(WORLD, sinceSeen + trip + 6), sinceSeen, trip, trail,
                                (int) Math.round(knownTheirs / 50.0), reach, 5);
                    }
                    if (holding > 0 && --holding == 0) {
                        toServer.add(new Mail(time + way(ping, random), order++, DOWN));
                    }
                    boolean wait = rule != Order.WHEN_DUE && tick - hitAt > 10 && apart > 1.5;
                    if (wait && rule == Order.MINE_IF_IT_CAN) {
                        wait = IncomingHit.oursCanWin(IncomingHit.ours(track.forecast(WORLD, sinceSeen + 6), sinceSeen, trail, 3.0, 5), due);
                    }
                    boolean press = first.now(due, early, holding == 0 && cooldown == 0, wait) && hold > 0;
                    if (apart <= 3.0 && couldAt < 0 && time >= mineNext) {
                        couldAt = tick;
                    }

                    if (holding == 0 && time >= mineNext) {
                        mineNext = time + 1000.0 / 13.0 * (0.85 + 0.3 * random.nextDouble());
                        if (apart <= 3.0 && !press) {
                            if (hitAt < 0 && over) {
                                out.replyLate += tick - couldAt;
                                out.replies++;
                                return;
                            }
                            if (hitAt < 0) {
                                out.mine++;
                                out.mineLate += tick - couldAt;
                                mineThere = time + way(ping, random);
                            }
                            hitAt = tick;
                            press |= first.hit() && hold > 0;
                        }
                    }
                    if (press) {
                        holding = hold;
                        cooldown = 10;
                        out.presses++;
                        toServer.add(new Mail(time + way(ping, random), order++, UP));
                    }
                    double dx = (double) serverB[0] - a.x();
                    double dz = (double) serverB[2] - a.z();
                    PlayerSim.Input in = new PlayerSim.Input();
                    in.yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
                    float slow = holding > 0 ? 0.2F : 1.0F;
                    if (own == Own.RUNS_AT_IT) {
                        in.forward = slow;
                        in.sprint = holding == 0;
                    } else if (own == Own.CIRCLES) {
                        in.strafe = slow;
                    } else if (own == Own.BACKS_OFF) {
                        in.forward = -slow;
                    }
                    a.sprinting = in.sprint;
                    a.tick(WORLD, in);
                    toServer.add(new Mail(time + way(ping, random), order++, MOVE, 0.0, a.x(), a.y(), a.z()));
                } else if (turn == 1) {
                    while (!toB.isEmpty() && toB.peek().due <= time) {
                        double[] says = toB.poll().says;
                        drawnTo = new double[]{says[0] / 32.0, says[1] / 32.0, says[2] / 32.0};
                        drawnSteps = 3;
                    }
                    if (drawnSteps > 0) {
                        for (int i = 0; i < 3; i++) {
                            drawn[i] += (drawnTo[i] - drawn[i]) / drawnSteps;
                        }
                        drawnSteps--;
                    }
                    if (time >= nextClick) {
                        nextClick = time + 1000.0 / cps * (0.7 + 0.6 * random.nextDouble());
                        if (IncomingHit.distance(b.x(), b.y(), b.z(), drawn) <= 3.0 && random.nextDouble() < 0.9) {
                            toServer.add(new Mail(time + way(theirPing, random), order++, ATTACK));
                        }
                    }
                    double dx = drawn[0] - b.x();
                    double dz = drawn[2] - b.z();
                    double off = Math.sqrt(dx * dx + dz * dz);
                    PlayerSim.Input in = new PlayerSim.Input();
                    in.yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
                    in.forward = 1.0F;
                    in.sprint = true;
                    if (enemy == Enemy.JUMPS) {
                        in.jump = off > 4.0;
                    } else if (enemy == Enemy.WEAVES) {
                        in.strafe = Math.sin(tick / 5.0 + weave) > 0.0 ? 1.0F : -1.0F;
                    } else if (enemy == Enemy.COMES_AND_GOES) {
                        if (backFor == 0 && backs > 0 && off < turnBack) {
                            backFor = 8 + random.nextInt(8);
                            backs--;
                        }
                        if (backFor > 0) {
                            backFor--;
                            in.forward = -1.0F;
                            in.sprint = false;
                        }
                    }
                    b.sprinting = in.sprint;
                    b.tick(WORLD, in);
                    toServer.add(new Mail(time + way(theirPing, random), order++, MOVE, 1.0, b.x(), b.y(), b.z(), b.onGround ? 1.0 : 0.0,
                            in.yaw, in.sprint ? 1.0 : 0.0));
                } else {
                    while (!toServer.isEmpty() && toServer.peek().due <= time) {
                        Mail mail = toServer.poll();
                        if (mail.kind == MOVE && mail.says[0] == 0.0) {
                            serverA = new double[]{mail.says[1], mail.says[2], mail.says[3]};
                        } else if (mail.kind == MOVE) {
                            serverB = Arrays.copyOfRange(mail.says, 1, 7);
                        } else if (mail.kind == UP) {
                            up = true;
                            wasUp = true;
                        } else if (mail.kind == DOWN) {
                            up = false;
                        } else if (!over) {
                            over = true;
                            overAt = tick;
                            out.fights++;
                            out.blocked += up ? 1 : 0;
                            boolean coming = false;
                            for (Mail rest : toServer) {
                                coming |= rest.kind == UP;
                            }
                            out.early += !up && wasUp ? 1 : 0;
                            out.late += !up && !wasUp && coming ? 1 : 0;
                            out.never += !up && !wasUp && !coming ? 1 : 0;
                            out.mineFirst += mineThere <= time ? 1 : 0;
                            if (hitAt >= 0) {
                                return;
                            }
                        }
                    }
                    if (++serverTick % 2 == 0) {
                        if (trackA.moved(serverA)) {
                            toB.add(new Mail(time + way(theirPing, random), order++, MOVE, trackA.x, trackA.y, trackA.z));
                        }
                        if (trackB.moved(serverB)) {
                            toA.add(new Mail(time + way(ping, random), order++, MOVE, trackB.x, trackB.y, trackB.z, serverB[3], serverB[4],
                                    serverB[5]));
                        }
                    }
                }
            }
        }
    }

    private static double way(double ping, Random random) {
        return Math.max(1.0, ping / 2.0 + random.nextGaussian() * 3.0);
    }

    private enum Order { WHEN_DUE, MINE_FIRST, MINE_IF_IT_CAN }

    private static Result fights(int each, double ping, double theirPing, double knownTheirs, int hold, int early, Own own, Enemy enemy) {
        return fights(each, ping, theirPing, knownTheirs, hold, early, own, enemy, Order.WHEN_DUE);
    }

    private static Result fights(int each, double ping, double theirPing, double knownTheirs, int hold, int early, Own own, Enemy enemy,
                                 Order rule) {
        Result out = new Result();
        Random random = new Random((long) (ping * 1000 + theirPing) * 31L + hold);
        for (int i = 0; i < each; i++) {
            for (Own o : own == null ? Own.values() : new Own[]{own}) {
                for (Enemy e : enemy == null ? Enemy.values() : new Enemy[]{enemy}) {
                    fight(out, random, o, e, ping, theirPing, knownTheirs, hold, early, 3.0, rule);
                }
            }
        }
        return out;
    }

    private static Result everywhere(int hold, int early, Own own) {
        Result all = new Result();
        for (double ping : new double[]{20, 60, 120, 250}) {
            for (double theirs : new double[]{20, 100, 250}) {
                Result r = fights(12, ping, theirs, theirs, hold, early, own, null);
                all.fights += r.fights;
                all.blocked += r.blocked;
                all.presses += r.presses;
            }
        }
        return all;
    }

    @Test
    public void mostFirstHitsAreMet() {
        StringBuilder said = new StringBuilder();
        for (Own own : Own.values()) {
            Result r = everywhere(4, 0, own);
            said.append(String.format(Locale.ROOT, "%s %.0f%% of %d, %.2f blocks each; ", own, r.share(), r.fights,
                    r.presses / (double) r.fights));
            assertTrue(said.toString(), r.fights > 200);
            assertTrue(said.toString(), r.share() >= (own == Own.BACKS_OFF ? 50.0 : 70.0));
            assertTrue("few for nothing: " + said, r.presses <= 1.5 * r.fights);
        }
        System.out.println(said);
        assertEquals("blocking only once hit meets none", 0.0, everywhere(0, 0, Own.RUNS_AT_IT).share(), 0.0);
    }

    @Test
    public void aLongerHoldMeetsMore() {
        for (Own own : new Own[]{Own.RUNS_AT_IT, Own.CIRCLES, Own.BACKS_OFF}) {
            double three = everywhere(3, 0, own).share();
            double five = everywhere(5, 0, own).share();
            assertTrue(own + ": " + three + " then " + five, five > three + 5.0);
        }
    }

    @Test
    public void atEveryPingAndWithTheEnemysUnknown() {
        for (double ping : new double[]{10, 40, 90, 160, 250, 350}) {
            for (double theirs : new double[]{20, 100, 250}) {
                Result known = fights(25, ping, theirs, theirs, 4, 0, Own.RUNS_AT_IT, null);
                assertTrue(ping + " against " + theirs + ": " + known.share(), known.share() >= 65.0);
                Result unknown = fights(25, ping, theirs, 100, 4, 0, Own.RUNS_AT_IT, null);
                assertTrue(ping + " against " + theirs + " taken for 100: " + unknown.share(), unknown.share() >= 45.0);
            }
        }
    }

    private static TargetForecast along(double z, double perTick, int moves) {
        TargetForecast forecast = new TargetForecast(moves);
        for (int i = 0; i <= moves; i++) {
            forecast.z[i] = z - perTick * i;
        }
        return forecast;
    }

    @Test
    public void theReachIsTheGames() {
        assertEquals(2.6, IncomingHit.distance(0.0, 0.0, 3.0, new double[]{0.0, 0.0, 0.0}), 1.0E-9);
        assertEquals("inside", 0.0, IncomingHit.distance(0.1, 0.0, 0.1, new double[]{0.0, 0.0, 0.0}), 0.0);
        assertEquals("from above", 1.0 + 1.62 - 0.1, IncomingHit.distance(0.0, 2.8, 0.0, new double[]{0.0, 0.0, 0.0}), 1.0E-9);
    }

    @Test
    public void aRoundTripAheadOfWhatIsKnown() {
        IncomingHit.Trail still = new IncomingHit.Trail();
        for (int i = 0; i < 20; i++) {
            still.add(0.0, 0.0, 0.0);
        }

        assertEquals(10, IncomingHit.due(along(5.38, 0.2, 20), 0, 0, still, 2, 3.0, 12));
        assertEquals(5, IncomingHit.due(along(5.38, 0.2, 20), 0, 5, still, 2, 3.0, 12));
        assertEquals(3, IncomingHit.due(along(5.38, 0.2, 20), 2, 5, still, 2, 3.0, 12));
        assertEquals(0, IncomingHit.due(along(5.38, 0.2, 20), 2, 12, still, 2, 3.0, 12));
        assertEquals("further than asked", -1, IncomingHit.due(along(5.38, 0.2, 20), 0, 0, still, 2, 3.0, 5));
        assertEquals("sooner with more reach", 5, IncomingHit.due(along(5.38, 0.2, 20), 0, 0, still, 2, 4.0, 12));
        assertEquals(-1, IncomingHit.due(null, 0, 0, still, 2, 3.0, 12));
        assertEquals(-1, IncomingHit.due(along(5.38, 0.2, 20), 0, 0, new IncomingHit.Trail(), 2, 3.0, 12));
    }

    @Test
    public void itHitsWhatItSeesNotWhereWeAre() {
        IncomingHit.Trail running = new IncomingHit.Trail();
        for (int i = 0; i < 30; i++) {
            running.add(0.0, 0.0, i * 0.25);
        }
        int near = IncomingHit.due(along(12.0, 0.0, 20), 0, 0, running, 0, 3.0, 18);
        int slow = IncomingHit.due(along(12.0, 0.0, 20), 0, 0, running, 5, 3.0, 18);
        assertTrue(near + " and with its ping " + slow, near >= 0 && slow == near + 5);
    }

    @Test
    public void onceForEachTimeItComes() {
        IncomingHit.FirstOf first = new IncomingHit.FirstOf(10);
        assertFalse(first.now(3, 0, true, false));
        assertFalse(first.now(1, 0, true, false));
        assertTrue(first.now(0, 0, true, false));
        for (int i = 0; i < 30; i++) {
            assertFalse("still there", first.now(0, 0, true, false));
        }
        for (int i = 0; i < 9; i++) {
            assertFalse(first.now(-1, 0, true, false));
        }
        assertFalse("only out for a moment", first.now(0, 0, true, false));
        for (int i = 0; i < 10; i++) {
            first.now(-1, 0, true, false);
        }
        assertTrue("two ticks before it has to", first.now(2, 2, true, false));
        first.clear();
        assertFalse("it could not", first.now(0, 0, false, false));
        assertFalse("and is not made up for", first.now(0, 0, true, false));
    }

    private static double oursFirst(int hold, Own own, Order rule) {
        int fights = 0;
        int mine = 0;
        for (double ping : new double[]{20, 60, 120, 250}) {
            for (double theirs : new double[]{20, 100, 250}) {
                Result r = fights(12, ping, theirs, theirs, hold, 0, own, null, rule);
                fights += r.fights;
                mine += r.mine;
            }
        }
        return 100.0 * mine / fights;
    }

    @Test
    public void ourOwnFirstHitIsNotLostToTheSword() {
        double without = oursFirst(0, Own.RUNS_AT_IT, Order.WHEN_DUE);
        double due = oursFirst(4, Own.RUNS_AT_IT, Order.WHEN_DUE);
        double first = oursFirst(4, Own.RUNS_AT_IT, Order.MINE_FIRST);
        double ifItCan = oursFirst(4, Own.RUNS_AT_IT, Order.MINE_IF_IT_CAN);
        String said = "no block " + without + ", when due " + due + ", ours first " + first + ", if it can " + ifItCan;
        assertTrue(said, due < without - 25.0);
        assertTrue(said, first >= without - 4.0);
        assertTrue(said, ifItCan >= without - 8.0);
        assertTrue("standing it is hit first anyway, and blocks", fights(30, 120, 100, 100, 4, 0, Own.STANDS, null, Order.MINE_IF_IT_CAN).share() >= 60.0);
    }
}
