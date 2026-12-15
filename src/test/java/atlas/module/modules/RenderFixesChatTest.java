package atlas.module.modules;

import net.minecraft.client.gui.ChatLine;
import net.minecraft.util.ChatComponentText;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;

public class RenderFixesChatTest {
    private static final int NOW = 1000;
    private static final int ROWS = 11;

    private static List<ChatLine> lines(int... ages) {
        List<ChatLine> lines = new ArrayList<ChatLine>();
        for (int age : ages) {
            lines.add(new ChatLine(NOW - age, new ChatComponentText("line"), 0));
        }
        return lines;
    }

    @Test
    public void closedThePanelOnlyCoversLinesThatStillShow() {
        assertEquals(2, RenderFixes.shownRows(lines(5, 60, 200, 300, 900), 0, ROWS, NOW, false));
        assertEquals(1, RenderFixes.shownRows(lines(5), 0, ROWS, NOW, false));
        assertEquals(0, RenderFixes.shownRows(lines(200, 300), 0, ROWS, NOW, false));
        assertEquals(0, RenderFixes.shownRows(Collections.<ChatLine>emptyList(), 0, ROWS, NOW, false));
    }

    @Test
    public void aLineTooFaintToDrawTakesNoRow() {
        assertEquals(1, RenderFixes.shownRows(lines(5, 199), 0, ROWS, NOW, false));
    }

    @Test
    public void aFadedLineBelowAShowingOneKeepsItsRow() {
        assertEquals(3, RenderFixes.shownRows(lines(5, 250, 60, 300), 0, ROWS, NOW, false));
    }

    @Test
    public void neverTallerThanTheChat() {
        assertEquals(3, RenderFixes.shownRows(lines(1, 1, 1, 1, 1), 0, 3, NOW, false));
    }

    @Test
    public void openThePanelKeepsItsFullHeight() {
        assertEquals(ROWS, RenderFixes.shownRows(lines(5, 900), 0, ROWS, NOW, true));
    }
}
