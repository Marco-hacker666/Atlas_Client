package atlas.ui.look.gfx;

public final class Noise {
    private final int seed;

    public Noise(String name) {
        this.seed = Col.hash(name);
    }

    private float cell(int x, int y) {
        int n = x * 374761393 + y * 668265263 ^ this.seed;
        n = (n ^ n >>> 13) * 1274126177;
        return ((n ^ n >>> 16) >>> 8) / 16777215.0F;
    }

    private float smooth(float x, float y) {
        int i = (int) Math.floor(x), j = (int) Math.floor(y);
        float a = x - i, b = y - j;
        a = a * a * (3.0F - 2.0F * a);
        b = b * b * (3.0F - 2.0F * b);
        return Col.lerp(Col.lerp(this.cell(i, j), this.cell(i + 1, j), a), Col.lerp(this.cell(i, j + 1), this.cell(i + 1, j + 1), a), b);
    }

    public float at(float x, float y, int octaves) {
        float s = 0.0F, a = 0.5F, t = 0.0F;
        for (int i = 0; i < octaves; i++) {
            s += this.smooth(x, y) * a;
            t += a;
            x = x * 2.03F + 11.3F;
            y = y * 2.03F + 7.7F;
            a *= 0.5F;
        }
        return s / t;
    }
}
