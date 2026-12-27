package atlas.module.modules;

import atlas.events.KnockbackEvent;
import atlas.events.StrafeEvent;
import atlas.util.LimitPath;
import atlas.util.MoveUtil;
import atlas.util.TimerControl;
import net.minecraft.block.Block;
import net.minecraft.block.BlockAnvil;
import net.minecraft.block.BlockChest;
import net.minecraft.client.Minecraft;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MathHelper;

final class LimitHop {
    private static final Minecraft mc = Minecraft.getMinecraft();

    static final float NCP_TIMER = 1.087F;
    private static final long TIMER_PAUSE = 6000L;
    private static final int PUSH_STEPS = 26;
    private static final double STRONG = 0.6;
    private static final int STRONG_STEPS = 90;
    private static final double BESIDE = 0.24;

    private final double fall;
    private final double rise;
    private LimitPath path;
    private double push;
    private int pushed;
    private double strong;
    private int since = -1;
    private long lastTick;
    private long pausedUntil;
    private double owedX;
    private double owedZ;

    LimitHop(double fall, double rise) {
        this.fall = fall;
        this.rise = rise;
    }

    void reset(Object owner) {
        this.path = null;
        this.push = 0.0;
        this.since = -1;
        this.owedX = 0.0;
        this.owedZ = 0.0;
        TimerControl.release(owner);
    }

    static double way() {
        return Math.toRadians(MoveUtil.adjustYaw(mc.thePlayer.rotationYaw, MoveUtil.getForwardValue(), MoveUtil.getLeftValue()));
    }

    static void go(StrafeEvent event, double way, double across, double up) {
        event.setFriction(0.0F);
        mc.thePlayer.motionX = -Math.sin(way) * across;
        mc.thePlayer.motionZ = Math.cos(way) * across;
        mc.thePlayer.motionY = up;
    }

    void limitPush(KnockbackEvent event) {
        double across = Math.hypot(event.getX(), event.getZ());
        if (event.isCancelled() || across < 0.05) {
            return;
        }
        event.setCancelled(true);
        this.push = across;
        this.pushed = 0;
    }

    void limit(StrafeEvent event) {
        if (this.path == null || mc.thePlayer.onGround) {
            this.path = new LimitPath(this.fall, this.rise, 0.609);
        }
        this.path.hop();
        double across = this.path.across();
        if (this.push > 0.0) {
            across = Math.max(across, LimitPath.reach(this.push, this.pushed++) - 0.004);
            if (this.pushed > PUSH_STEPS) {
                this.push = 0.0;
            }
        }
        go(event, way(), across, this.path.up());
    }

    void timer(Object owner, boolean on) {
        long now = System.currentTimeMillis();
        if (this.lastTick != 0L && now - this.lastTick > 100L) {
            this.pausedUntil = now + TIMER_PAUSE;
        }
        this.lastTick = now;
        if (on && now >= this.pausedUntil) {
            TimerControl.set(owner, NCP_TIMER);
        } else {
            TimerControl.release(owner);
        }
    }

    void strongPush(KnockbackEvent event) {
        if (!event.isCancelled() && Math.hypot(event.getX(), event.getZ()) >= STRONG) {
            this.since = 0;
        }
    }

    boolean isOpen() {
        return this.since >= 0;
    }

    void afterPush(StrafeEvent event, double step) {
        if (this.since < 0) {
            return;
        }
        if (++this.since > STRONG_STEPS) {
            this.since = -1;
        } else if (this.since >= 2) {
            go(event, way(), step, mc.thePlayer.motionY);
        }
    }

    private static boolean beside() {
        AxisAlignedBB box = mc.thePlayer.getEntityBoundingBox().expand(0.2, 0.0, 0.2);
        for (int x = MathHelper.floor_double(box.minX); x <= MathHelper.floor_double(box.maxX); x++) {
            for (int y = MathHelper.floor_double(box.minY); y <= MathHelper.floor_double(box.maxY); y++) {
                for (int z = MathHelper.floor_double(box.minZ); z <= MathHelper.floor_double(box.maxZ); z++) {
                    Block block = mc.theWorld.getBlockState(new BlockPos(x, y, z)).getBlock();
                    if (block instanceof BlockChest || block instanceof BlockAnvil) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    void besideChest() {
        this.owedX = 0.0;
        this.owedZ = 0.0;
        if (!beside()) {
            return;
        }
        double way = way();
        double drag = mc.thePlayer.onGround ? 0.6F * 0.91F : 0.91F;
        double x = -Math.sin(way) * BESIDE;
        double z = Math.cos(way) * BESIDE;
        mc.thePlayer.motionX += x;
        mc.thePlayer.motionZ += z;
        this.owedX = x * drag;
        this.owedZ = z * drag;
    }

    void giveBack() {
        if (this.owedX != 0.0 || this.owedZ != 0.0) {
            mc.thePlayer.motionX = mc.thePlayer.motionX == 0.0 ? 0.0 : mc.thePlayer.motionX - this.owedX;
            mc.thePlayer.motionZ = mc.thePlayer.motionZ == 0.0 ? 0.0 : mc.thePlayer.motionZ - this.owedZ;
            this.owedX = 0.0;
            this.owedZ = 0.0;
        }
    }
}
