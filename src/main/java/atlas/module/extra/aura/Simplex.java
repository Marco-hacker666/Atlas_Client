package atlas.module.extra.aura;

final class Simplex {
    private static final int[][] GRAD = {
            {1, 1}, {-1, 1}, {1, -1}, {-1, -1}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}
    };
    private static final short[] PERM = new short[512];
    private static final double F2 = 0.5 * (Math.sqrt(3.0) - 1.0);
    private static final double G2 = (3.0 - Math.sqrt(3.0)) / 6.0;

    static {
        short[] p = new short[256];
        for (short i = 0; i < 256; i++) {
            p[i] = i;
        }
        java.util.Random random = new java.util.Random(0x5EEDL);
        for (int i = 255; i > 0; i--) {
            int j = random.nextInt(i + 1);
            short t = p[i];
            p[i] = p[j];
            p[j] = t;
        }
        for (int i = 0; i < 512; i++) {
            PERM[i] = p[i & 255];
        }
    }

    private Simplex() {
    }

    private static int floor(double x) {
        int xi = (int) x;
        return x < xi ? xi - 1 : xi;
    }

    private static double corner(int gi, double x, double y) {
        double t = 0.5 - x * x - y * y;
        if (t < 0.0) {
            return 0.0;
        }
        t *= t;
        int[] g = GRAD[gi & 7];
        return t * t * (g[0] * x + g[1] * y);
    }

    static double noise(double xin, double yin) {
        double s = (xin + yin) * F2;
        int i = floor(xin + s);
        int j = floor(yin + s);
        double t = (i + j) * G2;
        double x0 = xin - (i - t);
        double y0 = yin - (j - t);
        int i1 = x0 > y0 ? 1 : 0;
        int j1 = x0 > y0 ? 0 : 1;
        double x1 = x0 - i1 + G2;
        double y1 = y0 - j1 + G2;
        double x2 = x0 - 1.0 + 2.0 * G2;
        double y2 = y0 - 1.0 + 2.0 * G2;
        int ii = i & 255;
        int jj = j & 255;
        double n0 = corner(PERM[ii + PERM[jj]], x0, y0);
        double n1 = corner(PERM[ii + i1 + PERM[jj + j1]], x1, y1);
        double n2 = corner(PERM[ii + 1 + PERM[jj + 1]], x2, y2);
        return 70.0 * (n0 + n1 + n2);
    }
}
