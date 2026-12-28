package atlas.util;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

public final class PushStore<T> {
    public enum Kind { PUSH, EMPTY, SPOILED }

    static final long PAIR_MS = 60L;

    static final long LEAD_MS = 10L;

    private static final class Entry<T> {
        final T item;

        final Kind kind;
        final long at;

        final boolean joined;
        double x, y, z;

        Entry(T item, Kind kind, long at, boolean joined) {
            this.item = item;
            this.kind = kind;
            this.at = at;
            this.joined = joined;
        }
    }

    private final ArrayDeque<Entry<T>> entries = new ArrayDeque<Entry<T>>();
    private int pushes;
    private double lastAcross;
    private long blastAt = Long.MIN_VALUE / 2;
    private long pairedWith;

    public synchronized Kind kindOf(double x, double y, double z) {
        double across = Math.hypot(x, z);
        if (this.pushes > 0 && Math.abs(y) < 0.01 && across > 0.01 && across < this.lastAcross * 0.75) {
            return Kind.SPOILED;
        }
        return y > 0.08 || across > 0.15 ? Kind.PUSH : Kind.EMPTY;
    }

    public synchronized Kind velocity(T item, double x, double y, double z, long now) {
        boolean joined = !this.entries.isEmpty() && now - this.blastAt <= PAIR_MS;
        this.blastAt = Long.MIN_VALUE / 2;
        Kind kind = joined ? Kind.PUSH : this.kindOf(x, y, z);
        if (kind == Kind.PUSH) {
            this.lastAcross = Math.hypot(x, z);
        }
        Entry<T> made = new Entry<T>(item, kind, now, joined);
        made.x = x;
        made.y = y;
        made.z = z;
        if (joined) {
            for (Entry<T> before : this.entries) {
                if (before.kind == Kind.PUSH && !before.joined && before.at == this.pairedWith) {
                    before.x = x;
                    before.y = y;
                    before.z = z;
                }
            }
        }
        this.put(made);
        return kind;
    }

    public synchronized void blast(T item, double x, double y, double z, long now) {
        this.lastAcross = Math.hypot(x, z);
        this.blastAt = this.pairedWith = now;
        Entry<T> made = new Entry<T>(item, Kind.PUSH, now, false);
        made.x = x;
        made.y = y;
        made.z = z;
        this.put(made);
    }

    public synchronized void behind(T item, long now) {
        this.entries.addLast(new Entry<T>(item, null, now, false));
    }

    private void put(Entry<T> entry) {
        this.entries.addLast(entry);
        if (entry.kind == Kind.PUSH && !entry.joined) {
            this.pushes++;
        }
    }

    /**
     * The next push as {@link #next()}, but behind the last one only as much as belongs to it: up to the first
     * confirmation after it. The rest stays, and with it the server's idea of how late the player is.
     */
    public synchronized List<T> next(java.util.function.Predicate<T> confirms) {
        if (this.pushes != 1) {
            return this.next();
        }
        List<T> out = new ArrayList<T>();
        long pushedAt = Long.MIN_VALUE;
        while (!this.entries.isEmpty()) {
            Entry<T> entry = this.entries.peekFirst();
            if (pushedAt != Long.MIN_VALUE && entry.kind != null && !entry.joined) {
                break;
            }
            this.entries.pollFirst();
            out.add(entry.item);
            if (entry.kind == Kind.PUSH && !entry.joined) {
                this.pushes--;
                pushedAt = entry.at;
            } else if (pushedAt != Long.MIN_VALUE && entry.kind == null && entry.at - pushedAt > PAIR_MS && confirms.test(entry.item)) {
                break;
            }
        }
        return out;
    }

    public synchronized List<T> next() {
        List<T> out = new ArrayList<T>();
        boolean taken = false;
        Entry<T> last = null;
        while (!this.entries.isEmpty()) {
            Entry<T> entry = this.entries.peekFirst();
            if (taken && entry.kind != null && !entry.joined) {
                if (last.kind == null && entry.at - last.at <= LEAD_MS) {
                    out.remove(out.size() - 1);
                    this.entries.addFirst(last);
                }
                break;
            }
            last = entry;
            this.entries.pollFirst();
            if (entry.kind == Kind.PUSH && !entry.joined) {
                this.pushes--;
                taken = true;
            }
            out.add(entry.item);
        }
        return out;
    }

    public synchronized List<T> all() {
        List<T> out = new ArrayList<T>();
        for (Entry<T> entry : this.entries) {
            out.add(entry.item);
        }
        this.clear();
        return out;
    }

    public synchronized void clear() {
        this.entries.clear();
        this.pushes = 0;
        this.blastAt = Long.MIN_VALUE / 2;
    }

    public synchronized int velocities() {
        int n = 0;
        for (Entry<T> entry : this.entries) {
            n += entry.kind != null && !entry.joined ? 1 : 0;
        }
        return n;
    }

    public synchronized int pushes() {
        return this.pushes;
    }

    /** Arrival and motion of every push that is kept, oldest first. */
    public synchronized List<double[]> list() {
        List<double[]> out = new ArrayList<double[]>();
        for (Entry<T> entry : this.entries) {
            if (entry.kind == Kind.PUSH && !entry.joined) {
                out.add(new double[]{entry.at, entry.x, entry.y, entry.z});
            }
        }
        return out;
    }

    public synchronized int size() {
        return this.entries.size();
    }

    public synchronized boolean isEmpty() {
        return this.entries.isEmpty();
    }

    public synchronized long oldest() {
        return this.entries.isEmpty() ? 0L : this.entries.peekFirst().at;
    }

    public static boolean due(double y, double motionY, double startY) {
        return motionY < 0.0 && y + motionY < startY;
    }
}
