package atlas.ui.hud;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class HudAnchorsTest {
    @Test
    public void elementsHangFromTheNearestThird() {
        assertEquals(0, HudAnchors.third(10, 100, 960));
        assertEquals(1, HudAnchors.third(430, 100, 960));
        assertEquals(2, HudAnchors.third(850, 100, 960));
    }

    @Test
    public void aRightAnchoredElementStaysAtTheRightEdge() {
        float offset = HudAnchors.pointOf(2, 850, 100) - HudAnchors.anchorAt(2, 960);
        assertEquals(-10.0F, offset, 1e-4F);
        assertEquals(1170.0F, HudAnchors.startFor(2, offset, 100, 1280), 1e-4F);
    }

    @Test
    public void aCentredElementStaysCentred() {
        float offset = HudAnchors.pointOf(1, 430, 100) - HudAnchors.anchorAt(1, 960);
        assertEquals(590.0F, HudAnchors.startFor(1, offset, 100, 1280), 1e-4F);
    }

    @Test
    public void neverPushedOffScreen() {
        assertEquals(0.0F, HudAnchors.startFor(0, -50, 100, 640), 1e-4F);
        assertEquals(540.0F, HudAnchors.startFor(0, 900, 100, 640), 1e-4F);
    }

    private static HudLayout.Element chat(final int[] offset) {
        HudLayout.Element e = new HudLayout.Element("Test.chat");
        e.width = 329;
        e.height = 98;
        e.mover = new HudLayout.Mover() {
            @Override
            public int[] moveBy(int dx, int dy) {
                offset[0] += dx;
                offset[1] += dy;
                return new int[]{dx, dy};
            }

            @Override
            public boolean atDefault() {
                return offset[0] == 0 && offset[1] == 0;
            }
        };
        return e;
    }

    private static void at(HudLayout.Element e, int[] offset, int screenH) {
        e.x = offset[0];
        e.y = screenH - 24 - 98 + offset[1];
    }

    @Test
    public void aSmallerScreenThatPushesTheChatHomeDoesNotLoseItsPlace() {
        int[] offset = {50, 0};
        HudLayout.Element e = chat(offset);
        HudAnchors.Anchor anchor = new HudAnchors.Anchor();
        at(e, offset, 400);
        HudAnchors.place(anchor, e, 640, 400);
        HudAnchors.follow(anchor, e, 540, 400);
        assertTrue(e.mover.atDefault());
        at(e, offset, 400);
        assertTrue(HudAnchors.heldByResize(anchor, e, 540, 400));
        assertTrue(HudAnchors.heldByResize(anchor, e, 640, 400));
        HudAnchors.follow(anchor, e, 640, 400);
        assertEquals(50, offset[0]);
        assertEquals(0, offset[1]);
    }

    @Test
    public void draggedHomeTheChatIsNoLongerHeld() {
        int[] offset = {50, 0};
        HudLayout.Element e = chat(offset);
        HudAnchors.Anchor anchor = new HudAnchors.Anchor();
        at(e, offset, 400);
        HudAnchors.place(anchor, e, 640, 400);
        offset[0] = 0;
        at(e, offset, 400);
        assertFalse(HudAnchors.heldByResize(anchor, e, 640, 400));
        assertFalse(HudAnchors.heldByResize(null, e, 640, 400));
    }
}
