package atlas.util;

public final class PushAnswer {
    public static final double JUMP = 0.42F;

    public static final double RUN = 0.45;
    private static final double ALLOWED = 0.32;

    private PushAnswer() {
    }

    public static double near(double push, double want) {
        return Math.max(push - ALLOWED, Math.min(push + ALLOWED, want));
    }
}
