package atlas.mixin;

import atlas.ui.look.Dress;
import net.minecraft.client.gui.GuiScreen;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@SideOnly(Side.CLIENT)
@Mixin(GuiScreen.class)
public abstract class MixinLookGuiScreen {
    @Shadow
    public int width;
    @Shadow
    public int height;

    @Inject(method = "drawWorldBackground", at = @At("HEAD"), cancellable = true)
    private void atlasGround(int tint, CallbackInfo ci) {
        if (Dress.ground()) {
            ci.cancel();
        }
    }

    @Inject(method = "drawBackground", at = @At("HEAD"), cancellable = true)
    private void atlasDirt(int tint, CallbackInfo ci) {
        if (Dress.ground()) {
            ci.cancel();
        }
    }

    @Inject(method = "drawHoveringText(Ljava/util/List;II)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void atlasTip(List<String> lines, int x, int y, CallbackInfo ci) {
        if (Dress.on()) {
            ci.cancel();
            Dress.tip(lines, x, y, this.width, this.height);
        }
    }
}
