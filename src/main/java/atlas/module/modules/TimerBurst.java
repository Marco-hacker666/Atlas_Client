package atlas.module.modules;

import atlas.Atlas;
import atlas.event.EventTarget;
import atlas.event.types.EventType;
import atlas.events.LoadWorldEvent;
import atlas.events.MoveInputEvent;
import atlas.events.PacketEvent;
import atlas.events.UpdateEvent;
import atlas.mixin.IAccessorEntityOtherPlayerMP;
import atlas.module.Module;
import atlas.module.extra.PacketQueue;
import atlas.module.extra.PlayerSim;
import atlas.module.extra.TimerHook;
import atlas.property.IntRange;
import atlas.property.properties.BooleanProperty;
import atlas.property.properties.FloatProperty;
import atlas.property.properties.IntProperty;
import atlas.property.properties.ModeProperty;
import atlas.util.Auras;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityOtherPlayerMP;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Timer;
import net.minecraft.util.Vec3;

import java.util.List;

public class TimerBurst extends Module implements TimerHook.Listener {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final float[][] PATTERNS = {{1.0F, 1.0F}, {0.0F, 1.0F}, {0.0F, 0.0F}, {-1.0F, 0.0F}, {-1.0F, -1.0F}, {-1.0F, 1.0F}};

    public final IntProperty delay = new IntProperty("delay", 0, 0, 20000);
    public final IntProperty ticksForward = new IntProperty("ticks-forward", 5, 1, 10);
    public final FloatProperty tolerance = new FloatProperty("tolerance", 0.0F, -1.0F, 1.0F);
    public final BooleanProperty balanceCheck = new BooleanProperty("balance-check", true);
    public final IntRange additionalStop = new IntRange("additional-stop", 1, 1, 0, 300);
    public final BooleanProperty onlyOnGround = new BooleanProperty("only-on-ground", false);
    public final BooleanProperty dynamic = new BooleanProperty("dynamic", true);
    public final BooleanProperty onlyAura = new BooleanProperty("only-aura", true);
    public final BooleanProperty notInLiquid = new BooleanProperty("not-in-liquid", false);
    public final BooleanProperty clickCheck = new BooleanProperty("click-check", false);
    public final BooleanProperty forbiddenSneak = new BooleanProperty("no-sneak", true);
    public final ModeProperty fixMode = new ModeProperty("fix-mode", 0, new String[]{"NONE", "FIX1", "FIX2"});

    private long balanceMs;
    private long lastMotionAt;
    private long recoveryStart = System.currentTimeMillis();
    private long activationStart = System.currentTimeMillis();
    private long worldChangeAt = System.currentTimeMillis();
    private WorldClient lastWorld;
    private volatile boolean delayingIncoming;
    private boolean burstHolds;
    private int pattern;
    private int patternTick = 2;
    private int additionalStopMs;
    private Vec3 sentPosition;
    private final PacketQueue held = new PacketQueue("TimerBurst", true);

    public TimerBurst() {
        super("TimerBurst", false);
        TimerHook.add(this);
    }

    @Override
    public void onEnabled() {
        this.balanceMs = -1L;
        this.lastMotionAt = System.currentTimeMillis();
    }

    @Override
    public void onDisabled() {
        this.lastWorld = null;
        this.delayingIncoming = false;
        this.held.release();
    }

    @EventTarget(whenDisabled = true)
    public void onLoadWorld(LoadWorldEvent event) {
        this.delayingIncoming = false;
        // the old world's packets were let go ahead of the packet that ended it (onPacket); anything still held
        // came after it and belongs to the new world, so it is let go in order on the next frame, not dropped.
        // Only a closed connection drops them. (No release here: this can run inside the game loop's task run.)
        if (event.isUnload()) {
            this.held.clear();
        }
    }

    @Override
    public String[] getSuffix() {
        return new String[]{String.valueOf(this.ticksForward.getValue())};
    }

    @EventTarget
    public void onUpdate(UpdateEvent event) {
        if (event.getType() != EventType.PRE) {
            return;
        }
        long now = System.currentTimeMillis();
        if (this.lastWorld == null || this.lastWorld != mc.theWorld) {
            this.worldChangeAt = now;
        }
        if (now - this.worldChangeAt < 500L) {
            this.balanceMs = -1L;
            this.lastMotionAt = now;
        }
        this.recoveryStart = now;
        long passed = now - this.lastMotionAt;
        this.balanceMs += 50L - passed;
        this.lastMotionAt = now;
        this.balanceMs = Math.max(-100L, this.balanceMs);
        this.lastWorld = mc.theWorld;
    }

