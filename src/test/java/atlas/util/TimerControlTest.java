package atlas.util;

import atlas.module.extra.TimeBank;
import org.junit.Test;

import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

public class TimerControlTest {
    @Test
    public void aPartSetsTheTimerForItsModule() {
        Object module = new Object();
        assertSame("a module sets it for itself", module, TimerControl.wholeOf(module));
        assertSame(module, TimerControl.wholeOf(new TimeBank(module)));
        assertNull("nobody is asked for", TimerControl.wholeOf(new TimeBank()));
        assertNull(TimerControl.wholeOf(null));
    }
}
