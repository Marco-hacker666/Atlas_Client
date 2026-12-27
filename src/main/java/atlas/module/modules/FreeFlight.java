package atlas.module.modules;

import atlas.Atlas;
import atlas.events.KnockbackEvent;
import atlas.events.StrafeEvent;
import atlas.util.ChatUtil;
import atlas.util.LimitPath;
import atlas.util.MoveUtil;
import atlas.util.PacketUtil;
import atlas.util.SilentTick;
import net.minecraft.client.Minecraft;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.util.MathHelper;

final class FreeFlight {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final double STRONG = 0.6;
    private static final double ASIDE = 60.0;
    private static final double SINK = -0.04;
    private static final double AFTER = 0.25;

    private static final int EMPTY_MOST = 19;

    private static final int[] EVERY = {0, 40, 20};
    private static final int[] LONGEST = {900, 760, 80};

    private final Fly fly;
    private final LimitHop glide = new LimitHop(LimitPath.LIGHT, LimitPath.PLAIN);
    private int since = -1;
    private double pushed;
    private boolean hovering;
    private int ticks;
    private int empty;
    private double x;
    private double y;
    private double z;

    FreeFlight(Fly fly) {
        this.fly = fly;
    }

    void start(boolean push) {
        this.since = -1;
        this.hovering = false;
        if (push) {
            ChatUtil.sendFormatted(String.format("%s%s: &ePUSH waits for a strong push (a fireball, TNT, a sprint hit)&r", Atlas.clientName, this.fly.getName()));
        }
    }

    void stop() {
        this.goOn();
        this.since = -1;
        this.glide.reset(this);
    }

    void push(KnockbackEvent event) {
        if (!event.isCancelled() && Math.hypot(event.getX(), event.getZ()) >= STRONG) {
            this.since = 0;
            this.pushed = Math.toDegrees(Math.atan2(-event.getX(), event.getZ()));
        }
    }

    void afterPush(StrafeEvent event) {
        if (this.since < 0) {
            return;
        }
        this.since++;
        if (this.since > 5 && mc.thePlayer.onGround) {
            this.since = -1;
            return;
        }
        double off = MoveUtil.isForwardPressed() ? MathHelper.wrapAngleTo180_double(Math.toDegrees(LimitHop.way()) - this.pushed) : 0.0;
        double way = Math.toRadians(this.pushed + Math.max(-ASIDE, Math.min(ASIDE, off)));
        if (this.since > this.fly.pushTicks.getValue()) {
            this.since = -1;
            mc.thePlayer.motionX = -Math.sin(way) * AFTER;
            mc.thePlayer.motionZ = Math.cos(way) * AFTER;
        } else if (this.since >= 2) {
            LimitHop.go(event, way, this.fly.pushStep.getValue(), Math.max(SINK, mc.thePlayer.motionY));
        }
    }

    void glide(StrafeEvent event) {
        if (MoveUtil.isForwardPressed()) {
            this.glide.limit(event);
        }
    }

    void hover() {
        int kind = this.fly.hoverFor.getValue();
        if (!this.hovering) {
            if (mc.thePlayer.onGround || mc.thePlayer.isInWater() || mc.thePlayer.isOnLadder()) {
                return;
            }
            this.hovering = true;
            this.ticks = 0;
            this.empty = 0;
            this.x = mc.thePlayer.motionX;
            this.y = mc.thePlayer.motionY;
            this.z = mc.thePlayer.motionZ;
        }
        if (++this.ticks > LONGEST[kind] || this.empty > EMPTY_MOST) {
            ChatUtil.sendFormatted(String.format("%s%s: &ethat was as long as one can hang here&r", Atlas.clientName, this.fly.getName()));
            this.fly.setEnabled(false);
            return;
        }
        if (EVERY[kind] > 0 && this.ticks % EVERY[kind] == 0) {
            this.empty++;
            PacketUtil.sendPacketNoEvent(new C03PacketPlayer(false));
        }
        SilentTick.ask();
    }

    private void goOn() {
        if (this.hovering) {
            this.hovering = false;
            SilentTick.clear();
            if (mc.thePlayer != null) {
                mc.thePlayer.motionX = this.x;
                mc.thePlayer.motionY = this.y;
                mc.thePlayer.motionZ = this.z;
            }
        }
    }

    boolean isMoving() {
        return this.hovering || this.since >= 0;
    }

    void moved() {
        if (this.hovering) {
            this.x = 0.0;
            this.y = 0.0;
            this.z = 0.0;
        }
        this.since = -1;
    }
}
