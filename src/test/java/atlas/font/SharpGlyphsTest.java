package atlas.font;

import org.junit.Test;

import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.InputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class SharpGlyphsTest {
    private static final int COUNT = 256;

    private static Font font(float size) throws Exception {
        try (InputStream in = SharpGlyphsTest.class.getResourceAsStream("/assets/atlas/font/product_sans_medium.ttf")) {
            return Font.createFont(Font.TRUETYPE_FONT, in).deriveFont(size);
        }
    }

    private static final class Cells {
        final int[] widths = new int[COUNT];
        final int[] heights = new int[COUNT];
        int ascent;
    }

    /** The cells as CFont measures them. */
    private static Cells cells(Font font) {
        BufferedImage image = new BufferedImage(8, 8, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setFont(font);
        FontMetrics metrics = g.getFontMetrics();
        Cells cells = new Cells();
        for (int i = 0; i < COUNT; i++) {
            cells.widths[i] = metrics.getStringBounds(String.valueOf((char) i), g).getBounds().width + 8;
            cells.heights[i] = metrics.getStringBounds(String.valueOf((char) i), g).getBounds().height;
        }
        cells.ascent = metrics.getAscent();
        g.dispose();
        return cells;
    }

    private static SharpGlyphs.Sheet sheet(float scale) throws Exception {
        Font font = font(19.0F);
        Cells cells = cells(font);
        return SharpGlyphs.make(font, true, cells.widths, cells.heights, cells.ascent, scale);
    }

    private static int alpha(SharpGlyphs.Sheet sheet, int x, int y) {
        return sheet.data.get(y * sheet.width + x) >>> 24;
    }

    @Test
    public void everyLetterKeepsTheShapeOfItsCell() throws Exception {
        Cells cells = cells(font(19.0F));
        for (float scale : new float[]{1.25F, 1.5F, 2.0F, 2.5F, 3.0F, 4.0F}) {
            SharpGlyphs.Sheet sheet = sheet(scale);
            assertNotNull(sheet);
            for (int c = 0; c < COUNT; c++) {
                assertEquals(cells.widths[c], sheet.ws[c] / scale, 1.0F);
                assertEquals(cells.heights[c], sheet.hs[c] / scale, 1.0F);
                assertTrue(sheet.xs[c] + sheet.ws[c] <= sheet.width);
                assertTrue(sheet.ys[c] + sheet.hs[c] <= sheet.height);
            }
        }
    }

    @Test
    public void lettersStandWhereTheSmallOnesDo() throws Exception {
        float[] small = box(sheet(1.0F), 'H', 1.0F);
        float[] large = box(sheet(3.0F), 'H', 3.0F);
        for (int i = 0; i < 4; i++) {
            assertEquals("edge " + i, small[i], large[i], 0.8F);
        }
    }

    private static float[] box(SharpGlyphs.Sheet sheet, char c, float scale) {
        int left = Integer.MAX_VALUE;
        int top = Integer.MAX_VALUE;
        int right = -1;
        int bottom = -1;
        for (int y = 0; y < sheet.hs[c]; y++) {
            for (int x = 0; x < sheet.ws[c]; x++) {
                if (alpha(sheet, sheet.xs[c] + x, sheet.ys[c] + y) > 127) {
                    left = Math.min(left, x);
                    right = Math.max(right, x + 1);
                    top = Math.min(top, y);
                    bottom = Math.max(bottom, y + 1);
                }
            }
        }
        return new float[]{left / scale, top / scale, right / scale, bottom / scale};
    }

    /** The point of it all: an edge is as thin at three times the size as it is at one. */
    @Test
    public void largeLettersHaveThinEdges() throws Exception {
        SharpGlyphs.Sheet sheet = sheet(3.0F);
        int grey = 0;
        int solid = 0;
        for (char c : "HEILT".toCharArray()) {
            for (int y = 0; y < sheet.hs[c]; y++) {
                for (int x = 0; x < sheet.ws[c]; x++) {
                    int a = alpha(sheet, sheet.xs[c] + x, sheet.ys[c] + y);
                    grey += a > 20 && a < 235 ? 1 : 0;
                    solid += a >= 235 ? 1 : 0;
                }
            }
        }
        assertTrue("grey " + grey + " solid " + solid, grey * 2 < solid);
    }

    @Test
    public void nothingAroundTheLettersIsDark() throws Exception {
        SharpGlyphs.Sheet sheet = sheet(2.0F);
        for (int i = 0; i < sheet.data.limit(); i++) {
            assertEquals(0xFFFFFF, sheet.data.get(i) & 0xFFFFFF);
        }
    }

    @Test
    public void stepsCoverWhatIsNeeded() {
        assertEquals(1.0F, TextDensity.step(0.5F, 8.0F), 0.0F);
        assertEquals(1.0F, TextDensity.step(1.0F, 8.0F), 0.0F);
        assertEquals(1.0F, TextDensity.step(Float.NaN, 8.0F), 0.0F);
        assertEquals(1.5F, TextDensity.step(1.5F, 8.0F), 0.0F);
        assertEquals(2.5F, TextDensity.step(2.25F, 8.0F), 0.0F);
        assertEquals(8.0F, TextDensity.step(20.0F, 8.0F), 0.0F);
        assertEquals(4.0F, TextDensity.step(6.0F, 4.5F), 0.0F);
        for (float needed = 1.03F; needed < 8.0F; needed += 0.01F) {
            assertTrue(TextDensity.step(needed, 8.0F) >= needed * 0.98F);
        }
    }

    @Test
    public void aScaleInsideAScaleMultiplies() {
        float outer = TextDensity.enter(1.5F);
        float inner = TextDensity.enter(2.0F);
        assertEquals(3.0F, TextDensity.scale(), 0.0001F);
        TextDensity.leave(inner);
        assertEquals(1.5F, TextDensity.scale(), 0.0001F);
        TextDensity.leave(outer);
        assertEquals(1.0F, TextDensity.scale(), 0.0001F);
    }
}
