package atlas.ui.impl.clickgui.atlas;

import atlas.property.Property;

import java.util.ArrayList;
import java.util.List;

final class SettingColumns {
    private SettingColumns() {
    }

    static List<int[]> units(List<Property<?>> properties, int columns) {
        List<int[]> groups = new ArrayList<int[]>();
        int start = 0;
        for (int i = 1; i < properties.size(); i++) {
            if (headingBefore(properties, i) != null) {
                groups.add(new int[]{start, i});
                start = i;
            }
        }
        groups.add(new int[]{start, properties.size()});
        if (groups.size() >= columns) {
            return groups;
        }
        List<int[]> single = new ArrayList<int[]>();
        for (int i = 0; i < properties.size(); i++) {
            single.add(new int[]{i, i + 1});
        }
        return single;
    }

    static List<Integer> split(int[] heights, int columns) {
        int low = 0;
        int high = 0;
        for (int height : heights) {
            low = Math.max(low, height);
            high += height;
        }
        while (low < high) {
            int middle = (low + high) >>> 1;
            if (columnsNeeded(heights, middle) <= columns) {
                high = middle;
            } else {
                low = middle + 1;
            }
        }
        List<Integer> starts = new ArrayList<Integer>();
        starts.add(Integer.valueOf(0));
        int filled = 0;
        for (int i = 0; i < heights.length; i++) {
            if (filled > 0 && filled + heights[i] > low) {
                starts.add(Integer.valueOf(i));
                filled = 0;
            }
            filled += heights[i];
        }
        return starts;
    }

    private static int columnsNeeded(int[] heights, int limit) {
        int needed = 1;
        int filled = 0;
        for (int height : heights) {
            if (filled > 0 && filled + height > limit) {
                needed++;
                filled = 0;
            }
            filled += height;
        }
        return needed;
    }

    static String headingBefore(List<Property<?>> properties, int index) {
        String group = properties.get(index).getGroup();
        if (group == null) {
            return null;
        }
        String previous = index == 0 ? null : properties.get(index - 1).getGroup();
        if (group.equals(previous)) {
            return null;
        }
        if (index == 0) {
            boolean other = false;
            for (Property<?> property : properties) {
                if (!group.equals(property.getGroup())) {
                    other = true;
                    break;
                }
            }
            if (!other) {
                return null;
            }
        }
        return group;
    }
}
