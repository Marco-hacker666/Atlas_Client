package atlas.management;

final class HitTotals {
    private final int[][] hits = new int[2][2];

    private final int[] costly = new int[2];
    private final float[] cost = new float[2];

    void clear() {
        for (int i = 0; i < 2; i++) {
            this.hits[i][0] = 0;
            this.hits[i][1] = 0;
            this.costly[i] = 0;
            this.cost[i] = 0.0F;
        }
    }

    void add(boolean next, boolean blocked, float health) {
        int b = blocked ? 1 : 0;
        this.hits[next ? 1 : 0][b]++;
        if (health > 0.0F) {
            this.costly[b]++;
            this.cost[b] += health;
        }
    }

    boolean any() {
        return this.hits[0][0] + this.hits[0][1] + this.hits[1][0] + this.hits[1][1] > 0;
    }

    private String share(int next) {
        return this.hits[next][1] + "/" + (this.hits[next][0] + this.hits[next][1]);
    }

    private String average(int blocked) {
        return this.costly[blocked] == 0 ? "-"
                : String.format("%.2f hp (%d)", this.cost[blocked] / this.costly[blocked], this.costly[blocked]);
    }

    @Override
    public String toString() {
        return "blocked: first hits " + this.share(0) + ", next hits " + this.share(1) + " | average blocked "
                + this.average(1) + ", open " + this.average(0);
    }
}
