package atlas.util;

import java.util.HashSet;
import java.util.Set;

public final class TunnelFlight {
    public interface Blocks {
        boolean solid(int x, int y, int z);
    }

    public static final class State implements Cloneable {
        public double x, y, z, mx, my, mz;
        public boolean onGround, sprint, airSprint;
        public int jumpTicks;

        State copy() {
            try {
                return (State) super.clone();
            } catch (CloneNotSupportedException e) {
                throw new AssertionError(e);
            }
        }
    }

    public static final class Step {
        public double yaw, pitch;

        public int forward;
        public boolean sprint, jump, place, floor;
        public int x, y, z, face;

        public double cx, cy, cz;
    }

    private static final class End {
        final int x, y, z, face;

        End(int x, int y, int z, int face) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.face = face;
        }
    }

    private static final class Option {
        boolean back, jump, floor;
        End on;
        double yaw;
    }

    private static final int[][] STEP = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};
    private static final double RAD = Math.PI / 180, EDGE = 0.04, HALF = 0.30000001192092896, TALL = 1.7999999523162842;
    private static final int DEPTH = 5;

    private final Blocks world;
    private final Set<Long> extra = new HashSet<Long>();
    private final int floorY;
    private End floor, roof;
    private double ox, oz;

    private double dir;

    public TunnelFlight(Blocks world, int x, int floorY, int z, int rx, int ry, int rz) {
        this.world = world;
        this.floorY = floorY;
        this.floor = new End(x, floorY, z, -1);
        this.roof = new End(rx, ry, rz, -1);
    }

    private static long key(int x, int y, int z) {
        return (x & 0x3FFFFFFL) << 38 | (z & 0x3FFFFFFL) << 12 | y & 0xFFFL;
    }

    private boolean solid(int x, int y, int z) {
        return this.extra.contains(key(x, y, z)) || this.world.solid(x, y, z);
    }

    private static int floor(double v) {
        int i = (int) v;
        return v < i ? i - 1 : i;
    }

    private double clip(int axis, double d, double x0, double y0, double z0, double x1, double y1, double z1) {
        if (d == 0) {
            return 0;
        }
        double ax = axis == 0 ? d : 0, ay = axis == 1 ? d : 0, az = axis == 2 ? d : 0;
        for (int x = floor(Math.min(x0, x0 + ax)); x <= floor(Math.max(x1, x1 + ax)); x++) {
            for (int y = floor(Math.min(y0, y0 + ay)); y <= floor(Math.max(y1, y1 + ay)); y++) {
                for (int z = floor(Math.min(z0, z0 + az)); z <= floor(Math.max(z1, z1 + az)); z++) {
                    if (axis != 0 && (x1 <= x || x0 >= x + 1) || axis != 1 && (y1 <= y || y0 >= y + 1) || axis != 2 && (z1 <= z || z0 >= z + 1) || !solid(x, y, z)) {
                        continue;
                    }
                    double lo = axis == 0 ? x : axis == 1 ? y : z, a0 = axis == 0 ? x0 : axis == 1 ? y0 : z0, a1 = axis == 0 ? x1 : axis == 1 ? y1 : z1;
                    if (d > 0 && a1 <= lo) {
                        d = Math.min(d, lo - a1);
                    } else if (d < 0 && a0 >= lo + 1) {
                        d = Math.max(d, lo + 1 - a0);
                    }
                }
            }
        }
        return d;
    }

    private void tick(State s, double yaw, int forward, boolean sprint, boolean jump) {
        s.sprint = sprint;
        if (s.jumpTicks > 0) {
            s.jumpTicks--;
        }
        if (Math.abs(s.mx) < 0.005) {
            s.mx = 0;
        }
        if (Math.abs(s.my) < 0.005) {
            s.my = 0;
        }
        if (Math.abs(s.mz) < 0.005) {
            s.mz = 0;
        }
        double sin = Math.sin(yaw * RAD), cos = Math.cos(yaw * RAD);
        if (!jump) {
            s.jumpTicks = 0;
        } else if (s.onGround && s.jumpTicks == 0) {
            s.my = 0.42F;
            if (sprint) {
                s.mx -= sin * 0.2;
                s.mz += cos * 0.2;
            }
            s.jumpTicks = 10;
        }
        double friction = s.onGround ? 0.6F * 0.91F : 0.91F;
        double push = 0.98 * forward * (s.onGround ? 0.1 * (sprint ? 1.3 : 1) * 0.16277136F / (friction * friction * friction) : s.airSprint ? 0.026 : 0.02);
        s.mx -= push * sin;
        s.mz += push * cos;
        double x0 = s.x - HALF, y0 = s.y, z0 = s.z - HALF, x1 = s.x + HALF, y1 = s.y + TALL, z1 = s.z + HALF;
        double dy = clip(1, s.my, x0, y0, z0, x1, y1, z1);
        y0 += dy;
        y1 += dy;
        double dx = clip(0, s.mx, x0, y0, z0, x1, y1, z1);
        x0 += dx;
        x1 += dx;
        double dz = clip(2, s.mz, x0, y0, z0, x1, y1, z1);
        s.onGround = dy != s.my && s.my < 0;
        if (dy != s.my) {
            s.my = 0;
        }
        if (dx != s.mx) {
            s.mx = 0;
        }
        if (dz != s.mz) {
            s.mz = 0;
        }
        s.x += dx;
        s.y += dy;
        s.z += dz;
        s.my = (s.my - 0.08) * 0.98F;
        s.mx *= friction;
        s.mz *= friction;
        s.airSprint = sprint;
    }

    private static int sideToExtend(End e, double x, double z) {
        double dx = x - e.x, dz = z - e.z, most = EDGE;
        int face = -1;
        if (dx - 1 > most) {
            most = dx - 1;
            face = 5;
        }
        if (-dx > most) {
            most = -dx;
            face = 4;
        }
        if (dz - 1 > most) {
            most = dz - 1;
            face = 3;
        }
        if (-dz > most) {
            face = 2;
        }
        return face;
    }

    private End walk(End e, double x, double z) {
        for (int i = 0; i < 6; i++) {
            int face = sideToExtend(e, x, z);
            if (face < 0) {
                return new End(e.x, e.y, e.z, -1);
            }
            int[] s = STEP[face];
            if (!solid(e.x + s[0], e.y, e.z + s[2])) {
                return new End(e.x, e.y, e.z, face);
            }
            e = new End(e.x + s[0], e.y, e.z + s[2], -1);
        }
        return e;
    }

    private static double lag(End e, double x, double z) {
        return e.face < 0 ? 0 : Math.max(0, Math.max(Math.abs(x - e.x - 0.5), Math.abs(z - e.z - 0.5)) - 0.5);
    }

    private static double inside(double v) {
        return Math.min(0.97, Math.max(0.03, v));
    }

    private static double lookBack(End e, double x, double z) {
        int[] s = STEP[e.face];
        double px = e.x + (s[0] != 0 ? (s[0] > 0 ? 1 : 0) : inside(x - e.x)), pz = e.z + (s[2] != 0 ? (s[2] > 0 ? 1 : 0) : inside(z - e.z));
        return -Math.atan2(px - x, pz - z) / RAD;
    }

    private static double[] ray(End e, double yaw, double x, double eye, double z, double cy) {
        int[] s = STEP[e.face];
        double ux = -Math.sin(yaw * RAD), uz = Math.cos(yaw * RAD);
        double r = s[0] != 0 ? (e.x + (s[0] > 0 ? 1 : 0) - x) / ux : (e.z + (s[2] > 0 ? 1 : 0) - z) / uz;
        if (!(r > 1.0E-5) || r > 4) {
            return null;
        }
        double cx = x + ux * r - e.x, cz = z + uz * r - e.z, along = s[0] != 0 ? cz : cx, down = e.y + cy - eye;
        if (along < 0.02 || along > 0.98 || r * r + down * down > 4.4 * 4.4) {
            return null;
        }
        return new double[]{-Math.atan2(down, r) / RAD, cx, cz};
    }

    private boolean underRoof(State s, End roof) {
        for (int i = 0; i < 4; i++) {
            if (solid(floor(s.x + ((i & 1) == 0 ? -0.3 : 0.3)), roof.y, floor(s.z + ((i & 2) == 0 ? -0.3 : 0.3)))) {
                return true;
            }
        }
        return false;
    }

    private Option best;

    private double search(State s, End floor, End roof, double lastYaw, int depth, boolean walkOnly, boolean top) {
        if (s.y < this.floorY + 0.92) {
            return -1000 - depth * 10;
        }
        boolean haveRoof = solid(roof.x, roof.y, roof.z);
        End f = walk(floor, s.x, s.z), c = haveRoof ? walk(roof, s.x, s.z) : roof;
        if (depth == 0) {
            double sin = Math.sin(this.dir * RAD), cos = Math.cos(this.dir * RAD);
            double v = (s.x - this.ox) * sin + (s.z - this.oz) * cos + 2.2 * (s.mx * sin + s.mz * cos);
            v -= haveRoof ? 0.5 * lag(c, s.x, s.z) : 6;
            v -= 0.6 * lag(f, s.x, s.z);
            return s.y > this.floorY + 1.35 ? v - 0.5 : v;
        }
        double eye = s.y + 1.62;
        if (eye + 0.18 > roof.y + 1.0E-6) {
            c = new End(c.x, c.y, c.z, -1);
        }
        boolean hop = s.onGround && (!haveRoof || underRoof(s, roof));
        boolean wasBack = Math.cos((lastYaw + this.dir) * RAD) < 0.2;
        double most = -1.0E9;
        boolean anyBack = false;
        Option choice = null;

        for (int i = 0; i < 8; i++) {
            Option o = new Option();
            o.jump = hop;
            if (i > 0 && i < 7) {
                o.floor = i < 4;
                o.on = o.floor ? f : c;
                if (o.on.face < 0) {
                    continue;
                }
                int kind = (i - 1) % 3;
                if (kind == 0 && (!wasBack || ray(o.on, lastYaw, s.x, eye, s.z, 0.5) == null) || kind == 2 && !hop) {
                    continue;
                }
                o.back = kind > 0;
                anyBack |= o.back;
                o.jump = hop && kind < 2;
                o.yaw = o.back ? lookBack(o.on, s.x, s.z) : -this.dir;
            } else {
                o.back = i == 7;
                if (o.back && (anyBack || walkOnly)) {
                    continue;
                }
                o.yaw = o.back ? 180 - this.dir : -this.dir;
            }
            State n = s.copy();
            End f2 = f, c2 = c;
            long added = 0;
            if (o.on != null) {
                int[] d = STEP[o.on.face];
                End e = new End(o.on.x + d[0], o.on.y, o.on.z + d[2], -1);
                added = key(e.x, e.y, e.z);
                this.extra.add(added);
                if (o.floor) {
                    f2 = e;
                } else {
                    c2 = e;
                }
            }
            tick(n, o.yaw, forward(o), !o.back && !walkOnly, o.jump);
            double v = search(n, f2, c2, o.yaw, depth - 1, false, false) - (n.y - s.y >= -0.03125 ? 1 : 0) - (o.back ? 0.01 : 0);
            if (o.on != null) {
                this.extra.remove(added);
            }
            if (v > most) {
                most = v;
                choice = o;
            }
        }
        if (top) {
            this.best = choice;
            this.floor = f;
            this.roof = haveRoof ? walk(roof, s.x, s.z) : roof;
        }
        return most;
    }

    private int forward(Option o) {
        if (!o.back) {
            return 1;
        }
        double c = Math.cos((o.yaw + this.dir) * RAD);
        return c < -0.3 ? -1 : c > 0.3 ? 1 : 0;
    }

    public Step next(State s, double dir, double lastYaw, boolean walkOnly, double cy) {
        this.dir = dir;
        this.ox = s.x;
        this.oz = s.z;
        this.best = null;
        this.extra.clear();
        search(s, this.floor, this.roof, lastYaw, DEPTH, walkOnly, true);
        Option o = this.best;
        if (o == null || !solid(this.floor.x, this.floor.y, this.floor.z)) {
            return null;
        }
        Step r = new Step();
        r.yaw = o.yaw;
        r.pitch = 5;
        r.forward = forward(o);
        r.sprint = !o.back && !walkOnly;
        r.jump = o.jump;
        if (o.on != null) {
            double[] hit = ray(o.on, o.back ? o.yaw : lastYaw, s.x, s.y + 1.62, s.z, cy);
            if (hit != null) {
                r.place = true;
                r.floor = o.floor;
                r.x = o.on.x;
                r.y = o.on.y;
                r.z = o.on.z;
                r.face = o.on.face;
                r.pitch = hit[0];
                r.cx = hit[1];
                r.cy = cy;
                r.cz = hit[2];
                int[] d = STEP[o.on.face];
                End e = new End(o.on.x + d[0], o.on.y, o.on.z + d[2], -1);
                if (o.floor) {
                    this.floor = e;
                } else {
                    this.roof = e;
                }
            }
        }
        return r;
    }

    public boolean roofLost() {
        return !solid(this.roof.x, this.roof.y, this.roof.z);
    }
}
