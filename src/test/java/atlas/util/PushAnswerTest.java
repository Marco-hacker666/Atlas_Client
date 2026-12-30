package atlas.util;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class PushAnswerTest {
    @Test
    public void goesHisOwnWayWhereThatIsNearEnough() {
        assertEquals(0.45, PushAnswer.near(0.3, 0.45), 1.0E-9);
        assertEquals(0.0, PushAnswer.near(-0.2, 0.0), 1.0E-9);
    }

    @Test
    public void goesOnlyAsFarWithThePushAsItTakes() {
        assertEquals(-0.13, PushAnswer.near(-0.45, 0.45), 1.0E-9);
        assertEquals(0.13, PushAnswer.near(0.45, -0.45), 1.0E-9);
        assertEquals(-0.13, PushAnswer.near(-0.45, 0.0), 1.0E-9);
    }
}
