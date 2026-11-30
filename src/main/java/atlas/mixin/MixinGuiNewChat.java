package atlas.mixin;

import atlas.module.modules.RenderFixes;
import net.minecraft.client.gui.ChatLine;
import net.minecraft.client.gui.GuiNewChat;
import net.minecraft.util.IChatComponent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

@SideOnly(Side.CLIENT)
@Mixin(value = {GuiNewChat.class}, priority = 9999)
public abstract class MixinGuiNewChat {
    @Shadow
    @Final
    private List<ChatLine> drawnChatLines;

    @Shadow
    private int scrollPos;

    @Shadow
    private boolean isScrolled;

    private List<ChatLine> atlas$shownLines;

    private Set<ChatLine> atlas$clientRows;

    private boolean atlas$addingClientRows;

    @Inject(method = "setChatLine", at = @At("HEAD"), require = 0)
    private void atlas$classifyMessage(IChatComponent component, int chatLineId, int updateCounter, boolean displayOnly,
                                       CallbackInfo ci) {
        this.atlas$addingClientRows = component != null
                && atlas.module.modules.AntiStrike.isClientMessage(component.getUnformattedText());
    }

    @Inject(method = "setChatLine", at = @At(value = "INVOKE", target = "Ljava/util/List;add(ILjava/lang/Object;)V",
            shift = At.Shift.AFTER), require = 0)
    private void atlas$markRow(IChatComponent component, int chatLineId, int updateCounter, boolean displayOnly,
                               CallbackInfo ci) {
        if (this.atlas$addingClientRows && !this.drawnChatLines.isEmpty()) {
            if (this.atlas$clientRows == null) {
                this.atlas$clientRows = Collections.newSetFromMap(new WeakHashMap<ChatLine, Boolean>());
            }
            this.atlas$clientRows.add(this.drawnChatLines.get(0));
        }
    }

    @Inject(method = "setChatLine", at = @At("RETURN"), require = 0)
    private void atlas$messageAdded(IChatComponent component, int chatLineId, int updateCounter, boolean displayOnly,
                                    CallbackInfo ci) {
        this.atlas$addingClientRows = false;
    }

    @Inject(method = {"drawChat"}, at = @At("HEAD"), cancellable = true)
    private void atlas$renderModernChat(int updateCounter, CallbackInfo callbackInfo) {
        this.atlas$shownLines = null;
        if (atlas.module.modules.AntiStrike.hidesChat()) {
            List<ChatLine> kept = atlas.module.modules.AntiStrike.clientLines(this.drawnChatLines, this.atlas$clientRows);
            if (RenderFixes.renderChat((GuiNewChat) (Object) this, updateCounter, kept, 0, false)) {
                callbackInfo.cancel();
            } else {
                this.atlas$shownLines = kept;
            }
            return;
        }
        if (RenderFixes.renderChat((GuiNewChat) (Object) this, updateCounter, this.drawnChatLines, this.scrollPos, this.isScrolled)) {
            callbackInfo.cancel();
        }
    }

    @Redirect(method = "drawChat", at = @At(value = "INVOKE", target = "Ljava/util/List;size()I"))
    private int atlas$shownSize(List<?> list) {
        return this.atlas$shownLines != null && list == this.drawnChatLines ? this.atlas$shownLines.size() : list.size();
    }

    @Redirect(method = "drawChat", at = @At(value = "INVOKE", target = "Ljava/util/List;get(I)Ljava/lang/Object;"))
    private Object atlas$shownGet(List<?> list, int index) {
        return this.atlas$shownLines != null && list == this.drawnChatLines ? this.atlas$shownLines.get(index) : list.get(index);
    }

    @Redirect(method = "drawChat", at = @At(value = "FIELD", target = "Lnet/minecraft/client/gui/GuiNewChat;scrollPos:I"))
    private int atlas$shownScroll(GuiNewChat chat) {
        return this.atlas$shownLines != null ? 0 : this.scrollPos;
    }

    @Inject(method = "getChatComponent", at = @At("HEAD"), cancellable = true)
    private void atlas$hiddenComponent(int mouseX, int mouseY, CallbackInfoReturnable<IChatComponent> cir) {
        if (atlas.module.modules.AntiStrike.hidesChat()) {
            cir.setReturnValue(null);
        }
    }

    @ModifyVariable(method = {"getChatComponent"}, at = @At("HEAD"), ordinal = 0, argsOnly = true)
    private int atlas$adjustChatComponentMouseX(int mouseX) {
        return RenderFixes.adjustChatMouseX(mouseX);
    }

    @ModifyVariable(method = {"getChatComponent"}, at = @At("HEAD"), ordinal = 1, argsOnly = true)
    private int atlas$adjustChatComponentMouseY(int mouseY) {
        return RenderFixes.adjustChatMouseY(mouseY);
    }
}
