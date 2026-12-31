package atlas.util;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.function.LongSupplier;

public final class LateArrivals<T> {
    private static final class Entry<T> {
        final T item;
        final long at;
        final boolean mark;

        Entry(T item, long at, boolean mark) {
            this.item = item;
            this.at = at;
            this.mark = mark;
        }
    }

    private final ArrayDeque<Entry<T>> line = new ArrayDeque<Entry<T>>();
    private final LongSupplier clock;
    private boolean withMark;

    public LateArrivals(LongSupplier clock) {
        this.clock = clock;
    }

    public synchronized void add(T item, boolean mark) {
        this.line.add(new Entry<T>(item, this.clock.getAsLong(), mark));
    }

    public synchronized void round() {
        this.withMark = false;
    }

    public synchronized T next(long delay) {
        Entry<T> first = this.line.peek();
        if (first == null) {
            return null;
        }
        boolean due = this.clock.getAsLong() - first.at >= delay;
        if (!due && (first.mark || !this.withMark)) {
            return null;
        }
        if (first.mark) {
            this.withMark = true;
        }
        return this.line.poll().item;
    }

    public synchronized T take() {
        Entry<T> first = this.line.poll();
        return first == null ? null : first.item;
    }

    public synchronized List<T> all() {
        List<T> all = new ArrayList<T>(this.line.size());
        for (Entry<T> one : this.line) {
            all.add(one.item);
        }
        return all;
    }

    public synchronized int olderThan(long ms) {
        long now = this.clock.getAsLong();
        int count = 0;
        for (Entry<T> one : this.line) {
            if (now - one.at < ms) {
                break;
            }
            count++;
        }
        return count;
    }

    public synchronized int size() {
        return this.line.size();
    }

    public synchronized long oldest() {
        Entry<T> first = this.line.peek();
        return first == null ? 0L : first.at;
    }

    public synchronized void clear() {
        this.line.clear();
        this.withMark = false;
    }
}
