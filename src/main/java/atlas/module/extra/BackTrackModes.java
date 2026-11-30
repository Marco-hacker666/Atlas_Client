package atlas.module.extra;

import atlas.event.types.EventType;
import atlas.events.PacketEvent;
import atlas.mixin.IAccessorRenderManager;
import atlas.property.FloatRange;
import atlas.property.IntRange;
import atlas.property.Property;
import atlas.property.PropertyGroup;
import atlas.property.properties.BooleanProperty;
import atlas.property.properties.ColorProperty;
import atlas.property.properties.FloatProperty;
import atlas.property.properties.IntProperty;
import atlas.property.properties.ModeProperty;
import atlas.util.KeyBindUtil;
import atlas.util.PacketUtil;
import atlas.util.Ping;
import atlas.util.RenderUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C07PacketPlayerDigging;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.client.C0APacketAnimation;
import net.minecraft.network.play.client.C0BPacketEntityAction;
import net.minecraft.network.play.client.C16PacketClientStatus;
import net.minecraft.network.play.server.S01PacketJoinGame;
import net.minecraft.network.play.server.S07PacketRespawn;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.network.play.server.S12PacketEntityVelocity;
import net.minecraft.network.play.server.S14PacketEntity;
import net.minecraft.network.play.server.S18PacketEntityTeleport;
import net.minecraft.network.play.server.S40PacketDisconnect;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;

public final class BackTrackModes implements PropertyGroup {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final int MAX_HELD = 2000;

    public static final int ATLAS = 0;
    public static final int BACKTRACK = 1;
    public static final int LAGTRACK = 2;
    public static final int GOMME = 3;
    public static final int PING = 4;
    public static final int CLASSIC = 5;

    public final ModeProperty mode = new ModeProperty("mode", ATLAS,
            new String[]{"ATLAS", "BACKTRACK", "LAGTRACK", "GOMME", "PING", "CLASSIC"});
    private final BooleanSupplier ported = () -> this.mode.getValue() != ATLAS;
    private final BooleanSupplier notClassic = () -> this.ported.getAsBoolean() && this.mode.getValue() != CLASSIC;

    public final FloatRange maxHitRange = new FloatRange("max-hit-range", 6.0F, 6.0F, 3.0F, 10.0F, this.ported);
    public final FloatProperty threshold = new FloatProperty("threshold", 0.125F, 0.0F, 0.2F, this.ported);
    public final BooleanProperty cancelUnreachableHits = new BooleanProperty("cancel-unreachable-hits", true, this.ported);
    public final IntRange classicDelay = new IntRange("classic-delay", 200, 250, 0, 5000, () -> this.is(CLASSIC));
    public final BooleanProperty onlyWhenNeed = new BooleanProperty("only-when-need", false, () -> this.is(CLASSIC));
    public final BooleanProperty dynamicClassic = new BooleanProperty("classic-dynamic", false, () -> this.is(CLASSIC));
    public final IntRange backTrackTime = new IntRange("backtrack-time", 200, 250, 0, 5000, () -> this.is(BACKTRACK));
    public final IntRange delayBetween = new IntRange("delay-between", 50, 150, 0, 5000, () -> this.is(BACKTRACK));
    public final BooleanProperty subtractPing = new BooleanProperty("subtract-ping", false, () -> this.is(BACKTRACK));
    public final BooleanProperty forceDelay = new BooleanProperty("force-delay", false, () -> this.is(BACKTRACK));
    public final BooleanProperty predict = new BooleanProperty("predict", true, () -> this.is(BACKTRACK));
    public final BooleanProperty dynamic = new BooleanProperty("dynamic", false, () -> this.is(BACKTRACK));
    public final IntRange maxLagPackets = new IntRange("max-lag-packets", 2, 2, 0, 10, () -> this.is(LAGTRACK));
    public final IntProperty delayBetweenLags = new IntProperty("delay-between-lags", 0, 0, 4000, () -> this.is(LAGTRACK));
    public final ModeProperty countMode = new ModeProperty("count-mode", 0, new String[]{"TICK", "MOVE_PACKET"},
            () -> this.is(LAGTRACK));
    public final BooleanProperty subtractPingLag = new BooleanProperty("lag-subtract-ping", false, () -> this.is(LAGTRACK));
    public final IntProperty gommeLagTicks = new IntProperty("gomme-lag-ticks", 10, 1, 10, () -> this.is(GOMME));
    public final IntRange pingDelay = new IntRange("ping-delay", 150, 150, 0, 2000, () -> this.is(PING));
    public final IntProperty delayBetweenPing = new IntProperty("ping-delay-between", 1200, 0, 5000, () -> this.is(PING));
    public final BooleanProperty subtractPingPing = new BooleanProperty("ping-subtract-ping", false, () -> this.is(PING));
    public final BooleanProperty dynamicPing = new BooleanProperty("ping-dynamic", false, () -> this.is(PING));
    public final BooleanProperty checkStartDistance = new BooleanProperty("check-start-distance", false, this.notClassic);
    public final FloatProperty startDistance = new FloatProperty("start-distance", 3.0F, 0.0F, 6.0F,
            () -> this.notClassic.getAsBoolean() && this.checkStartDistance.getValue());
    public final ModeProperty abortCriterion = new ModeProperty("abort-criterion", 0,
            new String[]{"NONE", "ON_ATTACK", "ON_RANGE"}, this.notClassic);
    public final FloatProperty stopOnAttackRange = new FloatProperty("stop-on-attack-range", 2.95F, 1.0F, 6.0F,
            () -> this.notClassic.getAsBoolean() && this.abortCriterion.getValue() == 2);
    public final BooleanProperty fixPacketOrder = new BooleanProperty("fix-packet-order", true,
            () -> this.notClassic.getAsBoolean() && this.abortCriterion.getValue() == 1);
    public final IntProperty stopOnAttackMaxHurtTime = new IntProperty("stop-on-attack-max-hurt-time", 3, 2, 10,
            () -> this.notClassic.getAsBoolean() && this.abortCriterion.getValue() != 0);
    public final BooleanProperty stopAtHurtTime = new BooleanProperty("stop-at-hurt-time", false, this.notClassic);
    public final IntProperty continueAtHurtTime = new IntProperty("continue-at-hurt-time", 0, 0, 10,
            () -> this.notClassic.getAsBoolean() && this.stopAtHurtTime.getValue());

