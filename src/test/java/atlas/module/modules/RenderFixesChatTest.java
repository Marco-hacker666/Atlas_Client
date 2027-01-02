package atlas.module.modules;

import net.minecraft.client.gui.ChatLine;
import net.minecraft.util.ChatComponentText;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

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

    private static void open(int wantX, int wantY, int x, int y, float right, float top, int screen) {
        int[] at = RenderFixes.openChatOffset(x, y, right, top, screen);
        assertEquals(wantX, at[0]);
        assertEquals(wantY, at[1]);
    }

    @Test
    public void openTheChatStaysWhereItWasPut() {
        open(0, 0, 0, 0, 329, 148, 640);
        open(200, -100, 200, -100, 329, 148, 640);
    }

    @Test
    public void openTheTallerChatStillFitsTheScreen() {
        open(0, -148, 0, -240, 329, 148, 640);
        open(311, 0, 5000, 0, 329, 148, 640);
        open(0, 0, -5000, 0, 329, 148, 640);
    }

    @Test
    public void openTheChatNeverCoversTheInputLine() {
        open(0, 8, 0, 24, 329, 148, 640);
        open(0, 8, 0, 5000, 329, 148, 640);
    }

    @Test
    public void aScreenTooSmallForTheOpenChatShowsItsNewestLines() {
        open(0, 0, 50, -50, 329, -20, 320);
    }

    @Test
    public void aScoreboardOfAnyLengthFitsWhereTheEmptyBoxWasPut() {
        for (int screen = 240; screen <= 1080; screen += 60) {
            float top = RenderFixes.scoreboardTop(15, 9, screen), bottom = top + 16 * 9 + 9;
            for (int rows = 1; rows <= 15; rows++) {
                float rowsTop = RenderFixes.scoreboardTop(rows, 9, screen);
                assertTrue(rowsTop >= top && rowsTop + (rows + 1) * 9 + 9 <= bottom);
            }
        }
    }
}
