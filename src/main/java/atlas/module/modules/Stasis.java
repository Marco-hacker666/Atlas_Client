package atlas.module.modules;

import atlas.event.EventTarget;
import atlas.event.types.EventType;
import atlas.events.LivingUpdateEvent;
import atlas.events.LoadWorldEvent;
import atlas.events.MoveInputEvent;
import atlas.events.PacketEvent;
import atlas.events.StrafeEvent;
import atlas.events.UpdateEvent;
import atlas.module.Module;
import net.minecraft.client.Minecraft;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;

public class Stasis extends Module {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private double savedMotionX;
    private double savedMotionY;
    private double savedMotionZ;

    private volatile S08PacketPlayerPosLook unanswered;

    private int tickCounter;
    private int phase;
    private static final int STASIS_TICKS = 45;
    private static final int RELEASE_TICKS = 1;

    public Stasis() {
        super("Stasis", false);
    }

    @Override
    public void onEnabled() {
        if (mc.thePlayer != null) {
            savedMotionX = mc.thePlayer.motionX;
            savedMotionY = mc.thePlayer.motionY;
            savedMotionZ = mc.thePlayer.motionZ;
        }
        this.unanswered = null;
        tickCounter = 0;
        phase = 0;
    }

    @EventTarget
    public void onUpdate(UpdateEvent event) {
        if (!this.isEnabled()) return;

        tickCounter++;

        if (phase == 0 && tickCounter >= STASIS_TICKS) {
            phase = 1;
            tickCounter = 0;
            mc.thePlayer.motionX = savedMotionX;
            mc.thePlayer.motionY = savedMotionY;
            mc.thePlayer.motionZ = savedMotionZ;
        } else if (phase == 1 && tickCounter >= RELEASE_TICKS) {
            phase = 0;
            tickCounter = 0;
            savedMotionX = mc.thePlayer.motionX;
            savedMotionY = mc.thePlayer.motionY;
            savedMotionZ = mc.thePlayer.motionZ;
        }

        if (phase == 0) {
            mc.thePlayer.motionX = 0.0;
            mc.thePlayer.motionZ = 0.0;
            mc.thePlayer.motionY = 0.0;
        }
        if (mc.thePlayer != null && mc.thePlayer.onGround) {
            this.setEnabled(false);
            return;
        }
    }

    @EventTarget
    public void onMoveInput(MoveInputEvent event) {
        if (this.isEnabled() && phase == 0) {
            mc.thePlayer.movementInput.moveForward = 0.0f;
            mc.thePlayer.movementInput.moveStrafe = 0.0f;
            mc.thePlayer.movementInput.jump = false;
            mc.thePlayer.movementInput.sneak = false;
        }
    }

    @EventTarget
    public void onLivingUpdate(LivingUpdateEvent event) {
        if (this.isEnabled() && phase == 0) {
            mc.thePlayer.motionX = 0.0;
            mc.thePlayer.motionY = 0.0;
            mc.thePlayer.motionZ = 0.0;
        }
    }

    @EventTarget
    public void onStrafe(StrafeEvent event) {
        if (this.isEnabled() && phase == 0) {
            event.setForward(0.0f);
            event.setStrafe(0.0f);
        }
    }

    @EventTarget
    public void onLoadWorld(LoadWorldEvent event) {
        this.unanswered = null;
        dropSavedMotion();
    }

    private void dropSavedMotion() {
        savedMotionX = 0.0;
        savedMotionY = 0.0;
        savedMotionZ = 0.0;
    }

    static boolean answers(C03PacketPlayer step, S08PacketPlayerPosLook to) {
        if (to == null || !(step instanceof C03PacketPlayer.C06PacketPlayerPosLook)) {
            return false;
        }
        java.util.Set<S08PacketPlayerPosLook.EnumFlags> relative = to.func_179834_f();
        return (relative.contains(S08PacketPlayerPosLook.EnumFlags.X) || Math.abs(step.getPositionX() - to.getX()) < 1.0E-4)
                && (relative.contains(S08PacketPlayerPosLook.EnumFlags.Y) || Math.abs(step.getPositionY() - to.getY()) < 1.0E-4)
                && (relative.contains(S08PacketPlayerPosLook.EnumFlags.Z) || Math.abs(step.getPositionZ() - to.getZ()) < 1.0E-4);
    }

    @EventTarget
    public void onSendPacket(PacketEvent e) {
        if (!this.isEnabled()) return;
        if (e.getType() == EventType.RECEIVE && e.getPacket() instanceof S08PacketPlayerPosLook) {
            this.unanswered = (S08PacketPlayerPosLook) e.getPacket();
            return;
        }
        if (e.getType() != EventType.SEND) return;
        if (!(e.getPacket() instanceof C03PacketPlayer)) return;
        if (answers((C03PacketPlayer) e.getPacket(), this.unanswered)) {
            this.unanswered = null;
            dropSavedMotion();
            return;
        }

        if (phase == 1) return;

        if (mc.thePlayer == null || mc.thePlayer.hurtTime != 0) {
            return;
        }
        if (!atlas.management.LagGuard.mayHold("Stasis", false, null)) {
            return;
        }

        if (!(e.getPacket() instanceof C03PacketPlayer.C05PacketPlayerLook)) {
            atlas.management.LagGuard.noteHeld("Stasis");
            e.setCancelled(true);
        }
    }

    @Override
    public void onDisabled() {
        if (mc.thePlayer != null) {
            mc.thePlayer.motionX = savedMotionX;
            mc.thePlayer.motionY = savedMotionY;
            mc.thePlayer.motionZ = savedMotionZ;
        }
        tickCounter = 0;
        phase = 0;
    }
}
