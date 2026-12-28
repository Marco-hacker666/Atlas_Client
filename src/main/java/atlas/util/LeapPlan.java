package atlas.util;

/** In which ticks of a leap the speed is set, and to what. */
public final class LeapPlan {
    /** The jump itself is the first move, the one after it the first that may be faster. */
    private static final int FIRST = 1;

    private double speed;
    private int every;
    private int boosts;
    private double lift;
    private int liftsLeft;
    private int sinceLift;
    private int boosted;
    private boolean lifted;

    /**
     * @param speed  blocks in a step that is set
     * @param every  ticks between two of them
     * @param boosts how many of them in each arc
     * @param lift   how fast up when he would come down below the start
     * @param lifts  how often that happens
     */
    public void begin(double speed, int every, int boosts, double lift, int lifts) {
        this.speed = speed;
        this.every = Math.max(1, every);
        this.boosts = boosts;
        this.lift = lift;
        this.liftsLeft = lifts;
        this.sinceLift = 0;
        this.boosted = 0;
        this.lifted = false;
    }

    /** Asked once for every move in the air after the jump. @return speed ahead and up for this move, or null for an ordinary one */
    public double[] next(double y, double motionY, double startY) {
        this.sinceLift++;
        if (this.liftsLeft > 0 && PushStore.due(y, motionY, startY)) {
            this.liftsLeft--;
            this.sinceLift = 0;
            this.boosted = 1;
            this.lifted = true;
            return new double[]{this.speed, this.lift};
        }
        int first = this.lifted ? 0 : FIRST;
        if (this.boosted < this.boosts && this.sinceLift >= first && (this.sinceLift - first) % this.every == 0) {
            this.boosted++;
            return new double[]{this.speed, motionY};
        }
        return null;
    }
}
