package atlas.management;

import net.minecraft.network.play.client.C00PacketKeepAlive;
import net.minecraft.network.play.client.C0FPacketConfirmTransaction;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ConfirmOrderTest {
    @Before
    @After
    public void reset() {
        ConfirmOrder.joined();
    }

    private static boolean passes() {
        return ConfirmOrder.mayPass(new C00PacketKeepAlive(1));
    }

    @Test
    public void withoutConfirmationsKeepAlivesGoOn() {
        assertTrue(passes());
        assertFalse("only keep-alives", ConfirmOrder.mayPass(new C0FPacketConfirmTransaction(0, (short) 1, true)));
    }

    @Test
    public void aRefusedClickNowAndThenIsNoAnticheat() {
        for (int i = 0; i < 50; i++) {
            ConfirmOrder.asked(i * 2000L);
        }
        assertTrue(passes());
    }

    @Test
    public void onceTheServerAsksTheyWaitAlsoWhenItFallsSilent() {
        for (int i = 0; i < 10; i++) {
            ConfirmOrder.asked(1000L + i * 50L);
        }
        assertFalse(passes());
        ConfirmOrder.asked(60000L);
        assertFalse("a later one must not overtake one that is held", passes());
        ConfirmOrder.joined();
        assertTrue("another server", passes());
    }
}
