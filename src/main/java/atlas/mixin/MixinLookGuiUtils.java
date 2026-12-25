package atlas.mixin;

import atlas.ui.look.Dress;
import net.minecraftforge.fml.client.config.GuiUtils;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@SideOnly(Side.CLIENT)
@Mixin(value = GuiUtils.class, remap = false)
public abstract class MixinLookGuiUtils {
    @Inject(method = "drawTexturedModalRect", at = @At("HEAD"), cancellable = true, require = 0)
    private static void atlasLook(int x, int y, int u, int v, int width, int height, float zLevel, CallbackInfo ci) {
        if (Dress.muted()) {
            ci.cancel();
        }
    }
}
