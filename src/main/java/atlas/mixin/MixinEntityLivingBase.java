package atlas.mixin;

import atlas.Atlas;
import atlas.event.EventManager;
import atlas.events.StrafeEvent;
import atlas.management.RotationState;
import atlas.module.modules.Jesus;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;

@SideOnly(Side.CLIENT)
@Mixin(value = {EntityLivingBase.class}, priority = 9999)
public abstract class MixinEntityLivingBase extends MixinEntity {
    @ModifyVariable(
            method = {"jump"},
            at = @At("STORE"),
            ordinal = 0
    )
    private float jump(float float1) {
        return (Entity) ((Object) this) instanceof EntityPlayerSP && RotationState.isActived()
                ? RotationState.getSmoothedYaw() * (float) (Math.PI / 180.0)
                : float1;
    }

    @org.spongepowered.asm.mixin.injection.Inject(method = {"getJumpUpwardsMotion"}, at = {@At("RETURN")}, cancellable = true)
    private void atlas$jumpFromWall(org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Float> info) {
        if ((Entity) ((Object) this) instanceof EntityPlayerSP) {
            info.setReturnValue(atlas.module.modules.HighJump.jump(atlas.module.modules.WallClimb.jump(info.getReturnValue())));
        }
    }

    @Redirect(
            method = {"moveEntityWithHeading"},
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/entity/EntityLivingBase;moveEntity(DDD)V"
            )
    )
    private void atlas$velocityMove(EntityLivingBase entityLivingBase, double x, double y, double z) {
        if (entityLivingBase instanceof EntityPlayerSP) {
            double[] move = atlas.module.modules.VelocityPorts.moveArgs(x, y, z);
            entityLivingBase.moveEntity(move[0], move[1], move[2]);
        } else {
            entityLivingBase.moveEntity(x, y, z);
        }
    }

    @Redirect(
            method = {"moveEntityWithHeading"},
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/entity/EntityLivingBase;moveFlying(FFF)V"
            )
    )
    private void moveEntityWithHeading(EntityLivingBase entityLivingBase, float float2, float float3, float float4) {
        if ((Entity) ((Object) this) instanceof EntityPlayerSP) {
            StrafeEvent event = new StrafeEvent(float2, float3, float4);
            EventManager.call(event);
            float2 = event.getStrafe();
            float3 = event.getForward();
            float4 = event.getFriction();
            boolean actived = RotationState.isActived();
            float yaw = this.rotationYaw;
            if (actived) {
                this.rotationYaw = RotationState.getSmoothedYaw();
            }
            entityLivingBase.moveFlying(float2, float3, float4);
            if (actived) {
                this.rotationYaw = yaw;
            }
            boolean jump = ((IAccessorEntityLivingBase) entityLivingBase).getJumpTicks() > 0
                    && net.minecraft.client.Minecraft.getMinecraft().gameSettings.keyBindJump.isKeyDown();
            EventManager.call(new atlas.events.PostStrafeEvent(float2, float3, float4, jump));
        } else {
            entityLivingBase.moveFlying(float2, float3, float4);
        }
    }

    @ModifyVariable(
            method = {"moveEntityWithHeading"},
            name = {"f3"},
            at = @At("STORE")
    )
    private float moveEntityWithHeading(float float1) {
        if ((EntityLivingBase) ((Object) this) instanceof EntityPlayerSP && float1 == (float) EnchantmentHelper.getDepthStriderModifier((EntityLivingBase) ((Object) this))) {
            if (Atlas.moduleManager == null) {
                return float1;
            }
            Jesus jesus = (Jesus) Atlas.moduleManager.modules.get(Jesus.class);
            if (jesus.isEnabled() && (!jesus.groundOnly.getValue() || this.onGround)) {
                float faster = Math.max(float1, jesus.speed.getValue());
                if (faster != float1) {
                    atlas.util.ActionWatch.silent(jesus.getName(), "water");
                }
                return faster;
            }
        }
        return float1;
    }
}
