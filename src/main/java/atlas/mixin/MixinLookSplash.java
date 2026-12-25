package atlas.mixin;

import atlas.ui.look.LookSplash;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "net.minecraftforge.fml.client.SplashProgress$3", remap = false)
public abstract class MixinLookSplash {
    @Inject(method = "run", at = @At(value = "INVOKE", target = "Ljava/util/concurrent/Semaphore;acquireUninterruptibly()V", remap = false), require = 0, remap = false)
    private void atlasLook(CallbackInfo ci) {
        LookSplash.draw();
    }
}
