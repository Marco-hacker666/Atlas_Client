package atlas.module.extra.aura;

import net.minecraft.entity.EntityLivingBase;

public final class Hysteresis {
    private boolean pendingIncrease;
    private boolean pendingDecrease;
    private boolean canShrink = true;
    private boolean canExpand = true;
    private boolean within;
    private double pending;
    private double threshold;
    private double lastDistance;

    public double threshold() {
        return this.threshold;
    }

    public boolean within() {
        return this.within;
    }

    public void reset(Drawn range) {
        this.threshold = range.next();
        this.within = false;
        this.canShrink = true;
        this.canExpand = true;
        this.pendingDecrease = false;
        this.pendingIncrease = false;
    }

    public void update(EntityLivingBase target, EntityLivingBase previous, Drawn range, double distance) {
        if (target == null && previous != null && this.canExpand) {
            this.threshold = range.next();
            this.within = false;
            this.canExpand = false;
            this.canShrink = true;
            this.pendingIncrease = false;
            this.pendingDecrease = false;
            return;
        }
        if (target == null) {
            return;
        }
        if (distance < this.threshold && this.canShrink) {
            this.pending = range.next();
            this.canShrink = false;
            this.canExpand = true;
            if (this.pending >= this.threshold) {
                this.threshold = this.pending;
            } else {
                this.pendingDecrease = true;
            }
        }
        if (this.pendingDecrease && (distance > this.lastDistance || distance < this.pending)) {
            this.threshold = this.pending;
            this.pendingDecrease = false;
        }
        if (distance > this.threshold && this.canExpand) {
            this.pending = range.next();
            this.canExpand = false;
            this.canShrink = true;
            if (this.pending <= this.threshold) {
                this.threshold = this.pending;
            } else {
                this.pendingIncrease = true;
            }
        }
        if (this.pendingIncrease && (distance < this.lastDistance || distance > this.pending)) {
            this.threshold = this.pending;
            this.pendingIncrease = false;
        }
        this.lastDistance = distance;
        this.within = distance < this.threshold;
    }
}
