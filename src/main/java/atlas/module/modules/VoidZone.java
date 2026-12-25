package atlas.module.modules;

final class VoidZone {
    static final int WAYS = 24;

    static final double SLACK = 1.0;

    static final int LINGER = 10;

    static final class Reading {
        final double edge;
        final double width;

        Reading(double edge, double width) {
            this.edge = edge;
            this.width = width;
        }

        boolean within(double distance, double bridge) {
            return this.edge <= distance || bridge > 0.0 && this.width <= bridge + 0.05;
        }

        @Override
        public String toString() {
            return (this.edge == Double.POSITIVE_INFINITY ? "no edge near" : String.format("edge %.1f", this.edge))
                    + (this.width == Double.POSITIVE_INFINITY ? "" : String.format(", %.1f wide", this.width));
        }
    }

    private Object target;
    private boolean on;
    private int nearAt;

    void forget() {
        this.target = null;
        this.on = false;
    }

    static Reading read(FlickPlan.Scene scene, double distance, double bridge) {
        double range = Math.max(distance, bridge) + SLACK;
        double[] edges = new double[WAYS];
        double edge = Double.POSITIVE_INFINITY;
        for (int way = 0; way < WAYS; way++) {
            edges[way] = edge(scene, way * 360.0 / WAYS, range);
            if (edges[way] < edge) {
                edge = edges[way];
            }
        }
        double width = Double.POSITIVE_INFINITY;
        for (int way = 0; way < WAYS / 2; way++) {
            if (edges[way] + edges[way + WAYS / 2] < width) {
                width = edges[way] + edges[way + WAYS / 2];
            }
        }
        return new Reading(edge, width);
    }

    private static double edge(FlickPlan.Scene scene, double way, double range) {
        double rough = FlickPlan.edge(scene, way, range);
        if (!(rough > 0.0)) {
            return rough;
        }
        double yaw = Math.toRadians(scene.straight + way);
        double off = rough + scene.half;
        double on = off - FlickPlan.PACE;
        for (int i = 0; i < 5; i++) {
            double middle = (on + off) / 2.0;
            if (FlickPlan.deep(scene.ground, scene.x - Math.sin(yaw) * middle, scene.floor, scene.z + Math.cos(yaw) * middle, scene.half)) {
                off = middle;
            } else {
                on = middle;
            }
        }
        return Math.max(0.0, off - scene.half);
    }

    boolean on(Object who, Reading reading, int tick, double distance, double bridge) {
        if (who != this.target) {
            this.target = who;
            this.on = false;
        }
        if (reading.within(distance, bridge)) {
            this.on = true;
            this.nearAt = tick;
        } else if (this.on && !reading.within(distance + SLACK, bridge > 0.0 ? bridge + SLACK : 0.0) && tick - this.nearAt > LINGER) {
            this.on = false;
        }
        return this.on;
    }
}
