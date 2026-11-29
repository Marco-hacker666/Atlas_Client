package atlas.mixin;

import atlas.module.modules.AntiStrike;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraftforge.client.GuiIngameForge;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@SideOnly(Side.CLIENT)
@Mixin(GuiIngameForge.class)
public abstract class MixinAntiStrikeToolTip {
    @Inject(method = "renderToolHightlight", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void atlas$hideToolTips(ScaledResolution resolution, CallbackInfo ci) {
        if (AntiStrike.hidesToolTips()) {
            ci.cancel();
        }
    }
}
