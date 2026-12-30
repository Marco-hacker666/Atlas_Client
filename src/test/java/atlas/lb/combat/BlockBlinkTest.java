package atlas.lb.combat;

import org.junit.Assert;
import org.junit.Test;

public class BlockBlinkTest {
    @Test
    public void holdsAlsoLongAfterTheGameHasStarted() {
        BlockBlink hold = new BlockBlink();
        for (int i = 0; i < 500; i++) {
            Assert.assertFalse(hold.tick(5, false, false));
        }
        for (int i = 0; i < 4; i++) {
            Assert.assertTrue("tick " + i, hold.tick(5, true, false));
        }
        Assert.assertFalse(hold.tick(5, true, false));
        Assert.assertTrue(hold.tick(5, true, false));
    }

    @Test
    public void nothingIsHeldWhileTheSwordIsReallyUp() {
        BlockBlink hold = new BlockBlink();
        for (int i = 0; i < 20; i++) {
            Assert.assertFalse(hold.tick(5, true, true));
        }
        Assert.assertTrue(hold.tick(5, true, false));
    }

    @Test
    public void zeroIsOff() {
        BlockBlink hold = new BlockBlink();
        for (int i = 0; i < 20; i++) {
            Assert.assertFalse(hold.tick(0, true, false));
        }
    }

    @Test
    public void raisingItStartsTheCountAnew() {
        BlockBlink hold = new BlockBlink();
        Assert.assertTrue(hold.tick(3, true, false));
        hold.letOut();
        Assert.assertTrue(hold.tick(3, true, false));
        Assert.assertTrue(hold.tick(3, true, false));
        Assert.assertFalse(hold.tick(3, true, false));
    }
}
