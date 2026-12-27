package atlas.util;

public final class SilentTick {
    private static volatile boolean asked;

    private SilentTick() {
    }

    public static void ask() {
        asked = true;
    }

    public static void clear() {
        asked = false;
    }

    public static boolean take() {
        boolean now = asked;
        asked = false;
        return now;
    }
}
