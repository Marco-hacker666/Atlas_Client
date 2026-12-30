package atlas.lb.combat;

/** While the sword only seems to be up, what is sent waits a few ticks, so that the server hardly sees it down (LiquidBounce NextGen port, GPL-3.0). */
public final class BlockBlink {
    private int ticks;

    public boolean tick(int most, boolean seemsUp, boolean up) {
        this.ticks++;
        if (!seemsUp || up || this.ticks >= most) {
            this.ticks = 0;
            return false;
        }
        return true;
    }

    public void letOut() {
        this.ticks = 0;
    }
}
