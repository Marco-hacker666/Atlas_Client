package atlas.ui.look.gfx;

public final class Col {
    private Col() {
    }

    public static int of(String hex) {
        long v = Long.parseLong(hex.substring(1), 16);
        return hex.length() > 7 ? (int) ((v & 255) << 24 | v >>> 8) : (int) (0xFF000000L | v);
    }

    public static int argb(float a, int r, int g, int b) {
        return Math.round(clamp(a) * 255.0F) << 24 | r << 16 | g << 8 | b;
    }

    public static int fade(int c, float k) {
        return Math.round((c >>> 24) * clamp(k)) << 24 | c & 0xFFFFFF;
    }

    public static int mix(int a, int b, float t) {
        if (t <= 0.0F) {
            return a;
        }
        if (t >= 1.0F) {
            return b;
        }
        return ch(a >>> 24, b >>> 24, t) << 24 | ch(a >> 16 & 255, b >> 16 & 255, t) << 16
                | ch(a >> 8 & 255, b >> 8 & 255, t) << 8 | ch(a & 255, b & 255, t);
    }

    private static int ch(int a, int b, float t) {
        return Math.round(a + (b - a) * t);
    }

    public static float clamp(float v) {
        return v < 0.0F ? 0.0F : v > 1.0F ? 1.0F : v;
    }

    public static float clamp(float v, float a, float b) {
        return v < a ? a : v > b ? b : v;
    }

    public static int hsb(float h, float s, float b) {
        return java.awt.Color.HSBtoRGB(h, s, b);
    }

    public static float[] toHsb(int c) {
        return java.awt.Color.RGBtoHSB(c >> 16 & 255, c >> 8 & 255, c & 255, null);
    }

    public static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    public static float easeOut(float t) {
        float q = 1.0F - clamp(t);
        return 1.0F - q * q * q;
    }

    public static float easeInOut(float t) {
        t = clamp(t);
        float q = -2.0F * t + 2.0F;
        return t < 0.5F ? 4.0F * t * t * t : 1.0F - q * q * q / 2.0F;
    }

    public static int hash(String s) {
        int h = 0x811C9DC5;
        for (int i = 0; i < s.length(); i++) {
            h ^= s.charAt(i);
            h *= 16777619;
        }
        return h;
    }

    public static int pick(String s, int n) {
        return (int) ((hash(s) & 0xFFFFFFFFL) % n);
    }
}
