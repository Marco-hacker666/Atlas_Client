package atlas.module.modules;

import atlas.Atlas;
import atlas.enums.BlinkModules;
import atlas.event.types.EventType;
import atlas.events.KnockbackEvent;
import atlas.events.PacketEvent;
import atlas.events.StrafeEvent;
import atlas.management.ConfirmOrder;
import atlas.management.PacketHolds;
import atlas.management.PacketHub;
import atlas.mixin.IAccessorEntityPlayerSP;
import atlas.mixin.IAccessorS27PacketExplosion;
import atlas.module.Module;
import atlas.module.extra.HeldArrivals;
import atlas.util.Allowance;
import atlas.util.Auras;
import atlas.util.MoveUtil;
import atlas.util.PacketUtil;
import atlas.util.PendingPush;
import atlas.util.PingClimb;
import atlas.util.PushAnswer;
import atlas.util.Shield;
import atlas.util.TeamUtil;
import atlas.util.TimerControl;
import net.minecraft.client.Minecraft;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.EnumCreatureAttribute;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C00PacketKeepAlive;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C0APacketAnimation;
import net.minecraft.network.play.client.C0FPacketConfirmTransaction;
import net.minecraft.network.play.server.S04PacketEntityEquipment;
import net.minecraft.network.play.server.S06PacketUpdateHealth;
import net.minecraft.network.play.server.S07PacketRespawn;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.network.play.server.S0CPacketSpawnPlayer;
import net.minecraft.network.play.server.S12PacketEntityVelocity;
import net.minecraft.network.play.server.S13PacketDestroyEntities;
import net.minecraft.network.play.server.S14PacketEntity;
import net.minecraft.network.play.server.S18PacketEntityTeleport;
import net.minecraft.network.play.server.S19PacketEntityHeadLook;
import net.minecraft.network.play.server.S1CPacketEntityMetadata;
import net.minecraft.network.play.server.S20PacketEntityProperties;
import net.minecraft.network.play.server.S27PacketExplosion;
import net.minecraft.util.MovingObjectPosition;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentLinkedQueue;

final class CheckGaps {
    static final int GRIM = 1;
    static final int INTAVE = 2;
    static final int NCP = 3;
    static final int HAWK = 4;

    static final int POLAR = 5;
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final String SHIELD = "Shield";
    private static final String PAST = "HawkPast";
    private static final int MOST_ANSWERS = 4000;

    private static final long PAUSE = 0L;

    private static final int DROP = 4;

    private static final double HIT_ACROSS = 0.55;
    private static final double HIT_UP = 0.36;

    private static final long FIGHT = 2000L;

    private static final float NCP_CLOCK = 1.05F;

    private static final int HAWK_TICKS = 135;
    private static final double HOP_UP = 0.0626;
    private static final double HOP_DOWN = 0.0014;

    private static final long BETWEEN_HITS = 480L;
    private static final double SAME = 0.006;

    private static final long SHORTLY = 3000L;

    private final Disabler module;
    private volatile Shield shield = new Shield(1500L, 10000L, PAUSE);
    private final ConcurrentLinkedQueue<Packet<?>> answers = new ConcurrentLinkedQueue<Packet<?>>();
    private volatile Object line;
    private volatile long began;
    private volatile boolean hurry;

    private volatile int raisedFor;
    private volatile long attacked;
    private volatile double[] push;
    private volatile int pushAge;
    private volatile PendingPush pending = new PendingPush();
    private final HeldArrivals past = new HeldArrivals(PAST, "Disabler", 5000L, "the others are shown a little late");
    private final Deque<Object[]> beats = new ArrayDeque<Object[]>();
    private final PingClimb climb = new PingClimb();

    private volatile boolean edge;
    private volatile int freeTicks;
    private volatile boolean died;
    private volatile boolean cameBack;
    private volatile boolean interrupted;
    private final SavedDash dash;
    private int met;

    private final Allowance doubles = new Allowance(10, 2500L);
    private long lastDouble;

