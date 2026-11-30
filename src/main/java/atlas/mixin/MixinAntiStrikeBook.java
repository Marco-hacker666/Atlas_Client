package atlas.mixin;

import atlas.module.modules.AntiStrike;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiScreenBook;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;
import org.spongepowered.asm.mixin.Shadow;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@SideOnly(Side.CLIENT)
@Mixin(GuiScreenBook.class)
public abstract class MixinAntiStrikeBook extends GuiScreen {
    private static final ResourceLocation ATLAS_BOOK = new ResourceLocation("textures/gui/book.png");

    @Shadow
    private int bookImageWidth;

    @Shadow
    private int bookImageHeight;

    @Inject(method = "drawScreen", at = @At("HEAD"), cancellable = true, require = 0)
    private void atlas$hideBooks(int mouseX, int mouseY, float partialTicks, CallbackInfo ci) {
        if (!AntiStrike.hidesBooks()) {
            return;
        }
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        this.mc.getTextureManager().bindTexture(ATLAS_BOOK);
        int left = (this.width - this.bookImageWidth) / 2;
        this.drawTexturedModalRect(left, 2, 0, 0, this.bookImageWidth, this.bookImageHeight);
        for (GuiButton button : this.buttonList) {
            button.drawButton(this.mc, mouseX, mouseY);
        }
        ci.cancel();
    }
}
