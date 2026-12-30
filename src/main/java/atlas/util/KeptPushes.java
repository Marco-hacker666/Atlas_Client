package atlas.util;

import java.util.ArrayList;
import java.util.List;

public final class KeptPushes {
    public static final class Push {
        public final double x;
        public final double y;
        public final double z;
        public final boolean sets;
        private Integer question;

        Push(double x, double y, double z, boolean sets) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.sets = sets;
        }

        public Integer question() {
            return this.question;
        }

        public double[] on(double motionX, double motionY, double motionZ) {
            return this.sets ? new double[]{this.x, this.y, this.z} : new double[]{motionX + this.x, motionY + this.y, motionZ + this.z};
        }
    }

    private final List<Push> pushes = new ArrayList<Push>();

    public synchronized void add(double x, double y, double z, boolean sets) {
        int last = this.pushes.size() - 1;
        Push before = last < 0 ? null : this.pushes.get(last);
        if (before == null || before.question != null) {
            this.pushes.add(new Push(x, y, z, sets));
        } else {
            this.pushes.set(last, sets ? new Push(x, y, z, true) : new Push(before.x + x, before.y + y, before.z + z, before.sets));
        }
    }

    public synchronized void asked(int question) {
        for (int i = this.pushes.size() - 1; i >= 0 && this.pushes.get(i).question == null; i--) {
            this.pushes.get(i).question = question;
        }
    }

    public synchronized boolean isEmpty() {
        return this.pushes.isEmpty();
    }

    public synchronized int size() {
        return this.pushes.size();
    }

    public synchronized Push next(boolean onlyTheLast) {
        if (this.pushes.isEmpty()) {
            return null;
        }
        if (!onlyTheLast) {
            return this.pushes.remove(0);
        }
        Push last = this.pushes.get(this.pushes.size() - 1);
        this.pushes.clear();
        return last;
    }

    public synchronized Push peek(boolean onlyTheLast) {
        return this.pushes.isEmpty() ? null : this.pushes.get(onlyTheLast ? this.pushes.size() - 1 : 0);
    }

    public synchronized PendingPush rest() {
        PendingPush rest = new PendingPush();
        for (Push push : this.pushes) {
            if (push.sets) {
                rest.set(push.x, push.y, push.z);
            } else {
                rest.add(push.x, push.y, push.z);
            }
        }
        return rest;
    }

    public synchronized void clear() {
        this.pushes.clear();
    }
}