    CheckGaps(Disabler module) {
        this.module = module;
        this.dash = new SavedDash(this, module);
        PacketHub.registerSide(SHIELD, this.answers::size);
        PacketHolds.register(() -> {
            int count = this.answers.size();
            return count == 0 ? null : new PacketHolds.Hold(SHIELD, PacketHolds.Direction.OUT, count, this.began, "pushes are left out",
                    "a while after the last push");
        }, new PacketHolds.Lease() {
            @Override
            public String owner() {
                return "Disabler";
            }

            @Override
            public long ceilingMs() {
                return CheckGaps.this.shield.most() + SHORTLY + 2L * PacketHolds.LEASE_MARGIN_MS;
            }

            @Override
            public void expire() {
                CheckGaps.this.hurry = true;
            }
        });
    }

    private int side() {
        return this.module.isEnabled() ? this.module.against.getValue() : 0;
    }

    static boolean shields(int side) {
        return side == GRIM || side == INTAVE || side == POLAR;
    }

    private static boolean on(Class<? extends Module> type) {
        Module module = Atlas.moduleManager.modules.get(type);
        return module != null && module.isEnabled();
    }

    private boolean leavesOut() {
        return !(System.currentTimeMillis() - this.blown < TOGETHER && this.pushFirst() != null) && this.module.noKnockback.getValue() && !on(Fly.class) && !on(LongJump.class)
                && (this.edge || this.shield.up() && !this.pending.isEmpty() || !this.module.onlyEdges.getValue() || this.side() == HAWK);
    }

    boolean takesPushes(boolean explosion) {
        int side = this.side();
        if (side == 0 || mc.thePlayer == null || explosion && (side == HAWK || !this.module.noExplosions.getValue()) || !this.leavesOut()) {
            return false;
        }
        return !shields(side) || (this.shield.up() ? !this.hurry : System.currentTimeMillis() - this.attacked >= FIGHT);
    }

    void packet(PacketEvent event) {
        if (mc.thePlayer == null || event.isCancelled()) {
            return;
        }
        if (event.getType() == EventType.RECEIVE) {
            this.arrives(event);
        } else if (event.getType() == EventType.SEND) {
            this.leaves(event);
        }
    }

    private void arrives(PacketEvent event) {
        Packet<?> packet = event.getPacket();
        int side = this.side();
        if (packet instanceof net.minecraft.network.play.server.S32PacketConfirmTransaction
                && ((net.minecraft.network.play.server.S32PacketConfirmTransaction) packet).getWindowId() == 0) {
            this.kept.asked(((net.minecraft.network.play.server.S32PacketConfirmTransaction) packet).getActionNumber());
            this.blown = 0L;
        } else if (packet instanceof S07PacketRespawn) {
            this.past.offer(event);
            this.hurry = true;
            this.cameBack = this.died;
            this.climb.reset();
        } else if (packet instanceof S08PacketPlayerPosLook) {
            this.hurry = true;
            this.interrupted = true;
        } else if (packet instanceof S06PacketUpdateHealth) {
            this.died = ((S06PacketUpdateHealth) packet).getHealth() <= 0.0F;
            this.hurry |= this.died;
        } else if (side != 0 && packet instanceof S12PacketEntityVelocity && HeldArrivals.isPush(packet) && this.leavesOut()) {
            this.pushed(event, (S12PacketEntityVelocity) packet, side);
        } else if (side != 0 && side != HAWK && packet instanceof S27PacketExplosion && HeldArrivals.isPush(packet)
                && this.module.noExplosions.getValue() && this.leavesOut()) {
            this.blownAway((S27PacketExplosion) packet, side);
        } else if (HeldArrivals.isPush(packet)) {
            this.blown = packet instanceof S27PacketExplosion ? System.currentTimeMillis() : this.blown;
            this.letsThrough();
        } else if (side == HAWK && this.module.hisPast.getValue() > 0 && ofOthers(packet)) {
            this.past.offer(event);
        }
    }

    private void pushed(PacketEvent event, S12PacketEntityVelocity packet, int side) {
        if (side == HAWK) {
            this.push = new double[]{packet.getMotionX() / 8000.0, packet.getMotionY() / 8000.0, packet.getMotionZ() / 8000.0};
            this.pushAge = 0;
            this.owned.put(packet, Boolean.TRUE);
        } else if (side == NCP) {
            event.setCancelled(true);
        } else {
            this.keepOut(event, packet);
        }
    }

