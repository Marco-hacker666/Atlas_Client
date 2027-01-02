package atlas.ui.hud;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;

public class HudLayoutGameTest {
    private static final HudLayout.Mover AT_DEFAULT = new HudLayout.Mover() {
        @Override
        public int[] moveBy(int dx, int dy) {
            return new int[]{dx, dy};
        }

        @Override
        public boolean atDefault() {
            return true;
        }
    };

    @Test
    public void theChatIsInTheEditorWhereItShows() {
        HudLayout.Element chat = HudLayout.game("Test.chat", "Chat", 0, 300, 328, 98, 4, -6, AT_DEFAULT, 640, 400);
        assertSame(AT_DEFAULT, chat.mover);
        assertEquals(4, chat.x, 0);
        assertEquals(294, chat.y, 0);
        assertSame(chat, HudLayout.visible().get(0));
    }

    @Test
    public void theChatLiesUnderTheModulesSoTheyCanStillBeGrabbed() {
        HudLayout.Element module = HudLayout.game("Test.module", "Keys", 4, 300, 70, 86, 0, 0, AT_DEFAULT, 640, 400);
        module.under = false;
        HudLayout.Element first = HudLayout.game("Test.under1", "Chat", 0, 300, 328, 98, 0, 0, AT_DEFAULT, 640, 400);
        HudLayout.Element second = HudLayout.game("Test.under2", "Scoreboard", 0, 0, 9, 9, 0, 0, AT_DEFAULT, 640, 400);
        List<HudLayout.Element> shown = HudLayout.visible();
        assertEquals(shown.indexOf(first) + 1, shown.indexOf(second));
        assertSame(module, shown.get(shown.size() - 1));
    }

    @Test
    public void whatHangsOverAnEdgeIsBroughtIn() {
        assertEquals(0, HudLayout.inside(-40, 150, 640), 0);
        assertEquals(490, HudLayout.inside(600, 150, 640), 0);
        assertEquals(200, HudLayout.inside(200, 150, 640), 0);
        assertEquals(0, HudLayout.inside(20, 700, 640), 0);
    }
}
