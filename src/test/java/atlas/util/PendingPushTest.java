package atlas.util;

import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertNull;

public class PendingPushTest {
    @Test
    public void nothingAtFirstAndAfterwards() {
        PendingPush push = new PendingPush();
        assertNull(push.on(1.0, 2.0, 3.0));
        push.add(0.1, 0.1, 0.1);
        push.clear();
        assertNull(push.on(1.0, 2.0, 3.0));
    }

    @Test
    public void knockbackReplacesWhatWasBefore() {
        PendingPush push = new PendingPush();
        push.add(5.0, 5.0, 5.0);
        push.set(0.4, 0.36, 0.0);
        push.set(-0.4, 0.36, 0.1);
        assertArrayEquals(new double[]{-0.4, 0.36, 0.1}, push.on(1.0, 1.0, 1.0), 1.0E-9);
    }

    @Test
    public void explosionsAddUp() {
        PendingPush push = new PendingPush();
        push.add(0.5, 0.2, 0.0);
        push.add(0.5, 0.2, 0.0);
        assertArrayEquals(new double[]{1.1, 0.4, -0.1}, push.on(0.1, 0.0, -0.1), 1.0E-9);
        push.set(0.0, 0.3, 0.0);
        push.add(1.0, 0.0, 0.0);
        assertArrayEquals(new double[]{1.0, 0.3, 0.0}, push.on(9.0, 9.0, 9.0), 1.0E-9);
    }
}