    public final BooleanProperty onlyAura = new BooleanProperty("only-fight-target", true, this.ported);
    public final FloatProperty preAimRange = new FloatProperty("pre-aim-range", 4.0F, 0.0F, 15.0F,
            () -> this.ported.getAsBoolean() && !this.onlyAura.getValue());
    public final BooleanProperty clickCheck = new BooleanProperty("click-check", false, this.ported);
    public final ModeProperty targetEsp = new ModeProperty("target-esp", 1, new String[]{"NONE", "CLASSIC"}, this.ported);
    public final ColorProperty targetColor = new ColorProperty("target-color", new Color(0, 255, 0).getRGB(),
            () -> this.ported.getAsBoolean() && this.targetEsp.getValue() == 1);
    public final FloatProperty targetLineWidth = new FloatProperty("target-line-width", 3.0F, 0.0F, 10.0F,
            () -> this.ported.getAsBoolean() && this.targetEsp.getValue() == 1);
    public final BooleanProperty smoothRendering = new BooleanProperty("smooth-rendering", false,
            () -> this.ported.getAsBoolean() && this.targetEsp.getValue() != 0);
    public final ModeProperty playerEsp = new ModeProperty("player-esp", 1, new String[]{"NONE", "CLASSIC"},
            () -> this.ported.getAsBoolean() && this.mode.getValue() != BACKTRACK);
    public final BooleanProperty onlyThirdPerson = new BooleanProperty("only-third-person", true,
            () -> this.ported.getAsBoolean() && this.mode.getValue() != BACKTRACK);
    public final ColorProperty playerColor = new ColorProperty("player-color", new Color(0, 255, 0).getRGB(),
            () -> this.ported.getAsBoolean() && this.mode.getValue() != BACKTRACK && this.playerEsp.getValue() == 1);
    public final FloatProperty playerLineWidth = new FloatProperty("player-line-width", 3.0F, 0.0F, 10.0F,
            () -> this.ported.getAsBoolean() && this.mode.getValue() != BACKTRACK && this.playerEsp.getValue() == 1);

    private final Predicate<EntityLivingBase> validTarget;
    private final Supplier<EntityLivingBase> auraTarget;

    private final Object lock = new Object();
    private final ConcurrentLinkedQueue<Held> incoming = new ConcurrentLinkedQueue<Held>();
    private final ConcurrentLinkedQueue<Packet<?>> outgoing = new ConcurrentLinkedQueue<Packet<?>>();

    private volatile EntityLivingBase target;

    private volatile Vec3 real;
    private volatile Vec3 previousReal;

    private volatile boolean delayingIncoming;
    /** Between onEnabled and onDisabled: a packet taken in outside that is let go at once. */
    private volatile boolean running;
    private boolean wasDelayingIncoming;
    private volatile boolean attackedTarget;
    private volatile boolean backtracking;
    private volatile boolean receivedVelocity;
    private volatile boolean waitingForHurtTime;
    private boolean wasBacktracking;
    private long backtrackStart = System.currentTimeMillis();
    private long betweenStart = System.currentTimeMillis();
    private volatile int currentDelayMs;
    private long betweenLagsStart = System.currentTimeMillis();
    private volatile int lagPacketCount;
    private volatile int effectiveLagPackets;
    private volatile boolean incomingReady = true;
    private volatile boolean outgoingReady = true;
    private volatile boolean attackSentInLag;
    private volatile boolean movePacketAfterAttack;
    private volatile boolean lagTrackActive;
    private volatile int gommeTicks;
    private volatile boolean gommeDelaying;
    private volatile boolean gommeAttacked;
    private volatile boolean pingModeActive = true;
    private volatile boolean classicActive;

    private float drawnHitRange;
    private int drawnDelayBetween;
    private int drawnMaxLagPackets;
    private int drawnPingDelay;
    private int drawnClassicDelay;

    private static final class Held {
        final Packet<?> packet;
        final long at = System.currentTimeMillis();

        final Vec3 targetPos;
        /** The connection it arrived on: it is never applied on another. */
        final Object origin;

        Held(Packet<?> packet, Vec3 targetPos, Object origin) {
            this.packet = packet;
            this.targetPos = targetPos;
            this.origin = origin;
        }
    }

    private static final java.util.function.Function<Held, Packet<?>> HELD_PACKET =
            new java.util.function.Function<Held, Packet<?>>() {
                @Override
                public Packet<?> apply(Held held) {
                    return held.packet;
                }
            };

    private static final java.util.function.Function<Held, Object> HELD_ORIGIN =
            new java.util.function.Function<Held, Object>() {
                @Override
                public Object apply(Held held) {
                    return held.origin;
                }
            };

    public BackTrackModes(Predicate<EntityLivingBase> validTarget, Supplier<EntityLivingBase> auraTarget) {
        this.validTarget = validTarget;
        this.auraTarget = auraTarget;

        atlas.management.PacketHub.registerSide("BacktrackOut", this.outgoing::size);
    }

    @Override
    public List<Property<?>> properties() {
        List<Property<?>> out = new ArrayList<Property<?>>();
        out.add(this.mode);
        out.addAll(this.maxHitRange.properties());
        out.addAll(Arrays.<Property<?>>asList(this.threshold, this.cancelUnreachableHits));
        out.addAll(this.classicDelay.properties());
        out.addAll(Arrays.<Property<?>>asList(this.onlyWhenNeed, this.dynamicClassic));
        out.addAll(this.backTrackTime.properties());
        out.addAll(this.delayBetween.properties());
        out.addAll(Arrays.<Property<?>>asList(this.subtractPing, this.forceDelay, this.predict, this.dynamic));
        out.addAll(this.maxLagPackets.properties());
        out.addAll(Arrays.<Property<?>>asList(this.delayBetweenLags, this.countMode, this.subtractPingLag,
                this.gommeLagTicks));
        out.addAll(this.pingDelay.properties());
        out.addAll(Arrays.<Property<?>>asList(this.delayBetweenPing, this.subtractPingPing, this.dynamicPing,
                this.checkStartDistance, this.startDistance, this.abortCriterion, this.stopOnAttackRange,
                this.fixPacketOrder, this.stopOnAttackMaxHurtTime, this.stopAtHurtTime, this.continueAtHurtTime,
                this.onlyAura, this.preAimRange, this.clickCheck, this.targetEsp, this.targetColor,
                this.targetLineWidth, this.smoothRendering, this.playerEsp, this.onlyThirdPerson, this.playerColor,
                this.playerLineWidth));
        return out;
    }

    private boolean is(int which) {
        return this.mode.getValue() == which;
    }

    public boolean active() {
        return this.mode.getValue() != ATLAS;
    }

    public int heldCount() {
        return this.incoming.size() + this.outgoing.size();
    }

    public EntityLivingBase target() {
        return this.target;
    }

    public Vec3 realPosition() {
        return this.real;
    }

    public boolean isBacktracking() {
        return this.backtracking;
    }

