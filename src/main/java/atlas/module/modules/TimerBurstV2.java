package atlas.module.modules;

import atlas.event.EventTarget;
import atlas.event.types.EventType;
import atlas.events.LoadWorldEvent;
import atlas.events.PacketEvent;
import atlas.events.UpdateEvent;
import atlas.mixin.IAccessorEntityOtherPlayerMP;
import atlas.module.Module;
import atlas.module.extra.PacketQueue;
import atlas.module.extra.PlayerSim;
import atlas.module.extra.TimerHook;
import atlas.property.properties.BooleanProperty;
import atlas.property.properties.FloatProperty;
import atlas.property.properties.IntProperty;
import atlas.property.properties.ModeProperty;
import atlas.util.Auras;
import atlas.util.ChatUtil;
import atlas.util.RotationUtil;
import atlas.util.TeamUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityOtherPlayerMP;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Timer;
import net.minecraft.util.Vec3;

import java.util.List;

public class TimerBurstV2 extends Module implements TimerHook.Listener {
    private static final Minecraft mc = Minecraft.getMinecraft();

    public final BooleanProperty dynamicLagTicks = new BooleanProperty("dynamic-lag-ticks", true);
    public final IntProperty lagTickDiff = new IntProperty("lag-tick-diff", 3, 0, 10, this.dynamicLagTicks::getValue);
    public final IntProperty lagTicks = new IntProperty("lag-ticks", 1, 0, 10, () -> !this.dynamicLagTicks.getValue());
    public final IntProperty timerTicks = new IntProperty("timer-ticks", 5, 0, 10);
    public final IntProperty maxTargetHurtTime = new IntProperty("max-target-hurt-time", 3, 0, 10);
    public final IntProperty delay = new IntProperty("delay", 500, 0, 4000);
    public final BooleanProperty dynamic = new BooleanProperty("dynamic", true);
    public final BooleanProperty accurate = new BooleanProperty("accurate", false);
    public final BooleanProperty debug = new BooleanProperty("debug", false);
    public final BooleanProperty onlyOnGround = new BooleanProperty("only-on-ground", false);
    public final BooleanProperty notInLiquid = new BooleanProperty("not-in-liquid", false);
    public final ModeProperty fixMode = new ModeProperty("fix-mode", 0, new String[]{"NONE", "FIX1", "FIX2"});
    public final BooleanProperty extreme = new BooleanProperty("extreme", false);
    public final BooleanProperty onlyAura = new BooleanProperty("only-aura", true);
    public final FloatProperty preAimRange = new FloatProperty("pre-aim-range", 4.0F, 0.0F, 15.0F, () -> !this.onlyAura.getValue());

    private long cooldownStart = System.currentTimeMillis();
    private volatile boolean delayingIncoming;
    private boolean canTimer;
    private boolean preStopDone;
    private volatile int stage;
    private int plannedTicks;
    private int initialPlanned;
    private int elapsedStageTicks;
    private volatile boolean extremeActive;
    private Vec3 sent;
    private Vec3 prevSent;
    private EntityLivingBase tracked;
    private Vec3 real;
    private Vec3 prevReal;
    private final PacketQueue incoming = new PacketQueue("TimerBurstV2", true);
    private final PacketQueue outgoing = new PacketQueue("TimerBurstV2Out", false);

    public TimerBurstV2() {
        super("TimerBurstV2", false);
        TimerHook.add(this);
    }

    @Override
    public void onEnabled() {
        this.canTimer = false;
        this.delayingIncoming = false;
        this.preStopDone = false;
        this.elapsedStageTicks = 0;
        this.reset();
        this.plannedTicks = 0;
        this.initialPlanned = 0;
    }

    @Override
    public void onDisabled() {
        this.delayingIncoming = false;
        this.extremeActive = false;
        this.incoming.release();
        this.outgoing.release();
    }

