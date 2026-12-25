package atlas.ui.look;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class HudRoomTest {
    private static HudRoom.Part part(String id, float x, float y, float w, float h) {
        HudRoom.Part p = new HudRoom.Part(id);
        p.l = x;
        p.t = y;
        p.r = x + w;
        p.b = y + h;
        return p;
    }

    private static float[] box(HudRoom.Part p) {
        return new float[]{p.l + p.toX, p.t + p.toY, p.r + p.toX, p.b + p.toY};
    }

    private static boolean cover(float[] a, float[] b) {
        return a[0] < b[2] && a[2] > b[0] && a[1] < b[3] && a[3] > b[1];
    }

    @Test
    public void aPartWithRoomStaysWhereItWasPut() {
        assertNull(HudRoom.place(100, 50, 80, 20, 0, 0, new ArrayList<float[]>(), 960, 540));
    }

    @Test
    public void partsThatOnlyTouchStay() {
        List<float[]> taken = new ArrayList<float[]>();
        taken.add(new float[]{0, 0, 100, 20});
        assertNull(HudRoom.place(0, 20, 100, 20, 0, 0, taken, 960, 540));
    }

    @Test
    public void aCoveredPartGoesUnderWhatHangsAtTheSameEdge() {
        HudRoom.Part mark = part("WaterMark", 4, 4, 120, 24), list = part("HUD.list", 8, 8, 90, 200);
        HudRoom.settle(Arrays.asList(list, mark), new ArrayList<float[]>(), 960, 540, true);
        assertEquals(0, mark.toX + mark.toY, 0);
        assertEquals(0, list.toX, 0);
        assertEquals(4 + 24 + HudRoom.GAP - 8, list.toY, 0.01F);
    }

    @Test
    public void whatThePlayerPlacedStaysAndTheDefaultMakesWay() {
        HudRoom.Part mark = part("WaterMark", 4, 4, 120, 24), radar = part("Radar", 0, 0, 100, 100);
        radar.own = true;
        HudRoom.settle(Arrays.asList(mark, radar), new ArrayList<float[]>(), 960, 540, true);
        assertEquals(0, radar.toX + radar.toY, 0);
        assertFalse(cover(box(mark), box(radar)));
    }

    @Test
    public void whatComesAndGoesMovesNobody() {
        HudRoom.Part keys = part("KeyStrokes", 400, 200, 70, 82), target = part("TargetHUD", 420, 220, 170, 50);
        target.own = true;
        HudRoom.settle(Arrays.asList(target, keys), new ArrayList<float[]>(), 960, 540, true);
        assertEquals(0, keys.toX + keys.toY, 0);
        assertFalse(cover(box(keys), box(target)));
    }

    @Test
    public void switchedOffEverythingIsWhereItsSettingsSay() {
        HudRoom.Part a = part("Radar", 0, 0, 100, 100), b = part("WaterMark", 0, 0, 100, 20);
        b.toX = 50;
        HudRoom.settle(Arrays.asList(a, b), new ArrayList<float[]>(), 960, 540, false);
        assertEquals(0, a.toX + a.toY + b.toX + b.toY, 0);
    }

    @Test
    public void nothingCoversAnythingWhereverThePartsWerePut() {
        Random r = new Random(20261225);
        for (int round = 0; round < 400; round++) {
            float sw = 640 + r.nextInt(1100), sh = 360 + r.nextInt(400);
            List<float[]> fixtures = new ArrayList<float[]>();
            fixtures.add(new float[]{sw / 2 - 91, sh - 60, sw / 2 + 91, sh});
            List<HudRoom.Part> parts = new ArrayList<HudRoom.Part>();
            for (int i = 0; i < 9; i++) {
                float w = 30 + r.nextInt(110), h = 12 + r.nextInt(70);
                HudRoom.Part p = part(i == 0 ? "HUD.list" : i == 1 ? "TargetHUD" : "part" + i, r.nextInt((int) sw) - 20, r.nextInt((int) sh) - 20, w, h);
                p.own = r.nextBoolean();
                parts.add(p);
            }
            HudRoom.settle(parts, fixtures, sw, sh, true);
            for (int i = 0; i < parts.size(); i++) {
                float[] a = box(parts.get(i));
                assertTrue("on the screen", a[0] >= -1 && a[1] >= -1 && a[2] <= sw + 1 && a[3] <= sh + 1);
                assertFalse("clear of the hot bar", cover(a, fixtures.get(0)));
                for (int j = i + 1; j < parts.size(); j++) {
                    assertFalse("round " + round + ", " + i + " and " + j, cover(a, box(parts.get(j))));
                }
            }
        }
    }

    @Test
    public void thePlacesHoldStillWhenNothingChanges() {
        HudRoom.Part a = part("KeyStrokes", 10, 10, 70, 80), b = part("Radar", 20, 30, 100, 100), c = part("Statistics", 30, 50, 130, 55);
        List<HudRoom.Part> parts = Arrays.asList(a, b, c);
        HudRoom.settle(parts, new ArrayList<float[]>(), 960, 540, true);
        float[] was = {b.toX, b.toY, c.toX, c.toY};
        HudRoom.settle(parts, new ArrayList<float[]>(), 960, 540, true);
        assertEquals(was[0], b.toX, 0);
        assertEquals(was[1], b.toY, 0);
        assertEquals(was[2], c.toX, 0);
        assertEquals(was[3], c.toY, 0);
    }
}
