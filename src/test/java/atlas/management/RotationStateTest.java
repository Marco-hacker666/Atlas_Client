package atlas.management;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class RotationStateTest {
    @Test
    public void aHiddenLookLeavesTheDrawingAsItWas() {
        assertEquals("shown as ever", 80.0F, RotationState.drawn(false, true, 10.0F, 12.0F, 80.0F), 0.0F);
        assertEquals("an aura's look before it stays", 10.0F, RotationState.drawn(true, true, 10.0F, 12.0F, 80.0F), 0.0F);
        assertEquals("the camera, with none before", 12.0F, RotationState.drawn(true, false, 10.0F, 12.0F, 80.0F), 0.0F);
    }
}
