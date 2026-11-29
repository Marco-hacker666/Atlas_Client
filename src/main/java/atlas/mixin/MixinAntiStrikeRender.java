package atlas.mixin;

import atlas.module.modules.AntiStrike;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@SideOnly(Side.CLIENT)
@Mixin(Render.class)
public abstract class MixinAntiStrikeRender {
    @Inject(method = "renderLivingLabel", at = @At("HEAD"), cancellable = true, require = 0)
    private void atlas$hideNameTag(Entity entity, String text, double x, double y, double z, int maxDistance,
                                    CallbackInfo ci) {
        if (entity instanceof EntityPlayer ? AntiStrike.hidesPlayerNameTags() : AntiStrike.hidesOtherNameTags()) {
            ci.cancel();
        }
    }
}
