package atlas.hand;

import org.junit.Test;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import static org.junit.Assert.*;

public class HandAimTest {
    private static final double COUNT = Fights.COUNT;
    private static final double EYE = 1.62;

    private static Body at(double degrees, double far) {
        double a = Math.toRadians(degrees + 90.0);
        return new Body(Math.cos(a) * far, 0.0, Math.sin(a) * far, 0.4, 2.0);
    }

    private static float[][] turn(Hand hand, long seed, double degrees, int ticks) {
        HandAim aim = new HandAim(hand, new Random(seed));
        float[][] out = new float[ticks][];
        float[] look = {0.0F, 5.0F};
        for (int i = 0; i < ticks; i++) {
            look = aim.tick(1, at(degrees, 3.0), 0.0, EYE, 0.0, look[0], look[1], COUNT);
            out[i] = look;
        }
        return out;
    }

    private static double step(float[][] looks, int i) {
        return looks[i][0] - (i == 0 ? 0.0 : looks[i - 1][0]);
    }

    @Test
    public void aNewTargetIsNoticedBeforeTheHandMoves() {
        double sum = 0.0;
        for (int seed = 0; seed < 200; seed++) {
            float[][] looks = turn(Hand.average(), seed, 60.0, 30);
            int first = 0;
            while (first < 30 && Math.abs(step(looks, first)) < 0.5) {
                first++;
            }
            assertTrue("moved after " + first, first >= 2 && first < 15);
            sum += first;
        }

        assertEquals(5.0, sum / 200.0, 1.0);
    }

    @Test
    public void aTurnSpeedsUpAndSlowsDownAndGetsThere() {
        int bells = 0;
        int there = 0;
        for (int seed = 0; seed < 200; seed++) {
            float[][] looks = turn(Hand.quick(), seed, 100.0, 40);
            int top = 0;
            for (int i = 0; i < 40; i++) {
                if (step(looks, i) > step(looks, top)) {
                    top = i;
                }
            }
            assertTrue("no turn is made in one tick: " + step(looks, top), step(looks, top) < 75.0);
            if (step(looks, top - 1) > 1.0 && step(looks, top + 1) > 1.0) {
                bells++;
            }
            there += Math.abs(looks[20][0] - 100.0) < 8.0 ? 1 : 0;
        }
        assertTrue("bells " + bells, bells > 185);
        assertTrue("there " + there, there > 190);
    }

    @Test
    public void someTurnsGoTooFarSomeNotFarEnoughAndNoTwoAreAlike() {
        Set<String> seen = new HashSet<String>();
        int over = 0;
        int under = 0;
        for (int seed = 0; seed < 200; seed++) {
            float[][] looks = turn(Hand.average(), seed, 90.0, 30);
            StringBuilder all = new StringBuilder();
            float most = 0.0F;
            for (float[] look : looks) {
                all.append(look[0]).append(' ');
                most = Math.max(most, look[0]);
            }
            seen.add(all.toString());
            over += most > 92.0F ? 1 : 0;
            under += most < 88.0F ? 1 : 0;
        }
        assertEquals(200, seen.size());
        assertTrue("over " + over, over > 20);
        assertTrue("under " + under, under > 20);
    }

    @Test
    public void onlyWholeMouseCounts() {
        HandAim aim = new HandAim(Hand.average(), new Random(4));
        float[] look = {0.0F, 0.0F};
        for (int i = 0; i < 400; i++) {
            Body body = at(40.0 * Math.sin(i / 9.0), 2.5 + Math.sin(i / 15.0));
            float[] next = aim.tick(1, body, 0.0, EYE, 0.0, look[0], look[1], COUNT);
            for (int axis = 0; axis < 2; axis++) {
                double counts = (next[axis] - look[axis]) / COUNT;
                assertEquals(Math.round(counts), counts, 1.0E-3);
            }
            assertTrue(Math.abs(next[1]) <= 90.0F);
            look = next;
        }
    }

    @Test
    public void aTargetThatTurnsRoundIsFollowedTheWrongWayForAWhile() {
        int wrong = 0;
        for (int seed = 0; seed < 100; seed++) {
            HandAim aim = new HandAim(Hand.average(), new Random(seed));
            float[] look = {0.0F, 5.0F};
            double where = 0.0;
            float turnedAt = 0.0F;
            for (int i = 0; i < 42; i++) {
                where += i < 40 ? 3.0 : -3.0;
                if (i == 40) {
                    turnedAt = look[0];
                }
                look = aim.tick(1, at(where, 3.0), 0.0, EYE, 0.0, look[0], look[1], COUNT);
            }
            wrong += look[0] > turnedAt ? 1 : 0;
        }
        assertTrue("went on the old way " + wrong + " of 100 times", wrong > 90);
    }

    @Test
    public void theMouseLiesStillOnATargetThatStandsStill() {
        float[][] looks = turn(Hand.quick(), 8, 30.0, 600);
        int still = 0;
        for (int i = 60; i < 600; i++) {
            still += looks[i][0] == looks[i - 1][0] && looks[i][1] == looks[i - 1][1] ? 1 : 0;
            assertEquals(30.0, looks[i][0], 9.0);
        }
        assertTrue("still " + still, still > 400);
    }

    @Test
    public void aLookTakenByAnotherModuleIsGoneOnFrom() {
        HandAim aim = new HandAim(Hand.quick(), new Random(2));
        float[] look = {0.0F, 5.0F};
        for (int i = 0; i < 30; i++) {
            look = aim.tick(1, at(20.0, 3.0), 0.0, EYE, 0.0, look[0], look[1], COUNT);
        }
        look = new float[]{95.0F, 5.0F};
        float[] next = aim.tick(1, at(20.0, 3.0), 0.0, EYE, 0.0, look[0], look[1], COUNT);
        assertEquals("nothing is made up for in the first tick", 95.0F, next[0], 1.0F);
        for (int i = 0; i < 20; i++) {
            next = aim.tick(1, at(20.0, 3.0), 0.0, EYE, 0.0, next[0], next[1], COUNT);
        }
        assertEquals(20.0F, next[0], 9.0F);
    }

    @Test
    public void theWayBackReachesACameraThatMoves() {
        int there = 0;
        for (int seed = 0; seed < 100; seed++) {
            HandAim aim = new HandAim(Hand.average(), new Random(seed));
            float[] look = {0.0F, 5.0F};
            float camera = 120.0F;
            for (int i = 0; i < 40; i++) {
                camera += 2.0F;
                look = aim.tickTo(camera, 20.0F, look[0], look[1], COUNT);
                if (Math.abs(camera - look[0]) < 1.5F && Math.abs(20.0F - look[1]) < 1.5F) {
                    there++;
                    break;
                }
            }
        }
        assertTrue("there " + there, there > 90);
    }

    @Test
    public void theFingerKeepsAboutItsPaceAndNeverPressesTwiceATick() {
        Finger finger = new Finger(new Random(1));
        finger.start(12, 12);
        int pressed = 0;
        for (int tick = 0; tick < 20000; tick++) {
            if (finger.ready(tick)) {
                finger.pressed(tick);
                pressed++;
            }
        }
        assertEquals(12.0, pressed / 1000.0, 0.8);
    }
}
