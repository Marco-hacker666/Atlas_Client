package atlas.mixin;

import atlas.ui.look.Dress;
import net.minecraft.client.gui.GuiTextField;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@SideOnly(Side.CLIENT)
@Mixin(GuiTextField.class)
public abstract class MixinLookGuiTextField {
    @Shadow
    public int xPosition;
    @Shadow
    public int yPosition;
    @Shadow
    public int width;
    @Shadow
    public int height;
    @Shadow
    private boolean enableBackgroundDrawing;
    @Shadow
    private boolean isFocused;
    @Shadow
    private boolean isEnabled;
    @Shadow
    private boolean visible;

    @Inject(method = "drawTextBox", at = @At("HEAD"))
    private void atlasField(CallbackInfo ci) {
        if (this.visible && this.enableBackgroundDrawing && Dress.on()) {
            Dress.field(this.xPosition, this.yPosition, this.width, this.height, this.isFocused, this.isEnabled);
        }
    }
}
