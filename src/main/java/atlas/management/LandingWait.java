package atlas.management;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

final class LandingWait {
    static final int SETTLED_TICKS = 3;
    private static final int FORGET_TICKS = 20;

    static final class Cell {
        final int x;
        final int y;
        final int z;

        Cell(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Cell && ((Cell) other).x == this.x && ((Cell) other).y == this.y && ((Cell) other).z == this.z;
        }

        @Override
        public int hashCode() {
            return (this.x * 31 + this.y) * 31 + this.z;
        }
    }

    private static final class Placed {
        final Cell on;
        final int tick;

        Placed(Cell on, int tick) {
            this.on = on;
            this.tick = tick;
        }
    }

    private final Map<Cell, Placed> placed = new HashMap<Cell, Placed>();

    void clear() {
        this.placed.clear();
    }

    void placed(Cell cell, Cell on, int tick) {
        for (Iterator<Placed> it = this.placed.values().iterator(); it.hasNext(); ) {
            if (tick - it.next().tick > FORGET_TICKS) {
                it.remove();
            }
        }
        this.placed.put(cell, new Placed(on, tick));
    }

    int ticks(List<Cell> under, int tick) {
        int least = under.isEmpty() ? 0 : Integer.MAX_VALUE;
        for (Cell cell : under) {
            least = Math.min(least, this.ticks(cell, tick));
        }
        return least;
    }

    private int ticks(Cell cell, int tick) {
        Placed block = this.placed.get(cell);
        if (block == null) {
            return 0;
        }
        Placed holding = this.placed.get(block.on);
        return holding == null ? 0 : Math.max(0, SETTLED_TICKS - (tick - holding.tick));
    }
}
