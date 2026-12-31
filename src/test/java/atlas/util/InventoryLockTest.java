package atlas.util;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class InventoryLockTest {
    private long now = 5000L;
    private final InventoryLock lock = new InventoryLock(() -> this.now);

    private void locked() {
        assertTrue(this.lock.mayAsk());
        this.lock.asked((short) 5);
        assertFalse(this.lock.mayAsk());
        assertTrue(this.lock.answer(0, (short) 5, false));
        this.lock.tick();
        assertFalse(this.lock.isLocked());
        this.lock.tick();
        assertTrue(this.lock.isLocked());
    }

    @Test
    public void onlyOurOwnAnswerIsKeptBack() {
        this.lock.asked((short) 5);
        assertFalse("an anticheat's own", this.lock.answer(0, (short) -31000, false));
        assertFalse("another window", this.lock.answer(2, (short) 5, false));
        assertFalse(this.lock.answer(0, (short) 5, true));
        assertTrue(this.lock.answer(0, (short) 5, false));
        assertFalse("once", this.lock.answer(0, (short) 5, false));
    }

    @Test
    public void releasedBeforeThePlayersOwnClickAndLockedAgainLater() {
        this.locked();
        assertEquals(Short.valueOf((short) 5), this.lock.release());
        assertFalse(this.lock.isLocked());
        assertNull("once", this.lock.release());
        assertFalse("not while they are at it", this.lock.mayAsk());
        this.now += 999L;
        assertFalse(this.lock.mayAsk());
        this.now++;
        this.locked();
    }

    @Test
    public void nothingIsOwedBeforeTheAnswer() {
        this.lock.asked((short) 5);
        assertNull(this.lock.release());
        assertFalse(this.lock.answer(0, (short) 5, false));
    }

    @Test
    public void aServerThatDoesNotAnswerIsAskedAgainMuchLater() {
        this.lock.asked((short) 5);
        for (int i = 0; i < 62; i++) {
            this.lock.tick();
        }
        assertEquals(InventoryLock.State.OPEN, this.lock.state());
        assertFalse(this.lock.mayAsk());
    }

    @Test
    public void thePauseRunsOnWhileNobodyWantsTheLock() {
        this.locked();
        this.lock.release();
        this.now += 1000L;
        assertTrue("without a single tick", this.lock.mayAsk());
        this.lock.release();
        this.lock.forget();
        assertTrue("another connection knows nothing of it", this.lock.mayAsk());
    }
}
