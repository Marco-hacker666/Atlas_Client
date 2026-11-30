package atlas.mixin;

import atlas.module.modules.AntiStrike;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@SideOnly(Side.CLIENT)
@Mixin(targets = "net.minecraft.client.gui.MapItemRenderer$Instance")
public abstract class MixinAntiStrikeMap {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true, require = 0)
    private void atlas$hideMaps(boolean noOverlayRendering, CallbackInfo ci) {
        if (AntiStrike.hidesMaps()) {
            ci.cancel();
        }
    }
}
