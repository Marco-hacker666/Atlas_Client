package atlas.mixin;

import atlas.module.modules.AntiStrike;
import net.minecraft.client.gui.FontRenderer;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@SideOnly(Side.CLIENT)
@Mixin(value = FontRenderer.class, priority = 10000)
public abstract class MixinAntiStrikeFont {
    @ModifyVariable(method = "renderString", at = @At("HEAD"), ordinal = 0, argsOnly = true, require = 0)
    private String atlas$filterDrawn(String text) {
        return AntiStrike.filter(text, true);
    }

    @ModifyVariable(method = "getStringWidth", at = @At("HEAD"), ordinal = 0, argsOnly = true, require = 0)
    private String atlas$filterMeasured(String text) {
        return AntiStrike.filter(text, false);
    }
}
