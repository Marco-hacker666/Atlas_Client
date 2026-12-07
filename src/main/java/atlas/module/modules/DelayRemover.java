package atlas.module.modules;

// Ported from OpenSkid (GPL-3.0)

import atlas.Atlas;
import atlas.event.EventTarget;
import atlas.event.types.EventType;
import atlas.events.TickEvent;
import atlas.mixin.IAccessorEntityLivingBase;
import atlas.module.Module;
import atlas.property.properties.BooleanProperty;
import net.minecraft.client.Minecraft;

public class DelayRemover extends Module {
    private static final Minecraft mc = Minecraft.getMinecraft();
    public final BooleanProperty hitReg = new BooleanProperty("hit-reg", true);
    public final BooleanProperty jumpTicks = new BooleanProperty("jump-ticks", false);
    public final BooleanProperty notWhileScaffold = new BooleanProperty("not-while-scaffold", false, () -> this.jumpTicks.getValue());

    public DelayRemover() {
        super("DelayRemover", false, false, "Removes hit and jump delays for faster combat movement.");
    }

    private boolean scaffoldActive() {
        try {
            Module scaffold = Atlas.moduleManager.getModule(Scaffold.class);
            return scaffold != null && scaffold.isEnabled();
        } catch (Exception ignored) {
            return false;
        }
    }

    private void clearClick() {
        atlas.mixin.IAccessorMinecraft access = (atlas.mixin.IAccessorMinecraft) mc;
        if (access.getLeftClickCounter() > 0) {
            access.setLeftClickCounter(0);
        }
    }

    @EventTarget
    public void onTick(TickEvent event) {
        if (!this.isEnabled() || event.getType() != EventType.PRE) {
            return;
        }
        if (mc.thePlayer == null || mc.theWorld == null) {
            return;
        }
        if (this.hitReg.getValue()) {
            this.clearClick();
        }
        if (this.jumpTicks.getValue()) {
            if (this.notWhileScaffold.getValue() && this.scaffoldActive()) {
                return;
            }
            ((IAccessorEntityLivingBase) mc.thePlayer).setJumpTicks(0);
        }
    }

    @Override
    public String[] getSuffix() {
        return new String[]{this.hitReg.getValue() ? "Hit" : "Jump"};
    }
}
