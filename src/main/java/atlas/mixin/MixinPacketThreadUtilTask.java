package atlas.mixin;

import atlas.module.modules.VelocityPorts;
import net.minecraft.network.INetHandler;
import net.minecraft.network.Packet;
import net.minecraft.network.play.INetHandlerPlayClient;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@SideOnly(Side.CLIENT)
@Mixin(targets = "net.minecraft.network.PacketThreadUtil$1")
public abstract class MixinPacketThreadUtilTask {
    @SuppressWarnings({"unchecked", "rawtypes"})
    @Redirect(
            method = "run",
            remap = false,
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/network/Packet;processPacket(Lnet/minecraft/network/INetHandler;)V",
                    remap = true
            ),
            require = 0
    )
    private void atlas$read(Packet packet, INetHandler handler) {
        if (handler instanceof INetHandlerPlayClient && VelocityPorts.read(packet)) {
            return;
        }
        packet.processPacket(handler);
    }
}
