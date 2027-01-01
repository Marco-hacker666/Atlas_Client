package atlas.ui.look.gfx;

import atlas.util.shader.ShaderUtil;
import org.lwjgl.opengl.GL20;

final class GlassProgram extends ShaderUtil {
    private final int[] places;
    private final int[] held;
    private final boolean[] known;

    GlassProgram(String vertex, String fragment, String... names) {
        super(vertex, fragment);
        this.places = new int[names.length];
        this.held = new int[names.length * 4];
        this.known = new boolean[names.length];
        for (int i = 0; i < names.length; i++) {
            this.places[i] = this.getUniform(names[i]);
        }
    }

    private boolean same(int at, int a, int b, int c, int d) {
        int i = at * 4;
        int[] h = this.held;
        if (this.known[at] && h[i] == a && h[i + 1] == b && h[i + 2] == c && h[i + 3] == d) {
            return true;
        }
        h[i] = a;
        h[i + 1] = b;
        h[i + 2] = c;
        h[i + 3] = d;
        this.known[at] = true;
        return false;
    }

    private static int bits(float v) {
        return Float.floatToRawIntBits(v);
    }

    void number(int at, int v) {
        if (this.places[at] != -1 && !this.same(at, v, 0, 0, 0)) {
            GL20.glUniform1i(this.places[at], v);
        }
    }

    void set(int at, float a) {
        if (this.places[at] != -1 && !this.same(at, bits(a), 0, 0, 0)) {
            GL20.glUniform1f(this.places[at], a);
        }
    }

    void set(int at, float a, float b) {
        if (this.places[at] != -1 && !this.same(at, bits(a), bits(b), 0, 0)) {
            GL20.glUniform2f(this.places[at], a, b);
        }
    }

    void set(int at, float a, float b, float c, float d) {
        if (this.places[at] != -1 && !this.same(at, bits(a), bits(b), bits(c), bits(d))) {
            GL20.glUniform4f(this.places[at], a, b, c, d);
        }
    }
}
