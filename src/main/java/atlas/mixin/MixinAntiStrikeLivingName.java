package atlas.mixin;

import atlas.module.modules.AntiStrike;
import net.minecraft.client.renderer.entity.RendererLivingEntity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@SideOnly(Side.CLIENT)
@Mixin(RendererLivingEntity.class)
public abstract class MixinAntiStrikeLivingName {
    @Inject(method = "renderName(Lnet/minecraft/entity/EntityLivingBase;DDD)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void atlas$hideLivingName(EntityLivingBase entity, double x, double y, double z, CallbackInfo ci) {
        if (entity instanceof EntityPlayer ? AntiStrike.hidesPlayerNameTags() : AntiStrike.hidesOtherNameTags()) {
            ci.cancel();
        }
    }
}
