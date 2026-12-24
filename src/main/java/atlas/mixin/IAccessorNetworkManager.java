package atlas.mixin;

import io.netty.util.concurrent.Future;
import io.netty.util.concurrent.GenericFutureListener;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@SideOnly(Side.CLIENT)
@Mixin({NetworkManager.class})
public interface IAccessorNetworkManager {
    @Invoker
    void callDispatchPacket(Packet<?> packet, GenericFutureListener<? extends Future<? super Void>>[] listeners);
}
