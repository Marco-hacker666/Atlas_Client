package atlas.module.modules;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

final class FreshStack {
    static final int FRESH_TICKS = 1;
    private static final int FORGET_TICKS = 20;

    private final Map<String, Integer> placed = new HashMap<String, Integer>();

    private static String key(int x, int y, int z) {
        return x + "," + y + "," + z;
    }

    void placed(int x, int y, int z, int tick) {
        for (Iterator<Integer> it = this.placed.values().iterator(); it.hasNext(); ) {
            if (tick - it.next() > FORGET_TICKS) {
                it.remove();
            }
        }
        this.placed.put(key(x, y, z), tick);
    }

    void clear() {
        this.placed.clear();
    }

    boolean refused(int x, int y, int z, int tick, double px, double feet, double pz, double mx, double my, double mz, double half,
                    int steps) {
        Integer below = this.placed.get(key(x, y - 1, z));
        if (below == null || tick - below > FRESH_TICKS) {
            return false;
        }
        double top = y + 1.0;
        if (feet < top - 0.05) {
            return false;
        }
        for (int step = 0; step < steps; step++) {
            double next = feet + my;
            if (next < top - 0.02) {
                return over(px, x, half) && over(pz, z, half) || over(px + mx, x, half) && over(pz + mz, z, half);
            }
            feet = next;
            px += mx;
            pz += mz;
            my = (my - 0.08) * 0.98;
        }
        return false;
    }

    private static boolean over(double at, int cell, double half) {
        return at + half > cell && at - half < cell + 1.0;
    }
}
