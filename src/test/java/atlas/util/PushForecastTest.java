package atlas.util;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class PushForecastTest {
    /** Fireballs at the ground behind the player, straight on. */
    private static PushForecast of(int pushes) {
        List<double[]> list = new ArrayList<double[]>();
        for (int i = 0; i < pushes; i++) {
            list.add(new double[]{i * 1500, 0.0, 1.5 * 0.67, 1.35});
        }
        return PushForecast.of(list, 0.0F);
    }

    @Test
    public void everyPushGoesOnFromTheHeightOfTheFirst() {
        PushForecast one = of(1);
        PushForecast three = of(3);
        assertTrue(three.blocks > 2.5 * one.blocks);
        assertEquals("each is used just above the start, never on top of the climb before", one.highest, three.highest, 1.0);
        assertTrue(three.ticks > 2.5 * one.ticks);
    }

    @Test
    public void theFallsAddUp() {
        assertEquals(3.0 * (of(1).damage + 3.0), of(3).damage + 3.0, 2.0);
    }

    @Test
    public void nothingKeptGoesNowhere() {
        PushForecast none = PushForecast.of(new ArrayList<double[]>(), 0.0F);
        assertEquals(0.0, none.blocks, 0.0);
        assertEquals(0.0, none.damage, 0.0);
    }

    @Test
    public void walkingWithAPushHelpsAndAgainstItDoesNot() {
        List<double[]> push = Arrays.asList(new double[]{0, 0.0, 1.0, 1.0});
        assertTrue(PushForecast.of(push, 0.0F).blocks > 0.0);
        assertTrue(PushForecast.of(push, 180.0F).blocks < 0.0);
    }
}
