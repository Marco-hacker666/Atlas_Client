package atlas.module.modules;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AntiStrikeTest {
    @Test
    public void theClientsOwnMessagesAreKeptWithTheirColourCodes() {
        assertTrue(AntiStrike.isClientMessage("§7[§bAtlas§7]§r Rejoin the server for full protection."));
        assertTrue(AntiStrike.isClientMessage("[Atlas] plain"));
        assertFalse(AntiStrike.isClientMessage("<Steve> [Atlas] is great"));
        assertFalse(AntiStrike.isClientMessage("§e§lHypixel§r welcome"));
    }

    @Test
    public void aSidebarLineKeepsTheCodesItWasDrawnWith() {
        // what the original keeps of a domain line: the formatting codes of its first part
        assertEquals("§e", AntiStrike.leadingCodes("§ewww"));
        assertEquals("§6§l", AntiStrike.leadingCodes("§6§lmc"));
        assertEquals("", AntiStrike.leadingCodes("play"));
        assertEquals("§6§e", AntiStrike.leadingCodes("§6w§ew"));
    }
}
