package atlas.mixin;

import atlas.ui.look.Dress;
import net.minecraft.client.gui.Gui;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@SideOnly(Side.CLIENT)
@Mixin(Gui.class)
public abstract class MixinLookGui {
    @Inject(method = "drawRect", at = @At("HEAD"), cancellable = true)
    private static void atlasRect(int left, int top, int right, int bottom, int color, CallbackInfo ci) {
        if (Dress.on() && Dress.rect(left, top, right, bottom, color)) {
            ci.cancel();
        }
    }

    @Inject(method = "drawGradientRect", at = @At("HEAD"), cancellable = true)
    private void atlasGradient(int left, int top, int right, int bottom, int startColor, int endColor, CallbackInfo ci) {
        if (Dress.on() && Dress.rect(left, top, right, bottom, startColor)) {
            ci.cancel();
        }
    }

    @Inject(method = "drawTexturedModalRect(IIIIII)V", at = @At("HEAD"), cancellable = true)
    private void atlasKnob(int x, int y, int textureX, int textureY, int width, int height, CallbackInfo ci) {
        if (Dress.muted()) {
            ci.cancel();
        }
    }
}
