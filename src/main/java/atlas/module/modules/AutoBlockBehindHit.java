package atlas.module.modules;

import atlas.management.HitTimer;
import atlas.util.DiagNotes;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;

final class AutoBlockBehindHit {
    private static final Minecraft mc = Minecraft.getMinecraft();

    private static final double NEAR = 3.6;

    enum Drop { KEEP, HURT, OUT_OF_REACH, OUR_TURN, LONG_ENOUGH }

    private final HitWindow window = new HitWindow();
    private EntityLivingBase target;
    private int tick;
    private int targetHurt;
    private int ownHurt;
    private boolean hurtNow;

    private int raised;
    private int ticksUp;
    private final int[] why = new int[Drop.values().length];

    void clear() {
        this.window.clear();
        this.target = null;
        this.ownHurt = 0;
        this.hurtNow = false;
    }

    void tick() {
        this.tick++;
        int hurt = mc.thePlayer.hurtTime;
        this.hurtNow = hurt > this.ownHurt;
        this.ownHurt = hurt;
        if (this.target == null) {
            return;
        }
        if (this.target.isDead || this.target.worldObj != mc.theWorld) {
            this.clear();
            return;
        }
        int trip = trip();
        this.window.tick(this.tick, trip);
        if (this.target.hurtTime > this.targetHurt) {
            this.window.hurt(this.tick, trip);
        }
        this.targetHurt = this.target.hurtTime;
    }

    boolean counts(Entity hit) {
        if (!(hit instanceof EntityLivingBase)) {
            return false;
        }
        if (hit != this.target) {
            this.target = (EntityLivingBase) hit;
            this.targetHurt = this.target.hurtTime;
            this.window.seed(this.tick, this.targetHurt, trip());
        }
        boolean counts = this.window.until(this.tick) <= 0;
        this.window.sent(this.tick);
        return counts;
    }

    void raised() {
        this.raised++;
    }

    static Drop drop(int held, int most, boolean hurtNow, boolean canHit, boolean ourTurn) {
        if (hurtNow) {
            return Drop.HURT;
        }
        if (held >= most) {
            return Drop.LONG_ENOUGH;
        }
        if (held < 1) {
            return Drop.KEEP;
        }
        return ourTurn ? Drop.OUR_TURN : canHit ? Drop.KEEP : Drop.OUT_OF_REACH;
    }

    boolean down(int held, int most, AutoBlockFirstHit ahead) {
        EntityLivingBase enemy = this.target;
        boolean ourTurn = enemy != null && this.window.until(this.tick) <= 1 && BlockHit.boxDistance(enemy) <= NEAR;
        boolean canHit = !(enemy instanceof EntityPlayer) || ahead.canHit((EntityPlayer) enemy);
        Drop drop = drop(held, most, this.hurtNow, canHit, ourTurn);
        if (drop == Drop.KEEP) {
            return false;
        }
        this.ticksUp += held;
        this.why[drop.ordinal()]++;
        return true;
    }

    void report() {
        if (this.raised > 0) {
            DiagNotes.note("AutoBlock", String.format("block-hit: up %d times, %.1f ticks each | down: hurt %d, enemy out of reach %d, our next hit %d, long enough %d",
                    this.raised, this.ticksUp / (double) this.raised, this.why[Drop.HURT.ordinal()], this.why[Drop.OUT_OF_REACH.ordinal()],
                    this.why[Drop.OUR_TURN.ordinal()], this.why[Drop.LONG_ENOUGH.ordinal()]));
        }
        this.raised = 0;
        this.ticksUp = 0;
        java.util.Arrays.fill(this.why, 0);
    }

    private static int trip() {
        return Math.max(1, HitTimer.ticks() + 1);
    }
}