    public void onEnabled() {
        this.attackedTarget = false;
        this.backtracking = false;
        this.drawnDelayBetween = this.delayBetween.random();
        this.incomingReady = true;
        this.outgoingReady = true;
        this.lagTrackActive = false;
        this.gommeTicks = 0;
        this.gommeDelaying = false;
        this.currentDelayMs = this.backTrackTime.random();
        this.drawnHitRange = this.maxHitRange.random();
        this.drawnMaxLagPackets = this.maxLagPackets.random();
        this.drawnPingDelay = this.pingDelay.random();
        this.drawnClassicDelay = this.classicDelay.random();
        this.pingModeActive = true;
        this.target = null;
        this.real = null;
        this.snap = null;
        this.endedFor.set(null);
        this.running = true;
    }

    public void onDisabled() {
        this.running = false;
        this.flushIncoming();
        this.flushOutgoing();
        this.target = null;
        this.real = null;
        this.snap = null;
    }

    /**
     * No lock on the incoming side here: a world load runs inside the game loop's own run of the client-thread
     * tasks, and a release on the network thread holds that lock while it hands packets to those tasks.
     * The old world's packets were let go ahead of the packet that ended it (onIncoming); anything still held came
     * after it and belongs to the new world, so it goes out in order with the next packet. Only a closed
     * connection drops it.
     */
    public void onLoadWorld(boolean unload) {
        if (unload) {
            this.incoming.clear();
        }
        synchronized (this.outgoingLock) {
            this.outgoing.clear();
        }
        this.target = null;
        this.real = null;
        this.previousReal = null;
        this.snap = null;
        this.delayingIncoming = false;
    }

    public void onModeChanged() {
        this.flushIncoming();
        this.flushOutgoing();
        this.delayingIncoming = false;
        this.real = null;
        this.previousReal = null;
        this.snap = null;
    }

    public void onPacket(PacketEvent event) {
        if (event.isCancelled()) {
            return;
        }
        if (event.getType() == EventType.RECEIVE) {
            this.onIncoming(event);
        } else if (event.getType() == EventType.SEND) {
            this.onOutgoing(event);
        }
    }

    private static boolean abortsIncoming(Packet<?> p) {
        if (p instanceof S12PacketEntityVelocity) {
            return mc.thePlayer != null && ((S12PacketEntityVelocity) p).getEntityID() == mc.thePlayer.getEntityId();
        }
        return p instanceof S08PacketPlayerPosLook || p instanceof S07PacketRespawn || p instanceof S01PacketJoinGame
                || p instanceof S40PacketDisconnect || p instanceof net.minecraft.network.play.server.S27PacketExplosion;
    }

    private void onIncoming(PacketEvent event) {
        Packet<?> packet = event.getPacket();
        EntityPlayerSP player = mc.thePlayer;
        if (player == null || mc.theWorld == null) {
            return;
        }
        synchronized (this.lock) {
            if (packet instanceof S12PacketEntityVelocity
                    && ((S12PacketEntityVelocity) packet).getEntityID() == player.getEntityId()) {
                this.receivedVelocity = true;
                this.waitingForHurtTime = true;
            }
            if (PacketQueue.endsWorld(packet)) {
                // the old world's packets go first, then this one; the old target is gone with its world, and
                // no picture of this player counts until the client has applied the change
                this.endedFor.set(player);
                this.flushIncoming();
                this.delayingIncoming = false;
                this.target = null;
                this.real = null;
                this.previousReal = null;
                this.snap = null;
                return;
            }
            Snap s = this.snap;
            if (s == null || s.world != mc.theWorld || s.player != player || s.player == this.endedFor.get()) {
                // no client-thread picture of this world yet (just turned on, or the world changed): hold
                // nothing, and let go what is held first so the order stays
                this.flushIncoming();
                this.delayingIncoming = false;
                return;
            }
            // every helper below reads this one picture, even if the client thread publishes a newer one meanwhile
            this.pinned.set(s);
            try {
                this.decideAndHold(event, packet, player, s);
            } finally {
                this.pinned.remove();
            }
        }
    }

    private void decideAndHold(PacketEvent event, Packet<?> packet, EntityPlayerSP player, Snap s) {
        EntityLivingBase t = s.target;
        Vec3 moved = t == null ? null : this.advance(t, packet);
        if (moved != null) {
            this.previousReal = this.real != null ? this.real : serverPosition(t);
            this.real = moved;
        }
        if (abortsIncoming(packet) || atlas.management.Arbiter.catching()) {
            this.flushIncoming();
            this.delayingIncoming = false;
            return;
        }
        if (this.wasDelayingIncoming && !this.delayingIncoming) {
            this.drawnHitRange = this.maxHitRange.random();
        }
        this.wasDelayingIncoming = this.delayingIncoming;

        Decision decision = this.decideIncoming(t, player);
        this.delayingIncoming = decision.delayed || decision.delayMs > 0;
        boolean ready = player.ticksExisted > 5;
        if (decision.delayed || decision.delayMs > 0 && ready) {
            if (atlas.module.modules.PingFix.exempt(packet)) {
                return;
            }
            if (this.incoming.size() >= MAX_HELD || !atlas.management.PacketHub.take(event, "Backtrack")) {
                this.flushIncoming();
                return;
            }
            this.incoming.add(new Held(packet, moved, PacketQueue.originOf(event)));
            if (!this.running || !this.active()) {
                // turned off (or switched to the Atlas mode) while this packet was being taken in: the flush
                // that ran then missed it, and nothing would let it go later
                this.flushIncoming();
                return;
            }
            if (decision.delayMs > 0 && !decision.delayed) {
                this.flushExpired(decision.delayMs);
                this.flushUntilTargetRange(decision.targetDistance, decision.target);
            }
            if (decision.delayed && decision.delayMs <= 0) {
                this.flushUntilTargetRange(decision.targetDistance, decision.target);
            }
            return;
        }
        this.flushIncoming();
    }

    private static final class Decision {
        boolean delayed;
        int delayMs = -1;
        EntityLivingBase target;
        double targetDistance;

        void delay(EntityLivingBase target, double distance) {
            this.delayed = true;
            this.target = target;
            this.targetDistance = distance;
        }
    }

    private Decision decideIncoming(EntityLivingBase t, EntityPlayerSP player) {
        Decision d = new Decision();
        switch (this.mode.getValue()) {
            case CLASSIC:
                if (this.dynamicClassic.getValue() && this.classicActive) {
                    d.delay(t, 3.0);
                } else if (this.classicActive) {
                    d.delayed = true;
                }
                break;
            case BACKTRACK:
                this.decideBackTrack(d, t, player);
                break;
            case LAGTRACK:
                if (player.ticksExisted < 10) {
                    return d;
                }
                this.updateLagTrackState();
                d.delayed = this.lagTrackActive;
                this.backtracking = this.lagTrackActive;
                this.incomingReady = !d.delayed;
                break;
            case PING:
                this.decidePing(d, t, player);
                break;
            default:
                break;
        }
        return d;
    }

