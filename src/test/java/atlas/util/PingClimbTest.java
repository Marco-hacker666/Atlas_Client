package atlas.util;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class PingClimbTest {
    @Test
    public void climbsByAQuarterOfTheRest() {
        PingClimb climb = new PingClimb();
        assertEquals(0L, climb.extra());
        climb.answered(400.0);
        assertEquals(100L, climb.extra());
        climb.answered(400.0);
        assertEquals(175L, climb.extra());
        for (int i = 0; i < 20; i++) {
            climb.answered(400.0);
        }
        assertTrue(climb.extra() >= 398L && climb.extra() <= 400L);
    }

    @Test
    public void comesDownAgain() {
        PingClimb climb = new PingClimb();
        climb.answered(400.0);
        climb.answered(0.0);
        assertEquals(75L, climb.extra());
        climb.reset();
        assertEquals(0L, climb.extra());
    }
}
