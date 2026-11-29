package atlas.mixin;

import net.minecraft.util.Timer;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@SideOnly(Side.CLIENT)
@Mixin(Timer.class)
public abstract class MixinTimerHook {
    @Inject(method = "updateTimer", at = @At("TAIL"), require = 0)
    private void atlas$afterUpdate(CallbackInfo ci) {
        atlas.module.extra.TimerHook.afterUpdate((Timer) (Object) this);
    }
}
