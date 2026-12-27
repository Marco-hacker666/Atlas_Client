package atlas.module.modules;

import atlas.mixin.IAccessorEntityLivingBase;
import atlas.util.MoveUtil;
import atlas.util.SneakPulse;
import net.minecraft.client.Minecraft;

final class PulseHop {
    private static final Minecraft mc = Minecraft.getMinecraft();

    private SneakPulse pulse = new SneakPulse();
    private boolean on;
    private boolean sneak;
    private double x;
    private double z;

    void reset() {
        this.pulse = new SneakPulse();
        this.on = false;
        this.sneak = false;
    }

    void tick(boolean may) {
        this.on = may && mc.thePlayer.movementInput != null && MoveUtil.isForwardPressed();
        if (!this.on) {
            this.sneak = false;
            return;
        }
        float way = this.aim();
        this.sneak = this.pulse.tick(mc.thePlayer.onGround, SneakPulse.aligned(way) && MoveUtil.getForwardValue() > 0);
    }

    void upright() {
        this.sneak = false;
        this.pulse.skip();
    }

    float aim() {
        float way = MoveUtil.adjustYaw(mc.thePlayer.rotationYaw, MoveUtil.getForwardValue(), MoveUtil.getLeftValue());
        double angle = Math.toRadians(way);
        this.x = -Math.sin(angle);
        this.z = Math.cos(angle);
        return way;
    }

    void input() {
        if (!this.on) {
            return;
        }
        if (this.sneak) {
            mc.thePlayer.movementInput.moveForward *= 0.3F;
            mc.thePlayer.movementInput.moveStrafe *= 0.3F;
            mc.thePlayer.movementInput.sneak = true;
        }
        mc.thePlayer.movementInput.jump = mc.thePlayer.onGround;
        if (mc.thePlayer.onGround) {
            ((IAccessorEntityLivingBase) mc.thePlayer).setJumpTicks(0);
        }
    }

    void step() {
        if (!this.on) {
            return;
        }
        boolean sprint = !this.sneak && mc.thePlayer.movementInput.moveForward >= 0.8F && !mc.thePlayer.isCollidedHorizontally
                && !mc.thePlayer.isUsingItem() && mc.thePlayer.getFoodStats().getFoodLevel() > 6;
        if (sprint != mc.thePlayer.isSprinting()) {
            mc.thePlayer.setSprinting(sprint);
        }
    }

    void strafe() {
        if (!this.on || mc.thePlayer.onGround) {
            return;
        }
        double push = this.pulse.push(mc.thePlayer.motionX, mc.thePlayer.motionZ, this.x, this.z);
        mc.thePlayer.motionX += this.x * push;
        mc.thePlayer.motionZ += this.z * push;
    }

    boolean sneaks() {
        return this.on && this.sneak;
    }

    int airTicks() {
        return this.pulse.airTicks();
    }

    double wayX() {
        return this.x;
    }

    double wayZ() {
        return this.z;
    }
}
