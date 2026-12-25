package atlas.mixin;

import net.minecraft.client.gui.GuiDisconnected;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.IChatComponent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@SideOnly(Side.CLIENT)
@Mixin(GuiDisconnected.class)
public interface IAccessorGuiDisconnected {
    @Accessor("reason")
    String getReason();

    @Accessor("message")
    IChatComponent getMessage();

    @Accessor("parentScreen")
    GuiScreen getParentScreen();
}
