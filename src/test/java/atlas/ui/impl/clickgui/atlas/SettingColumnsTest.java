package atlas.ui.impl.clickgui.atlas;

import atlas.property.Property;
import atlas.property.properties.BooleanProperty;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

public class SettingColumnsTest {
    private static List<Property<?>> settings(String... groups) {
        List<Property<?>> out = new ArrayList<Property<?>>();
        for (int i = 0; i < groups.length; i++) {
            BooleanProperty property = new BooleanProperty("s" + i, false);
            property.setGroup(groups[i]);
            out.add(property);
        }
        return out;
    }

    @Test
    public void columnsStayInOrderAndTheTallestIsAsShortAsItCanBe() {
        assertEquals(Arrays.asList(0, 2), SettingColumns.split(new int[]{40, 40, 40, 40}, 2));
        assertEquals(Arrays.asList(0, 1), SettingColumns.split(new int[]{90, 30, 30, 30}, 3));
        assertEquals(Arrays.asList(0, 2, 3), SettingColumns.split(new int[]{30, 30, 50, 40}, 3));
        assertEquals(Arrays.asList(0, 1), SettingColumns.split(new int[]{100, 10, 10}, 2));
    }

    @Test
    public void neverMoreColumnsThanThereArePieces() {
        assertEquals(Arrays.asList(0), SettingColumns.split(new int[]{50}, 3));
        assertEquals(Arrays.asList(0, 1), SettingColumns.split(new int[]{20, 20}, 4));
    }

    @Test
    public void groupsAreKeptWholeWhenThereAreEnoughOfThem() {
        List<int[]> units = SettingColumns.units(settings("General", "General", "Timing", "Timing", "Render"), 2);
        assertEquals(3, units.size());
        assertArrayEquals(new int[]{0, 2}, units.get(0));
        assertArrayEquals(new int[]{2, 4}, units.get(1));
        assertArrayEquals(new int[]{4, 5}, units.get(2));
    }

    @Test
    public void tooFewGroupsSplitSettingBySetting() {
        List<int[]> units = SettingColumns.units(settings(null, null, null), 2);
        assertEquals(3, units.size());
        assertArrayEquals(new int[]{1, 2}, units.get(1));
    }
}