    @EventTarget(whenDisabled = true)
    public void onLoadWorld(LoadWorldEvent event) {
        // the old world's packets were let go ahead of the packet that ended it (onPacket): what is still held
        // came after it, belongs to the new world and is let go in order on the next frame. Only a closed
        // connection drops them. (No release here: this can run inside the game loop's own task run.)
        if (event.isUnload()) {
            this.incoming.clear();
        }
        this.outgoing.clear();
        this.tracked = null;
        this.real = null;
        this.prevReal = null;
        this.sent = null;
        this.prevSent = null;
        this.stage = 0;
        this.canTimer = false;
        this.preStopDone = false;
        this.plannedTicks = 0;
        this.initialPlanned = 0;
        this.elapsedStageTicks = 0;
        this.delayingIncoming = false;
        this.extremeActive = false;
        this.cooldownStart = System.currentTimeMillis();
    }

    @Override
    public String[] getSuffix() {
        return new String[]{"stage " + this.stage};
    }

    private void reset() {
        this.stage = 0;
        this.cooldownStart = System.currentTimeMillis();
    }

    @EventTarget
    public void onUpdate(UpdateEvent event) {
        if (event.getType() != EventType.PRE || mc.thePlayer == null) {
            return;
        }
        EntityLivingBase t = this.findTarget();
        if (t != this.tracked) {
            this.tracked = t;
            this.real = null;
            this.prevReal = null;
        }
        if (t != null) {
            this.prevReal = this.real;
            this.real = new Vec3(t.serverPosX / 32.0, t.serverPosY / 32.0, t.serverPosZ / 32.0);
        }
    }

    @EventTarget
    public void onPacket(PacketEvent event) {
        if (event.isCancelled() || mc.thePlayer == null) {
            return;
        }
        if (event.getType() == EventType.SEND) {
            if (event.getPacket() instanceof C03PacketPlayer && ((C03PacketPlayer) event.getPacket()).isMoving()) {
                C03PacketPlayer p = (C03PacketPlayer) event.getPacket();
                this.prevSent = this.sent;
                this.sent = new Vec3(p.getPositionX(), p.getPositionY(), p.getPositionZ());
            }
            if (!this.extreme.getValue() || this.stage != 3) {
                this.extremeActive = false;
                if (this.outgoing.size() > 0) {
                    event.setCancelled(true);
                    this.outgoing.release();
                    atlas.util.PacketUtil.sendPacketNoEvent(event.getPacket());
                }
            } else if (event.getPacket() instanceof C02PacketUseEntity && !this.extremeActive) {
                this.extremeActive = true;
            } else if (this.extremeActive) {
                this.outgoing.hold(event);
            }
            return;
        }
        if (event.getType() != EventType.RECEIVE) {
            return;
        }
        if (PacketQueue.endsWorld(event.getPacket())) {
            this.delayingIncoming = false;
            this.incoming.release();
            return;
        }
        if (this.fixMode.getValue() != 0 && mc.thePlayer.ticksExisted > 10 && this.delayingIncoming) {
            if (!this.incoming.hold(event)) {
                this.incoming.release();
            } else if (!this.delayingIncoming) {
                // the stop ended (or the world changed) while this packet was being taken in: the release that
                // ran then found nothing, so let it go now
                this.incoming.release();
            }
        } else if (this.incoming.size() > 0) {
            this.incoming.release();
        }
    }

    private EntityLivingBase findTarget() {
        EntityLivingBase active = Auras.target();
        if (active != null || this.onlyAura.getValue() || mc.theWorld == null) {
            return active;
        }
        EntityLivingBase best = null;
        float bestAngle = Float.MAX_VALUE;
        for (Entity e : mc.theWorld.loadedEntityList) {
            if (!(e instanceof EntityPlayer) || e == mc.thePlayer || ((EntityPlayer) e).deathTime > 0) {
                continue;
            }
            EntityPlayer p = (EntityPlayer) e;
            if (TeamUtil.isFriend(p) || TeamUtil.isSameTeam(p) || TeamUtil.isBot(p)
                    || mc.thePlayer.getDistanceToEntity(p) > this.preAimRange.getValue()) {
                continue;
            }
            float angle = RotationUtil.angleToEntity(p);
            if (angle < bestAngle) {
                bestAngle = angle;
                best = p;
            }
        }
        return best;
    }