    @EventTarget
    public void onPacket(PacketEvent event) {
        if (event.getType() == EventType.SEND && event.getPacket() instanceof C03PacketPlayer) {
            C03PacketPlayer p = (C03PacketPlayer) event.getPacket();
            if (p.isMoving()) {
                this.sentPosition = new Vec3(p.getPositionX(), p.getPositionY(), p.getPositionZ());
            }
            return;
        }
        if (event.getType() != EventType.RECEIVE || event.isCancelled() || mc.thePlayer == null) {
            return;
        }
        if (PacketQueue.endsWorld(event.getPacket())) {
            this.delayingIncoming = false;
            this.held.release();
            return;
        }
        if (this.fixMode.getValue() != 0 && mc.thePlayer.ticksExisted > 10 && this.delayingIncoming) {
            if (!this.held.hold(event)) {
                this.held.release();
            } else if (!this.delayingIncoming || !this.isEnabled()) {
                // the stop ended (or the module was turned off) while this packet was being taken in: the
                // release that ran then found nothing, so let it go now, or it could stay held
                this.held.release();
            }
        } else if (this.held.size() > 0) {
            this.held.release();
        }
    }

    @EventTarget
    public void onMoveInput(MoveInputEvent event) {
        if (mc.thePlayer == null) {
            return;
        }
        if (this.patternTick < 2) {
            mc.thePlayer.movementInput.moveForward *= PATTERNS[this.pattern][this.patternTick];
        }
        this.patternTick++;
    }

    private boolean allowed() {
        if (mc.theWorld == null || mc.thePlayer == null || mc.currentScreen != null) {
            return false;
        }
        Module scaffold = Atlas.moduleManager.getModule(Scaffold.class);
        if (scaffold != null && scaffold.isEnabled()) {
            return false;
        }
        if (this.notInLiquid.getValue() && (mc.thePlayer.isInWater() || mc.thePlayer.isInLava())) {
            return false;
        }
        if (this.forbiddenSneak.getValue() && mc.thePlayer.isSneaking()) {
            return false;
        }
        if (this.clickCheck.getValue() && !mc.gameSettings.keyBindAttack.isKeyDown()) {
            return false;
        }
        return !this.onlyOnGround.getValue() || mc.thePlayer.onGround;
    }

    private static Vec3 interpolated(EntityOtherPlayerMP p, int ticks) {
        IAccessorEntityOtherPlayerMP a = (IAccessorEntityOtherPlayerMP) p;
        int n = a.getIncrements() - ticks;
        double div = Math.max(1, n);
        return new Vec3(p.posX + (a.getTargetX() - p.posX) / div, p.posY + (a.getTargetY() - p.posY) / div,
                p.posZ + (a.getTargetZ() - p.posZ) / div);
    }

    private static Vec3 nearest(Vec3 from, AxisAlignedBB box) {
        return new Vec3(MathHelper.clamp_double(from.xCoord, box.minX, box.maxX),
                MathHelper.clamp_double(from.yCoord, box.minY, box.maxY),
                MathHelper.clamp_double(from.zCoord, box.minZ, box.maxZ));
    }

    private static AxisAlignedBB box(Entity e, double x, double y, double z) {
        float half = e.width / 2.0F;
        double grow = e.getCollisionBorderSize();
        return new AxisAlignedBB(x - half, y, z - half, x + half, y + e.height, z + half).expand(grow, grow, grow);
    }

    @Override
    public void afterTimer(Timer timer) {
        if (!this.isEnabled()) {
            return;
        }
        this.burstHolds = false;
        // The debt hold goes by the time since the last game tick. A burst chosen while in debt was stopped by
        // the hold in the same frame, and choosing it restarted that time, so with the target still in reach no
        // game tick could ever run again. As before, no burst gets through while in debt, but none is chosen
        // either: once the hold has passed, game ticks run and pay the debt off, then bursts may come again.
        boolean inDebt = this.balanceCheck.getValue() && this.balanceMs > 0L;
        boolean debtHeld = inDebt && System.currentTimeMillis() - this.recoveryStart < this.balanceMs + this.additionalStopMs;
        if (!inDebt && this.allowed()) {
            long now = System.currentTimeMillis();
            EntityLivingBase auraTarget = Auras.target();
            if (now - this.activationStart >= this.delay.getValue() && (auraTarget != null || !this.onlyAura.getValue())) {
                int frameTicks = timer.elapsedTicks;
                for (int i = this.ticksForward.getValue(); i >= 1; i--) {
                    List<Entity> entities = mc.theWorld.loadedEntityList;
                    for (int e = 0; e < entities.size(); e++) {
                        Entity obj = entities.get(e);
                        if (!(obj instanceof EntityLivingBase)) {
                            continue;
                        }
                        if (this.onlyAura.getValue()) {
                            obj = auraTarget;
                        }
                        if (obj instanceof EntityOtherPlayerMP) {
                            this.tryBurst(timer, (EntityOtherPlayerMP) obj, i, frameTicks);
                        }
                        if (!this.dynamic.getValue() || this.onlyAura.getValue()) {
                            break;
                        }
                    }
                }
            }
        }
        boolean delay = this.burstHolds;
        if (debtHeld) {
            // stop as the original does: drop the frame's time and its fraction too, so everything is drawn
            // where the last tick left it instead of sliding forward and snapping back each tick
            stop(timer);
            delay = true;
        }
        // set once, at the end: the network thread never sees a passing "not holding" in the middle of a stop
        this.delayingIncoming = delay;
        if (!delay && this.held.size() > 0) {
            this.held.release();
        }
    }

