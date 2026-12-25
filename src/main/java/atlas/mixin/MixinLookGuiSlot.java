package atlas.mixin;

import atlas.ui.look.Dress;
import net.minecraft.client.gui.GuiSlot;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@SideOnly(Side.CLIENT)
@Mixin(GuiSlot.class)
public abstract class MixinLookGuiSlot {
    @Shadow
    public int width;
    @Shadow
    public int top;
    @Shadow
    public int bottom;
    @Shadow
    public int left;
    @Shadow
    public int right;
    @Shadow
    public int slotHeight;
    @Shadow
    protected int mouseX;
    @Shadow
    protected int mouseY;
    @Shadow
    protected float amountScrolled;
    @Shadow
    protected boolean field_178041_q;
    @Shadow
    protected boolean showSelectionBox;
    @Shadow
    protected boolean hasListHeader;
    @Shadow
    public int headerPadding;

    @Shadow
    protected abstract int getSize();

    @Shadow
    protected abstract boolean isSelected(int slot);

    @Shadow
    protected abstract int getContentHeight();

    @Shadow
    protected abstract void drawBackground();

    @Shadow
    protected abstract void func_178040_a(int slot, int x, int y);

    @Shadow
    protected abstract void drawSlot(int slot, int x, int y, int height, int mouseX, int mouseY);

    @Shadow
    protected abstract void drawListHeader(int x, int y, Tessellator tessellator);

    @Shadow
    protected abstract void func_148142_b(int mouseX, int mouseY);

    @Shadow
    protected abstract void bindAmountScrolled();

    @Shadow
    public abstract int func_148135_f();

    @Shadow
    public abstract int getListWidth();

    @Shadow
    protected abstract int getScrollBarX();

    @Inject(method = "drawScreen", at = @At("HEAD"), cancellable = true)
    private void atlasList(int mouseXIn, int mouseYIn, float ticks, CallbackInfo ci) {
        if (!Dress.on()) {
            return;
        }
        ci.cancel();
        if (!this.field_178041_q) {
            return;
        }
        this.mouseX = mouseXIn;
        this.mouseY = mouseYIn;
        this.drawBackground();
        this.bindAmountScrolled();
        GlStateManager.disableLighting();
        GlStateManager.disableFog();
        GlStateManager.disableDepth();
        Dress.list(this.left, this.top, this.right - this.left, this.bottom - this.top);
        Dress.cut(this.top, this.bottom);
        int x = this.left + this.width / 2 - this.getListWidth() / 2 + 2, y = this.top + 4 - (int) this.amountScrolled;
        if (this.hasListHeader) {
            this.drawListHeader(x, y, Tessellator.getInstance());
        }
        int n = this.getSize(), tall = this.slotHeight - 4;
        for (int i = 0; i < n; i++) {
            int at = y + i * this.slotHeight + this.headerPadding;
            if (at > this.bottom || at + tall < this.top) {
                this.func_178040_a(i, x, at);
                continue;
            }
            if (this.showSelectionBox && this.isSelected(i)) {
                Dress.chosen(this.left + this.width / 2.0F - this.getListWidth() / 2.0F, at - 2, this.getListWidth(), tall + 4);
            }
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            this.drawSlot(i, x, at, tall, mouseXIn, mouseYIn);
        }
        Dress.uncut();
        int over = this.func_148135_f();
        if (over > 0) {
            float full = this.getContentHeight(), show = this.bottom - this.top;
            Dress.bar(this.getScrollBarX(), this.top, show, this.amountScrolled / full, Math.min(1.0F, (this.amountScrolled + show) / full));
        }
        this.func_148142_b(mouseXIn, mouseYIn);
        GlStateManager.enableTexture2D();
        GlStateManager.shadeModel(7424);
        GlStateManager.enableAlpha();
        GlStateManager.disableBlend();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }
}
