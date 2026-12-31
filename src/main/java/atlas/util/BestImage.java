package atlas.util;

public final class BestImage {
    private BestImage() {
    }

    public static int letIn(double shown, double[] later, int due, double reach) {
        for (int i = later.length - 1; i >= due; i--) {
            if (later[i] <= reach) {
                return i + 1;
            }
        }
        double best = due > 0 ? later[due - 1] : shown;
        int in = due;
        if (best <= reach) {
            return in;
        }
        for (int i = due; i < later.length; i++) {
            if (later[i] < best) {
                best = later[i];
                in = i + 1;
            }
        }
        return in;
    }
}