    private void decideBackTrack(Decision d, EntityLivingBase t, EntityPlayerSP player) {
        if (player.ticksExisted < 10) {
            return;
        }
        if (t != null) {
            Vec3 server = serverPosition(t);
            Vec3 realPos = this.realOf(t);
            double[] at;
            Snap s = this.current();
            double[] predicted = s != null && s.target == t ? s.predicted : null;
            if (this.predict.getValue() && !realPos.equals(server) && predicted != null) {
                at = predicted.clone();
            } else {
                at = new double[]{realPos.xCoord, realPos.yCoord, realPos.zCoord};
            }
            Vec3 eyes = this.eyes(player);
            double heldDistance = eyes.distanceTo(nearest(eyes, boxAt(t, server)));
            double realDistance = eyes.distanceTo(nearest(eyes, boxAt(t, new Vec3(at[0], at[1], at[2]))));
            if (this.passesClickCheck() && this.checkHurtTime(player)
                    && System.currentTimeMillis() - this.betweenStart >= this.drawnDelayBetween
                    && this.checkAbortAndStartDistance(player, this.delayingIncoming, t)
                    && this.exceedsThreshold(realDistance, heldDistance)
                    && this.withinMaxHitRange(player, t)
                    && System.currentTimeMillis() - this.backtrackStart < this.currentDelayMs) {
                if (this.dynamic.getValue()) {
                    if (this.delayingIncoming || realDistance > 3.0) {
                        d.delay(t, 3.0);
                    }
                } else {
                    d.delayed = true;
                }
            }
        }
        this.backtracking = d.delayed;
        if (d.delayed && !this.wasBacktracking) {
            this.drawnDelayBetween = this.delayBetween.random();
        }
        if (!d.delayed) {
            this.attackedTarget = false;
            if (this.wasBacktracking || this.currentDelayMs <= 0) {
                int drawn = this.backTrackTime.random();
                this.currentDelayMs = this.subtractPing.getValue() ? Math.max(0, drawn - Ping.own()) : drawn;
                this.betweenStart = System.currentTimeMillis();
            }
            this.backtrackStart = System.currentTimeMillis();
        }
        this.wasBacktracking = d.delayed;
    }

    private void decidePing(Decision d, EntityLivingBase t, EntityPlayerSP player) {
        if (t == null || player.ticksExisted < 10) {
            return;
        }
        Vec3 eyes = this.eyes(player);
        double held = eyes.distanceTo(nearest(eyes, boxAt(t, serverPosition(t))));
        double realDistance = eyes.distanceTo(nearest(eyes, boxAt(t, this.realOf(t))));
        if (this.exceedsThreshold(realDistance, held)
                && System.currentTimeMillis() - this.betweenStart >= this.delayBetweenPing.getValue()
                && this.checkHurtTime(player)
                && this.checkAbortAndStartDistance(player, this.delayingIncoming, t)
                && this.withinMaxHitRange(player, t)) {
            if (this.dynamicPing.getValue()) {
                if (this.delayingIncoming || realDistance > 3.0) {
                    d.delayMs = this.drawnPingDelay;
                    d.target = t;
                    d.targetDistance = 3.0;
                }
            } else {
                d.delayMs = this.drawnPingDelay;
            }
            this.pingModeActive = true;
            this.backtracking = true;
            return;
        }
        this.attackedTarget = false;
        if (this.pingModeActive) {
            this.betweenStart = System.currentTimeMillis();
            this.drawnPingDelay = this.pingDelay.random();
            if (this.subtractPingPing.getValue()) {
                this.drawnPingDelay = Math.max(0, this.drawnPingDelay - Ping.own());
            }
        }
        this.pingModeActive = false;
        this.backtracking = false;
    }

    private void onOutgoing(PacketEvent event) {
        Packet<?> packet = event.getPacket();
        EntityLivingBase t = this.target;
        boolean delayed = false;
        if (this.notClassicMode() && this.abortCriterion.getValue() == 1 && t != null) {
            if (this.fixPacketOrder.getValue() && reordersWithAttack(packet)) {
                delayed = true;
            }
            if (packet instanceof C02PacketUseEntity
                    && ((C02PacketUseEntity) packet).getAction() == C02PacketUseEntity.Action.ATTACK
                    && this.stopOnAttackMaxHurtTime.getValue() >= t.hurtTime) {
                this.attackedTarget = true;
            }
        }
        EntityPlayerSP player = mc.thePlayer;
        switch (this.mode.getValue()) {
            case LAGTRACK:
                if (player == null || mc.theWorld == null || player.ticksExisted < 10) {
                    return;
                }
                if (packet instanceof C02PacketUseEntity) {
                    this.attackSentInLag = true;
                }
                if (packet instanceof C03PacketPlayer && this.attackSentInLag) {
                    this.movePacketAfterAttack = true;
                }
                if (this.lagTrackActive && this.countMode.getValue() == 1 && packet instanceof C03PacketPlayer) {
                    this.lagPacketCount++;
                }
                delayed |= this.lagTrackActive;
                this.outgoingReady = !delayed;
                break;
            case GOMME:
                if (packet instanceof C02PacketUseEntity) {
                    this.gommeAttacked = true;
                }
                delayed |= this.gommeDelaying;
                break;
            default:
                break;
        }
        if (delayed) {
            if (this.outgoing.size() < MAX_HELD) {
                // (take refuses only a packet that must pass held ones: the PingFix keep-alive)
                if (atlas.management.PacketHub.take(event, "BacktrackOut")) {
                    this.outgoing.add(packet);
                }
            } else if (!atlas.module.modules.PingFix.exempt(packet)) {
                // full: this packet must not overtake the held ones, so all of them go first, then it
                // (an exempt keep-alive passes them, as below the limit)
                synchronized (this.outgoingLock) {
                    event.setCancelled(true);
                    this.flushOutgoingThen(packet);
                }
            }
        } else {
            // A drain on another thread (releaseAll from the network thread) may have taken the last held
            // packet and still be sending it: wait for it under the same lock, then decide on a fresh look at
            // the queue, so this packet never overtakes one that was held before it.
            if (atlas.module.modules.PingFix.exempt(packet)) {
                // an exempt keep-alive passes held packets, as when it is not delayed in the first place
                return;
            }
            synchronized (this.outgoingLock) {
                if (!this.outgoing.isEmpty() && this.isDelayableOutgoing()) {
                    event.setCancelled(true);
                    this.flushOutgoingThen(packet);
                }
            }
        }
    }

    private boolean isDelayableOutgoing() {
        return mc.getNetHandler() != null;
    }

    private boolean notClassicMode() {
        return this.mode.getValue() != CLASSIC;
    }