    @Override
    public void afterTimer(Timer timer) {
        if (!this.isEnabled()) {
            return;
        }
        if (mc.thePlayer == null || mc.theWorld == null) {
            // out of the game nothing may stay held for the next connection
            this.incoming.clear();
            this.outgoing.clear();
            return;
        }

        int vanillaTicks = timer.elapsedTicks;
        EntityLivingBase target = this.tracked;
        int ticks = this.timerTicks.getValue();
        this.preStopDone = this.lagTicks.getValue() <= 0 && !this.dynamicLagTicks.getValue() || this.preStopDone;
        int configuredLag = this.lagTicks.getValue();
        long sinceCooldown = System.currentTimeMillis() - this.cooldownStart;
        boolean run = true;
        if (timer.elapsedTicks >= 1) {
            if (!this.preStopDone) {
                if (this.stage == 0) {
                    if (sinceCooldown < this.delay.getValue()) {
                        run = false;
                    } else {
                        int lag = this.dynamicLagTicks.getValue() ? ticks - this.lagTickDiff.getValue() : configuredLag;
                        this.canTimer = false;
                        if (target != null) {
                            for (int i = ticks; i > Math.max(1, lag); i--) {
                                if (this.advantage(target, i, Math.max(0, lag))) {
                                    this.canTimer = true;
                                    this.plannedTicks = i;
                                    this.initialPlanned = i;
                                    break;
                                }
                                if (!this.dynamic.getValue()) {
                                    break;
                                }
                            }
                        }
                        if (this.canTimer) {
                            this.stage = lag > 0 ? 1 : 2;
                            this.elapsedStageTicks = 0;
                            this.say("PreStop");
                        }
                    }
                }
            } else if (sinceCooldown < this.delay.getValue()) {
                run = false;
            } else {
                int lag = this.dynamicLagTicks.getValue() ? this.plannedTicks - this.lagTickDiff.getValue() : configuredLag;
                if (this.elapsedStageTicks >= lag && this.stage != 3) {
                    this.canTimer = false;
                    if (target != null) {
                        int from = this.dynamicLagTicks.getValue() ? Math.max(this.plannedTicks, this.lagTickDiff.getValue()) : ticks;
                        for (int j = from; j > Math.max(1, lag); j--) {
                            if (this.advantage(target, j, 0)) {
                                this.canTimer = true;
                                this.plannedTicks = j;
                                break;
                            }
                            if (!this.dynamic.getValue()) {
                                break;
                            }
                        }
                    }
                    this.stage = 2;
                }
            }
        }
        if (run) {
            this.runStage(timer);
        }
        this.elapsedStageTicks += vanillaTicks;
        if (this.stage != 0 && this.elapsedStageTicks > 40) {
            this.reset();
            this.preStopDone = false;
            this.delayingIncoming = false;
        }
        if (!this.delayingIncoming && this.incoming.size() > 0) {
            this.incoming.release();
        }
    }

    private void runStage(Timer timer) {
        if (this.stage == 1) {
            if (this.canTimer) {
                timer.elapsedTicks = 0;
                timer.renderPartialTicks = 0.0F;
                this.preStopDone = true;
                this.delayingIncoming = true;
            }
        } else if (this.stage == 2) {
            if (this.canTimer) {
                timer.elapsedTicks = this.plannedTicks;
                this.stage = 3;
                this.elapsedStageTicks = 0;
                this.initialPlanned = 0;
                this.say("TimerSuccessful " + this.plannedTicks);
                if (this.fixMode.getValue() == 2) {
                    this.delayingIncoming = true;
                }
            } else if (this.dynamicLagTicks.getValue()) {
                if (this.plannedTicks - this.lagTickDiff.getValue() > 0) {
                    timer.elapsedTicks = this.lagTicks.getValue();
                    this.abort();
                } else {
                    // no lag to pay back, so the plan is retried each frame as the original does; but nothing is
                    // held while it does not fit, or the game would tick on without server packets meanwhile
                    this.delayingIncoming = false;
                }
            } else if (this.lagTicks.getValue() > 0) {
                timer.elapsedTicks = this.lagTicks.getValue();
                this.abort();
            } else {
                this.delayingIncoming = false;
            }
        } else if (this.stage == 3) {
            int payBack = this.dynamicLagTicks.getValue()
                    ? this.plannedTicks - Math.max(0, this.plannedTicks - this.lagTickDiff.getValue())
                    : this.plannedTicks - this.lagTicks.getValue();
            if (this.elapsedStageTicks <= payBack) {
                timer.elapsedTicks = 0;
                timer.renderPartialTicks = 0.0F;
                this.preStopDone = false;
                this.delayingIncoming = true;
            } else {
                this.reset();
                this.say("LastTimerStop");
                this.delayingIncoming = false;
            }
        }
    }

