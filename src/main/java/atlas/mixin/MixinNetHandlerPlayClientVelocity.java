package atlas.mixin;

import atlas.module.modules.VelocityPorts;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.entity.Entity;
import net.minecraft.network.play.server.S12PacketEntityVelocity;
import net.minecraft.network.play.server.S27PacketExplosion;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@SideOnly(Side.CLIENT)
@Mixin(NetHandlerPlayClient.class)
public abstract class MixinNetHandlerPlayClientVelocity {
    @Inject(method = {"handleEntityVelocity"}, at = {@At("HEAD")})
    private void atlas$velocityStart(S12PacketEntityVelocity packet, CallbackInfo callbackInfo) {
        VelocityPorts.handlingVelocity(packet);
    }

    @Redirect(
            method = {"handleEntityVelocity"},
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/entity/Entity;setVelocity(DDD)V"
            )
    )
    private void atlas$velocityKeep(Entity entity, double x, double y, double z) {
        int keeps = VelocityPorts.velocityKeeps();
        if ((keeps & 1) != 0) {
            x = entity.motionX;
            z = entity.motionZ;
        }
        if ((keeps & 2) != 0) {
            y = entity.motionY;
        }
        entity.setVelocity(x, y, z);
    }

    @Inject(method = {"handleExplosion"}, at = {@At("TAIL")})
    private void atlas$explosionReset(S27PacketExplosion packet, CallbackInfo callbackInfo) {
        int resets = VelocityPorts.explosionResets(packet);
        EntityPlayerSP player = Minecraft.getMinecraft().thePlayer;
        if (resets == 0 || player == null) {
            return;
        }
        if ((resets & 1) != 0) {
            player.motionX = 0.0;
            player.motionZ = 0.0;
        }
        if ((resets & 2) != 0) {
            player.motionY = 0.0;
        }
    }
}
