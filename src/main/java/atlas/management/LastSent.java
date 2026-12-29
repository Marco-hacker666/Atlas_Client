package atlas.management;

import atlas.mixin.IAccessorEntityPlayerSP;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;

public final class LastSent {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private final double x;
    private final double y;
    private final double z;
    private final double motionX;
    private final double motionY;
    private final double motionZ;
    private final boolean ground;
    private final boolean sprint;

    private LastSent(EntityPlayerSP p) {
        this.x = p.posX;
        this.y = p.posY;
        this.z = p.posZ;
        this.motionX = p.motionX;
        this.motionY = p.motionY;
        this.motionZ = p.motionZ;
        this.ground = p.onGround;
        this.sprint = p.isSprinting();
    }

    static LastSent now() {
        return mc == null || mc.thePlayer == null ? null : new LastSent(mc.thePlayer);
    }

    public double y() {
        return this.y;
    }

    void restore(double[] push, boolean serverSprint, boolean serverSneak) {
        EntityPlayerSP p = mc.thePlayer;
        p.setPosition(this.x, this.y, this.z);
        p.prevPosX = p.lastTickPosX = this.x;
        p.prevPosY = p.lastTickPosY = this.y;
        p.prevPosZ = p.lastTickPosZ = this.z;
        p.motionX = push != null ? push[0] : this.motionX;
        p.motionY = push != null ? push[1] : this.motionY;
        p.motionZ = push != null ? push[2] : this.motionZ;
        p.onGround = this.ground;
        p.fallDistance = 0.0F;
        p.setSprinting(this.sprint);
        IAccessorEntityPlayerSP sent = (IAccessorEntityPlayerSP) p;
        sent.setServerSprintState(serverSprint);
        sent.setServerSneakState(serverSneak);

        sent.setPositionUpdateTicks(20);
    }
}
