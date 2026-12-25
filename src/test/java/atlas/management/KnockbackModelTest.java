package atlas.management;

import org.junit.Test;

import java.util.Random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

public class KnockbackModelTest {
    private static double push(KnockbackModel.Source source, double look) {
        double l = Math.toRadians(look);
        return source == KnockbackModel.Source.LINE ? 0.0 : source == KnockbackModel.Source.LOOK ? look
                : Math.toDegrees(Math.atan2(0.5 * Math.sin(l), 0.4 + 0.5 * Math.cos(l)));
    }

    private static KnockbackModel after(KnockbackModel.Source source, int hits, Random random) {
        KnockbackModel model = new KnockbackModel();
        for (int i = 0; i < hits; i++) {
            double look = random.nextGaussian() * 18.0;
            model.taken(look, push(source, look) + random.nextGaussian() * 6.0, random.nextBoolean() ? 0.72 : 0.87, 0.32);
        }
        return model;
    }

    @Test
    public void eachKindIsToldApart() {
        Random random = new Random(5L);
        for (KnockbackModel.Source source : new KnockbackModel.Source[]{KnockbackModel.Source.LINE, KnockbackModel.Source.MIXED,
                KnockbackModel.Source.LOOK}) {
            int right = 0;
            int wrong = 0;
            for (int i = 0; i < 200; i++) {
                KnockbackModel.Source found = after(source, 40, random).source();
                right += found == source ? 1 : 0;
                wrong += found != source && found != KnockbackModel.Source.UNKNOWN ? 1 : 0;
            }
            assertTrue(source + " found " + right + "/200", right >= 170);
            assertTrue(source + " taken for another " + wrong + "/200", wrong <= 4);
        }
    }

    @Test
    public void aFewHitsSeldomMislead() {
        Random random = new Random(9L);
        int turns = 0;
        for (int i = 0; i < 1000; i++) {
            KnockbackModel.Source found = after(KnockbackModel.Source.LINE, 12, random).source();
            turns += found == KnockbackModel.Source.MIXED || found == KnockbackModel.Source.LOOK ? 1 : 0;
        }
        assertTrue("would turn " + turns + " of 1000", turns <= 10);
    }

    @Test
    public void nothingIsSaidTooSoon() {
        KnockbackModel model = new KnockbackModel();
        assertEquals(KnockbackModel.Source.UNKNOWN, model.source());
        for (int i = 0; i < 30; i++) {
            model.taken(2.0, 1.0, 0.72, 0.32);
        }
        assertEquals("attackers looking straight tell nothing", KnockbackModel.Source.UNKNOWN, model.source());
    }

    @Test
    public void aLongFightWithGoodAimKeepsWhatIsKnown() {
        KnockbackModel model = after(KnockbackModel.Source.LOOK, 40, new Random(3L));
        assertEquals(KnockbackModel.Source.LOOK, model.source());
        for (int i = 0; i < 200; i++) {
            model.taken(1.5, 1.0, 0.72, 0.32);
        }
        assertEquals(KnockbackModel.Source.LOOK, model.source());
    }

    @Test
    public void aServerThatChangesIsLearntAgain() {
        Random random = new Random(4L);
        KnockbackModel model = after(KnockbackModel.Source.LOOK, 60, random);
        int until = -1;
        for (int i = 1; i <= 120; i++) {
            model.taken(random.nextGaussian() * 18.0, random.nextGaussian() * 6.0, 0.72, 0.32);
            if (until < 0 && model.source() != KnockbackModel.Source.LOOK) {
                until = i;
            }
        }
        assertTrue("still turned after " + until, until > 0 && until <= 25);
        assertEquals(KnockbackModel.Source.LINE, model.source());
    }

    @Test
    public void theStrengthWithAndWithoutASprint() {
        KnockbackModel model = after(KnockbackModel.Source.LINE, 40, new Random(2L));
        assertEquals(0.72, model.strength(false)[0], 0.0);
        assertEquals(0.87, model.strength(true)[0], 0.0);
        model.clear();
        assertNotEquals(0.87, model.strength(true)[0], 0.0);
    }
}
