package atlas.mixin;

import atlas.ui.look.Dress;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraftforge.fml.client.config.GuiButtonExt;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@SideOnly(Side.CLIENT)
@Mixin(GuiButtonExt.class)
public abstract class MixinLookGuiButtonExt extends GuiButton {
    public MixinLookGuiButtonExt(int id, int x, int y, String text) {
        super(id, x, y, text);
    }

    @Inject(method = "drawButton", at = @At("HEAD"), cancellable = true, require = 0)
    private void atlasLook(Minecraft mc, int mouseX, int mouseY, CallbackInfo ci) {
        if (!Dress.on()) {
            return;
        }
        ci.cancel();
        if (!this.visible) {
            return;
        }
        this.hovered = mouseX >= this.xPosition && mouseY >= this.yPosition && mouseX < this.xPosition + this.width && mouseY < this.yPosition + this.height;
        Dress.muted(true);
        try {
            this.mouseDragged(mc, mouseX, mouseY);
        } finally {
            Dress.muted(false);
        }
        Dress.button(this, this.hovered);
    }
}
