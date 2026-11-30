package atlas.mixin;

import atlas.module.modules.AntiStrike;
import net.minecraft.client.gui.GuiPlayerTabOverlay;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@SideOnly(Side.CLIENT)
@Mixin(GuiPlayerTabOverlay.class)
public abstract class MixinAntiStrikeTabList {
    @Inject(method = "renderPlayerlist", at = @At("HEAD"), cancellable = true, require = 0)
    private void atlas$hideTabList(int width, Scoreboard scoreboard, ScoreObjective objective, CallbackInfo ci) {
        if (AntiStrike.hidesTabList()) {
            ci.cancel();
        }
    }
}
