package atlas.mixin;

import atlas.Atlas;
import atlas.module.modules.KeepSprint;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@SideOnly(Side.CLIENT)
@Mixin(value = {EntityPlayer.class}, priority = 9999)
public abstract class MixinEntityPlayer extends MixinEntityLivingBase {
    @Inject(method = {"attackTargetEntityWithCurrentItem"}, at = {@At("HEAD")})
    private void atlas$attackStarted(Entity target, CallbackInfo callbackInfo) {
        atlas.module.modules.VelocityPorts.attackStarted((EntityPlayer) (Object) this);
    }

    @Inject(
            method = {"attackTargetEntityWithCurrentItem"},
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/entity/player/EntityPlayer;setLastAttacker(Lnet/minecraft/entity/Entity;)V"
            )
    )
    private void atlas$secondSlowdown(Entity target, CallbackInfo callbackInfo) {
        atlas.module.modules.VelocityPorts.secondStage((EntityPlayer) (Object) this, target);
    }

    @ModifyConstant(
            method = {"attackTargetEntityWithCurrentItem"},
            constant = {@Constant(
                    doubleValue = 0.6
            )}
    )
    private double attackTargetEntityWithCurrentItem(double speed) {
        double velocity = atlas.module.modules.VelocityPorts.firstStage((EntityPlayer) (Object) this);
        if (!Double.isNaN(velocity)) {
            return velocity;
        }
        if (Atlas.moduleManager == null) {
            return speed;
        } else {
            KeepSprint keepSprint = (KeepSprint) Atlas.moduleManager.modules.get(KeepSprint.class);
            if (!keepSprint.isEnabled() || !keepSprint.shouldKeepSprint()) {
                return speed;
            }
            double kept = keepSprint.hitMotionForAxis();
            if (kept != speed && (Object) this instanceof net.minecraft.client.entity.EntityPlayerSP) {
                atlas.util.ActionWatch.silent(keepSprint.getName(), "hit");
            }
            return kept;
        }
    }

    @Redirect(
            method = {"attackTargetEntityWithCurrentItem"},
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/entity/player/EntityPlayer;setSprinting(Z)V"
            )
    )
    private void setSprinnt(EntityPlayer entityPlayer, boolean boolean2) {
        if (atlas.module.modules.VelocityPorts.firstStageSet(entityPlayer)) {
            entityPlayer.setSprinting(false);
            return;
        }
        if (Atlas.moduleManager != null) {
            KeepSprint keepSprint = (KeepSprint) Atlas.moduleManager.modules.get(KeepSprint.class);
            if (!keepSprint.isEnabled() || !keepSprint.shouldKeepSprint() || !keepSprint.shouldKeepThisHitSprint()) {
                entityPlayer.setSprinting(boolean2);
            }
        }
    }
}
