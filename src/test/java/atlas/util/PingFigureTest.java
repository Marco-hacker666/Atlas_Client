package atlas.util;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class PingFigureTest {
    private static final String PIKA = "play.pika-network.net";

    private static int shown(int real, long sinceJoin, long told) {
        if (sinceJoin < told) {
            return 0;
        }
        long at = told + (sinceJoin - told) / 30000L * 30000L;
        int average = 0;
        for (long t = 2000L; t + real <= at; t += 2000L) {
            average = (average * 3 + real) / 4;
        }
        return average;
    }

    private static int play(PingFigure ping, long from, int real, long told, long length) {
        ping.joined(PIKA, from);
        int least = Integer.MAX_VALUE;
        for (long t = 0L; t <= length; t += 50L) {
            ping.see(shown(real, t, told), 2, from + t);
            if (ping.settled() != PingFigure.NONE) {
                least = Math.min(least, ping.settled());
            }
        }
        return least;
    }

    @Test
    public void theFirstFigureOfARoundIsNotBelieved() {
        assertEquals("what the owner's log showed", 63, shown(252, 5000L, 3000L));
        PingFigure ping = new PingFigure();
        assertEquals("the lobby, a minute: only the settled one", 247, play(ping, 0L, 252, 3000L, 60000L), 3);
        for (long told = 2500L; told < 19000L; told += 1500L) {
            assertEquals("a round, told after " + told, 247, play(ping, 100000L + told * 10L, 252, told, 60000L), 6);
        }
        for (int round = 0; round < 40; round++) {
            assertEquals("short rounds do not wear it down", 247, play(ping, 1000000L + round * 25000L, 252, 9500L + round * 200L, 24000L), 6);
        }
    }

    @Test
    public void withNothingFromBeforeItSaysNothing() {
        PingFigure ping = new PingFigure();
        ping.joined(PIKA, 0L);
        for (long t = 0L; t < 30000L; t += 50L) {
            ping.see(shown(252, t, 3000L), 2, t);
            assertEquals("at " + t, PingFigure.NONE, ping.settled());
        }
    }

    @Test
    public void aFigureThatStandsIsBelievedInTheEnd() {
        PingFigure ping = new PingFigure();
        ping.joined("near", 0L);
        for (long t = 0L; t <= 40000L; t += 50L) {
            ping.see(17, 2, t);
        }
        assertEquals(17, ping.settled());
        ping.joined("near", 50000L);
        ping.see(19, 2, 50050L);
        assertEquals("on its way up it is never too high", 19, ping.settled());
    }

    @Test
    public void aBetterWayThereIsLearntOnceTheAverageIsUp() {
        PingFigure ping = new PingFigure();
        play(ping, 0L, 250, 3000L, 60000L);
        play(ping, 60000L, 90, 3000L, 60000L);
        assertEquals(89, ping.settled(), 4);
    }

    @Test
    public void anotherServersFigureIsNotThisOnes() {
        PingFigure ping = new PingFigure();
        play(ping, 0L, 250, 3000L, 60000L);
        ping.joined("hypixel.net", 70000L);
        ping.see(1, 2, 70050L);
        assertEquals("1 is no figure", PingFigure.NONE, ping.settled());
        ping.joined(null, 80000L);
        assertEquals(PingFigure.NONE, ping.settled());
    }
}
