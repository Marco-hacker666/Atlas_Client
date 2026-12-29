package atlas.util;

import java.util.ArrayDeque;
import java.util.Iterator;

/**
 * The server itself puts a player back who moves more than ten blocks in one step, and takes the next place within half a block for his
 * answer. This says when such a step is due, keeps the places the server will answer with, and counts what it throws out for floating.
 */
public final class PutBack {
    /** The server subtracts how fast he falls by its own count, which is 3.9 at most, before it compares with ten. */
    public static final double FAR = 12.0;
    /** Ticks from one step to the next. */
    public static final int EVERY = 9;
    /** The same place, but for what is lost on the way. */
    private static final double SAME = 0.01;
    /** The server throws out after eighty steps in the air that do not go down by this much. */
    private static final double SINKS = -0.03125;
    private static final int FLOATS = 80;
    /** From here on he sinks a little in most steps and goes up again in one of them. */
    private static final int CAREFUL = 45;
    private static final int LAST = 74;
    private static final double SLOWLY = -0.0375;

    public static final class Place {
        public final double x;
        public final double y;
        public final double z;

        public Place(double x, double y, double z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    private final ArrayDeque<Place> waiting = new ArrayDeque<Place>();
    private int tick;
    private int floated;

    public synchronized void begin() {
        this.waiting.clear();
        this.tick = 0;
        this.floated = 0;
    }

    /** The next tick of the flight. */
    public void next() {
        this.tick++;
    }

    /** In this tick the far step goes out first. */
    public boolean due() {
        return this.tick % EVERY == 1;
    }

    /** The step has three packets in one tick, so nothing is sent in the one before it and the one after it. */
    public boolean silent() {
        int at = this.tick % EVERY;
        return this.tick > 1 && (at == 0 || at == 2);
    }

    public synchronized void sent(double x, double y, double z) {
        this.waiting.add(new Place(x, y, z));
    }

    /** @return whether this is the answer to one of the steps, which has been answered already */
    public synchronized boolean expected(double x, double y, double z) {
        for (Iterator<Place> places = this.waiting.iterator(); places.hasNext(); ) {
            Place place = places.next();
            if (Math.abs(place.x - x) < SAME && Math.abs(place.y - y) < SAME && Math.abs(place.z - z) < SAME) {
                // the ones before it will not come any more
                while (this.waiting.peek() != place) {
                    this.waiting.poll();
                }
                this.waiting.poll();
                return true;
            }
        }
        return false;
    }

    public synchronized int open() {
        return this.waiting.size();
    }

    public synchronized void forget() {
        this.waiting.clear();
    }

    /** A step has been counted by the server. @param near something is beside or below him */
    public void went(double up, boolean near) {
        this.floated = near ? 0 : up >= SINKS ? this.floated + 1 : this.floated;
    }

    /** How fast up so that he is not thrown out. @param wanted what he asks for, 0 = level */
    public double up(double wanted) {
        if (wanted < SINKS || this.floated < (wanted > 0.0 ? LAST : CAREFUL)) {
            return wanted;
        }
        if (this.floated >= LAST) {
            return SLOWLY;
        }
        return this.tick % EVERY == 4 ? -SLOWLY * (EVERY - 1) : SLOWLY;
    }

    public int floated() {
        return this.floated;
    }
}
