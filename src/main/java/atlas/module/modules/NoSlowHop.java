package atlas.module.modules;

import atlas.events.StrafeEvent;
import atlas.util.ItemUtil;
import atlas.util.LimitPath;
import atlas.util.MoveUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.item.EnumAction;

final class NoSlowHop {
    static final String MODE = "NCP-Hop";
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final int FILL = 14;
    private static final double SLOW = 0.075;

    private final NoSlow module;
    private LimitPath.Blocking path;
    private int ticks;

    NoSlowHop(NoSlow module) {
        this.module = module;
    }

    boolean hops() {
        return this.module.isEnabled() && mc.thePlayer != null && mc.thePlayer.isUsingItem() && ItemUtil.isHoldingSword() && !NoSlow.swordYields()
                && MODE.equals(this.module.modeFor(EnumAction.BLOCK));
    }

    void strafe(StrafeEvent event) {
        if (!this.hops() || !MoveUtil.isForwardPressed()) {
            this.path = null;
            this.ticks = 0;
            return;
        }
        if (++this.ticks <= FILL || this.path == null && !mc.thePlayer.onGround) {
            LimitHop.go(event, LimitHop.way(), SLOW, mc.thePlayer.motionY);
            return;
        }
        if (this.path == null) {
            this.path = new LimitPath.Blocking();
        }
        this.path.next(mc.thePlayer.onGround);
        LimitHop.go(event, LimitHop.way(), this.path.across(), this.path.up());
    }
}
