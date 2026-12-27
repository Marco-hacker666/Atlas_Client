package atlas.util;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class GuardHoldTest {
    private static final short CLICK = 7;
    private static final short NEXT = -30;

    private static void raise(GuardHold hold) {
        assertEquals(GuardHold.Step.OPEN, hold.beginTick(true));
        assertEquals(GuardHold.Step.CLICK, hold.beginTick(true));
        hold.clicked(CLICK);
        assertEquals(GuardHold.State.SLOW, hold.state());
    }

    private static void answer(GuardHold hold) {
        hold.refusal(CLICK);
        hold.items();
        hold.refusal(NEXT);
        hold.answered(NEXT);
    }

    @Test
    public void fullSpeedOnlyOnceTheConfirmationBehindTheInventoryIsAnswered() {
        GuardHold hold = new GuardHold();
        raise(hold);
        hold.beginTick(true);
        hold.items();
        hold.refusal(CLICK);
        hold.answered(CLICK);
        hold.beginTick(true);
        assertEquals("an inventory before the refusal is the old one", GuardHold.State.SLOW, hold.state());
        hold.items();
        hold.refusal(NEXT);
        hold.beginTick(true);
        assertEquals(GuardHold.State.SLOW, hold.state());
        hold.answered(NEXT);
        hold.beginTick(true);
        assertEquals(GuardHold.State.UP, hold.state());
    }

    @Test
    public void upForAsLongAsItIsWantedThenDownOnce() {
        GuardHold hold = new GuardHold();
        raise(hold);
        answer(hold);
        for (int i = 0; i < 100; i++) {
            assertEquals(GuardHold.Step.NONE, hold.beginTick(true));
        }
        assertEquals(GuardHold.Step.RELEASE, hold.beginTick(false));
        assertEquals(GuardHold.Step.NONE, hold.beginTick(false));
    }

    @Test
    public void notAgainBeforeTheLastClickIsAnswered() {
        GuardHold hold = new GuardHold();
        raise(hold);
        hold.dropped();
        for (int i = 0; i < 5; i++) {
            assertEquals(GuardHold.Step.NONE, hold.beginTick(true));
        }
        answer(hold);
        assertEquals(GuardHold.Step.OPEN, hold.beginTick(true));
        hold.reset();
        assertEquals(GuardHold.Reply.IDLE, hold.reply());
    }
}
