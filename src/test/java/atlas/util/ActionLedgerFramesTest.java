package atlas.util;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class ActionLedgerFramesTest {

    @Test
    public void moduleOfReadsFramesAsBefore() {
        assertEquals("KillAura", ActionLedger.moduleOf("atlas.module.modules.KillAura", null));
        assertEquals("KillAura", ActionLedger.moduleOf("atlas.module.modules.KillAura$1", null));
        assertEquals("Scaffold", ActionLedger.moduleOf("atlas.module.modules.Scaffold$Place$2", "KillAura"));
        assertNull(ActionLedger.moduleOf("atlas.module.modules.FlagDetector", "FlagDetector"));
        assertNull(ActionLedger.moduleOf("atlas.module.modules.FlagDetector$Inner", "FlagDetector"));
        assertNull(ActionLedger.moduleOf("atlas.util.ActionLedger", null));
        assertNull(ActionLedger.moduleOf("net.minecraft.client.Minecraft", null));
    }

    @Test
    public void framesOneAtATimeAreTheFullStack() {
        if (!ActionLedger.framesWalkable()) {
            return; // Only Java 8 reads frames one at a time; elsewhere the full stack is used as before.
        }
        Throwable here = new Throwable();
        // No module frame in a test, so the walk must go through every frame and find nothing.
        assertNull(ActionLedger.walkFrames(here, null));
        // Reading frames one at a time leaves the throwable's own stack as it was.
        assertTrue(here.getStackTrace().length > 0);
    }

    @Test
    public void cosmeticPacketsByName() {
        assertFalse(ActionLedger.cancelMattersFor("S03PacketTimeUpdate"));
        assertFalse(ActionLedger.cancelMattersFor("S02PacketChat"));
        assertFalse(ActionLedger.cancelMattersFor("S1CPacketEntityMetadata"));
        assertTrue(ActionLedger.cancelMattersFor("S12PacketEntityVelocity"));
        assertTrue(ActionLedger.cancelMattersFor("C03PacketPlayer"));
        assertTrue(ActionLedger.cancelMattersFor(""));
    }
}
