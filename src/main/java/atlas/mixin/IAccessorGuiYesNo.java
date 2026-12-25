package atlas.mixin;

import net.minecraft.client.gui.GuiYesNo;
import net.minecraft.client.gui.GuiYesNoCallback;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@SideOnly(Side.CLIENT)
@Mixin(GuiYesNo.class)
public interface IAccessorGuiYesNo {
    @Accessor("messageLine1")
    String getMessageLine1();

    @Accessor("messageLine2")
    String getMessageLine2();

    @Accessor("confirmButtonText")
    String getConfirmButtonText();

    @Accessor("cancelButtonText")
    String getCancelButtonText();

    @Accessor("parentButtonClickedId")
    int getParentButtonClickedId();

    @Accessor("parentScreen")
    GuiYesNoCallback getParentScreen();
}
