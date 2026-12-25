package atlas.mixin;

import atlas.ui.look.Looks;
import net.minecraft.client.LoadingScreenRenderer;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@SideOnly(Side.CLIENT)
@Mixin(LoadingScreenRenderer.class)
public abstract class MixinLookLoading {
    @Shadow
    private String message;
    @Shadow
    private String currentlyDisplayedText;

    @Inject(method = "setLoadingProgress", at = @At("HEAD"), cancellable = true)
    private void atlasLoading(int progress, CallbackInfo ci) {
        if (Looks.loading(this.message, this.currentlyDisplayedText, progress)) {
            ci.cancel();
        }
    }
}
