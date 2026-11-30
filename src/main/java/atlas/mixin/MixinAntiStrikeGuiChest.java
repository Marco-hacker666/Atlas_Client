package atlas.mixin;

import atlas.module.modules.AntiStrike;
import net.minecraft.client.gui.inventory.GuiChest;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@SideOnly(Side.CLIENT)
@Mixin(GuiChest.class)
public abstract class MixinAntiStrikeGuiChest {
    @Inject(method = "drawGuiContainerForegroundLayer", at = @At("HEAD"), cancellable = true, require = 0)
    private void atlas$hideChestNames(int mouseX, int mouseY, CallbackInfo ci) {
        if (AntiStrike.hidesChestNames()) {
            ci.cancel();
        }
    }
}
