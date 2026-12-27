package atlas.util;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ResyncOrderTest {
    private final ResyncOrder order = new ResyncOrder();

    private void used() {
        this.order.begin((short) 7);
        assertTrue(this.order.slowedStep());
        assertTrue(this.order.slowedStep());
    }

    @Test
    public void freeOnTheStepAfterTheAnswer() {
        this.used();
        this.order.confirmationIn(0, (short) 7, false);
        assertTrue(this.order.slowedStep());
        this.order.inventoryIn(0);
        assertTrue(this.order.slowedStep());
        this.order.confirmationIn(0, (short) -31, false);
        assertTrue("not answered yet", this.order.slowedStep());
        this.order.confirmationOut(0, (short) -31);
        assertTrue("the answer goes out ahead of this one", this.order.slowedStep());
        assertFalse(this.order.slowedStep());
        assertFalse(this.order.slowedStep());
    }

    @Test
    public void anInventoryBeforeTheAnswerToOurClickIsNotIt() {
        this.used();
        this.order.inventoryIn(0);
        this.order.confirmationIn(0, (short) -5, false);
        this.order.confirmationOut(0, (short) -5);
        this.order.confirmationIn(0, (short) 7, false);
        this.order.confirmationIn(0, (short) -6, false);
        this.order.confirmationOut(0, (short) -6);
        for (int i = 0; i < 5; i++) {
            assertTrue(this.order.slowedStep());
        }
        this.order.inventoryIn(0);
        this.order.confirmationIn(0, (short) -7, false);
        this.order.confirmationOut(0, (short) -7);
        assertTrue(this.order.slowedStep());
        assertFalse(this.order.slowedStep());
    }

    @Test
    public void otherWindowsAndAcceptedOnesDoNotCount() {
        this.used();
        this.order.confirmationIn(3, (short) 7, false);
        this.order.confirmationIn(0, (short) 7, true);
        this.order.inventoryIn(0);
        this.order.confirmationIn(0, (short) -7, false);
        this.order.confirmationOut(0, (short) -7);
        assertTrue(this.order.slowedStep());
        assertTrue(this.order.slowedStep());
    }

    @Test
    public void theNextUseStartsSlowedAgain() {
        this.freeOnTheStepAfterTheAnswer();
        this.order.begin((short) 8);
        assertTrue(this.order.slowedStep());
        assertTrue(this.order.slowedStep());
        this.order.end();
        assertTrue(this.order.slowedStep());
    }
}
