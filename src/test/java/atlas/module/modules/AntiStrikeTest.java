package atlas.module.modules;

import net.minecraft.client.gui.ChatLine;
import net.minecraft.util.ChatComponentText;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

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
    public void everyRowOfAWrappedClientMessageIsKept() {
        // the game stores a long message as rows, newest first; only the first row starts with the prefix
        ChatLine first = new ChatLine(5, new ChatComponentText("§7[§bAtlas§7]§r a message long enough"), 0);
        ChatLine rest = new ChatLine(5, new ChatComponentText("to be wrapped onto a second row"), 0);
        ChatLine server = new ChatLine(5, new ChatComponentText("Welcome to play.example.com"), 0);
        List<ChatLine> drawn = Arrays.asList(rest, first, server);
        Set<ChatLine> marked = Collections.newSetFromMap(new IdentityHashMap<ChatLine, Boolean>());
        marked.add(rest);
        marked.add(first);

        assertEquals(Arrays.asList(rest, first), AntiStrike.clientLines(drawn, marked));
        // rows that were never marked still go by their own prefix
        assertEquals(Collections.singletonList(first), AntiStrike.clientLines(drawn, null));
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
