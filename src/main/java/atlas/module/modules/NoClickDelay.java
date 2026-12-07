package atlas.module.modules;

// Ported from OpenSkid (GPL-3.0), itself adapted from MiauMinus ghost/NoClickDelay

import atlas.event.EventTarget;
import atlas.event.types.EventType;
import atlas.events.UpdateEvent;
import atlas.mixin.IAccessorMinecraft;
import atlas.module.Module;
import net.minecraft.client.Minecraft;

public class NoClickDelay extends Module {
    private static final Minecraft mc = Minecraft.getMinecraft();

    public NoClickDelay() {
        super("NoClickDelay", false, false, "Removes the delay between left clicks.");
    }

    @Override
    public void onEnabled() {
        this.clearCounter();
    }

    @Override
    public void onDisabled() {
        this.clearCounter();
    }

    @Override
    public String[] getSuffix() {
        return new String[]{"0ms"};
    }

    @EventTarget
    public void onUpdate(UpdateEvent event) {
        if (!this.isEnabled() || event.getType() != EventType.PRE) {
            return;
        }
        if (mc.thePlayer == null || mc.theWorld == null) {
            return;
        }
        this.clearCounter();
    }

    private void clearCounter() {
        IAccessorMinecraft access = (IAccessorMinecraft) mc;
        if (access.getLeftClickCounter() > 0) {
            access.setLeftClickCounter(0);
        }
    }
}