    private void abort() {
        this.reset();
        this.preStopDone = false;
        this.initialPlanned = 0;
        this.say("TimerAbort");
        this.delayingIncoming = false;
    }

    private void say(String text) {
        if (this.debug.getValue()) {
            ChatUtil.sendFormatted(atlas.Atlas.clientName + text);
        }
    }

    private static Vec3 clamp(Vec3 v, AxisAlignedBB b) {
        return new Vec3(MathHelper.clamp_double(v.xCoord, b.minX, b.maxX), MathHelper.clamp_double(v.yCoord, b.minY, b.maxY),
                MathHelper.clamp_double(v.zCoord, b.minZ, b.maxZ));
    }

    private static AxisAlignedBB boxAt(Entity e, Vec3 at) {
        float half = e.width / 2.0F;
        double grow = e.getCollisionBorderSize();
        return new AxisAlignedBB(at.xCoord - half, at.yCoord, at.zCoord - half, at.xCoord + half, at.yCoord + e.height,
                at.zCoord + half).expand(grow, grow, grow);
    }

    private Vec3 constant(EntityLivingBase t, int ticks) {
        Vec3 r = this.real != null ? this.real : new Vec3(t.posX, t.posY, t.posZ);
        Vec3 p = this.prevReal != null ? this.prevReal : r;
        return new Vec3(r.xCoord + (r.xCoord - p.xCoord) * ticks, r.yCoord, r.zCoord + (r.zCoord - p.zCoord) * ticks);
    }