    private static boolean reordersWithAttack(Packet<?> packet) {
        if (packet instanceof C07PacketPlayerDigging) {
            C07PacketPlayerDigging.Action a = ((C07PacketPlayerDigging) packet).getStatus();
            return a == C07PacketPlayerDigging.Action.DROP_ALL_ITEMS || a == C07PacketPlayerDigging.Action.DROP_ITEM
                    || a == C07PacketPlayerDigging.Action.RELEASE_USE_ITEM;
        }
        if (packet instanceof C16PacketClientStatus) {
            return ((C16PacketClientStatus) packet).getStatus()
                    == C16PacketClientStatus.EnumState.OPEN_INVENTORY_ACHIEVEMENT;
        }
        if (packet instanceof C0BPacketEntityAction) {
            return ((C0BPacketEntityAction) packet).getAction() == C0BPacketEntityAction.Action.OPEN_INVENTORY;
        }
        if (packet instanceof C08PacketPlayerBlockPlacement) {
            C08PacketPlayerBlockPlacement p = (C08PacketPlayerBlockPlacement) packet;
            return p.getPlacedBlockDirection() == 255 && p.getPlacedBlockOffsetX() == 0.0F
                    && p.getPlacedBlockOffsetY() == 0.0F && p.getPlacedBlockOffsetZ() == 0.0F;
        }
        return packet instanceof C0APacketAnimation;
    }

    public void onTickPre() {
        EntityPlayerSP player = mc.thePlayer;
        if (player == null || mc.theWorld == null) {
            return;
        }
        EntityPlayerSP ended = this.endedFor.get();
        if (ended != null && ended != player) {
            // the change was applied (a new player): forget the old one, so its world is not kept. Only that
            // one: if the network thread has just recorded another world end, it stays.
            this.endedFor.compareAndSet(ended, null);
        }
        Snap last = this.snap;
        EntityLivingBase before = this.target;
        this.snapshot(player, before, last != null && last.target == before ? last.predicted : null);
        this.earlyTick(player);
        EntityLivingBase found = this.findTarget();
        // under the receive lock: a decision in flight on the network thread finishes before the switch (its
        // write of the old target's position is then reset), or starts after it with the new picture
        synchronized (this.lock) {
            if (found != this.target) {
                this.flushIncoming();
                this.real = null;
                this.previousReal = null;
            }
            this.target = found;
            // published again with the target just chosen and its prediction, so the network thread reads one
            // consistent picture
            double[] predicted = this.mode.getValue() == BACKTRACK && found != null ? this.predictTarget(found) : null;
            this.snapshot(player, found, predicted);
        }
        switch (this.mode.getValue()) {
            case BACKTRACK:
                if (System.currentTimeMillis() - this.backtrackStart >= this.currentDelayMs
                        && this.forceDelay.getValue() && this.delayingIncoming) {
                    this.flushIncoming();
                    this.delayingIncoming = false;
                }
                break;
            case GOMME:
                this.gommeTick(player, found);
                break;
            case LAGTRACK:
                if (player.ticksExisted >= 10 && this.countMode.getValue() == 0) {
                    // the count is taken now, not from the last received packet, so a gap in incoming packets
                    // cannot stretch the lag past its budget
                    if (this.lagTrackActive && this.lagPacketsNow() > this.drawnMaxLagPackets) {
                        // the original sends a flush marker down the receive path here: the lag decision runs
                        // as for a received packet, so the budget ends the lag (outgoing let go, cooldown
                        // started) even when no packet arrives
                        this.lagTrackMarker();
                    }
                    this.lagPacketCount++;
                }
                break;
            case PING:
                if (this.delayingIncoming && this.drawnPingDelay > 0) {
                    synchronized (this.lock) {
                        this.flushExpired(this.drawnPingDelay);
                    }
                }
                break;
            default:
                break;
        }
    }

    private void earlyTick(EntityPlayerSP player) {
        if (this.stopAtHurtTime.getValue()) {
            if (player.hurtTime == 10) {
                this.waitingForHurtTime = false;
            } else if (player.hurtTime == 0) {
                this.receivedVelocity = false;
            }
        }
        EntityLivingBase t = this.target;
        if (this.mode.getValue() != CLASSIC || t == null) {
            this.classicActive = false;
            return;
        }
        Vec3 eyes = this.eyes(player);
        double shown = eyes.distanceTo(nearest(eyes, boxAt(t, new Vec3(t.posX, t.posY, t.posZ))));
        double realDistance = eyes.distanceTo(nearest(eyes, boxAt(t, this.realOf(t))));
        double px = player.prevPosX + (player.posX - player.prevPosX) / 3.0;
        double py = player.prevPosY + (player.posY - player.prevPosY) / 3.0;
        double pz = player.prevPosZ + (player.posZ - player.prevPosZ) / 3.0;
        Vec3 theirEyes = t.getPositionEyes(1.0F);
        double theirReach = theirEyes.distanceTo(nearest(theirEyes, boxAt(player, new Vec3(px, py, pz))));
        boolean needed = !this.onlyWhenNeed.getValue() || theirReach > 3.0 || player.hurtTime < 8 && player.hurtTime > 3;
        if (needed && this.passesClickCheck() && this.exceedsThreshold(realDistance, shown)
                && this.withinMaxHitRange(player, t)
                && System.currentTimeMillis() - this.backtrackStart < this.drawnClassicDelay) {
            if (!this.dynamicClassic.getValue() || this.delayingIncoming || realDistance > 3.0) {
                this.classicActive = true;
            }
            return;
        }
        if (this.delayingIncoming) {
            this.flushIncoming();
            this.delayingIncoming = false;
        }
        this.classicActive = false;
        this.backtrackStart = System.currentTimeMillis();
        this.drawnClassicDelay = this.classicDelay.random();
    }

    private void gommeTick(EntityPlayerSP player, EntityLivingBase t) {
        this.gommeTicks++;
        boolean keep = false;
        if (t != null) {
            Vec3 eyes = this.eyes(player);
            double shown = eyes.distanceTo(nearest(eyes, boxAt(t, new Vec3(t.posX, t.posY, t.posZ))));
            double realDistance = eyes.distanceTo(nearest(eyes, boxAt(t, this.realOf(t))));
            boolean start = this.checkAbortAndStartDistance(player, this.gommeDelaying, t);
            if (this.passesClickCheck() && this.checkHurtTime(player)
                    && this.exceedsThreshold(realDistance, shown) && start
                    && this.withinMaxHitRange(player, t)
                    && player.getDistanceToEntity(t)
                    < new Vec3(player.prevPosX, player.prevPosY, player.prevPosZ).distanceTo(new Vec3(t.posX, t.posY, t.posZ))) {
                keep = true;
            }
        }
        if (keep && !this.gommeAttacked && this.gommeTicks <= this.gommeLagTicks.getValue()) {
            this.backtracking = false;
            this.gommeDelaying = true;
        } else {
            this.attackedTarget = false;
            this.flushOutgoing();
            this.backtracking = true;
            this.gommeDelaying = false;
            this.gommeTicks = 0;
            this.gommeAttacked = false;
        }
    }

