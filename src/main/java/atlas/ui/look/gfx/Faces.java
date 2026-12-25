package atlas.ui.look.gfx;

import java.util.Random;

public final class Faces {
    private static final String[][] LOOKS = {{"#F0C8A0", "#6B4326", "#2F4FA0"}, {"#F2CFB0", "#D8A64E", "#2E7A49"}, {"#C98F62", "#241C1A", "#4B2E1D"},
            {"#8D5B3C", "#1B1614", "#2A1A12"}, {"#F3D3BD", "#A5452A", "#3B7A8C"}, {"#E2B48C", "#3A2A22", "#5B7A2F"}, {"#F4DAC8", "#C9CCD6", "#4A5FA8"},
            {"#EBC19B", "#3E4F8F", "#1D2A55"}, {"#A9764F", "#5A2E1C", "#20302A"}};
    private static final java.util.Map<String, int[]> KNOWN = new java.util.concurrent.ConcurrentHashMap<String, int[]>();

    private Faces() {
    }

    public static int[] of(String name) {
        int[] g = KNOWN.get(name);
        if (g == null) {
            KNOWN.put(name, g = make(name));
        }
        return g;
    }

    private static int[] make(String name) {
        Random r = new Random(Col.hash("face" + name));
        String[] l = LOOKS[r.nextInt(LOOKS.length)];
        int skin = Col.of(l[0]), hair = Col.of(l[1]), eye = Col.of(l[2]), fringe = r.nextInt(4), black = 0xFF000000;
        boolean beard = r.nextFloat() < 0.22F, band = r.nextFloat() < 0.3F;
        int bandOf = Col.of(new String[]{"#D64545", "#3C9D6B", "#F0B93A", "#5C6BD6"}[r.nextInt(4)]);
        int[] g = new int[64];
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 8; x++) {
                int c = Col.mix(skin, black, (x * 7 + y * 13) % 5 * 0.012F);
                boolean over = y < 2 || y == 2 && (fringe == 0 || fringe == 1 && x < 5 || fringe == 2 && (x < 2 || x > 5) || fringe == 3 && x > 1) || y < 4 && (x == 0 || x == 7);
                if (over) {
                    c = Col.mix(hair, black, (x * 5 + y * 3) % 4 * 0.05F);
                }
                if (band && y == 1) {
                    c = bandOf;
                }
                if (y == 4 && (x == 1 || x == 6)) {
                    c = 0xFFFFFFFF;
                }
                if (y == 4 && (x == 2 || x == 5)) {
                    c = eye;
                }
                if (y == 5 && (x == 3 || x == 4)) {
                    c = Col.mix(skin, 0xFF7A3A26, 0.22F);
                }
                if (y == 6 && x > 2 && x < 5) {
                    c = Col.mix(skin, 0xFF7A2E2A, 0.5F);
                }
                if (beard && (y == 7 || y == 6 && (x < 3 || x > 4))) {
                    c = hair;
                }
                g[y * 8 + x] = c;
            }
        }
        return g;
    }

    public static void paint(Art a, String name) {
        int[] g = of(name);
        float z = a.w / 8.0F;
        for (int i = 0; i < 64; i++) {
            a.rect(i % 8 * z, (i >> 3) * z, z + 0.02F, z + 0.02F, g[i]);
        }
    }
}
