package atlas.ui.look.gfx;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class Ui {
    private static final int STRIDE = 20;
    private static final int QUADS = 6000;

    public float w = 960.0F, h = 540.0F, s = 2.0F;

    public float dt = 0.016F;
    public double now;

    public boolean still;

    private final boolean raw;
    private final Sheet sheet;
    private final Pics pics;
    private final Glass glass = new Glass();
    private final ByteBuffer buffer = BufferUtils.createByteBuffer(QUADS * 4 * STRIDE);

    private final java.nio.IntBuffer ints = this.buffer.asIntBuffer();
    private final int[] data = new int[QUADS * 4 * STRIDE / 4];
    private int at;
    private int quads;
    private int texture = -1;
    private int screenW, screenH;
    private int was;
    private boolean open;

    public int statQuads, statCalls, statPanes;
    private int nQuads, nCalls, nPanes;

    private float a = 1.0F, b, c, d = 1.0F, e, f;
    private float alpha = 1.0F;
    private final float[][] stack = new float[64][];
    private int depth;
    private final int[][] clips = new int[32][];
    private int clipped;

    public Ui(boolean raw) {
        this.raw = raw;
        this.sheet = new Sheet(raw);
        this.pics = new Pics(raw);
        this.sheet.beforeReset = this::flush;
    }

    private Ui(Ui other) {
        this.raw = other.raw;
        this.sheet = other.sheet;
        this.pics = other.pics;
    }

    public Ui sibling() {
        return new Ui(this);
    }

    public Sheet sheet() {
        return this.sheet;
    }

    public void begin(int screenW, int screenH, float scale, long nanos) {
        this.screenW = screenW;
        this.screenH = screenH;
        this.s = scale;
        this.w = screenW / scale;
        this.h = screenH / scale;
        double ms = nanos / 1.0E6;
        this.dt = this.now == 0.0 ? 0.016F : (float) Math.max(0.0005, Math.min(0.05, (ms - this.now) / 1000.0));
        this.now = ms;
        this.depth = 0;
        this.clipped = 0;
        this.alpha = 1.0F;
        this.a = this.d = scale;
        this.b = this.c = this.e = this.f = 0.0F;
        this.quads = 0;
        this.at = 0;
        this.texture = -1;
        this.nQuads = this.nCalls = this.nPanes = 0;
        this.sheet.beforeReset = this::flush;
        this.pics.frame();
        this.glass.frame();
        this.sheet.texture();
        this.was = Gl.begin(this.raw, screenW, screenH);
        this.open = true;
        this.hot();
    }

    public void time(long nanos) {
        double ms = nanos / 1.0E6;
        this.dt = this.now == 0.0 ? 0.016F : (float) Math.max(0.0005, Math.min(0.05, (ms - this.now) / 1000.0));
        this.now = ms;
    }

    public void fresh(long nanos) {
        this.time(nanos);
        this.pics.frame();
        this.glass.frame();
        this.sheet.beforeReset = this::flush;
    }

    public void part(int screenW, int screenH, float a, float b, float c, float d, float e, float f) {
        this.screenW = screenW;
        this.screenH = screenH;
        this.a = a;
        this.b = b;
        this.c = c;
        this.d = d;
        this.e = e;
        this.f = f;
        this.s = Math.max(0.25F, this.unit());
        this.w = screenW / this.s;
        this.h = screenH / this.s;
        this.depth = 0;
        this.clipped = 0;
        this.alpha = 1.0F;
        this.quads = 0;
        this.at = 0;
        this.texture = -1;
        this.sheet.beforeReset = this::flush;
        this.sheet.texture();
        this.was = Gl.begin(this.raw, screenW, screenH);
        this.open = true;
    }

    public void end() {
        if (!this.open) {
            return;
        }
        this.flush();
        if (this.clipped > 0) {
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
        }
        this.open = false;
        Gl.end(this.raw, this.was);
        this.statQuads = this.nQuads;
        this.statCalls = this.nCalls;
        this.statPanes = this.nPanes;
    }

    public boolean blank;

    public void flush() {
        if (this.quads == 0) {
            return;
        }
        if (this.blank) {
            this.quads = 0;
            this.at = 0;
            return;
        }
        Gl.bind(this.raw, this.texture);
        this.ints.clear();
        this.ints.put(this.data, 0, this.at);
        this.buffer.limit(this.quads * 4 * STRIDE);
        this.buffer.position(0);
        GL11.glVertexPointer(2, GL11.GL_FLOAT, STRIDE, this.buffer);
        this.buffer.position(8);
        GL11.glTexCoordPointer(2, GL11.GL_FLOAT, STRIDE, this.buffer);
        this.buffer.position(16);
        GL11.glColorPointer(4, true, STRIDE, this.buffer);
        GL11.glEnableClientState(GL11.GL_VERTEX_ARRAY);
        GL11.glEnableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
        GL11.glEnableClientState(GL11.GL_COLOR_ARRAY);
        GL11.glDrawArrays(GL11.GL_QUADS, 0, this.quads * 4);
        GL11.glDisableClientState(GL11.GL_VERTEX_ARRAY);
        GL11.glDisableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
        GL11.glDisableClientState(GL11.GL_COLOR_ARRAY);

        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        if (!this.raw) {
            net.minecraft.client.renderer.GlStateManager.resetColor();
        }
        this.nQuads += this.quads;
        this.nCalls++;
        this.quads = 0;
        this.at = 0;
        this.buffer.clear();
    }

    private void use(int texture) {
        if (this.texture != texture) {
            this.flush();
            this.texture = texture;
        }
    }

    private void v(float x, float y, float u, float t, int c) {
        int[] d = this.data;
        int i = this.at;
        d[i] = Float.floatToRawIntBits(x);
        d[i + 1] = Float.floatToRawIntBits(y);
        d[i + 2] = Float.floatToRawIntBits(u);
        d[i + 3] = Float.floatToRawIntBits(t);

        d[i + 4] = c & 0xFF00FF00 | c << 16 & 0xFF0000 | c >> 16 & 0xFF;
        this.at = i + 5;
    }

    private void q(float x1, float y1, int c1, float x2, float y2, int c2, float x3, float y3, int c3, float x4, float y4, int c4) {
        if (this.quads >= QUADS) {
            this.flush();
        }
        this.quads++;
        float u = Sheet.WHITE;
        this.v(x1, y1, u, u, c1);
        this.v(x2, y2, u, u, c2);
        this.v(x3, y3, u, u, c3);
        this.v(x4, y4, u, u, c4);
    }

    private int tone(int c) {
        return this.alpha >= 0.999F ? c : Col.fade(c, this.alpha);
    }

    public void push() {
        float[] m = this.stack[this.depth];
        if (m == null) {
            m = this.stack[this.depth] = new float[7];
        }
        this.depth++;
        m[0] = this.a;
        m[1] = this.b;
        m[2] = this.c;
        m[3] = this.d;
        m[4] = this.e;
        m[5] = this.f;
        m[6] = this.alpha;
    }

    public void pop() {
        float[] m = this.stack[--this.depth];
        this.a = m[0];
        this.b = m[1];
        this.c = m[2];
        this.d = m[3];
        this.e = m[4];
        this.f = m[5];
        this.alpha = m[6];
    }

    public void tr(float x, float y) {
        this.e += this.a * x + this.c * y;
        this.f += this.b * x + this.d * y;
    }

    public void sc(float x, float y) {
        this.a *= x;
        this.b *= x;
        this.c *= y;
        this.d *= y;
    }

    public void sc(float k) {
        this.sc(k, k);
    }

    public void sc(float k, float x, float y) {
        this.tr(x, y);
        this.sc(k, k);
        this.tr(-x, -y);
    }

    public void rot(float angle) {
        float q = (float) Math.cos(angle), n = (float) Math.sin(angle), a0 = this.a, b0 = this.b;
        this.a = a0 * q + this.c * n;
        this.b = b0 * q + this.d * n;
        this.c = -a0 * n + this.c * q;
        this.d = -b0 * n + this.d * q;
    }

    public void alpha(float k) {
        this.alpha *= Col.clamp(k);
    }

    private float px(float x, float y) {
        return this.a * x + this.c * y + this.e;
    }

    private float py(float x, float y) {
        return this.b * x + this.d * y + this.f;
    }

    private float unit() {
        return (float) Math.sqrt(Math.abs(this.a * this.d - this.b * this.c));
    }

    private boolean level() {
        return this.b == 0.0F && this.c == 0.0F;
    }

    public float[] box(float x, float y, float w, float h) {
        float x1 = this.px(x, y), y1 = this.py(x, y), x2 = this.px(x + w, y + h), y2 = this.py(x + w, y + h);
        if (!this.level()) {
            float x3 = this.px(x + w, y), y3 = this.py(x + w, y), x4 = this.px(x, y + h), y4 = this.py(x, y + h);
            float l = Math.min(Math.min(x1, x2), Math.min(x3, x4)), r = Math.max(Math.max(x1, x2), Math.max(x3, x4));
            float t = Math.min(Math.min(y1, y2), Math.min(y3, y4)), m = Math.max(Math.max(y1, y2), Math.max(y3, y4));
            return new float[]{l / this.s, t / this.s, (r - l) / this.s, (m - t) / this.s};
        }
        return new float[]{Math.min(x1, x2) / this.s, Math.min(y1, y2) / this.s, Math.abs(x2 - x1) / this.s, Math.abs(y2 - y1) / this.s};
    }

    public void clip(float x, float y, float w, float h) {
        this.flush();
        float[] r = this.box(x, y, w, h);
        int x1 = Math.round(r[0] * this.s), y1 = Math.round(r[1] * this.s), x2 = Math.round((r[0] + r[2]) * this.s), y2 = Math.round((r[1] + r[3]) * this.s);
        if (this.clipped > 0) {
            int[] o = this.clips[this.clipped - 1];
            x1 = Math.max(x1, o[0]);
            y1 = Math.max(y1, o[1]);
            x2 = Math.min(x2, o[0] + o[2]);
            y2 = Math.min(y2, o[1] + o[3]);
        }
        this.clips[this.clipped++] = new int[]{x1, y1, Math.max(0, x2 - x1), Math.max(0, y2 - y1)};
        this.scissor();
    }

    public void unclip() {
        this.flush();
        this.clipped--;
        this.scissor();
    }

    private void scissor() {
        if (this.clipped == 0) {
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            return;
        }
        int[] o = this.clips[this.clipped - 1];
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(o[0], this.screenH - o[1] - o[3], o[2], o[3]);
    }

    public void rect(float x, float y, float w, float h, int c) {
        this.grad(x, y, w, h, c, c, false);
    }

    public void grad(float x, float y, float w, float h, int c1, int c2, boolean sideways) {
        if (w <= 0.0F || h <= 0.0F || ((c1 | c2) >>> 24) == 0) {
            return;
        }
        this.use(this.sheet.texture());
        int p = this.tone(c1), r = this.tone(c2);
        if (!this.level()) {
            float x1 = this.px(x, y), y1 = this.py(x, y), x2 = this.px(x, y + h), y2 = this.py(x, y + h);
            float x3 = this.px(x + w, y + h), y3 = this.py(x + w, y + h), x4 = this.px(x + w, y), y4 = this.py(x + w, y);
            this.q(x1, y1, p, x2, y2, sideways ? p : r, x3, y3, r, x4, y4, sideways ? r : p);
            return;
        }
        float x1 = Math.round(this.a * x + this.e), y1 = Math.round(this.d * y + this.f);
        float x2 = Math.max(x1 + 1.0F, Math.round(this.a * (x + w) + this.e)), y2 = Math.max(y1 + 1.0F, Math.round(this.d * (y + h) + this.f));
        this.q(x1, y1, p, x1, y2, sideways ? p : r, x2, y2, r, x2, y1, sideways ? r : p);
    }

    public void frame(float x, float y, float w, float h, int c, float t) {
        this.rect(x, y, w, t, c);
        this.rect(x, y + h - t, w, t, c);
        this.rect(x, y + t, t, h - 2 * t, c);
        this.rect(x + w - t, y + t, t, h - 2 * t, c);
    }

    private float[] xs = new float[256], ys = new float[256], nx = new float[256], ny = new float[256];
    private int n;

    private void add(float x, float y) {
        if (this.n == this.xs.length) {
            int m = this.n * 2;
            this.xs = java.util.Arrays.copyOf(this.xs, m);
            this.ys = java.util.Arrays.copyOf(this.ys, m);
            this.nx = java.util.Arrays.copyOf(this.nx, m);
            this.ny = java.util.Arrays.copyOf(this.ny, m);
        }
        float px = this.px(x, y), py = this.py(x, y);

        if (this.n > 0 && Math.abs(px - this.xs[this.n - 1]) + Math.abs(py - this.ys[this.n - 1]) < 0.02F) {
            return;
        }
        this.xs[this.n] = px;
        this.ys[this.n++] = py;
    }

    private static final float[][] QUARTER = new float[17][];

    static {
        for (int s = 1; s < QUARTER.length; s++) {
            QUARTER[s] = new float[(s + 1) * 2];
            for (int i = 0; i <= s; i++) {
                QUARTER[s][i * 2] = (float) Math.cos(Math.PI / 2.0 * i / s);
                QUARTER[s][i * 2 + 1] = (float) Math.sin(Math.PI / 2.0 * i / s);
            }
        }
    }

    private static final float[][] ROUND = new float[73][];

    static {
        for (int m = 10; m < ROUND.length; m++) {
            ROUND[m] = new float[m * 2];
            for (int i = 0; i < m; i++) {
                double t = Math.PI * 2.0 * i / m;
                ROUND[m][i * 2] = (float) Math.cos(t);
                ROUND[m][i * 2 + 1] = (float) Math.sin(t);
            }
        }
    }

    private static final float[][] CUT = new float[4][18], NOTCH = new float[4][];

    static {
        for (int q = 0; q < 4; q++) {
            double from = q == 0 ? 0 : q == 1 ? Math.PI / 2 : q == 2 ? Math.PI : Math.PI * 1.5;
            for (int i = 0; i < 6; i += 2) {
                for (int j = 0; j < 3; j++) {
                    double z = from + Math.PI / 2 * (i + j) / 6.0;
                    CUT[q][(i / 2 * 3 + j) * 2] = (float) Math.cos(z);
                    CUT[q][(i / 2 * 3 + j) * 2 + 1] = (float) Math.sin(z);
                }
            }
        }
        NOTCH[0] = notch(Math.PI, Math.PI / 2);
        NOTCH[1] = notch(Math.PI * 1.5, Math.PI);
        NOTCH[2] = notch(Math.PI * 2, Math.PI * 1.5);
        NOTCH[3] = notch(Math.PI / 2, 0);
    }

    private static float[] notch(double from, double to) {
        float[] out = new float[14];
        for (int i = 0; i <= 6; i++) {
            double q = from + (to - from) * i / 6.0;
            out[i * 2] = (float) Math.cos(q);
            out[i * 2 + 1] = (float) Math.sin(q);
        }
        return out;
    }

    private boolean pointed;

    private void corner(float cx, float cy, float r, int turn, int steps) {
        float[] q = QUARTER[steps];
        for (int i = 0; i <= steps; i++) {
            float c = q[i * 2], s = q[i * 2 + 1], x = turn == 0 ? c : turn == 1 ? -s : turn == 2 ? -c : s, y = turn == 0 ? s : turn == 1 ? c : turn == 2 ? -s : -c;
            int was = this.n;
            this.add(cx + x * r, cy + y * r);
            if (this.n > was) {
                this.nx[was] = x;
                this.ny[was] = y;
            }
        }
    }

    private void roundPath(float x, float y, float w, float h, float r) {
        this.n = 0;
        r = Math.max(0.0F, Math.min(r, Math.min(w, h) / 2.0F));
        if (r <= 0.01F) {
            this.add(x + w, y + h);
            this.add(x, y + h);
            this.add(x, y);
            this.add(x + w, y);
            return;
        }
        this.roundPath(x, y, w, h, r, steps(r * this.unit()));
    }

    private void roundPath(float x, float y, float w, float h, float r, int steps) {
        this.n = 0;
        this.corner(x + w - r, y + h - r, r, 0, steps);
        this.corner(x + r, y + h - r, r, 1, steps);
        this.corner(x + r, y + r, r, 2, steps);
        this.corner(x + w - r, y + r, r, 3, steps);
        this.pointed = this.level() && this.a > 0.0F && this.d > 0.0F && r * this.unit() > 1.5F;
    }

    private static int steps(float r) {
        return Math.max(3, Math.min(16, (int) (Math.sqrt(r) * 1.5F) + 1));
    }

    private void normals(boolean closed) {
        while (closed && this.n > 3 && Math.abs(this.xs[0] - this.xs[this.n - 1]) + Math.abs(this.ys[0] - this.ys[this.n - 1]) < 0.02F) {
            this.n--;
        }
        if (this.pointed) {
            this.pointed = false;
            return;
        }
        int n = this.n;
        float area = 0.0F;
        if (closed) {
            for (int i = 0, j = n - 1; i < n; j = i++) {
                area += this.xs[j] * this.ys[i] - this.xs[i] * this.ys[j];
            }
        }
        float side = area >= 0.0F ? 1.0F : -1.0F;
        for (int i = 0; i < n; i++) {
            int p = i > 0 ? i - 1 : closed ? n - 1 : 0, q = i < n - 1 ? i + 1 : closed ? 0 : n - 1;
            float ax = this.xs[i] - this.xs[p], ay = this.ys[i] - this.ys[p], bx = this.xs[q] - this.xs[i], by = this.ys[q] - this.ys[i];
            float al = (float) Math.sqrt(ax * ax + ay * ay), bl = (float) Math.sqrt(bx * bx + by * by);
            if (al < 1.0E-4F) {
                ax = bx;
                ay = by;
                al = bl;
            }
            if (bl < 1.0E-4F) {
                bx = ax;
                by = ay;
                bl = al;
            }
            if (al < 1.0E-4F) {
                this.nx[i] = this.ny[i] = 0.0F;
                continue;
            }
            float ux = ay / al + by / bl, uy = -ax / al - bx / bl, l2 = ux * ux + uy * uy;
            float k = l2 < 0.5F ? 1.0F : 2.0F / l2;
            this.nx[i] = ux * k * side;
            this.ny[i] = uy * k * side;
        }
    }

    private void fill(int top, int bottom, float y0, float y1) {
        this.use(this.sheet.texture());
        this.normals(true);
        int n = this.n;
        float o = 0.5F;
        for (int i = 1; i < n - 1; i += 2) {
            int j = Math.min(i + 1, n - 1), k = Math.min(i + 2, n - 1);
            this.q(this.xs[0] - this.nx[0] * o, this.ys[0] - this.ny[0] * o, this.shade(top, bottom, 0, y0, y1),
                    this.xs[i] - this.nx[i] * o, this.ys[i] - this.ny[i] * o, this.shade(top, bottom, i, y0, y1),
                    this.xs[j] - this.nx[j] * o, this.ys[j] - this.ny[j] * o, this.shade(top, bottom, j, y0, y1),
                    this.xs[k] - this.nx[k] * o, this.ys[k] - this.ny[k] * o, this.shade(top, bottom, k, y0, y1));
        }
        for (int i = 0, j = n - 1; i < n; j = i++) {
            int c1 = this.shade(top, bottom, j, y0, y1), c2 = this.shade(top, bottom, i, y0, y1);
            this.q(this.xs[j] - this.nx[j] * o, this.ys[j] - this.ny[j] * o, c1, this.xs[j] + this.nx[j] * o, this.ys[j] + this.ny[j] * o, c1 & 0xFFFFFF,
                    this.xs[i] + this.nx[i] * o, this.ys[i] + this.ny[i] * o, c2 & 0xFFFFFF, this.xs[i] - this.nx[i] * o, this.ys[i] - this.ny[i] * o, c2);
        }
    }

    private int shade(int top, int bottom, int i, float y0, float y1) {
        return top == bottom ? top : Col.mix(top, bottom, (this.ys[i] - y0) / Math.max(1.0E-3F, y1 - y0));
    }

    private void band(boolean closed, float half, int c) {
        this.use(this.sheet.texture());
        this.normals(closed);

        if (half < 0.5F) {
            c = Col.fade(c, half * 2.0F);
            half = 0.5F;
        }
        float in = half - 0.5F, out = half + 0.5F;
        int n = this.n, z = c & 0xFFFFFF;
        for (int i = closed ? 0 : 1, j = closed ? n - 1 : 0; i < n; j = i++) {
            float x1 = this.xs[j], y1 = this.ys[j], x2 = this.xs[i], y2 = this.ys[i], ax = this.nx[j], ay = this.ny[j], bx = this.nx[i], by = this.ny[i];
            this.q(x1 + ax * out, y1 + ay * out, z, x1 + ax * in, y1 + ay * in, c, x2 + bx * in, y2 + by * in, c, x2 + bx * out, y2 + by * out, z);
            if (in > 0.0F) {
                this.q(x1 + ax * in, y1 + ay * in, c, x1 - ax * in, y1 - ay * in, c, x2 - bx * in, y2 - by * in, c, x2 + bx * in, y2 + by * in, c);
            }
            this.q(x1 - ax * in, y1 - ay * in, c, x1 - ax * out, y1 - ay * out, z, x2 - bx * out, y2 - by * out, z, x2 - bx * in, y2 - by * in, c);
        }
    }

    public void rr(float x, float y, float w, float h, float r, int c) {
        this.rr(x, y, w, h, r, c, c);
    }

    public void rr(float x, float y, float w, float h, float r, int top, int bottom) {
        if (w <= 0.0F || h <= 0.0F || ((top | bottom) >>> 24) == 0) {
            return;
        }
        if (r <= 0.01F) {
            this.grad(x, y, w, h, top, bottom, false);
            return;
        }
        this.roundPath(x, y, w, h, r);
        this.fill(this.tone(top), this.tone(bottom), this.py(x, y), this.py(x, y + h));
    }

    public void rrs(float x, float y, float w, float h, float r, int c, float t) {
        if (w <= t || h <= t || c >>> 24 == 0) {
            return;
        }
        this.roundPath(x + t / 2, y + t / 2, w - t, h - t, Math.max(0.0F, r - t / 2));
        this.band(true, t * this.unit() / 2.0F, this.tone(c));
    }

    public void plate(float x, float y, float w, float h, float r, int fill, int edge, float t) {
        r = Math.min(r, Math.min(w, h) / 2.0F);
        if (fill >>> 24 != 0) {
            this.rect(x + r, y, w - 2 * r, h, fill);
            this.rect(x, y + r, r, h - 2 * r, fill);
            this.rect(x + w - r, y + r, r, h - 2 * r, fill);
            int c = this.tone(fill);
            this.use(this.sheet.texture());
            for (int q = 0; q < 4; q++) {
                float cx = q == 0 || q == 3 ? x : x + w, cy = q < 2 ? y : y + h, ix = q == 0 || q == 3 ? x + r : x + w - r, iy = q < 2 ? y + r : y + h - r;
                float px = this.px(ix, iy), py = this.py(ix, iy);
                float[] z = CUT[q], a = this.cut;
                for (int i = 0; i < 18; i += 6) {
                    for (int j = 0; j < 6; j += 2) {
                        float ax = cx + z[i + j] * r, ay = cy + z[i + j + 1] * r;
                        a[j] = this.px(ax, ay);
                        a[j + 1] = this.py(ax, ay);
                    }
                    this.q(px, py, c, a[0], a[1], c, a[2], a[3], c, a[4], a[5], c);
                }
            }
        }
        int line = edge >>> 24 != 0 ? edge : fill;
        if (line >>> 24 == 0) {
            return;
        }
        this.n = 0;
        this.notch(x + w, y, r, NOTCH[0]);
        this.notch(x + w, y + h, r, NOTCH[1]);
        this.notch(x, y + h, r, NOTCH[2]);
        this.notch(x, y, r, NOTCH[3]);
        this.band(true, (edge >>> 24 != 0 ? t : 0.4F) * this.unit() / 2.0F, this.tone(line));
    }

    private final float[] cut = new float[6];

    private void notch(float x, float y, float r, float[] q) {
        for (int i = 0; i < 14; i += 2) {
            this.add(x + q[i] * r, y + q[i + 1] * r);
        }
    }

    public void shadow(float x, float y, float w, float h, float r, float blur, int c, float dy) {
        c = this.tone(c);
        if (c >>> 24 == 0 || blur <= 0.0F) {
            return;
        }
        this.use(this.sheet.texture());
        float k = blur * this.unit();
        r = Math.min(Math.max(r, 2.0F), Math.min(w, h) / 2.0F);

        this.roundPath(x, y + dy, w, h, r, Math.max(3, Math.min(7, steps(r * this.unit()) / 2 + 1)));
        this.normals(true);
        int n = this.n, rings = k > 24.0F ? 6 : 4;
        int full = 0;
        for (int g = 0; g < rings; g++) {
            float t0 = g / (float) rings, t1 = (g + 1) / (float) rings, o0 = (t0 * 1.5F - 0.5F) * k, o1 = (t1 * 1.5F - 0.5F) * k;
            int c0 = Col.fade(c, soft(t0)), c1 = Col.fade(c, soft(t1));
            if (g == 0) {
                full = c0;
            }
            for (int i = 0, j = n - 1; i < n; j = i++) {
                this.q(this.xs[j] + this.nx[j] * o0, this.ys[j] + this.ny[j] * o0, c0, this.xs[j] + this.nx[j] * o1, this.ys[j] + this.ny[j] * o1, c1,
                        this.xs[i] + this.nx[i] * o1, this.ys[i] + this.ny[i] * o1, c1, this.xs[i] + this.nx[i] * o0, this.ys[i] + this.ny[i] * o0, c0);
            }
        }
        float o = 0.5F * k;
        for (int i = 1; i < n - 1; i += 2) {
            int j = Math.min(i + 1, n - 1), m = Math.min(i + 2, n - 1);
            this.q(this.xs[0] - this.nx[0] * o, this.ys[0] - this.ny[0] * o, full, this.xs[i] - this.nx[i] * o, this.ys[i] - this.ny[i] * o, full,
                    this.xs[j] - this.nx[j] * o, this.ys[j] - this.ny[j] * o, full, this.xs[m] - this.nx[m] * o, this.ys[m] - this.ny[m] * o, full);
        }
    }

    private static float soft(float t) {
        float q = 1.0F - t * t * (3.0F - 2.0F * t);
        return q * q;
    }

    public void circ(float x, float y, float r, int c) {
        if (r <= 0.0F || c >>> 24 == 0) {
            return;
        }
        this.circle(x, y, r);
        this.fill(this.tone(c), this.tone(c), 0.0F, 1.0F);
    }

    private void circle(float x, float y, float r) {
        this.n = 0;
        this.pointed = false;
        int m = Math.max(10, Math.min(72, (int) (Math.sqrt(r * this.unit()) * 7.0F)));
        float[] q = ROUND[m];
        for (int i = 0; i < m; i++) {
            this.add(x + q[i * 2] * r, y + q[i * 2 + 1] * r);
        }
    }

    public void ring(float x, float y, float r, int c, float t) {
        if (r <= 0.0F || c >>> 24 == 0) {
            return;
        }
        this.circle(x, y, r);
        this.band(true, t * this.unit() / 2.0F, this.tone(c));
    }

    public void arc(float x, float y, float r, double from, double to, int c, float t, boolean roundEnds) {
        int m = Math.max(3, (int) (Math.sqrt(r * this.unit()) * 7.0F * Math.abs(to - from) / (Math.PI * 2.0)) + 2);
        this.n = 0;
        for (int i = 0; i <= m; i++) {
            double q = from + (to - from) * i / m;
            this.add(x + (float) Math.cos(q) * r, y + (float) Math.sin(q) * r);
        }
        this.band(false, t * this.unit() / 2.0F, this.tone(c));
        if (roundEnds) {
            this.circ(x + (float) Math.cos(from) * r, y + (float) Math.sin(from) * r, t / 2.0F, c);
            this.circ(x + (float) Math.cos(to) * r, y + (float) Math.sin(to) * r, t / 2.0F, c);
        }
    }

    public void ellipse(float x, float y, float rx, float ry, int c, float t, float dash, float gap, float shift) {
        float[] p = new float[2 * 73];
        for (int i = 0; i <= 72; i++) {
            double q = Math.PI * 2.0 * i / 72.0;
            p[i * 2] = x + (float) Math.cos(q) * rx;
            p[i * 2 + 1] = y + (float) Math.sin(q) * ry;
        }
        this.dashes(c, t, dash, gap, shift, p);
    }

    public void line(float x, float y, float x2, float y2, int c, float t) {
        this.lines(c, t, x, y, x2, y2);
    }

    public void lines(int c, float t, float... p) {
        if (c >>> 24 == 0) {
            return;
        }
        this.n = 0;
        for (int i = 0; i < p.length; i += 2) {
            this.add(p[i], p[i + 1]);
        }
        this.band(false, t * this.unit() / 2.0F, this.tone(c));
    }

    public void dashes(int c, float t, float dash, float gap, float shift, float... p) {
        float pos = -(((shift % (dash + gap)) + dash + gap) % (dash + gap));
        int tone = this.tone(c);
        float half = t * this.unit() / 2.0F, start = 0.0F;
        for (int i = 2; i < p.length; i += 2) {
            float x0 = p[i - 2], y0 = p[i - 1], dx = p[i] - x0, dy = p[i + 1] - y0, l = (float) Math.sqrt(dx * dx + dy * dy);
            if (l < 1.0E-4F) {
                continue;
            }
            float from = start, to = start + l;
            float k = (float) Math.floor((from - pos) / (dash + gap));
            for (float at = pos + k * (dash + gap); at < to; at += dash + gap) {
                float s0 = Math.max(at, from), s1 = Math.min(at + dash, to);
                if (s1 > s0) {
                    this.n = 0;
                    this.add(x0 + dx * (s0 - from) / l, y0 + dy * (s0 - from) / l);
                    this.add(x0 + dx * (s1 - from) / l, y0 + dy * (s1 - from) / l);
                    this.band(false, half, tone);
                }
            }
            start = to;
        }
    }

    public void poly(int c, float... p) {
        if (c >>> 24 == 0) {
            return;
        }
        this.n = 0;
        for (int i = 0; i < p.length; i += 2) {
            this.add(p[i], p[i + 1]);
        }
        this.fill(this.tone(c), this.tone(c), 0.0F, 1.0F);
    }

    public static float width(Fonts.Face face, String t, float size) {
        return Fonts.width(face, t, size, 0.0F);
    }

    public static float width(Fonts.Face face, String t, float size, float track) {
        return Fonts.width(face, t, size, track);
    }

    public float text(String t, float x, float y, Fonts.Face face, float size, int c) {
        return this.text(t, x, y, face, size, c, 0.0F, 0.0F);
    }

    public float text(String t, float x, float y, Fonts.Face face, float size, int c, float align) {
        return this.text(t, x, y, face, size, c, align, 0.0F);
    }

    public float text(String t, float x, float y, Fonts.Face face, float size, int c, float align, float track) {
        return this.write(t, x, y, face, size, c, align, track, 0.0F);
    }

    public float halo(String t, float x, float y, Fonts.Face face, float size, int c, int edge, float width, float align) {
        this.write(t, x, y, face, size, edge, align, 0.0F, width);
        return this.write(t, x, y, face, size, c, align, 0.0F, 0.0F);
    }

    private float write(String t, float x, float y, Fonts.Face face, float size, int c, float align, float track, float halo) {
        int len = t.length();
        if (len == 0) {
            return 0.0F;
        }
        float w = align == 0.0F ? -1.0F : Fonts.width(face, t, size, track), left = x - (align == 0.0F ? 0.0F : w * align);
        c = this.tone(c);
        float unit = this.unit();

        float px = size * this.s;
        Sheet.Letters letters = this.sheet.letters(face, px, halo > 0.0F ? Math.round(halo * this.s * 4.0F) / 4.0F : 0.0F);
        boolean crisp = this.level() && Math.abs(this.a - this.s) < 0.001F && Math.abs(this.d - this.s) < 0.001F;
        float k = 1.0F / this.s, pen = left, base = y + size * 0.35F;
        for (int i = 0; i < len; i++) {
            char ch = t.charAt(i);
            float adv = (face.advance(ch) + track) * size;
            if (ch > ' ' && ch != '\u00a0') {
                Sheet.Region r = this.sheet.letter(letters, ch);
                if (!r.empty) {
                    this.use(this.sheet.texture());
                    if (crisp) {
                        float gx = Math.round(this.a * pen + this.e) + r.dx, gy = Math.round(this.d * base + this.f) + r.dy;
                        this.glyph(gx, gy, gx + r.w, gy + r.h, r, c);
                    } else {
                        this.picture(pen + r.dx * k, base + r.dy * k, r.w * k, r.h * k, r.u0, r.v0, r.u1, r.v1, c);
                    }
                }
            }
            pen += adv;
        }
        return w >= 0.0F ? w : pen - left - track * size;
    }

    private void glyph(float x1, float y1, float x2, float y2, Sheet.Region r, int c) {
        if (this.quads >= QUADS) {
            this.flush();
        }
        this.quads++;
        this.v(x1, y1, r.u0, r.v0, c);
        this.v(x1, y2, r.u0, r.v1, c);
        this.v(x2, y2, r.u1, r.v1, c);
        this.v(x2, y1, r.u1, r.v0, c);
    }

    private void picture(float x, float y, float w, float h, float u0, float v0, float u1, float v1, int c) {
        if (this.quads >= QUADS) {
            this.flush();
        }
        this.quads++;
        this.v(this.px(x, y), this.py(x, y), u0, v0, c);
        this.v(this.px(x, y + h), this.py(x, y + h), u0, v1, c);
        this.v(this.px(x + w, y + h), this.py(x + w, y + h), u1, v1, c);
        this.v(this.px(x + w, y), this.py(x + w, y), u1, v0, c);
    }

    private final HashMap<String, String> trims = new HashMap<String, String>();

    public String trim(String t, Fonts.Face face, float size, float w) {
        if (Fonts.width(face, t, size, 0.0F) <= w) {
            return t;
        }
        String key = face.file + size + '|' + Math.round(w) + t, out = this.trims.get(key);
        if (out == null) {
            float used = face.advance('\u2026') * size;
            int i = 0;
            while (i < t.length() && used + face.advance(t.charAt(i)) * size <= w) {
                used += face.advance(t.charAt(i++)) * size;
            }
            while (i > 0 && t.charAt(i - 1) == ' ') {
                i--;
            }
            out = t.substring(0, i) + '\u2026';
            if (this.trims.size() > 3000) {
                this.trims.clear();
            }
            this.trims.put(key, out);
        }
        return out;
    }

    private final HashMap<String, List<String>> wraps = new HashMap<String, List<String>>();

    public List<String> wrap(String t, Fonts.Face face, float size, float w, int max) {
        String key = face.file + size + '|' + Math.round(w) + '|' + max + t;
        List<String> out = this.wraps.get(key);
        if (out == null) {
            out = new ArrayList<String>();
            for (String part : t.split("\n")) {
                StringBuilder line = new StringBuilder();
                for (String word : part.split(" ")) {
                    if (line.length() > 0 && Fonts.width(face, line + " " + word, size, 0.0F) > w) {
                        out.add(line.toString());
                        line.setLength(0);
                    }
                    if (line.length() > 0) {
                        line.append(' ');
                    }
                    line.append(word);
                }
                out.add(line.toString());
            }
            if (out.size() > max) {
                String last = out.get(max - 1) + ' ' + out.get(max);
                out = new ArrayList<String>(out.subList(0, max));
                out.set(max - 1, this.trim(last + "\u2026", face, size, w));
            }
            if (this.wraps.size() > 1500) {
                this.wraps.clear();
            }
            this.wraps.put(key, out);
        }
        return out;
    }

    public float para(String t, float x, float y, Fonts.Face face, float size, int c, float w, float lineHeight, int max) {
        List<String> l = this.wrap(t, face, size, w, max);
        for (int i = 0; i < l.size(); i++) {
            this.text(l.get(i), x, y + i * lineHeight, face, size, c);
        }
        return l.size() * lineHeight;
    }

    public void icon(Icons set, String name, float x, float y, float z, int c, int accent) {
        Icons.Icon icon = set.get(name);
        c = this.tone(c);
        accent = this.tone(accent);

        boolean level = this.level() && Math.abs(this.a - this.d) < 0.001F;
        float want = z * (level ? this.a : this.unit());
        boolean still = level && Math.abs(this.a - this.s) < 0.001F;
        int px = Math.max(6, Math.round(want));
        if (!still && px > 24) {
            int step = Math.max(1, Math.round(px * 0.035F));
            px = (px + step / 2) / step * step;
        }
        float k = want / px / (level ? this.a : this.unit());
        for (int part = 0; part < 4; part++) {
            Sheet.Region r = this.sheet.icon(set, icon, part, px);
            if (r == null || r.empty) {
                continue;
            }
            this.use(this.sheet.texture());
            int tone = part < 2 ? c : accent;
            if (still) {
                float gx = Math.round(this.a * x + this.e + r.dx), gy = Math.round(this.d * y + this.f + r.dy);
                this.glyph(gx, gy, gx + r.w, gy + r.h, r, tone);
            } else {
                this.picture(x + r.dx * k, y + r.dy * k, r.w * k, r.h * k, r.u0, r.v0, r.u1, r.v1, tone);
            }
        }
    }

    public Pics.Pic pic(String key, String stamp, float w, float h, float pad, boolean now, Pics.Paint paint) {
        return this.pics.get(key, stamp, w, h, this.s, pad, now, paint);
    }

    public Pics.Pic pic(String key, String stamp, float w, float h, float scale, float pad, boolean now, Pics.Paint paint) {
        return this.pics.get(key, stamp, w, h, scale, pad, now, paint);
    }

    public void put(Pics.Pic pic, float x, float y) {
        this.put(pic, x - pic.pad, y - pic.pad, pic.width, pic.height, 0xFFFFFFFF);
    }

    public void put(Pics.Pic pic, float x, float y, float w, float h, int tone) {
        if (pic.texture != 0) {
            this.tex(pic.texture, x, y, w, h, 0.0F, 0.0F, 1.0F, 1.0F, tone);
        }
    }

    public void slice(Pics.Pic pic, float x, float y, float w, float h, float x0, float x1, float lean, int tone) {
        if (pic.texture == 0) {
            return;
        }
        this.use(pic.texture);
        if (this.quads >= QUADS) {
            this.flush();
        }
        this.quads++;
        int c = this.tone(tone);
        float a = Col.clamp(x0 + lean / 2, 0, w), b = Col.clamp(x1 + lean / 2, 0, w), p = Col.clamp(x0 - lean / 2, 0, w), q = Col.clamp(x1 - lean / 2, 0, w);
        this.v(this.px(x + a, y), this.py(x + a, y), a / w, 0.0F, c);
        this.v(this.px(x + p, y + h), this.py(x + p, y + h), p / w, 1.0F, c);
        this.v(this.px(x + q, y + h), this.py(x + q, y + h), q / w, 1.0F, c);
        this.v(this.px(x + b, y), this.py(x + b, y), b / w, 0.0F, c);
    }

    public void cover(Pics.Pic pic, float x, float y, float w, float h, float zoom, float radius) {
        if (pic.texture == 0) {
            return;
        }
        float k = Math.max(w / pic.w, h / pic.h) * zoom, u = w / (pic.w * k), t = h / (pic.h * k);
        this.texRound(pic.texture, x, y, w, h, radius, 0.5F - u / 2, 0.5F - t / 2, 0.5F + u / 2, 0.5F + t / 2);
    }

    public void tex(int texture, float x, float y, float w, float h, float u0, float v0, float u1, float v1, int tone) {
        this.use(texture);
        this.picture(x, y, w, h, u0, v0, u1, v1, this.tone(tone));
    }

    public void texRound(int texture, float x, float y, float w, float h, float r, float u0, float v0, float u1, float v1) {
        if (r <= 0.01F) {
            this.tex(texture, x, y, w, h, u0, v0, u1, v1, 0xFFFFFFFF);
            return;
        }
        this.use(texture);
        this.roundPath(x, y, w, h, r);
        this.normals(true);
        int n = this.n, full = this.tone(0xFFFFFFFF), none = full & 0xFFFFFF;
        float x0 = this.px(x, y), y0 = this.py(x, y), xw = this.px(x + w, y) - x0, yh = this.py(x, y + h) - y0;
        for (int i = 1; i < n - 1; i += 2) {
            int j = Math.min(i + 1, n - 1), k = Math.min(i + 2, n - 1);
            if (this.quads >= QUADS) {
                this.flush();
            }
            this.quads++;
            this.at(0, -0.5F, x0, y0, xw, yh, u0, v0, u1, v1, full);
            this.at(i, -0.5F, x0, y0, xw, yh, u0, v0, u1, v1, full);
            this.at(j, -0.5F, x0, y0, xw, yh, u0, v0, u1, v1, full);
            this.at(k, -0.5F, x0, y0, xw, yh, u0, v0, u1, v1, full);
        }
        for (int i = 0, j = n - 1; i < n; j = i++) {
            if (this.quads >= QUADS) {
                this.flush();
            }
            this.quads++;
            this.at(j, -0.5F, x0, y0, xw, yh, u0, v0, u1, v1, full);
            this.at(j, 0.5F, x0, y0, xw, yh, u0, v0, u1, v1, none);
            this.at(i, 0.5F, x0, y0, xw, yh, u0, v0, u1, v1, none);
            this.at(i, -0.5F, x0, y0, xw, yh, u0, v0, u1, v1, full);
        }
    }

    private void at(int i, float o, float x0, float y0, float xw, float yh, float u0, float v0, float u1, float v1, int c) {
        float x = this.xs[i] + this.nx[i] * o, y = this.ys[i] + this.ny[i] * o;
        this.v(x, y, u0 + (u1 - u0) * Col.clamp((x - x0) / xw), v0 + (v1 - v0) * Col.clamp((y - y0) / yh), c);
    }

    public boolean glass(float x, float y, float w, float h, float r, Glass.Kind kind, boolean fresh, float blur, int shadow) {
        if (w < 1.0F || h < 1.0F || this.blank) {
            return true;
        }
        boolean can = !this.raw && Glass.available();
        float[] q = this.box(x, y, w, h);
        float k = q[2] / w * this.s, gx = q[0] * this.s, gy = q[1] * this.s, gw = q[2] * this.s, gh = q[3] * this.s;
        int[] clip = this.clipped > 0 ? this.clips[this.clipped - 1] : null;
        if (can) {
            this.flush();
            this.nPanes++;
            this.glass.touchX = this.mx * this.s;
            this.glass.touchY = this.my * this.s;
            this.glass.touch = this.glow * (kind.sharp ? 0.6F : 1.0F);
            can = this.glass.under(this.screenW, this.screenH, gx, gy, gw, gh, kind, k, fresh, clip);
            this.texture = -1;
        }
        if (blur > 0.0F) {
            this.shadow(x, y, w, h, r, blur, shadow, blur * 0.28F);
        }
        if (can) {
            this.flush();
            can = this.glass.pane(this.screenW, this.screenH, gx, gy, gw, gh, r * k, kind, k, this.alpha);
            this.texture = -1;
        }
        return can;
    }

    public void backdrop(Pics.Pic pic, float zoom, float dx, float dy) {
        if (pic.texture == 0) {
            return;
        }
        float k = Math.max(this.w / pic.w, this.h / pic.h) * zoom, iw = pic.w * k, ih = pic.h * k, ox = (this.w - iw) / 2.0F, oy = (this.h - ih) / 2.0F;
        dx = Col.clamp(dx, ox, -ox);
        dy = Col.clamp(dy, oy, -oy);
        this.tex(pic.texture, 0.0F, 0.0F, this.w, this.h, -(ox + dx) / iw, -(oy + dy) / ih, (this.w - ox - dx) / iw, (this.h - oy - dy) / ih, 0xFFFFFFFF);
    }

    public void ground() {
        if (!this.raw && !this.blank && Glass.available()) {
            this.flush();
            this.glass.ground(this.screenW, this.screenH, this.clipped > 0 ? this.clips[this.clipped - 1] : null);
            this.texture = -1;
        }
    }

    public void ground(float x, float y, float w, float h) {
        if (!this.raw && !this.blank && Glass.available()) {
            this.flush();
            this.glass.ground(this.screenW, this.screenH, x * this.s, y * this.s, w * this.s, h * this.s, this.clipped > 0 ? this.clips[this.clipped - 1] : null);
            this.texture = -1;
        }
    }

    public void strip(Pics.Pic pic, float x, float y, float w, float h, float top, float bottom) {
        if (pic.texture == 0) {
            return;
        }
        float k = Math.max(this.w / pic.w, this.h / pic.h), iw = pic.w * k, ih = pic.h * k, ox = (this.w - iw) / 2.0F, oy = (this.h - ih) / 2.0F;
        float u0 = (x - ox) / iw, u1 = (x + w - ox) / iw, v0 = (y - oy) / ih, v1 = (y + h - oy) / ih;
        int a = this.tone(Col.fade(0xFFFFFFFF, top)), b = this.tone(Col.fade(0xFFFFFFFF, bottom));
        this.use(pic.texture);
        if (this.quads >= QUADS) {
            this.flush();
        }
        this.quads++;
        this.v(this.px(x, y), this.py(x, y), u0, v0, a);
        this.v(this.px(x, y + h), this.py(x, y + h), u0, v1, b);
        this.v(this.px(x + w, y + h), this.py(x + w, y + h), u1, v1, b);
        this.v(this.px(x + w, y), this.py(x + w, y), u1, v0, a);
    }

    public float glow;

    public void pause() {
        this.flush();
        Gl.end(this.raw, this.was);
    }

    public void resume() {
        this.was = Gl.begin(this.raw, this.screenW, this.screenH);
        this.texture = -1;
        this.scissor();
    }

    private final Map<String, float[]> moves = new HashMap<String, float[]>();

    public float ease(String key, float to, float speed, float from) {
        float[] v = this.moves.get(key);
        if (v == null) {
            this.moves.put(key, v = new float[]{from, 0.0F});
        }
        if (this.still) {
            return v[0] = to;
        }
        v[0] += (to - v[0]) * (1.0F - (float) Math.exp(-speed * this.dt));
        if (Math.abs(to - v[0]) < 0.0005F) {
            v[0] = to;
        }
        return v[0];
    }

    public float ease(String key, float to, float speed) {
        return this.ease(key, to, speed, to);
    }

    public float spring(String key, float to, float stiff, float damp, float from) {
        float[] v = this.moves.get(key);
        if (v == null) {
            this.moves.put(key, v = new float[]{from, 0.0F});
        }
        if (this.still) {
            v[1] = 0.0F;
            return v[0] = to;
        }
        int n = Math.max(1, (int) Math.ceil(this.dt / 0.008F));
        float d = this.dt / n;
        for (int i = 0; i < n; i++) {
            v[1] += ((to - v[0]) * stiff - v[1] * damp) * d;
            v[0] += v[1] * d;
        }
        if (Math.abs(to - v[0]) < 0.0005F && Math.abs(v[1]) < 0.002F) {
            v[0] = to;
            v[1] = 0.0F;
        }
        return v[0];
    }

    public float spring(String key, float to, float stiff, float damp) {
        return this.spring(key, to, stiff, damp, to);
    }

    public void kick(String key, float speed) {
        float[] v = this.moves.get(key);
        if (v != null && !this.still) {
            v[1] += speed;
        }
    }

    public float speed(String key) {
        float[] v = this.moves.get(key);
        return v == null ? 0.0F : v[1];
    }

    public boolean rests(String key, float at) {
        float[] v = this.moves.get(key);
        return v == null || v[0] == at;
    }

    public void forget(String key) {
        this.moves.remove(key);
    }

    public void tidy() {
        if (this.moves.size() > 6000) {
            this.moves.clear();
        }
        this.touches.clear();
    }

    public interface At {
        void at(float x, float y);
    }

    public static final class Act {
        At click, right;
        Drag drag;
        Wheel wheel;
        boolean keep, quiet;

        public static Act click(Runnable r) {
            Act a = new Act();
            a.click = (x, y) -> r.run();
            return a;
        }

        public static Act none() {
            Act a = new Act();
            a.quiet = true;
            return a;
        }

        public Act right(Runnable r) {
            this.right = (x, y) -> r.run();
            return this;
        }

        public Act drag(Drag d) {
            this.drag = d;
            return this;
        }

        public Act wheel(Wheel w) {
            this.wheel = w;
            return this;
        }

        public Act quiet() {
            this.quiet = true;
            return this;
        }

        public Act keep() {
            this.keep = true;
            return this;
        }
    }

    public interface Drag {
        void to(float x, float y, float dx, float dy, boolean start);
    }

    public interface Wheel {
        void by(float amount);
    }

    public static final class Hit {
        public final String id;
        final float x, y, w, h;
        final Act act;
        final float[] m = new float[6];

        Hit(String id, float x, float y, float w, float h, Act act) {
            this.id = id;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            this.act = act;
        }

        boolean has(float px, float py) {
            return px >= this.x && px < this.x + this.w && py >= this.y && py < this.y + this.h;
        }
    }

    public static final class Touch {
        public boolean over, down;
        public float t, p;
    }

    public float mx = -99.0F, my = -99.0F;
    private List<Hit> hits = new ArrayList<Hit>(), last = new ArrayList<Hit>();
    public Hit hot;
    private Hit pressed;
    private int pressedWith;
    private float pressX, pressY;

    public boolean dead;

    public boolean touch;
    private double pressedAt;
    private Scroll pulled;
    private float pull, pulledBy;
    public java.util.function.Consumer<String> sound;
    private final Touch noTouch = new Touch();
    private final Map<String, Touch> touches = new HashMap<String, Touch>();

    public void play(String name) {
        if (this.sound != null) {
            this.sound.accept(name);
        }
    }

    private void hot() {
        this.settle();
        Hit now = this.under();
        if (this.pressed != null && this.pressed.act.drag != null) {
            now = this.pressed;
        }
        if (now != null && (this.hot == null || !this.hot.id.equals(now.id)) && !now.act.quiet && now.act.click != null) {
            this.play("hover");
        }
        this.hot = now;
    }

    private Hit under() {
        for (int i = this.last.size() - 1; i >= 0; i--) {
            if (this.last.get(i).has(this.mx, this.my)) {
                return this.last.get(i);
            }
        }
        return null;
    }

    public Touch hit(String id, float x, float y, float w, float h, Act act) {
        if (this.dead) {
            return this.noTouch;
        }
        float[] r = this.box(x, y, w, h);
        float x1 = r[0], y1 = r[1], x2 = x1 + r[2], y2 = y1 + r[3];
        if (this.clipped > 0) {
            int[] o = this.clips[this.clipped - 1];
            x1 = Math.max(x1, o[0] / this.s);
            y1 = Math.max(y1, o[1] / this.s);
            x2 = Math.min(x2, (o[0] + o[2]) / this.s);
            y2 = Math.min(y2, (o[1] + o[3]) / this.s);
        }
        if (x2 > x1 && y2 > y1) {
            Hit hit = new Hit(id, x1, y1, x2 - x1, y2 - y1, act);
            hit.m[0] = this.a;
            hit.m[1] = this.b;
            hit.m[2] = this.c;
            hit.m[3] = this.d;
            hit.m[4] = this.e;
            hit.m[5] = this.f;
            this.hits.add(hit);
        }
        Touch t = this.touches.get(id);
        if (t == null) {
            this.touches.put(id, t = new Touch());
        }
        t.over = this.hot != null && this.hot.id.equals(id);
        t.down = t.over && this.pressed != null && this.pressed.id.equals(id);
        t.t = this.near(t.t, t.over ? 1.0F : 0.0F, 18.0F);
        t.p = this.near(t.p, t.down ? 1.0F : 0.0F, 30.0F);
        return t;
    }

    private float near(float v, float to, float speed) {
        v += (to - v) * (this.still ? 1.0F : 1.0F - (float) Math.exp(-speed * this.dt));
        return Math.abs(to - v) < 0.002F ? to : v;
    }

    private float[] local(Hit h) {
        float[] m = h.m;
        float det = m[0] * m[3] - m[1] * m[2], x = this.mx * this.s - m[4], y = this.my * this.s - m[5];
        return new float[]{(m[3] * x - m[2] * y) / det, (m[0] * y - m[1] * x) / det};
    }

    private Hit fresh(Hit h) {
        for (int i = this.last.size() - 1; i >= 0; i--) {
            if (this.last.get(i).id.equals(h.id)) {
                return this.last.get(i);
            }
        }
        return h;
    }

    private void settle() {
        if (!this.hits.isEmpty()) {
            List<Hit> t = this.last;
            this.last = this.hits;
            this.hits = t;
            this.hits.clear();
        }
    }

    public void press(int button) {
        this.settle();
        this.hot = this.under();
        if (this.focus != null && !(this.hot != null && this.hot.act.keep)) {
            this.blur();
        }
        if (this.hot == null) {
            return;
        }
        this.pressed = this.hot;
        this.pressedWith = button;
        this.pressX = this.mx;
        this.pressY = this.my;
        this.pressedAt = this.now;
        this.pulled = null;
        this.pulledBy = 0;
        if (this.touch && button == 0 && this.hot.act.drag == null) {
            for (int i = this.last.size() - 1; i >= 0 && this.pulled == null; i--) {
                Hit h = this.last.get(i);
                if (h.id.startsWith("scroll:") && h.has(this.mx, this.my)) {
                    this.pulled = this.scrolls.get(h.id.substring(7));
                }
            }
        }
        if (this.hot.act.drag != null && button == 0) {
            float[] p = this.local(this.hot);
            this.hot.act.drag.to(p[0], p[1], 0.0F, 0.0F, true);
        }
    }

    public void move(float x, float y) {
        float dx = x - this.mx, dy = y - this.my;
        this.mx = x;
        this.my = y;
        if (this.pressed != null && this.pulled != null && dy != 0.0F) {
            this.pulledBy += Math.abs(dy);
            this.pull = this.pull * 0.6F + dy / Math.max(0.004F, this.dt) * 0.4F;
            if (this.pulledBy > 5.0F) {
                float to = this.pulled.y - dy;
                this.pulled.y = this.pulled.to = Col.clamp(to, 0.0F, this.pulled.max);
                if (to != this.pulled.y) {
                    this.pulled.over = Col.clamp(this.pulled.over + (to - this.pulled.y) * 0.5F, -34.0F, 34.0F);
                }
            }
        }
        if (this.pressed != null && this.pressed.act.drag != null && this.pressedWith == 0 && (dx != 0.0F || dy != 0.0F)) {
            float[] p = this.local(this.pressed);
            this.pressed.act.drag.to(p[0], p[1], dx, dy, false);
        }
    }

    public void release(int button) {
        Hit h = this.pressed;
        this.pressed = null;
        if (h == null) {
            return;
        }
        Scroll s = this.pulled;
        this.pulled = null;
        if (s != null && this.pulledBy > 5.0F) {
            s.to = Col.clamp(s.y - this.pull * 0.22F, 0.0F, s.max);
            return;
        }
        if (this.touch && button == 0 && this.now - this.pressedAt > 420.0 && Math.hypot(this.mx - this.pressX, this.my - this.pressY) < 8.0 && h.act.right != null) {
            button = 1;
        }
        this.settle();
        boolean far = Math.hypot(this.mx - this.pressX, this.my - this.pressY) > 6.0;
        if (h.act.drag != null && far) {
            return;
        }
        Hit now = this.under();
        if (now == null || !now.id.equals(h.id)) {
            return;
        }
        float[] p = this.local(this.fresh(h));
        if (button == 0 && now.act.click != null) {
            now.act.click.at(p[0], p[1]);
        } else if (button == 1) {
            At act = now.act.right != null ? now.act.right : now.act.click;
            if (act != null) {
                act.at(p[0], p[1]);
            }
        }
    }

    public boolean wheel(float amount) {
        this.settle();
        for (int i = this.last.size() - 1; i >= 0; i--) {
            Hit h = this.last.get(i);
            if (h.act.wheel != null && h.has(this.mx, this.my)) {
                h.act.wheel.by(amount);
                return true;
            }
        }
        return false;
    }

    public void loose() {
        this.pressed = null;
        this.hot = null;
        this.hits.clear();
        this.last.clear();
        this.focus = null;
    }

    public static final class Scroll {
        public float y, to, max;

        float over;
    }

    public boolean elastic;

    private final Map<String, Scroll> scrolls = new HashMap<String, Scroll>();

    public Scroll scrollOf(String id) {
        Scroll q = this.scrolls.get(id);
        if (q == null) {
            this.scrolls.put(id, q = new Scroll());
        }
        return q;
    }

    public interface Body {
        void draw(float y, float h);
    }

    public Scroll scroll(String id, float x, float y, float w, float h, float full, Body body) {
        Scroll q = this.scrollOf(id);
        q.max = Math.max(0.0F, full - h);
        q.to = Col.clamp(q.to, 0.0F, q.max);
        q.y += (q.to - q.y) * (this.still ? 1.0F : 1.0F - (float) Math.exp(-20.0F * this.dt));
        if (Math.abs(q.to - q.y) < 0.1F) {
            q.y = q.to;
        }
        this.hit("scroll:" + id, x, y, w, h, Act.none().wheel(d -> {
            float to = q.to + d;
            q.to = Col.clamp(to, 0.0F, q.max);
            if (this.elastic && to != q.to) {
                q.over = Col.clamp(q.over + (to - q.to) * 0.32F, -34.0F, 34.0F);
            }
        }));
        q.over *= this.still ? 0.0F : (float) Math.exp(-9.0F * this.dt);
        if (Math.abs(q.over) < 0.1F) {
            q.over = 0.0F;
        }
        this.clip(x, y, w, h);
        this.push();

        this.tr(x, y - Math.round((q.y + q.over) * this.s) / this.s);
        body.draw(q.y, h);
        this.pop();
        this.unclip();
        return q;
    }

    public static final class Focus {
        public final String id;
        public String value;
        public int caret;

        public boolean all;

        float clicked = Float.NaN;
        int max;
        boolean digits;
        java.util.function.Consumer<String> set;
        java.util.function.Consumer<String> enter;
        Runnable left;

        Focus(String id) {
            this.id = id;
        }
    }

    public Focus focus;

    public void blur() {
        Focus was = this.focus;
        this.focus = null;
        if (was != null && was.left != null) {
            was.left.run();
        }
    }

    public static final class Field {
        public boolean on, caret, over;
        public float t;
        public String value;
        public int at;
    }

    public Field field(String id, float x, float y, float w, float h, String value, int max, boolean digits,
                       java.util.function.Consumer<String> set, java.util.function.Consumer<String> enter, Runnable left) {
        Act act = Act.click(null);
        act.click = (px, py) -> {
            boolean had = this.focus != null && this.focus.id.equals(id);
            this.focus(id, had ? this.focus.value : value, max, digits, set, enter, left);

            this.focus.all = digits && !had;
            this.focus.clicked = digits && !had ? Float.NaN : px;
            this.play("type");
        };
        Touch t = this.hit(id, x, y, w, h, act.keep());
        Field f = new Field();
        f.on = this.focus != null && this.focus.id.equals(id);
        if (f.on) {
            this.focus.set = set;
            this.focus.enter = enter;
            this.focus.left = left;
            f.value = this.focus.value;
            f.at = this.focus.caret;
        } else {
            f.value = value;
            f.at = value.length();
        }
        f.over = t.over;
        f.t = t.t;
        f.caret = f.on && this.now % 1000.0 < 560.0;
        return f;
    }

    public void typed(Field f, float x, float y, float w, Fonts.Face face, float size, int c, int caret, float align, boolean secret) {
        String t = f.value;
        if (secret) {
            StringBuilder dots = new StringBuilder();
            for (int i = 0; i < t.length(); i++) {
                dots.append('\u2022');
            }
            t = dots.toString();
        }
        int at = Math.max(0, Math.min(f.at, t.length()));
        if (!f.on) {
            t = this.trim(t, face, size, w);
            this.text(t, x, y, face, size, c, align);
            return;
        }
        int from = 0, to = t.length();
        while (from < at && width(face, t.substring(from, at), size) > w - 4.0F) {
            from++;
        }
        while (to > at && width(face, t.substring(from, to), size) > w - 2.0F) {
            to--;
        }
        String part = t.substring(from, to);
        float left = align == 0.0F ? x : x - width(face, part, size);
        if (this.focus != null && !Float.isNaN(this.focus.clicked)) {
            int i = from;
            while (i < to && left + (width(face, t.substring(from, i), size) + width(face, t.substring(from, i + 1), size)) / 2.0F < this.focus.clicked) {
                i++;
            }
            this.focus.clicked = Float.NaN;
            this.focus.caret = at = i;
        }
        if (this.focus != null && this.focus.all && !t.isEmpty()) {
            this.rr(left - 1.5F, y - size * 0.68F, width(face, part, size) + 3.0F, size * 1.36F, 2.0F, Col.fade(caret, 0.3F));
        }
        this.text(part, left, y, face, size, c);
        if (f.caret) {
            this.rect(left + width(face, t.substring(from, at), size) + 0.3F, y - size * 0.62F, 1.0F, size * 1.24F, caret);
        }
    }

    public void focus(String id, String value, int max, boolean digits, java.util.function.Consumer<String> set,
                      java.util.function.Consumer<String> enter, Runnable left) {
        Focus q = new Focus(id);
        q.value = value;
        q.caret = value.length();
        q.max = max;
        q.digits = digits;
        q.set = set;
        q.enter = enter;
        q.left = left;
        Focus was = this.focus;
        this.focus = q;
        if (was != null && !was.id.equals(id) && was.left != null) {
            was.left.run();
        }
    }

    public boolean key(char typed, int code, boolean ctrl) {
        Focus q = this.focus;
        if (q == null) {
            return false;
        }
        String v = q.value;
        q.caret = Math.max(0, Math.min(q.caret, v.length()));
        if (ctrl && code == org.lwjgl.input.Keyboard.KEY_A) {
            q.all = !v.isEmpty();
            q.caret = v.length();
            return true;
        }
        if (ctrl && code == org.lwjgl.input.Keyboard.KEY_X) {
            net.minecraft.client.gui.GuiScreen.setClipboardString(v);
            q.all = true;
            code = org.lwjgl.input.Keyboard.KEY_BACK;
            ctrl = false;
        }
        boolean all = q.all && !(ctrl && code == org.lwjgl.input.Keyboard.KEY_C);
        if (all) {
            q.all = false;
            boolean typing = ctrl ? code == org.lwjgl.input.Keyboard.KEY_V : net.minecraft.util.ChatAllowedCharacters.isAllowedCharacter(typed);
            if (code == org.lwjgl.input.Keyboard.KEY_BACK || code == org.lwjgl.input.Keyboard.KEY_DELETE || typing) {
                v = "";
                q.caret = 0;
            } else if (code != org.lwjgl.input.Keyboard.KEY_LEFT && code != org.lwjgl.input.Keyboard.KEY_RIGHT && code != org.lwjgl.input.Keyboard.KEY_HOME
                    && code != org.lwjgl.input.Keyboard.KEY_END && code != org.lwjgl.input.Keyboard.KEY_ESCAPE && code != org.lwjgl.input.Keyboard.KEY_RETURN
                    && code != org.lwjgl.input.Keyboard.KEY_NUMPADENTER) {
                q.all = true;
            }
        }
        switch (code) {
            case org.lwjgl.input.Keyboard.KEY_ESCAPE:
                this.blur();
                return true;
            case org.lwjgl.input.Keyboard.KEY_RETURN:
            case org.lwjgl.input.Keyboard.KEY_NUMPADENTER:
                this.focus = null;
                if (q.enter != null) {
                    q.enter.accept(q.value);
                }
                return true;
            case org.lwjgl.input.Keyboard.KEY_BACK:
                if (ctrl) {
                    int i = q.caret;
                    while (i > 0 && v.charAt(i - 1) == ' ') {
                        i--;
                    }
                    while (i > 0 && v.charAt(i - 1) != ' ') {
                        i--;
                    }
                    v = v.substring(0, i) + v.substring(q.caret);
                    q.caret = i;
                } else if (q.caret > 0) {
                    v = v.substring(0, q.caret - 1) + v.substring(q.caret);
                    q.caret--;
                }
                break;
            case org.lwjgl.input.Keyboard.KEY_DELETE:
                if (q.caret < v.length()) {
                    v = v.substring(0, q.caret) + v.substring(q.caret + 1);
                }
                break;
            case org.lwjgl.input.Keyboard.KEY_LEFT:
                q.caret = Math.max(0, q.caret - 1);
                return true;
            case org.lwjgl.input.Keyboard.KEY_RIGHT:
                q.caret = Math.min(v.length(), q.caret + 1);
                return true;
            case org.lwjgl.input.Keyboard.KEY_HOME:
                q.caret = 0;
                return true;
            case org.lwjgl.input.Keyboard.KEY_END:
                q.caret = v.length();
                return true;
            default:
                String add = null;
                if (ctrl && code == org.lwjgl.input.Keyboard.KEY_V) {
                    add = net.minecraft.client.gui.GuiScreen.getClipboardString();
                } else if (ctrl && code == org.lwjgl.input.Keyboard.KEY_C) {
                    net.minecraft.client.gui.GuiScreen.setClipboardString(v);
                    return true;
                } else if (!ctrl && net.minecraft.util.ChatAllowedCharacters.isAllowedCharacter(typed)) {
                    add = String.valueOf(typed);
                }
                if (add == null) {
                    return false;
                }
                StringBuilder clean = new StringBuilder();
                for (char ch : add.toCharArray()) {
                    if (net.minecraft.util.ChatAllowedCharacters.isAllowedCharacter(ch) && (!q.digits || "-.0123456789".indexOf(ch) >= 0)
                            && v.length() + clean.length() < q.max) {
                        clean.append(ch);
                    }
                }
                v = v.substring(0, q.caret) + clean + v.substring(q.caret);
                q.caret += clean.length();
        }
        if (!v.equals(q.value)) {
            q.value = v;
            if (q.set != null) {
                q.set.accept(v);
            }
            this.play("type");
        }
        return true;
    }

    public void delete() {
        this.pics.clear();
        this.sheet.delete();
    }
}
