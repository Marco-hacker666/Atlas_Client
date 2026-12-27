package atlas.util;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class TunnelFlightTest {
    private final Set<String> blocks = new HashSet<String>();

    @Test
    public void everyBlockLeansOnAnotherAndTheFirstStepsStayLevel() {
        for (int z = -3; z <= 0; z++) {
            for (int x = -1; x <= 1; x++) {
                this.blocks.add(x + " 60 " + z);
            }
        }
        this.blocks.add("0 63 1");
        TunnelFlight flight = new TunnelFlight((x, y, z) -> this.blocks.contains(x + " " + y + " " + z), 0, 60, 0, 0, 63, 1);
        TunnelFlight.State state = new TunnelFlight.State();
        state.x = 0.5;
        state.y = 61.0;
        state.z = 0.9;
        state.mz = 0.2;
        state.onGround = true;
        TunnelFlight.Step step = flight.next(state, 0.0, 0.0, false, 0.3);
        assertNotNull(step);
        assertTrue(step.jump);
        assertEquals(1, step.forward);
        assertTrue(step.sprint);
        if (step.place) {
            assertTrue(this.blocks.contains(step.x + " " + step.y + " " + step.z));
        }
    }

    @Test
    public void nothingToStandOnIsTheEnd() {
        TunnelFlight flight = new TunnelFlight((x, y, z) -> false, 0, 60, 0, 0, 63, 1);
        TunnelFlight.State state = new TunnelFlight.State();
        state.y = 61.0;
        org.junit.Assert.assertNull(flight.next(state, 0.0, 0.0, false, 0.3));
    }
}