    /** The lag counted so far, less the own ping when lag-subtract-ping is on. */
    private int lagPacketsNow() {
        return this.subtractPingLag.getValue()
                ? (int) (Math.max(0, this.lagPacketCount * 50 - Ping.own()) / 50.0) : this.lagPacketCount;
    }

    /** The receive-side LAGTRACK decision for the original's flush marker: no packet of its own to hold. */
    private void lagTrackMarker() {
        synchronized (this.lock) {
            this.updateLagTrackState();
            this.backtracking = this.lagTrackActive;
            this.incomingReady = !this.lagTrackActive;
            this.delayingIncoming = this.lagTrackActive;
            if (!this.lagTrackActive) {
                this.flushIncoming();
            }
        }
    }

    private void updateLagTrackState() {
        boolean was = this.lagTrackActive;
        this.lagTrackActive = this.shouldContinueLagTrack();
        if (this.movePacketAfterAttack && this.attackSentInLag) {
            this.attackSentInLag = false;
            this.movePacketAfterAttack = false;
            this.lagTrackActive = false;
        }
        if (!this.lagTrackActive && was) {
            this.betweenLagsStart = System.currentTimeMillis();
            this.flushOutgoing();
        }
        if (!this.lagTrackActive) {
            this.lagPacketCount = 0;
        }
    }

    private boolean shouldContinueLagTrack() {
        EntityLivingBase t = this.target;
        EntityPlayerSP player = mc.thePlayer;
        if (t != null && player != null && mc.theWorld != null) {
            Vec3 eyes = this.eyes(player);
            double held = eyes.distanceTo(nearest(eyes, boxAt(t, serverPosition(t))));
            double realDistance = eyes.distanceTo(nearest(eyes, boxAt(t, this.realOf(t))));
            boolean start = this.checkAbortAndStartDistance(player, this.lagTrackActive, t);
            this.effectiveLagPackets = this.lagPacketsNow();
            if (this.passesClickCheck() && this.checkHurtTime(player)
                    && System.currentTimeMillis() - this.betweenLagsStart >= this.delayBetweenLags.getValue()
                    && (this.outgoingReady && this.incomingReady || this.lagTrackActive) && start
                    && this.exceedsThreshold(realDistance, held)
                    && this.withinMaxHitRange(player, t) && this.effectiveLagPackets <= this.drawnMaxLagPackets) {
                this.drawnMaxLagPackets = this.maxLagPackets.random();
                if (this.outgoingReady && this.incomingReady) {
                    this.lagPacketCount = 0;
                }
                return true;
            }
        }
        this.attackedTarget = false;
        return false;
    }

    private boolean checkAbortAndStartDistance(EntityPlayerSP player, boolean holding, EntityLivingBase t) {
        Vec3 eyes = this.eyes(player);
        int abort = this.abortCriterion.getValue();
        boolean range = eyes.distanceTo(nearest(eyes, this.targetBox(t))) > this.stopOnAttackRange.getValue()
                || t.hurtTime > this.stopOnAttackMaxHurtTime.getValue();
        if (holding) {
            if (abort == 0) {
                return true;
            }
            if (abort == 1) {
                return !this.attackedTarget;
            }
            return range;
        }
        boolean ok = abort != 2 || range;
        Vec3 realNearest = nearest(eyes, boxAt(t, this.realOf(t)));
        return (!this.checkStartDistance.getValue() || eyes.distanceTo(realNearest) > this.startDistance.getValue()) && ok;
    }

    private boolean withinMaxHitRange(EntityPlayerSP player, EntityLivingBase t) {
        Vec3 realPos = this.realOf(t);
        return this.feet(player).distanceTo(realPos) < this.drawnHitRange;
    }

    public boolean withinServerHitRange(EntityLivingBase t, float reach) {
        double limit = mc.thePlayer.canEntityBeSeen(t) ? 6.0 : Math.min(6.0, reach);
        return new Vec3(mc.thePlayer.posX, mc.thePlayer.posY, mc.thePlayer.posZ).distanceTo(this.realOf(t)) < limit;
    }

    public boolean allowsClick(float reach) {
        EntityLivingBase t = this.target;
        if (t == null || !this.cancelUnreachableHits.getValue() || this.real == null) {
            return true;
        }

        MovingObjectPosition over = mc.objectMouseOver;
        if (over == null || over.typeOfHit != MovingObjectPosition.MovingObjectType.ENTITY || over.entityHit != t) {
            return true;
        }
        return this.withinServerHitRange(t, reach);
    }

    private boolean passesClickCheck() {
        Snap s = this.current();
        return !this.clickCheck.getValue() || s != null && s.attack;
    }

    private boolean checkHurtTime(EntityPlayerSP player) {
        if (!this.stopAtHurtTime.getValue()) {
            this.waitingForHurtTime = false;
            this.receivedVelocity = false;
            return true;
        }
        if (this.receivedVelocity && this.waitingForHurtTime) {
            return false;
        }
        if (!this.receivedVelocity) {
            return true;
        }
        boolean ok = player.hurtTime <= this.continueAtHurtTime.getValue();
        if (ok) {
            this.receivedVelocity = false;
        }
        return ok;
    }

    private boolean exceedsThreshold(double real, double held) {
        return real > held + this.threshold.getValue();
    }

    private EntityLivingBase findTarget() {
        EntityLivingBase active = this.auraTarget.get();
        if (active != null || this.onlyAura.getValue()) {
            return active;
        }
        EntityLivingBase best = null;
        double bestScore = Double.MAX_VALUE;
        for (Entity entity : mc.theWorld.loadedEntityList) {
            if (!(entity instanceof EntityLivingBase)) {
                continue;
            }
            EntityLivingBase e = (EntityLivingBase) entity;
            if (!this.validTarget.test(e) || mc.thePlayer.getDistanceToEntity(e) > this.preAimRange.getValue()) {
                continue;
            }
            double score = atlas.util.RotationUtil.angleToEntity(e);
            if (score < bestScore) {
                bestScore = score;
                best = e;
            }
        }
        return best;
    }

    private Vec3 realOf(EntityLivingBase t) {
        Vec3 r = this.real;
        return r != null ? r : serverPosition(t);
    }

    private static Vec3 serverPosition(Entity entity) {
        return new Vec3(entity.serverPosX / 32.0, entity.serverPosY / 32.0, entity.serverPosZ / 32.0);
    }