    private void blownAway(S27PacketExplosion packet, int side) {
        synchronized (this.gate) {
            if (side != NCP) {
                if (!this.raise(System.currentTimeMillis())) {
                    this.letsThrough();
                    return;
                }
                this.pending.add(packet.func_149149_c(), packet.func_149144_d(), packet.func_149147_e());
                this.kept.add(packet.func_149149_c(), packet.func_149144_d(), packet.func_149147_e(), false);
                this.letting = false;
            }
            IAccessorS27PacketExplosion push = (IAccessorS27PacketExplosion) packet;
            push.setField_149152_f(0.0F);
            push.setField_149153_g(0.0F);
            push.setField_149159_h(0.0F);
            this.owned.put(packet, Boolean.TRUE);
        }
    }

    private final java.util.Map<Packet<?>, Boolean> owned = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<Packet<?>, Boolean>());
    private boolean ours;

    void reads(Packet<?> packet) {
        this.ours = this.owned.remove(packet) != null;
    }

    boolean ours() {
        return this.ours;
    }

    private void keepOut(PacketEvent event, S12PacketEntityVelocity packet) {
        synchronized (this.gate) {
            if (this.raise(System.currentTimeMillis())) {
                this.pending.set(packet.getMotionX() / 8000.0, packet.getMotionY() / 8000.0, packet.getMotionZ() / 8000.0);
                this.kept.add(packet.getMotionX() / 8000.0, packet.getMotionY() / 8000.0, packet.getMotionZ() / 8000.0, true);
                this.letting = false;
                event.setCancelled(true);
            } else {
                this.letsThrough();
            }
        }
    }

    private void letsThrough() {
        if (!this.shield.up()) {
            return;
        }
        this.hurry = true;
        mc.addScheduledTask(() -> {
            if (this.hurry && this.shield.up()) {
                this.lower();
            }
        });
    }

    private boolean raise(long now) {
        return this.raise(now, this.longest());
    }

    private boolean raise(long now, long most) {
        if (!this.module.isEnabled() || mc.thePlayer.getHealth() <= 0.0F || this.shield.up() && (this.hurry || this.side() != this.raisedFor)) {
            return false;
        }
        if (!this.shield.up()) {
            if (now - this.attacked < FIGHT) {
                return false;
            }
            this.shield = this.next(most);
            this.raisedFor = this.side();
            this.line = connection();
            this.began = now;
            this.hurry = false;
            this.pending.clear();
            this.kept.clear();
            this.letting = false;
        }
        return this.shield.push(now);
    }

    boolean holds() {
        return this.shield.up();
    }

    boolean interrupted() {
        boolean now = this.interrupted;
        this.interrupted = false;
        return now;
    }

    boolean hold(long now, long most) {
        synchronized (this.gate) {
            return this.raise(now, most);
        }
    }

    void letGo() {
        synchronized (this.gate) {
            if (this.shield.up() && this.pending.isEmpty()) {
                this.letOut();
            }
        }
    }

    private final Object gate = new Object();
    private Shield spare;

    private Shield next(long most) {
        if (this.spare == null || this.spare.quiet() != this.module.shieldQuiet.getValue() || this.spare.most() != most) {
            this.spare = new Shield(this.module.shieldQuiet.getValue(), most, PAUSE);
        }
        return this.spare;
    }

    private static boolean ofOthers(Packet<?> packet) {
        return packet instanceof net.minecraft.network.play.server.S38PacketPlayerListItem || packet instanceof S14PacketEntity || packet instanceof S18PacketEntityTeleport || packet instanceof S19PacketEntityHeadLook
                || packet instanceof S0CPacketSpawnPlayer || packet instanceof S13PacketDestroyEntities
                || packet instanceof S04PacketEntityEquipment && ((S04PacketEntityEquipment) packet).getEntityID() != mc.thePlayer.getEntityId()
                || packet instanceof S1CPacketEntityMetadata && ((S1CPacketEntityMetadata) packet).getEntityId() != mc.thePlayer.getEntityId()
                || packet instanceof S20PacketEntityProperties && ((S20PacketEntityProperties) packet).getEntityId() != mc.thePlayer.getEntityId();
    }

    private void leaves(PacketEvent event) {
        Packet<?> packet = event.getPacket();
        if (isAttack(packet)) {
            this.attacked = System.currentTimeMillis();
            this.interrupted = true;
        }
        if (this.shield.up()) {
            if (packet instanceof C0APacketAnimation && aimsAtSomebody() && !this.hurry && this.pushFirst() != null) {
                if (!this.letting) {
                    this.lowerInSteps();
                }
            } else if (this.hurry && (packet instanceof C0FPacketConfirmTransaction || packet instanceof C03PacketPlayer)
                    || packet instanceof C0APacketAnimation && aimsAtSomebody()) {
                this.lower();
            } else if (isAttack(packet) && this.letting) {
                return;
            } else if (isAttack(packet)) {
                this.hurry = true;
            } else if (isAnswer(packet, !this.answers.isEmpty()) && this.keepBack(event)) {
                return;
            }
        }
        int side = this.side();
        if (side == HAWK && packet instanceof C00PacketKeepAlive && this.module.hisPast.getValue() > 0 && PacketHub.take(event, PAST + "Beat")) {
            synchronized (this.beats) {
                this.beats.add(new Object[]{packet, System.currentTimeMillis() + this.module.hisPast.getValue(), connection()});
            }
        } else if (side == NCP && this.module.doubleHit.getValue() && isAttack(packet)) {
            this.twice((C02PacketUseEntity) packet);
        }
    }

    private boolean keepBack(PacketEvent event) {
        synchronized (this.gate) {
            if (!this.shield.up() || !PacketHub.take(event, SHIELD)) {
                return false;
            }
            this.answers.add(event.getPacket());
            if (this.answers.size() > MOST_ANSWERS) {
                this.hurry = true;
            }
            return true;
        }
    }

    static boolean isAnswer(Packet<?> packet, boolean olderWait) {
        return packet instanceof C0FPacketConfirmTransaction || packet instanceof C00PacketKeepAlive && (olderWait || !ConfirmOrder.mayPass(packet));
    }

    private static boolean kept() {
        return PacketHub.holding() != null || Atlas.blinkManager != null && Atlas.blinkManager.getBlinkingModule() != BlinkModules.NONE
                || Atlas.lagManager != null && !Atlas.lagManager.packetQueue.isEmpty();
    }

    private static boolean aimsAtSomebody() {
        return mc.objectMouseOver != null && mc.objectMouseOver.typeOfHit == MovingObjectPosition.MovingObjectType.ENTITY || Auras.target() != null;
    }

    private static boolean isAttack(Packet<?> packet) {
        return packet instanceof C02PacketUseEntity && ((C02PacketUseEntity) packet).getAction() == C02PacketUseEntity.Action.ATTACK;
    }

    private static Object connection() {
        return mc.getNetHandler() == null ? null : mc.getNetHandler().getNetworkManager();
    }

    private static boolean atAnEdge() {
        if (mc.thePlayer == null || mc.theWorld == null) {
            return false;
        }
        for (int i = 0; i < 8; i++) {
            double way = Math.PI / 4.0 * i;
            if (!KnockbackMerge.landsWell(Math.cos(way) * HIT_ACROSS, HIT_UP, Math.sin(way) * HIT_ACROSS, DROP)) {
                return true;
            }
        }
        return false;
    }

    private boolean waits(long now) {
        if (!this.module.takeLast.getValue() || this.shield.age(now) >= this.longest() || mc.thePlayer == null) {
            return false;
        }
        Boolean onlyTheLast = this.pushFirst();
        atlas.util.KeptPushes.Push next = onlyTheLast == null ? null : this.kept.peek(onlyTheLast);
        double[] push = next != null ? next.on(mc.thePlayer.motionX, mc.thePlayer.motionY, mc.thePlayer.motionZ)
                : this.pending.on(mc.thePlayer.motionX, mc.thePlayer.motionY, mc.thePlayer.motionZ);
        return push != null && !KnockbackMerge.landsWell(push[0], push[1], push[2], DROP);
    }

    private final atlas.util.KeptPushes kept = new atlas.util.KeptPushes();
    private volatile boolean letting;
    private volatile long blown;
    private static final long TOGETHER = 300L;
    private int took;
    private static final int ALL_AT_ONCE = 1;
    private static final int PUSH_FIRST = 2;

    private Boolean pushFirst() {
        int how = this.module.letGo.getValue();
        if (!this.module.takeLast.getValue() || how == ALL_AT_ONCE || how == 0 && this.side() != POLAR) {
            return null;
        }
        return how == PUSH_FIRST;
    }

    private static final int CAREFUL_PUSHES = 3;
    private static final int CAREFUL_MS = 5000;

    private boolean careful() {
        return this.side() == POLAR && this.module.letGo.getValue() == 0 && this.module.takeLast.getValue();
    }

    private int longest() {
        return this.careful() ? Math.min(CAREFUL_MS, this.module.shieldMost.getValue()) : this.module.shieldMost.getValue();
    }

    private void lowerInSteps() {
        Boolean onlyTheLast = this.pushFirst();
        synchronized (this.gate) {
            atlas.util.KeptPushes.Push push = onlyTheLast == null || !mc.isCallingFromMinecraftThread() || mc.thePlayer.getHealth() <= 0.0F ? null
                    : this.kept.peek(onlyTheLast);
            if (push == null || push.question() == null || !this.answeredUpTo(push.question())) {
                this.letOut();
                return;
            }
            double[] speed = push.on(mc.thePlayer.motionX, mc.thePlayer.motionY, mc.thePlayer.motionZ);
            if (!KnockbackMerge.landsWell(speed[0], speed[1], speed[2], DROP)) {
                if (!this.letting || this.shield.age(System.currentTimeMillis()) >= this.longest()) {
                    this.letOut();
                }
                return;
            }
            this.kept.next(onlyTheLast);
            this.took = mc.thePlayer.ticksExisted;
            Packet<?> packet;
            while ((packet = this.answers.poll()) != null) {
                if (this.line != null && this.line == connection()) {
                    PacketUtil.sendPacketNoEvent(packet);
                }
                if (answers(packet, push.question())) {
                    break;
                }
            }
            if (this.kept.isEmpty()) {
                this.pending.clear();
            }
            this.letting = true;
            this.push(speed);
        }
    }

    private boolean answeredUpTo(int question) {
        for (Packet<?> packet : this.answers) {
            if (answers(packet, question)) {
                return true;
            }
        }
        return false;
    }

    private static boolean answers(Packet<?> packet, int question) {
        return packet instanceof C0FPacketConfirmTransaction && ((C0FPacketConfirmTransaction) packet).getWindowId() == 0
                && ((C0FPacketConfirmTransaction) packet).getUid() == question;
    }

    private void push(double[] speed) {
        this.ours = true;
        mc.thePlayer.setVelocity(speed[0], speed[1], speed[2]);
        this.ours = false;
    }

    private void lower() {
        synchronized (this.gate) {
            this.letOut();
        }
    }

    private void letOut() {
        boolean here = this.line != null && this.line == connection();
        Packet<?> packet;
        while ((packet = this.answers.poll()) != null) {
            if (here) {
                PacketUtil.sendPacketNoEvent(packet);
            }
        }
        this.shield.down(System.currentTimeMillis());
        this.hurry = false;
        this.letting = false;
        this.kept.clear();
        PendingPush left = this.pending;
        this.pending = new PendingPush();
        if (!here || !this.module.takeLast.getValue()) {
            return;
        }
        Object line = this.line;
        if (mc.isCallingFromMinecraftThread()) {
            take(left, line);
        } else {
            mc.addScheduledTask(() -> take(left, line));
        }
    }

    private void take(PendingPush left, Object line) {
        if (mc.thePlayer == null || mc.theWorld == null || line != connection() || mc.thePlayer.getHealth() <= 0.0F) {
            return;
        }
        double[] push = left.on(mc.thePlayer.motionX, mc.thePlayer.motionY, mc.thePlayer.motionZ);
        if (push != null && KnockbackMerge.landsWell(push[0], push[1], push[2], DROP)) {
            this.push(push);
        }
    }

    private void twice(C02PacketUseEntity attack) {
        Entity target = attack.getEntityFromWorld(mc.theWorld);
        long now = System.currentTimeMillis();
        if (!(target instanceof EntityLivingBase) || !hurtsByOne() || now - this.lastDouble < BETWEEN_HITS || !this.doubles.has(now)
                || mc.thePlayer.isInWater() || mc.thePlayer.isOnLadder() || mc.thePlayer.isRiding() || kept()) {
            return;
        }
        boolean falls = !mc.thePlayer.onGround && mc.thePlayer.fallDistance > 0.0F;
        if (!falls && !mc.thePlayer.onGround) {
            return;
        }
        this.lastDouble = now;
        this.doubles.take(now);
        if (!falls) {
            double x = mc.thePlayer.posX;
            double y = mc.thePlayer.getEntityBoundingBox().minY;
            double z = mc.thePlayer.posZ;
            PacketUtil.sendPacketNoEvent(new C03PacketPlayer.C04PacketPlayerPosition(x, y + HOP_UP, z, false));
            PacketUtil.sendPacketNoEvent(new C03PacketPlayer.C04PacketPlayerPosition(x, y + HOP_DOWN, z, false));
            ((IAccessorEntityPlayerSP) mc.thePlayer).setPositionUpdateTicks(20);
        }
        PacketUtil.sendPacketNoEvent(new C02PacketUseEntity(target, C02PacketUseEntity.Action.ATTACK));
        PacketUtil.sendPacketNoEvent(new C03PacketPlayer(true));
        if (this.module.hitEveryone.getValue()) {
            for (EntityPlayer other : mc.theWorld.playerEntities) {
                if (other != target && near(other)) {
                    PacketUtil.sendPacketNoEvent(new C02PacketUseEntity(other, C02PacketUseEntity.Action.ATTACK));
                }
            }
        }
    }

    private static boolean near(EntityPlayer other) {
        return other != mc.thePlayer && other.isEntityAlive() && other.hurtTime == 0
                && mc.thePlayer.getDistanceToEntity(other) < (mc.thePlayer.canEntityBeSeen(other) ? 5.7F : 2.8F)
                && !TeamUtil.isFriend(other) && !TeamUtil.isSameTeam(other) && !TeamUtil.isBot(other);
    }

    private static boolean hurtsByOne() {
        double damage = mc.thePlayer.getEntityAttribute(SharedMonsterAttributes.attackDamage).getAttributeValue();
        return damage == 1.0 && EnchantmentHelper.getModifierForCreature(mc.thePlayer.getHeldItem(), EnumCreatureAttribute.UNDEFINED) == 0.0F;
    }

    void tick() {
        long now = System.currentTimeMillis();
        int side = this.side();
        this.ours = false;
        if (this.shield.up() && (this.hurry || !shields(side) || side != this.raisedFor)) {
            this.lower();
        } else if (this.shield.up() && (this.letting || (this.shield.over(now) || this.careful() && this.kept.size() >= CAREFUL_PUSHES) && !this.waits(now)
                && !(this.dash.spends() && this.shield.age(now) < this.shield.most() + SHORTLY))) {
            if (!this.letting || mc.thePlayer.ticksExisted != this.took) {
                this.lowerInSteps();
            }
        }
        this.edge = side != 0 && this.module.onlyEdges.getValue() && atAnEdge();
        this.pastTick(side, now);
        this.clock(side);
        this.dash.tick(side, now);
        if (this.push != null && ++this.pushAge > 4) {
            this.push = null;
        }
    }

    private void pastTick(int side, long now) {
        int late = side == HAWK ? this.module.hisPast.getValue() : 0;
        if (late > 0) {
            long shown = Math.min(late, this.climb.extra());
            if (!this.past.isOn()) {
                this.past.begin(shown);
            }
            this.past.delay(shown);
            this.past.pump();
        } else if (this.past.isOn()) {
            this.past.end();
        }
        synchronized (this.beats) {
            while (!this.beats.isEmpty() && (late == 0 || (Long) this.beats.peek()[1] <= now)) {
                Object[] beat = this.beats.poll();
                if (beat[2] != null && beat[2] == connection()) {
                    PacketUtil.sendPacketNoEvent((Packet<?>) beat[0]);
                    this.climb.answered(late);
                }
            }
        }
    }

    private void clock(int side) {
        if (this.freeTicks > 0) {
            this.freeTicks--;
        }
        Object owner = TimerControl.owner();
        float speed = !this.module.clock.getValue() ? 1.0F : side == NCP ? NCP_CLOCK : side == HAWK && this.freeTicks > 0 ? this.module.clockSpeed.getValue() : 1.0F;
        if (speed != 1.0F && (owner == null || owner == this)) {
            TimerControl.set(this, speed);
        } else if (owner == this) {
            TimerControl.release(this);
        }
    }

    void knockback(KnockbackEvent event) {
        if (this.side() == HAWK && this.push != null && this.leavesOut() && !event.isCancelled()
                && (!this.module.takeLast.getValue() || !KnockbackMerge.landsWell(event.getX(), event.getY(), event.getZ(), DROP))) {
            this.push = null;
            event.setX(mc.thePlayer.motionX);
            event.setY(mc.thePlayer.motionY);
            event.setZ(mc.thePlayer.motionZ);
        }
    }

    void strafe(StrafeEvent event) {
        double[] push = this.push;
        if (push == null || this.side() != HAWK) {
            return;
        }
        boolean arrived = Math.abs(mc.thePlayer.motionX - push[0]) < SAME && Math.abs(mc.thePlayer.motionZ - push[2]) < SAME;
        if (!arrived) {
            return;
        }
        this.push = null;
        if (++this.met % 4 == 0 || !mc.thePlayer.onGround || mc.thePlayer.isUsingItem() || mc.thePlayer.isSneaking() || mc.thePlayer.isInWater()) {
            return;
        }
        double forward = MoveUtil.getForwardValue();
        double left = MoveUtil.getLeftValue();
        double wantX = 0.0;
        double wantZ = 0.0;
        if (forward != 0.0 || left != 0.0) {
            double way = Math.toRadians(MoveUtil.adjustYaw(mc.thePlayer.rotationYaw, (float) forward, (float) left));
            wantX = -Math.sin(way) * PushAnswer.RUN;
            wantZ = Math.cos(way) * PushAnswer.RUN;
        }
        mc.thePlayer.setSprinting(true);
        event.setFriction(0.0F);
        mc.thePlayer.motionX = PushAnswer.near(push[0], wantX);
        mc.thePlayer.motionZ = PushAnswer.near(push[2], wantZ);
        mc.thePlayer.motionY = PushAnswer.JUMP;
    }

    void arrived() {
        this.freeTicks = this.cameBack ? 0 : HAWK_TICKS;
    }

    void gone() {
        this.dash.forget();
        this.died = false;
        this.cameBack = false;
        synchronized (this.gate) {
            this.answers.clear();
            this.shield.down(System.currentTimeMillis());
            this.pending.clear();
            this.kept.clear();
            this.letting = false;
            this.blown = 0L;
        }
        this.past.forget();
        synchronized (this.beats) {
            this.beats.clear();
        }
        this.climb.reset();
        this.push = null;
        this.freeTicks = 0;
        if (TimerControl.owner() == this) {
            TimerControl.release(this);
        }
    }

    void close() {
        this.dash.stop();
        if (this.shield.up()) {
            this.lower();
        }
        this.pastTick(0, System.currentTimeMillis());
        this.push = null;
        if (TimerControl.owner() == this) {
            TimerControl.release(this);
        }
    }

    String state() {
        int side = this.side();
        String name = this.module.against.getModeString();
        if (this.dash.saved() > 0) {
            return name + " +" + this.dash.saved();
        }
        return this.shield.up() ? name + " " + this.shield.age(System.currentTimeMillis()) / 1000L + "s" : side == HAWK && this.freeTicks > 0 && this.module.clock.getValue()
                ? name + " x" + this.module.clockSpeed.getValue() : name;
    }
}