    private static void stop(Timer timer) {
        timer.elapsedTicks = 0;
        timer.elapsedPartialTicks = 0.0F;
        timer.renderPartialTicks = 0.0F;
    }

    private void tryBurst(Timer timer, EntityOtherPlayerMP target, int ticks, int frameTicks) {
        Vec3 future = interpolated(target, ticks);
        AxisAlignedBB futureBox = box(target, future.xCoord, future.yCoord, future.zCoord);
        float strafe = mc.thePlayer.movementInput.moveStrafe;
        float forwardKey = mc.thePlayer.movementInput.moveForward;
        Vec3 sent = this.sentPosition != null ? this.sentPosition : new Vec3(mc.thePlayer.posX, mc.thePlayer.posY, mc.thePlayer.posZ);
        double reach = Auras.attackRange(3.0F);
        IAccessorEntityOtherPlayerMP a = (IAccessorEntityOtherPlayerMP) target;
        Vec3 theirEyes = new Vec3(a.getTargetX(), a.getTargetY() + target.getEyeHeight(), a.getTargetZ());
        double grow = target.getCollisionBorderSize();
        AxisAlignedBB nowBox = target.getEntityBoundingBox().expand(grow, grow, grow);
        Vec3 eyes = mc.thePlayer.getPositionEyes(1.0F);
        int best = -1;
        double bestTheirDistance = 0.0;
        for (int m = 0; m < PATTERNS.length; m++) {
            int steps = Math.max(1, ticks);
            float[] forward = new float[steps];
            float[] strafes = new float[steps];
            for (int idx = 0; idx < steps; idx++) {
                forward[idx] = idx >= PATTERNS[m].length ? forwardKey : forwardKey * PATTERNS[m][idx];
                strafes[idx] = strafe;
            }
            List<Vec3> path = PlayerSim.simulate(mc.thePlayer, mc.thePlayer.rotationYaw, forward, strafes);
            Vec3 first = path.get(0);
            Vec3 last = path.get(path.size() - 1);
            Vec3 between = new Vec3(sent.xCoord + (first.xCoord - sent.xCoord) / 3.0, sent.yCoord + (first.yCoord - sent.yCoord) / 3.0,
                    sent.zCoord + (first.zCoord - sent.zCoord) / 3.0);
            Vec3 ourEyes = last.addVector(0.0, mc.thePlayer.getEyeHeight(), 0.0);
            AxisAlignedBB ourBox = box(mc.thePlayer, between.xCoord, between.yCoord, between.zCoord);
            double theirReach = theirEyes.distanceTo(nearest(theirEyes, ourBox));
            boolean firstWorks = false;
            if (ourEyes.distanceTo(nearest(ourEyes, futureBox)) < reach && theirReach > 3.0 - this.tolerance.getValue()
                    && eyes.distanceTo(nearest(eyes, nowBox)) > 3.0) {
                if (m == 0) {
                    firstWorks = true;
                }
                if (frameTicks == 1 && theirReach > bestTheirDistance) {
                    bestTheirDistance = theirReach;
                    best = m;
                }
            }
            if (!firstWorks || ticks <= 2) {
                break;
            }
        }
        if (best >= 0) {
            this.pattern = best;
            timer.elapsedTicks = ticks;
            // the original sets the frame's time to exactly these ticks: no fraction carries over
            timer.elapsedPartialTicks = 0.0F;
            timer.renderPartialTicks = 0.0F;
            int low = this.additionalStop.low();
            int high = this.additionalStop.high();
            this.additionalStopMs = low >= high ? low : low + (int) (Math.random() * (high - low + 1));
            this.burstHolds = this.fixMode.getValue() == 2;
            this.recoveryStart = System.currentTimeMillis();
            this.activationStart = System.currentTimeMillis();
            this.patternTick = 0;
        }
    }
}