    private Vec3 advance(EntityLivingBase t, Packet<?> packet) {
        if (packet instanceof S14PacketEntity) {
            S14PacketEntity p = (S14PacketEntity) packet;
            // by id: looking the entity up in the world is not safe on the network thread
            if (((atlas.mixin.IAccessorS14PacketEntity) p).getEntityId() != t.getEntityId()) {
                return null;
            }
            Vec3 from = this.real != null ? this.real : serverPosition(t);
            return from.addVector(p.func_149062_c() / 32.0, p.func_149061_d() / 32.0, p.func_149064_e() / 32.0);
        }
        if (packet instanceof S18PacketEntityTeleport) {
            S18PacketEntityTeleport p = (S18PacketEntityTeleport) packet;
            if (p.getEntityId() != t.getEntityId()) {
                return null;
            }
            return new Vec3(p.getX() / 32.0, p.getY() / 32.0, p.getZ() / 32.0);
        }
        return null;
    }

    private static AxisAlignedBB boxAt(Entity entity, Vec3 pos) {
        double hw = entity.width / 2.0;
        return new AxisAlignedBB(pos.xCoord - hw, pos.yCoord, pos.zCoord - hw,
                pos.xCoord + hw, pos.yCoord + entity.height, pos.zCoord + hw);
    }

    private static Vec3 nearest(Vec3 from, AxisAlignedBB box) {
        return new Vec3(Math.max(box.minX, Math.min(box.maxX, from.xCoord)),
                Math.max(box.minY, Math.min(box.maxY, from.yCoord)),
                Math.max(box.minZ, Math.min(box.maxZ, from.zCoord)));
    }

    private double[] predictTarget(EntityLivingBase t) {
        Vec3 now = this.realOf(t);
        Vec3 before = this.previousReal;
        if (before == null || t.ticksExisted < 20) {
            return new double[]{now.xCoord, now.yCoord, now.zCoord};
        }
        double dx = Math.max(-20.0, Math.min(20.0, now.xCoord - before.xCoord));
        double dy = Math.max(-20.0, Math.min(20.0, now.yCoord - before.yCoord));
        double dz = Math.max(-20.0, Math.min(20.0, now.zCoord - before.zCoord));
        if (t.rotationPitch < 75.0F && t instanceof EntityPlayer && ((EntityPlayer) t).getCurrentEquippedItem() != null
                && ((EntityPlayer) t).getCurrentEquippedItem().getItem() instanceof ItemBlock) {
            dy = 0.0;
        }
        AxisAlignedBB box = boxAt(t, now);
        List<AxisAlignedBB> blocks = mc.theWorld.getCollidingBoundingBoxes(t, box.addCoord(dx, dy, dz));
        for (AxisAlignedBB b : blocks) {
            dy = b.calculateYOffset(box, dy);
        }
        box = box.offset(0.0, dy, 0.0);
        for (AxisAlignedBB b : blocks) {
            dx = b.calculateXOffset(box, dx);
        }
        box = box.offset(dx, 0.0, 0.0);
        for (AxisAlignedBB b : blocks) {
            dz = b.calculateZOffset(box, dz);
        }
        return new double[]{now.xCoord + dx, now.yCoord + dy, now.zCoord + dz};
    }

    /**
     * Lets go every held packet, in order (see OrderedRelease). It takes no lock of this class: it can run inside
     * the game loop's run of the client-thread tasks (a module turned off by a task), while a network-thread
     * release holds {@code lock} and waits for that run to end.
     */
    private void flushIncoming() {
        PacketQueue.releaseInOrder(new Supplier<Held>() {
            @Override
            public Held get() {
                return BackTrackModes.this.incoming.poll();
            }
        }, HELD_PACKET, HELD_ORIGIN);
    }

    public void releaseAll() {
        this.flushIncoming();
        this.flushOutgoing();
    }

    private void flushExpired(final int ms) {
        final long now = System.currentTimeMillis();
        PacketQueue.releaseInOrder(new Supplier<Held>() {
            @Override
            public Held get() {
                Held held = BackTrackModes.this.incoming.peek();
                if (held == null || now - held.at < ms) {
                    return null;
                }
                return BackTrackModes.this.incoming.remove(held) ? held : null;
            }
        }, HELD_PACKET, HELD_ORIGIN);
    }

    private void flushUntilTargetRange(double distance, EntityLivingBase t) {
        EntityPlayerSP player = mc.thePlayer;
        if (this.incoming.isEmpty() || t == null || player == null) {
            return;
        }
        Vec3 eyes = this.eyes(player);
        // everything up to the last target move that is back in range, before the first one that is not
        Held last = null;
        for (Held held : this.incoming) {
            if (held.targetPos == null) {
                continue;
            }
            if (eyes.distanceTo(nearest(eyes, boxAt(t, held.targetPos))) >= distance) {
                break;
            }
            last = held;
        }
        if (last != null) {
            PacketQueue.releaseInOrder(new Through(last), HELD_PACKET, HELD_ORIGIN);
        }
    }

    /** The held packets from the oldest through {@code last}; nothing if another release took {@code last} already. */
    private final class Through implements Supplier<Held> {
        private final Held last;
        private boolean started;
        private boolean done;

        Through(Held last) {
            this.last = last;
        }

        @Override
        public Held get() {
            if (this.done) {
                return null;
            }
            if (!this.started) {
                this.started = true;
                if (!BackTrackModes.this.incoming.contains(this.last)) {
                    this.done = true;
                    return null;
                }
            }
            Held held = BackTrackModes.this.incoming.poll();
            if (held == null || held == this.last) {
                this.done = true;
            }
            return held;
        }
    }

    private final Object outgoingLock = new Object();

    private void flushOutgoing() {
        this.flushOutgoingThen(null);
    }

    private void flushOutgoingThen(Packet<?> last) {
        synchronized (this.outgoingLock) {
            if (mc.getNetHandler() == null) {
                this.outgoing.clear();
                return;
            }
            Packet<?> packet;
            while ((packet = this.outgoing.poll()) != null) {
                PacketUtil.sendPacketNoEvent(packet);
            }
            if (last != null) {
                PacketUtil.sendPacketNoEvent(last);
            }
        }
    }

    /**
     * What the receive side may know of the client, taken on the client thread: one object, so the target, its
     * box and its predicted position always belong together, tied to the world and the player it was taken for.
     */
    private static final class Snap {
        final net.minecraft.world.World world;
        final EntityPlayerSP player;
        final Vec3 eyes;
        final Vec3 feet;
        final boolean attack;
        final EntityLivingBase target;
        final AxisAlignedBB targetBox;
        /** Where BACKTRACK predicts this target next tick, or null. */
        final double[] predicted;

        Snap(net.minecraft.world.World world, EntityPlayerSP player, Vec3 eyes, Vec3 feet, boolean attack,
             EntityLivingBase target, AxisAlignedBB targetBox, double[] predicted) {
            this.world = world;
            this.player = player;
            this.eyes = eyes;
            this.feet = feet;
            this.attack = attack;
            this.target = target;
            this.targetBox = targetBox;
            this.predicted = predicted;
        }
    }

