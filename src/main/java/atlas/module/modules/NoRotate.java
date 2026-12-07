package atlas.module.modules;

import atlas.event.EventTarget;
import atlas.event.types.EventType;
import atlas.events.LoadWorldEvent;
import atlas.events.PacketEvent;
import atlas.module.Module;
import atlas.util.PacketUtil;
import atlas.util.RandomUtil;
import atlas.util.RotationUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.network.play.client.C03PacketPlayer.C06PacketPlayerPosLook;
import net.minecraft.network.play.server.S01PacketJoinGame;
import net.minecraft.network.play.server.S02PacketChat;
import net.minecraft.network.play.server.S07PacketRespawn;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.network.play.server.S08PacketPlayerPosLook.EnumFlags;

public class NoRotate extends Module {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private boolean reset = false;

    private volatile boolean awaitingTerrain = false;

    public NoRotate() {
        super("NoRotate", false);
    }

    @EventTarget(whenDisabled = true)
    public void onPacket(PacketEvent event) {
        if (event.getType() == EventType.RECEIVE) {
            if (event.getPacket() instanceof S01PacketJoinGame || event.getPacket() instanceof S07PacketRespawn) {
                this.awaitingTerrain = true;
            } else if (event.getPacket() instanceof S08PacketPlayerPosLook && this.awaitingTerrain) {
                this.awaitingTerrain = false;
                return;
            }
        }
        if (this.isEnabled() && event.getType() == EventType.RECEIVE && !event.isCancelled() && mc.thePlayer != null && mc.theWorld != null) {
            if (mc.thePlayer.rotationYaw != -180.0F || mc.thePlayer.rotationPitch != 0.0F) {
                if (event.getPacket() instanceof S02PacketChat) {
                    String msg = ((S02PacketChat) event.getPacket()).getChatComponent().getFormattedText();
                    if (msg.contains("§e§lProtect your bed and destroy the enemy beds.") || msg.contains("§eYou will respawn in §r§c1 §r§esecond!")) {
                        this.reset = true;
                    }
                }
                if (event.getPacket() instanceof S08PacketPlayerPosLook) {
                    if (this.reset) {
                        this.reset = false;
                        return;
                    }
                    S08PacketPlayerPosLook packet = (S08PacketPlayerPosLook) event.getPacket();
                    event.setCancelled(true);
                    double x = packet.getX();
                    double y = packet.getY();
                    double z = packet.getZ();
                    float yaw = packet.getYaw();
                    float pitch = packet.getPitch();
                    if (packet.func_179834_f().contains(EnumFlags.X)) {
                        x += mc.thePlayer.posX;
                    } else {
                        mc.thePlayer.motionX = 0.0;
                    }
                    if (packet.func_179834_f().contains(EnumFlags.Y)) {
                        y += mc.thePlayer.posY;
                    } else {
                        mc.thePlayer.motionY = 0.0;
                    }
                    if (packet.func_179834_f().contains(EnumFlags.Z)) {
                        z += mc.thePlayer.posZ;
                    } else {
                        mc.thePlayer.motionZ = 0.0;
                    }
                    if (packet.func_179834_f().contains(EnumFlags.X_ROT)) {
                        pitch += mc.thePlayer.rotationPitch;
                    }
                    if (packet.func_179834_f().contains(EnumFlags.Y_ROT)) {
                        yaw += mc.thePlayer.rotationYaw;
                    }
                    mc.thePlayer
                            .setPositionAndRotation(
                                    x,
                                    y,
                                    z,
                                    RotationUtil.quantizeAngle(mc.thePlayer.rotationYaw + RandomUtil.nextFloat(-0.01F, 0.01F)),
                                    RotationUtil.quantizeAngle(mc.thePlayer.rotationPitch + RandomUtil.nextFloat(-0.01F, 0.01F))
                            );
                    PacketUtil.sendPacketNoEvent(
                            new C06PacketPlayerPosLook(
                                    mc.thePlayer.posX, mc.thePlayer.getEntityBoundingBox().minY, mc.thePlayer.posZ, yaw % 360.0F, pitch % 360.0F, false
                            )
                    );
                }
            }
        }
    }

    @EventTarget(whenDisabled = true)
    public void onLoadWorld(LoadWorldEvent event) {
        this.reset = false;
    }

    @Override
    public void onDisabled() {
        this.reset = false;
    }
}
