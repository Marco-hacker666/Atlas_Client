package atlas.mixin;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiScreen;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@SideOnly(Side.CLIENT)
@Mixin(GuiScreen.class)
public interface IAccessorGuiFont {
    @Accessor("fontRendererObj")
    FontRenderer getFontRendererObj();

    @Accessor("fontRendererObj")
    void setFontRendererObj(FontRenderer font);
}
