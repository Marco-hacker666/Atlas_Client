package atlas.util;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class RoundCountdownTest {
    private final RoundCountdown countdown = new RoundCountdown();

    private long count(String line, int from, long at) {
        for (int n = from; n >= 1; n--) {
            this.countdown.say(line.replace("#", String.valueOf(n)), at);
            at += 1000L;
        }
        return at;
    }

    @Test
    public void whileItCountsAndShortlyAfterThePlacesAreTheServers() {
        this.countdown.say("Game starts in 5...", 10000L);
        assertFalse("one line is no count", this.countdown.placing(10500L));
        this.countdown.say("Game starts in 4...", 11000L);
        assertTrue("held in place", this.countdown.placing(11000L));
        long zero = this.count("Game starts in #...", 3, 12000L);
        assertTrue("0 to 1 s after the last line", this.countdown.placing(zero));
        assertTrue(this.countdown.placing(zero + 2000L));
        assertFalse("then it is about the player again", this.countdown.placing(zero + 2500L));
    }

    @Test
    public void numbersAloneAreACount() {
        long zero = this.count("#...", 3, 10000L);
        assertTrue(this.countdown.placing(zero));
    }

    @Test
    public void aLastLineInOtherWordsDoesNotEndItEarly() {
        this.countdown.say("The match will start in 3 seconds.", 10000L);
        this.countdown.say("The match will start in 2 seconds.", 11000L);
        this.countdown.say("The match will start in 1 second.", 12000L);
        assertTrue(this.countdown.placing(13500L));
    }

    @Test
    public void otherCountsAreNotOne() {
        long zero = this.count("All items on the ground will be cleaned in # seconds!", 5, 10000L);
        assertFalse(this.countdown.placing(zero));
        zero = this.count("This server restarts in # seconds", 5, 30000L);
        assertFalse(this.countdown.placing(zero));
    }

    @Test
    public void aLongCountOnlyWaits() {
        this.countdown.say("Game starts in 20...", 10000L);
        this.countdown.say("Game starts in 19...", 11000L);
        assertFalse(this.countdown.placing(11500L));
    }

    @Test
    public void somebodyTypingNumbersIsNotOne() {
        this.countdown.say("3", 10000L);
        this.countdown.say("2", 10100L);
        assertFalse("too fast", this.countdown.placing(10200L));
        this.countdown.say("Steve: I start in 3", 20000L);
        this.countdown.say("Steve: I start in 3", 21000L);
        assertFalse("the same number", this.countdown.placing(21100L));
        this.countdown.say("3...", 30000L);
        this.countdown.say("2...", 34000L);
        assertFalse("too slow", this.countdown.placing(34100L));
    }
}
