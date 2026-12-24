package atlas.util;

import net.minecraft.network.play.client.C0BPacketEntityAction.Action;
import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertNotEquals;

public class SprintPacketsTest {
    private static final Action STOP = Action.STOP_SPRINTING;
    private static final Action START = Action.START_SPRINTING;

    @Test
    public void aSprintingPlayerStopsAndStarts() {
        assertArrayEquals(new Action[]{STOP, START}, SprintPackets.plan(true, 1));
        assertArrayEquals(new Action[]{STOP, START, STOP, START}, SprintPackets.plan(true, 2));
    }

    @Test
    public void aWalkingPlayerOnlyStarts() {
        assertArrayEquals(new Action[]{START}, SprintPackets.plan(false, 1));
        assertArrayEquals(new Action[]{START, STOP, START}, SprintPackets.plan(false, 2));
    }

    @Test
    public void noTwoAlikeInARow() {
        for (boolean sprinting : new boolean[]{true, false}) {
            Action last = sprinting ? START : STOP;
            for (Action action : SprintPackets.plan(sprinting, 5)) {
                assertNotEquals(last, action);
                last = action;
            }
        }
    }
}
