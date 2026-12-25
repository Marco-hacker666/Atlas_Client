package atlas.mixin;

import net.minecraft.client.gui.GuiScreen;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@SideOnly(Side.CLIENT)
@Mixin(GuiScreen.class)
public interface IAccessorGuiScreen {
    @Invoker("mouseClicked")
    void callMouseClicked(int mouseX, int mouseY, int mouseButton);

    @Invoker("actionPerformed")
    void callActionPerformed(net.minecraft.client.gui.GuiButton button);

    @Invoker("keyTyped")
    void callKeyTyped(char typed, int key);
}
