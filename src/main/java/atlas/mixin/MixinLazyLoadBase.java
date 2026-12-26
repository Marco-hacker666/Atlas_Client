package atlas.mixin;

import net.minecraft.util.LazyLoadBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LazyLoadBase.class)
public abstract class MixinLazyLoadBase<T> {
    @Shadow
    private T value;
    @Shadow
    private boolean isLoaded;

    @Shadow
    protected abstract T load();

    @Inject(method = "getValue", at = @At("HEAD"), cancellable = true)
    private void loadedOnceItIs(CallbackInfoReturnable<T> callbackInfo) {
        synchronized (this) {
            if (!this.isLoaded) {
                T made;
                try {
                    made = this.load();
                } catch (RuntimeException first) {
                    made = this.load();
                }
                this.value = made;
                this.isLoaded = true;
            }
            callbackInfo.setReturnValue(this.value);
        }
    }
}
