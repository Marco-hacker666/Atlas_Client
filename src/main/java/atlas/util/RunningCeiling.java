package atlas.util;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

public final class RunningCeiling {
    public interface World {
        boolean solid(int x, int y, int z);

        double[][] ahead(float yaw, int ticks, boolean jumpFirst);
    }

    public static final class Out {
        public float yaw, pitch;
        public float forward, strafe;
        public boolean sprint, jump;

        public int[] click;

        public int face;
        public double hitX, hitY, hitZ;

        public int start = -1;

        public boolean ready;
    }

    private static final class Plan {
        int[] cell;
        int postX, postZ, face, first, feet;
        double score;
    }

    static final int[][] STEP = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};
    private static final double DEG = 180.0 / Math.PI;

    public int starts;
    public int hops;
    public int plainJumps;
    public int placed;

    public final Map<String, Integer> lost = new HashMap<String, Integer>();
    public double maxTurn = 8;

    public boolean sway = true;

    public boolean firstPostLow = true;
    public int patience = 4;

    public boolean ghost;
    private static final int LIFE_ROOF = 14;
    private static final int LIFE_POST = 13;
    private static final int LIFE_NEXT = 7;
    private final Map<Long, Long> stands = new HashMap<Long, Long>();

    public int since;

    private final Random random = new Random();
    private long t;
    private double dir;
    private boolean begun;
    private Plan plan;
    private int k, wait;
    private int[] last;
    private double lineX, lineZ;
    private long lineAt = -1000;

    private World w;
    private double x;
    private double y;
    private double z;
    private boolean onGround;
    private int[] before;

    private double base;
    private Out out;

    public void pulledBack() {
        this.plan = null;
        lose("pull");
    }

    private static long key(int x, int y, int z) {
        return (x & 0x3FFFFFFL) << 38 | (z & 0x3FFFFFFL) << 12 | y & 0xFFFL;
    }

    private void lay(int[] cell, int life) {
        if (this.ghost) {
            this.stands.put(key(cell[0], cell[1], cell[2]), this.t + life);
        }
    }

    private boolean stands(int x, int y, int z, int steps) {
        if (!this.ghost) {
            return true;
        }
        Long until = this.stands.get(key(x, y, z));
        return until != null && until > this.t + steps;
    }

    public boolean isUp() {
        return this.plan != null || this.last != null;
    }

    private void lose(String why) {
        Integer n = this.lost.get(why);
        this.lost.put(why, n == null ? 1 : n + 1);
        this.last = null;
    }

    static double near(double a, double to) {
        return a + 360.0 * Math.round((to - a) / 360.0);
    }

    private static double in(double v, double cell) {
        return Math.min(0.97, Math.max(0.03, v - cell));
    }

    private static int floor(double v) {
        return (int) Math.floor(v);
    }

    static boolean hits(double px, double py, double pz, int cx, int cy, int cz) {
        return px + 0.3 > cx && px - 0.3 < cx + 1 && pz + 0.3 > cz && pz - 0.3 < cz + 1
                && py + 1.8 > cy + 1e-6 && py < cy + 1 - 1e-6;
    }

    private void keys(double towards, boolean sprint) {
        double r = (-towards - this.out.yaw) / DEG, f = Math.cos(r), s = -Math.sin(r);
        this.out.forward = f > 0.38 ? 1 : f < -0.38 ? -1 : 0;
        this.out.strafe = s > 0.38 ? 1 : s < -0.38 ? -1 : 0;
        this.out.sprint = sprint && this.out.forward > 0;
    }

    private void click(int bx, int by, int bz, int face, double cx, double cy, double cz) {
        int[] s = STEP[face];
        double hx = bx + (s[0] != 0 ? (s[0] > 0 ? 1 : 0) : cx);
        double hy = by + (s[1] != 0 ? (s[1] > 0 ? 1 : 0) : cy);
        double hz = bz + (s[2] != 0 ? (s[2] > 0 ? 1 : 0) : cz);
        double dx = hx - this.x, dy = hy - (this.y + 1.62), dz = hz - this.z;
        this.out.yaw = (float) near(-Math.atan2(dx, dz) * DEG, this.base);
        this.out.pitch = (float) (-Math.atan2(dy, Math.hypot(dx, dz)) * DEG);
        this.out.click = new int[]{bx, by, bz};
        this.out.face = face;
        this.out.hitX = hx;
        this.out.hitY = hy;
        this.out.hitZ = hz;
        this.placed++;
    }

    public void missed() {
        this.placed--;
        if (this.plan == null) {
            this.last = this.before;
            return;
        }
        if (this.k - this.plan.first == 3) {
            this.last = null;
            this.starts--;
        }
        this.plan.first++;
    }

    public Out tick(World world, double px, double py, double pz, boolean ground, boolean sprinting, float yawNow, double wanted, int blocks) {
        this.w = world;
        this.x = px;
        this.y = py;
        this.z = pz;
        this.onGround = ground;
        this.out = new Out();
        this.before = this.last;
        this.t++;
        if (!this.begun) {
            this.begun = true;
            this.dir = wanted;
            this.base = yawNow;
        }
        if (this.plan == null) {
            this.dir += Math.max(-this.maxTurn, Math.min(this.maxTurn, near(wanted, this.dir) - this.dir));
        }
        double swing = this.sway ? (this.t % 2 == 0 ? 1 : -1) * (5 + this.random.nextDouble() * 1.5) : 0;
        this.base = near(-this.dir, this.base);
        this.out.yaw = (float) near(-this.dir + swing, this.base);
        this.out.pitch = (float) (5 + (this.sway ? this.random.nextDouble() * 4 : 0));
        keys(this.dir, true);
        if (this.t - this.lineAt < 26) {
            this.out.yaw = (float) near(-this.dir - straighten() + swing, this.base);
        }
        if (this.plan != null && building()) {
            return this.out;
        }
        if (this.last != null && underCeiling(blocks)) {
            return this.out;
        }
        if (this.last == null && ground) {
            start(sprinting, blocks);
        }
        return this.out;
    }

    private boolean building() {
        Plan p = this.plan;
        this.k++;
        int i = this.k - p.first;
        if (i == -1 && this.ghost) {
            this.out.ready = true;
            this.out.sprint = false;
        }
        if (i > 1 && i < 4 && !this.onGround) {
            int[] cell = i < 3 ? new int[]{p.postX, p.feet + i, p.postZ} : p.cell;
            for (int c = 0; c < 4; c++) {
                if (hits(this.x + (c < 2 ? 0.02 : -0.02), this.y, this.z + (c % 2 == 0 ? 0.02 : -0.02), cell[0], cell[1], cell[2])) {
                    p.first++;
                    return true;
                }
            }
        }
        if (i >= 0 && i < 4) {
            double cx = in(this.x, p.postX) * 0.8 + 0.1, cz = in(this.z, p.postZ) * 0.8 + 0.1;
            if (i < 3) {
                click(p.postX, p.feet - 1 + i, p.postZ, 1, cx, 0, cz);
            } else {
                click(p.postX, p.feet + 2, p.postZ, p.face, cx, 0.4, cz);
                this.last = p.cell;
                this.starts++;
                this.since = 0;
                lay(p.cell, LIFE_ROOF);
                lay(new int[]{p.postX, p.feet + 2, p.postZ}, LIFE_POST);
            }
            this.out.start = i;
            keys(this.dir, !this.ghost || i > 1);
            return true;
        }
        if (i >= 4) {
            if (this.onGround) {
                this.plan = null;
                return false;
            }
            return true;
        }
        if (this.onGround && this.k > 1) {
            this.plan = null;
            lose("early");
            return false;
        }
        return true;
    }

    private boolean underCeiling(int blocks) {
        int[] c = this.last;
        int feet = c[1] - 2;
        if (!this.w.solid(c[0], c[1], c[2])) {
            lose("gone");
            return false;
        }
        if (this.onGround && Math.abs(this.y - feet) > 0.01) {
            lose("level");
            return false;
        }
        double ux = Math.sin(this.dir / DEG), uz = Math.cos(this.dir / DEG);
        boolean blocked = false;
        for (double m : new double[]{0.9, 1.6, 2.3}) {
            int bx = floor(this.x + ux * m), bz = floor(this.z + uz * m);
            blocked |= this.w.solid(bx, feet, bz) || this.w.solid(bx, feet + 1, bz);
        }
        boolean under = roof(c[1]);
        if (this.onGround && under && !blocked) {
            this.out.jump = true;
            this.hops++;
            return true;
        }
        double ex = this.x - c[0], ez = this.z - c[2];
        double[] over = {0, 0, -ez, ez - 1, -ex, ex - 1};
        int face = 2;
        for (int f = 3; f < 6; f++) {
            if (over[f] > over[face]) {
                face = f;
            }
        }
        if (!blocked && over[face] > 0.004 && over[face] < 2.5 && this.y + 1.8 <= c[1] + 1e-6) {
            int[] s = STEP[face];
            int[] next = {c[0] + s[0], c[1], c[2] + s[2]};
            if (this.w.solid(next[0], next[1], next[2])) {
                if (!stands(next[0], next[1], next[2], 3)) {
                    lose("old");
                    return false;
                }
                this.last = next;
                return true;
            }
            if (blocks < 1) {
                lose("empty");
                return false;
            }
            double off = this.sway ? (this.t % 2 == 0 ? 1 : -1) * (0.12 + this.random.nextDouble() * 0.08) : 0;
            click(c[0], c[1], c[2], face, in(this.x + off, c[0]), 0.15 + this.random.nextDouble() * 0.3, in(this.z + off, c[2]));
            this.last = next;
            this.since++;
            lay(next, LIFE_NEXT);
            keys(this.dir, false);
            return true;
        }
        if (this.onGround && !under) {
            lose(blocked ? "step" : "behind");
            return false;
        }
        return true;
    }

    private boolean roof(int level) {
        for (int i = 0; i < 4; i++) {
            int bx = floor(this.x + (i < 2 ? 0.3 : -0.3));
            int bz = floor(this.z + (i % 2 == 0 ? 0.3 : -0.3));
            if (this.w.solid(bx, level, bz) && (this.last == null || stands(bx, level, bz, 0))) {
                return true;
            }
        }
        return false;
    }

    private void start(boolean sprinting, int blocks) {
        if (roof(floor(this.y + 2.1))) {
            return;
        }
        Plan p = blocks > 5 && sprinting && this.out.sprint ? find() : null;
        this.wait++;
        if (p != null || blocks <= 5 || this.wait > this.patience) {
            this.out.jump = true;
            this.wait = 0;
            if (p != null) {
                this.plan = p;
                this.k = 0;
                this.lineX = this.x;
                this.lineZ = this.z;
                this.lineAt = this.t;
            } else {
                this.plainJumps++;
            }
        }
    }

    private Plan find() {
        double[][] path = this.w.ahead((float) -this.dir, 22, true);
        int land = -1;
        for (int i = 1; i < path.length && land < 0; i++) {
            if (path[i][3] != 0 && path[i - 1][3] == 0) {
                land = i;
            }
        }
        if (land < 7 || land > 20) {
            return null;
        }
        double[] e = path[land];
        int feet = (int) Math.round(e[1]);
        if (Math.abs(e[1] - feet) > 0.01) {
            return null;
        }
        for (int i = 0; i < land; i++) {
            if (path[i][4] != 0) {
                return null;
            }
        }
        double ux = Math.sin(this.dir / DEG), uz = Math.cos(this.dir / DEG);
        Plan best = null;
        for (int cx = floor(e[0] - 0.3); cx <= floor(e[0] + 0.3); cx++) {
            for (int cz = floor(e[2] - 0.3); cz <= floor(e[2] + 0.3); cz++) {
                if (this.w.solid(cx, feet + 2, cz) || touches(path, land, cx, feet + 2, cz)) {
                    continue;
                }
                double ahead = (cx + 0.5 - e[0]) * ux + (cz + 0.5 - e[2]) * uz;
                for (int face = 2; face < 6; face++) {
                    Plan p = post(path, land, e, feet, cx, cz, face, ux, uz, ahead);
                    if (p != null && (best == null || p.score < best.score)) {
                        best = p;
                    }
                }
            }
        }
        return best;
    }

    private static boolean touches(double[][] path, int land, int cx, int cy, int cz) {
        for (int i = 0; i <= land; i++) {
            if (hits(path[i][0], path[i][1], path[i][2], cx, cy, cz)) {
                return true;
            }
        }
        return false;
    }

    private Plan post(double[][] path, int land, double[] e, int feet, int cx, int cz, int face, double ux, double uz, double ahead) {
        int[] s = STEP[face];
        int sx = cx - s[0], sz = cz - s[2];
        if (!this.w.solid(sx, feet - 1, sz)) {
            return null;
        }
        double tight = 9;
        for (int i = 0; i < 3; i++) {
            if (this.w.solid(sx, feet + i, sz) || touches(path, land, sx, feet + i, sz)) {
                return null;
            }
        }
        for (int n = 1; n < 12; n++) {
            double ax = e[0] + ux * 0.4 * n, az = e[2] + uz * 0.4 * n;
            if (hits(ax, feet, az, sx, feet, sz)) {
                return null;
            }
            tight = Math.min(tight, Math.max(Math.abs(ax - sx - 0.5), Math.abs(az - sz - 0.5)));
        }
        tight -= 0.8;
        Plan best = null;
        for (int a = this.ghost ? 2 : 1; a + 3 < land; a++) {
            double far = 0;
            boolean ok = true;
            for (int i = 0; i < 4 && ok; i++) {
                double[] p = path[a - 1 + i];
                double ex = p[0], ey = p[1] + 1.62, ez = p[2];
                double qx = sx + Math.min(0.85, Math.max(0.15, ex - sx)), qz = sz + Math.min(0.85, Math.max(0.15, ez - sz)), qy = feet + i;
                if (i == 0 && this.firstPostLow && p[1] >= feet + 1 - 1e-6) {
                    ok = false;
                }
                if (i < 3) {
                    ok &= ey >= qy + 0.03;
                } else {
                    qy = feet + 2.4;
                    qx = s[0] != 0 ? sx + (s[0] > 0 ? 1 : 0) : qx;
                    qz = s[2] != 0 ? sz + (s[2] > 0 ? 1 : 0) : qz;
                    ok &= (ex - qx) * s[0] + (ez - qz) * s[2] >= 0.03;
                }
                double d = Math.sqrt((qx - ex) * (qx - ex) + (qy - ey) * (qy - ey) + (qz - ez) * (qz - ez));
                far = Math.max(far, d);
                ok &= d <= 4.35 && clear(ex, ey, ez, qx, qy, qz, sx, feet - 1 + i, sz, feet, i);
            }
            if (!ok) {
                continue;
            }
            double score = far + Math.abs(a - 2) * 0.02 - Math.min(0.3, tight) - Math.min(0.5, ahead) * 0.8;
            if (best == null || score < best.score) {
                best = new Plan();
                best.score = score;
                best.cell = new int[]{cx, feet + 2, cz};
                best.postX = sx;
                best.postZ = sz;
                best.face = face;
                best.first = a;
                best.feet = feet;
            }
        }
        return best;
    }

    private boolean clear(double ex, double ey, double ez, double qx, double qy, double qz, int tx, int ty, int tz, int feet, int up) {
        for (int i = 1; i < 60; i++) {
            double f = i / 60.0;
            int cx = floor(ex + (qx - ex) * f), cy = floor(ey + (qy - ey) * f), cz = floor(ez + (qz - ez) * f);
            if (cx == tx && cy == ty && cz == tz) {
                continue;
            }
            if (this.w.solid(cx, cy, cz) || cx == tx && cz == tz && cy >= feet && cy < feet + up) {
                return false;
            }
        }
        return true;
    }

    private double straighten() {
        double best = 0, least = 9;
        double ux = Math.sin(this.dir / DEG), uz = Math.cos(this.dir / DEG);
        for (double q : new double[]{0, -8, 8, -16, 16, -24, 24}) {
            double[] p = this.w.ahead((float) (-this.dir - q), 7, false)[6];
            double off = Math.abs((p[0] - this.lineX) * uz - (p[2] - this.lineZ) * ux) + Math.abs(q) * 0.0004;
            if (off < least) {
                least = off;
                best = q;
            }
        }
        return best;
    }
}
