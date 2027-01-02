package atlas.shot;

public final class Clock {
    private static volatile boolean frozen;
    private static volatile long ms = 1_800_000_000_000L;
    private static volatile long ns = 5_000_000_000_000L;
    private static volatile Thread main;

    public static void freeze() { main = Thread.currentThread(); frozen = true; reset(); }
    public static void thaw() { frozen = false; }
    public static void reset() { ms = 1_800_000_000_000L; }
    public static void step(int by) { ms += by; ns += by * 1_000_000L; }
    public static long millis() { return frozen && Thread.currentThread() == main ? ms : System.currentTimeMillis(); }
    public static long nanos() { return frozen && Thread.currentThread() == main ? ns : System.nanoTime(); }
}
