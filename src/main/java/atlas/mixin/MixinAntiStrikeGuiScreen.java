package atlas.mixin;

import atlas.module.modules.AntiStrike;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@SideOnly(Side.CLIENT)
@Mixin(GuiScreen.class)
public abstract class MixinAntiStrikeGuiScreen {
    @Inject(method = "renderToolTip", at = @At("HEAD"), cancellable = true, require = 0)
    private void atlas$hideItemNames(ItemStack stack, int x, int y, CallbackInfo ci) {
        if (AntiStrike.hidesItemNames()) {
            ci.cancel();
        }
    }
}
