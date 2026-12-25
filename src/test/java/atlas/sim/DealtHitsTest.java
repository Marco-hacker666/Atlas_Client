package atlas.sim;

import atlas.management.KnockbackModel.Source;
import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

public class DealtHitsTest {
    private static final double[] STRONG = {0.87, 0.39};
    private static final double[] WEAK = {0.72, 0.32};

    @Test
    public void theAttackARoundTripAgoDidIt() {
        DealtHits hits = new DealtHits();
        double[][][] each = new double[8][][];
        for (int i = 0; i < 8; i++) {
            each[i] = new double[][]{{i, 0.0, 0.0}};
            hits.sent(100 + 2 * i, each[i]);
        }
        assertSame("at 250 ms", each[3], hits.could(hits.hurt(111, 5)));
        assertSame("at 50 ms", each[5], hits.could(hits.hurt(111, 1)));
        assertEquals("long before any of ours", -1, hits.hurt(95, 5));
        assertEquals("long after the last", -1, hits.hurt(140, 5));
        assertEquals("nothing sent at all", -1, new DealtHits().hurt(111, 5));
    }

    @Test
    public void onlyTheLastAreKept() {
        DealtHits hits = new DealtHits();
        for (int i = 0; i < 200; i++) {
            hits.sent(i, new double[][]{{i, 0.0, 0.0}});
        }
        assertEquals(195.0, hits.could(hits.hurt(200, 5))[0][0], 0.0);
        assertEquals(-1, hits.hurt(100, 5));
    }

    @Test
    public void alongTheLookOrTheLineAsTheServerDoes() {
        double[][] look = DealtHits.could(Source.LOOK, STRONG, WEAK, 0.0, 1.0, 90.0F, 0);
        assertEquals(2, look.length);
        assertArrayEquals(new double[]{-0.87, 0.39, 0.0}, look[0], 1.0E-6);
        assertArrayEquals(new double[]{-0.72, 0.32, 0.0}, look[1], 1.0E-6);
        double[][] line = DealtHits.could(Source.LINE, STRONG, STRONG, 0.0, 1.0, 90.0F, 0);
        assertEquals("one strength, one motion", 1, line.length);
        assertArrayEquals(new double[]{0.0, 0.39, -0.87}, line[0], 1.0E-6);
    }

    @Test
    public void theGamesOwnRuleWhereItHolds() {
        double[] sprint = {0.9, 0.4608};
        double[] standing = {0.4, 0.3608};
        double[][] known = DealtHits.could(Source.MIXED, sprint, standing, 0.0, 1.0, 90.0F, 0);
        assertArrayEquals(TargetTrack.vanillaHit(0.0, 1.0, 90.0F, 1), known[0], 1.0E-9);
        assertArrayEquals(TargetTrack.vanillaHit(0.0, 1.0, 90.0F, 0), known[1], 1.0E-9);
        double[][] seenOnly = DealtHits.could(Source.UNKNOWN, sprint, standing, 0.0, 1.0, 90.0F, 0);
        assertArrayEquals("the strengths alone say it is", known[0], seenOnly[0], 1.0E-9);
        double[][] weaker = DealtHits.could(Source.MIXED, new double[]{0.72, 0.36}, new double[]{0.32, 0.29}, 0.0, 1.0, 180.0F, 0);
        assertArrayEquals(new double[]{0.0, 0.36, -0.72}, weaker[0], 1.0E-6);
    }

    @Test
    public void nothingIsMadeUp() {
        assertNull("no hit taken here yet", DealtHits.could(Source.UNKNOWN, null, null, 0.0, 1.0, 90.0F, 0));
        assertNull("strengths of its own, and which way they go not known", DealtHits.could(Source.UNKNOWN, STRONG, WEAK, 0.0, 1.0, 90.0F, 0));
    }
}
