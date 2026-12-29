package atlas.util;

import java.util.ArrayDeque;
import java.util.Iterator;

public final class PutBack {
    public static final double FAR = 12.0;

    public static final int EVERY = 9;

    private static final double SAME = 0.01;

    private static final double SINKS = -0.03125;
    private static final int FLOATS = 80;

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

    public void next() {
        this.tick++;
    }

    public boolean due() {
        return this.tick % EVERY == 1;
    }

    public boolean silent() {
        int at = this.tick % EVERY;
        return this.tick > 1 && (at == 0 || at == 2);
    }

    public synchronized void sent(double x, double y, double z) {
        this.waiting.add(new Place(x, y, z));
    }

    public synchronized boolean expected(double x, double y, double z) {
        for (Iterator<Place> places = this.waiting.iterator(); places.hasNext(); ) {
            Place place = places.next();
            if (Math.abs(place.x - x) < SAME && Math.abs(place.y - y) < SAME && Math.abs(place.z - z) < SAME) {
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

    public void went(double up, boolean near) {
        this.floated = near ? 0 : up >= SINKS ? this.floated + 1 : this.floated;
    }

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