    private boolean advantage(EntityLivingBase target, int n, int lag) {
        if (this.onlyOnGround.getValue() && !mc.thePlayer.onGround
                || this.notInLiquid.getValue() && (mc.thePlayer.isInWater() || mc.thePlayer.isInLava())
                || target.ticksExisted < 20) {
            return false;
        }
        Vec3 goal = lag <= 0 ? (this.real != null ? this.real : new Vec3(target.posX, target.posY, target.posZ)) : this.constant(target, lag);
        int increments = target instanceof EntityOtherPlayerMP ? ((IAccessorEntityOtherPlayerMP) target).getIncrements() : 3;
        double x = target.posX;
        double y = target.posY;
        double z = target.posZ;
        for (int i = 0; i < n - 1; i++) {
            double div = Math.max(1, increments);
            x += (goal.xCoord - x) / div;
            y += (goal.yCoord - y) / div;
            z += (goal.zCoord - z) / div;
            increments--;
        }
        AxisAlignedBB targetBox = boxAt(target, new Vec3(x, y, z));
        Vec3 server = this.sent != null ? this.sent : new Vec3(mc.thePlayer.posX, mc.thePlayer.posY, mc.thePlayer.posZ);
        Vec3 prevServer = this.prevSent != null ? this.prevSent : server;
        Vec3 from = this.initialPlanned > 0 || lag > 0 ? server : new Vec3((prevServer.xCoord + server.xCoord) / 2.0,
                (prevServer.yCoord + server.yCoord) / 2.0, (prevServer.zCoord + server.zCoord) / 2.0);
        List<Vec3> path = PlayerSim.toward(mc.thePlayer, target.posX, target.posZ, Math.max(1, n - 1));
        Vec3 first = path.get(0);
        Vec3 last = path.get(path.size() - 1);
        Vec3 twoThirds = new Vec3(from.xCoord + (first.xCoord - from.xCoord) * (2.0 / 3.0),
                from.yCoord + (first.yCoord - from.yCoord) * (2.0 / 3.0), from.zCoord + (first.zCoord - from.zCoord) * (2.0 / 3.0));
        Vec3 third = new Vec3(from.xCoord + (first.xCoord - from.xCoord) / 3.0, from.yCoord + (first.yCoord - from.yCoord) / 3.0,
                from.zCoord + (first.zCoord - from.zCoord) / 3.0);
        AxisAlignedBB ourBoxLate = boxAt(mc.thePlayer, twoThirds);
        AxisAlignedBB ourBoxEarly = boxAt(mc.thePlayer, third);

        Vec3 next = this.constant(target, lag + 1);
        Vec3 now = this.constant(target, lag);
        boolean ground = target.onGround;
        float slip = 0.91F;
        if (ground) {
            slip = target.worldObj.getBlockState(new BlockPos(MathHelper.floor_double(next.xCoord), MathHelper.floor_double(next.yCoord) - 1,
                    MathHelper.floor_double(next.zCoord))).getBlock().slipperiness * 0.91F;
        }
        double kx = next.xCoord - now.xCoord;
        double ky = next.yCoord - now.yCoord;
        double kz = next.zCoord - now.zCoord;
        if (!mc.theWorld.isBlockLoaded(new BlockPos((int) next.xCoord, 0, (int) next.zCoord))) {
            ky = next.yCoord > 0.0 ? -0.1 : 0.0;
        } else {
            ky -= 0.08;
        }
        ky *= 0.98F;
        kx *= slip;
        kz *= slip;
        double ax = mc.thePlayer.posX - now.xCoord;
        double az = mc.thePlayer.posZ - now.zCoord;
        float dist = Math.max(1.0E-4F, MathHelper.sqrt_double(ax * ax + az * az));
        kx = kx / 2.0 - ax / dist * 0.4F;
        ky = Math.min(ky / 2.0 + 0.4F, 0.4F);
        kz = kz / 2.0 - az / dist * 0.4F;
        Vec3 ourFinalEyes = last.addVector(0.0, mc.thePlayer.getEyeHeight(), 0.0);
        Vec3 aimAt = clamp(ourFinalEyes, targetBox);
        float hitYaw = (float) (MathHelper.atan2(aimAt.zCoord - last.zCoord, aimAt.xCoord - last.xCoord) * 180.0 / Math.PI - 90.0);
        int knockback = 1 + EnchantmentHelper.getKnockbackModifier(mc.thePlayer);
        kx += -MathHelper.sin(hitYaw * (float) Math.PI / 180.0F) * knockback * 0.5F;
        ky += 0.1;
        kz += MathHelper.cos(hitYaw * (float) Math.PI / 180.0F) * knockback * 0.5F;
        float speed = ground ? target.getAIMoveSpeed() * (0.16277136F / (slip * slip * slip)) : target.jumpMovementFactor;
        float back = 0.98F * speed;
        float backYaw = (float) (MathHelper.atan2(-kz, -kx) * 180.0 / Math.PI - 90.0);
        kx += -back * MathHelper.sin(backYaw * (float) Math.PI / 180.0F);
        kz += back * MathHelper.cos(backYaw * (float) Math.PI / 180.0F);
        Vec3 afterHit = next.addVector(kx, ky, kz);
        Vec3 theirEyesAfter = afterHit.addVector(0.0, target.getEyeHeight(), 0.0);
        Vec3 theirEyesBefore = next.addVector(0.0, target.getEyeHeight(), 0.0);
        double reach = Auras.attackRange(3.0F);
        double grow = target.getCollisionBorderSize();
        AxisAlignedBB currentBox = target.getEntityBoundingBox().expand(grow, grow, grow);
        Vec3 eyes = mc.thePlayer.getPositionEyes(1.0F);
        double before = theirEyesBefore.distanceTo(clamp(theirEyesBefore, ourBoxEarly));
        double after = theirEyesAfter.distanceTo(clamp(theirEyesAfter, ourBoxLate));
        double ours = ourFinalEyes.distanceTo(aimAt);
        double nowDistance = eyes.distanceTo(clamp(eyes, currentBox));
        boolean ok = target.hurtTime <= this.maxTargetHurtTime.getValue()
                && (before > 3.0 || !this.accurate.getValue()) && after > 3.0 && ours < reach && nowDistance > 3.0;
        if (ok && this.debug.getValue()) {
            this.say(String.format("%.4f  %.4f  %.4f", before, after, ours));
        }
        return ok;
    }
}