    private volatile Snap snap;

    /**
     * The player whose world a join, respawn or disconnect has ended. Until the client has applied that packet
     * (it then has a new player), a picture of that player is out of date: none is published, and the receive
     * side ignores one published just before.
     */
    private final java.util.concurrent.atomic.AtomicReference<EntityPlayerSP> endedFor =
            new java.util.concurrent.atomic.AtomicReference<EntityPlayerSP>();

    private void snapshot(EntityPlayerSP player, EntityLivingBase t, double[] predicted) {
        if (player == this.endedFor.get()) {
            this.snap = null;
            return;
        }
        this.snap = new Snap(mc.theWorld, player, player.getPositionEyes(1.0F),
                new Vec3(player.posX, player.posY, player.posZ),
                KeyBindUtil.isKeyDown(mc.gameSettings.keyBindAttack.getKeyCode()), t,
                t == null ? null : t.getEntityBoundingBox(), predicted);
    }

    private final ThreadLocal<Snap> pinned = new ThreadLocal<Snap>();

    /** The picture a receive decision pinned, else the latest one. */
    private Snap current() {
        Snap s = this.pinned.get();
        return s != null ? s : this.snap;
    }

    private Vec3 eyes(EntityPlayerSP player) {
        Snap s = this.current();
        return s != null ? s.eyes : player.getPositionEyes(1.0F);
    }

    private Vec3 feet(EntityPlayerSP player) {
        Snap s = this.current();
        return s != null ? s.feet : new Vec3(player.posX, player.posY, player.posZ);
    }

    private AxisAlignedBB targetBox(EntityLivingBase t) {
        Snap s = this.current();
        if (s != null && s.target == t && s.targetBox != null) {
            return s.targetBox;
        }
        // only the client thread reads the live box; the network thread goes by where the server has it
        return mc.isCallingFromMinecraftThread() ? t.getEntityBoundingBox() : boxAt(t, serverPosition(t));
    }

    private static final long ESP_FADE_MS = 300L;
    private Vec3 espTarget;
    private Vec3 espPlayer;
    private long espTargetAt;
    private long espPlayerAt;

    public void render(float partial) {
        EntityLivingBase t = this.target;
        if (mc.thePlayer == null) {
            return;
        }
        long now = System.currentTimeMillis();
        int m = this.mode.getValue();
        boolean incomingHeld = t != null && (m == PING || m == BACKTRACK || m == CLASSIC) && !this.incoming.isEmpty();
        boolean outgoingHeld = t != null && (m == LAGTRACK || m == GOMME) && !this.outgoing.isEmpty();
        if (incomingHeld || outgoingHeld) {
            Vec3 at;
            if (incomingHeld) {
                at = this.realOf(t);
            } else if (this.smoothRendering.getValue()) {
                at = new Vec3(RenderUtil.lerpDouble(t.posX, t.lastTickPosX, partial),
                        RenderUtil.lerpDouble(t.posY, t.lastTickPosY, partial),
                        RenderUtil.lerpDouble(t.posZ, t.lastTickPosZ, partial));
            } else {
                at = serverPosition(t);
            }
            this.espTarget = this.espTarget == null || !this.smoothRendering.getValue() ? at : new Vec3(
                    this.espTarget.xCoord + (at.xCoord - this.espTarget.xCoord) * 0.35,
                    this.espTarget.yCoord + (at.yCoord - this.espTarget.yCoord) * 0.35,
                    this.espTarget.zCoord + (at.zCoord - this.espTarget.zCoord) * 0.35);
            this.espTargetAt = now;
        }
        if (outgoingHeld && this.lastSentPosition() != null) {
            this.espPlayer = this.lastSentPosition();
            this.espPlayerAt = now;
        }
        float targetAlpha = fade(now - this.espTargetAt);
        float playerAlpha = fade(now - this.espPlayerAt);
        if (targetAlpha <= 0.0F && playerAlpha <= 0.0F) {
            return;
        }
        IAccessorRenderManager rm = (IAccessorRenderManager) mc.getRenderManager();
        RenderUtil.enableRenderState();
        Entity shown = t != null ? t : this.lastShown;
        if (t != null) {
            this.lastShown = t;
        }
        if (this.targetEsp.getValue() == 1 && targetAlpha > 0.0F && this.espTarget != null && shown != null) {
            drawBox(boxAt(shown, this.espTarget).offset(-rm.getRenderPosX(), -rm.getRenderPosY(), -rm.getRenderPosZ()),
                    this.targetColor.getValue(), this.targetLineWidth.getValue(), targetAlpha);
        }
        if (this.playerEsp.getValue() == 1 && playerAlpha > 0.0F && this.espPlayer != null
                && (mc.gameSettings.thirdPersonView != 0 || !this.onlyThirdPerson.getValue())) {
            drawBox(boxAt(mc.thePlayer, this.espPlayer).offset(-rm.getRenderPosX(), -rm.getRenderPosY(), -rm.getRenderPosZ()),
                    this.playerColor.getValue(), this.playerLineWidth.getValue(), playerAlpha);
        }
        RenderUtil.disableRenderState();
    }

    private Entity lastShown;

    private static float fade(long since) {
        if (since <= 0L) {
            return 1.0F;
        }
        return since >= ESP_FADE_MS ? 0.0F : 1.0F - since / (float) ESP_FADE_MS;
    }

    private volatile Vec3 sentPosition;

    public void noteSent(Packet<?> packet) {
        if (packet instanceof C03PacketPlayer && ((C03PacketPlayer) packet).isMoving()) {
            C03PacketPlayer p = (C03PacketPlayer) packet;
            this.sentPosition = new Vec3(p.getPositionX(), p.getPositionY(), p.getPositionZ());
        }
    }

    private Vec3 lastSentPosition() {
        return this.sentPosition;
    }

    private static void drawBox(AxisAlignedBB box, int rgb, float width, float alpha) {
        Color c = new Color(rgb);
        RenderUtil.drawFilledBox(box, c.getRed(), c.getGreen(), c.getBlue(), (int) (55 * alpha));
        RenderUtil.drawBoundingBox(box, c.getRed(), c.getGreen(), c.getBlue(), (int) (200 * alpha), Math.max(0.5F, width));
    }

    public String suffix() {
        switch (this.mode.getValue()) {
            case BACKTRACK:
                return Math.max(0, this.currentDelayMs) + " ms";
            case LAGTRACK:
                return String.valueOf(this.drawnMaxLagPackets);
            case GOMME:
                return String.valueOf(this.gommeLagTicks.getValue());
            case PING:
                return this.drawnPingDelay + " ms";
            case CLASSIC:
                return Math.max(0, this.drawnClassicDelay) + " ms";
            default:
                return "";
        }
    }
}
