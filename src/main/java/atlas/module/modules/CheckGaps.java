package atlas.module.modules;

import atlas.Atlas;
import atlas.event.types.EventType;
import atlas.events.PacketEvent;
import atlas.events.StrafeEvent;
import atlas.management.PacketHolds;
import atlas.management.PacketHub;
import atlas.mixin.IAccessorEntityPlayerSP;
import atlas.module.Module;
import atlas.module.extra.HeldArrivals;
import atlas.util.Allowance;
import atlas.util.Auras;
import atlas.util.MoveUtil;
import atlas.util.PacketUtil;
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
import net.minecraft.network.play.server.S07PacketRespawn;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.network.play.server.S0CPacketSpawnPlayer;
import net.minecraft.network.play.server.S12PacketEntityVelocity;
import net.minecraft.network.play.server.S13PacketDestroyEntities;
import net.minecraft.network.play.server.S14PacketEntity;
import net.minecraft.network.play.server.S18PacketEntityTeleport;
import net.minecraft.network.play.server.S19PacketEntityHeadLook;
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
    private static final long PAUSE = 300L;

    private static final int DROP = 4;

    private static final long FIGHT = 2000L;

    private static final float NCP_CLOCK = 1.05F;

    private static final int HAWK_TICKS = 135;
    private static final double LONG_WAY = 160.0;
    private static final double HOP_UP = 0.0626;
    private static final double HOP_DOWN = 0.0014;

    private static final long BETWEEN_HITS = 480L;
    private static final double SAME = 0.006;

    private final Disabler module;
    private volatile Shield shield = new Shield(1500L, 10000L, PAUSE);
    private final ConcurrentLinkedQueue<Packet<?>> answers = new ConcurrentLinkedQueue<Packet<?>>();
    private volatile Object line;
    private volatile long began;
    private volatile boolean hurry;
    private volatile long attacked;
    private volatile double[] push;
    private volatile int pushAge;
    private volatile S12PacketEntityVelocity last;
    private final HeldArrivals past = new HeldArrivals(PAST, "Disabler", 5000L, "the others are shown a little late");
    private final Deque<Object[]> beats = new ArrayDeque<Object[]>();
    private final PingClimb climb = new PingClimb();
    private volatile int freeTicks;
    private int met;

    private final Allowance doubles = new Allowance(10, 2500L);
    private long lastDouble;

    CheckGaps(Disabler module) {
        this.module = module;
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
                return CheckGaps.this.module.shieldMost.getValue() + 2L * PacketHolds.LEASE_MARGIN_MS;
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
        return this.module.noKnockback.getValue() && !on(Fly.class) && !on(LongJump.class);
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
        if (packet instanceof S07PacketRespawn) {
            this.hurry = true;
            this.freeTicks = HAWK_TICKS;
            this.climb.reset();
        } else if (packet instanceof S08PacketPlayerPosLook) {
            this.hurry = true;
            S08PacketPlayerPosLook place = (S08PacketPlayerPosLook) packet;
            if (Math.hypot(place.getX() - mc.thePlayer.posX, place.getZ() - mc.thePlayer.posZ) > LONG_WAY) {
                this.freeTicks = HAWK_TICKS;
            }
        } else if (side != 0 && packet instanceof S12PacketEntityVelocity && HeldArrivals.isPush(packet) && this.leavesOut()) {
            this.pushed(event, (S12PacketEntityVelocity) packet, side);
        } else if (side == HAWK && this.module.hisPast.getValue() > 0 && ofOthers(packet)) {
            this.past.offer(event);
        }
    }

    private void pushed(PacketEvent event, S12PacketEntityVelocity packet, int side) {
        if (side == HAWK) {
            this.push = new double[]{packet.getMotionX() / 8000.0, packet.getMotionY() / 8000.0, packet.getMotionZ() / 8000.0};
            this.pushAge = 0;
        } else if (side == NCP) {
            event.setCancelled(true);
        } else {
            long now = System.currentTimeMillis();
            if (!this.shield.up()) {
                if (now - this.attacked < FIGHT) {
                    return;
                }
                this.shield = this.next();
                this.line = connection();
                this.began = now;
                this.hurry = false;
            }
            if (this.shield.push(now)) {
                this.last = packet;
                event.setCancelled(true);
            }
        }
    }

    private Shield spare;

    private Shield next() {
        if (this.spare == null || this.spare.quiet() != this.module.shieldQuiet.getValue() || this.spare.most() != this.module.shieldMost.getValue()) {
            this.spare = new Shield(this.module.shieldQuiet.getValue(), this.module.shieldMost.getValue(), PAUSE);
        }
        return this.spare;
    }

    private static boolean ofOthers(Packet<?> packet) {
        return packet instanceof S14PacketEntity || packet instanceof S18PacketEntityTeleport || packet instanceof S19PacketEntityHeadLook
                || packet instanceof S0CPacketSpawnPlayer || packet instanceof S13PacketDestroyEntities;
    }

    private void leaves(PacketEvent event) {
        Packet<?> packet = event.getPacket();
        if (isAttack(packet)) {
            this.attacked = System.currentTimeMillis();
        }
        if (this.shield.up()) {
            if (this.hurry && (packet instanceof C0FPacketConfirmTransaction || packet instanceof C03PacketPlayer)
                    || packet instanceof C0APacketAnimation && aimsAtSomebody()) {
                this.lower();
            } else if (isAttack(packet)) {
                this.hurry = true;
            } else if (packet instanceof C0FPacketConfirmTransaction && PacketHub.take(event, SHIELD)) {
                this.answers.add(packet);
                if (this.answers.size() > MOST_ANSWERS) {
                    this.hurry = true;
                }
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

    private static boolean aimsAtSomebody() {
        return mc.objectMouseOver != null && mc.objectMouseOver.typeOfHit == MovingObjectPosition.MovingObjectType.ENTITY || Auras.target() != null;
    }

    private static boolean isAttack(Packet<?> packet) {
        return packet instanceof C02PacketUseEntity && ((C02PacketUseEntity) packet).getAction() == C02PacketUseEntity.Action.ATTACK;
    }

    private static Object connection() {
        return mc.getNetHandler() == null ? null : mc.getNetHandler().getNetworkManager();
    }

    private boolean waits(long now) {
        S12PacketEntityVelocity push = this.last;
        return this.module.takeLast.getValue() && push != null && this.shield.age(now) < this.module.shieldMost.getValue()
                && mc.thePlayer != null && !KnockbackMerge.landsWell(push, DROP);
    }

    private void lower() {
        boolean here = this.line != null && this.line == connection();
        Packet<?> packet;
        while ((packet = this.answers.poll()) != null) {
            if (here) {
                PacketUtil.sendPacketNoEvent(packet);
            }
        }
        this.shield.down(System.currentTimeMillis());
        this.hurry = false;
        S12PacketEntityVelocity push = this.last;
        this.last = null;
        if (here && push != null && this.module.takeLast.getValue() && mc.thePlayer != null && KnockbackMerge.landsWell(push, DROP)) {
            mc.thePlayer.setVelocity(push.getMotionX() / 8000.0, push.getMotionY() / 8000.0, push.getMotionZ() / 8000.0);
        }
    }

    private void twice(C02PacketUseEntity attack) {
        Entity target = attack.getEntityFromWorld(mc.theWorld);
        long now = System.currentTimeMillis();
        if (!(target instanceof EntityLivingBase) || !hurtsByOne() || now - this.lastDouble < BETWEEN_HITS || !this.doubles.has(now)
                || mc.thePlayer.isInWater() || mc.thePlayer.isOnLadder() || mc.thePlayer.isRiding()) {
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
        if (this.shield.up() && (this.hurry || !shields(side) || this.shield.over(now) && !this.waits(now))) {
            this.lower();
        }
        this.pastTick(side, now);
        this.clock(side);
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

    void close() {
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
        return this.shield.up() ? name + " " + this.shield.age(System.currentTimeMillis()) / 1000L + "s" : side == HAWK && this.freeTicks > 0 && this.module.clock.getValue()
                ? name + " x" + this.module.clockSpeed.getValue() : name;
    }
}
