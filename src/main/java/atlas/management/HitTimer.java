package atlas.management;

import atlas.event.EventTarget;
import atlas.event.types.Priority;
import atlas.event.types.EventType;
import atlas.events.PacketEvent;
import net.minecraft.client.Minecraft;
import atlas.util.Ping;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.server.S19PacketEntityStatus;

public class HitTimer {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final int MIN_MEASURED = 3;

    private static final byte HURT = 2;

    private static HitTimer instance;

    private final HitClock clock = new HitClock();

    public HitTimer() {
        instance = this;
    }

    public static HitTimer get() {
        return instance;
    }

    @EventTarget(Priority.LOWEST)
    public void onPacket(PacketEvent event) {
        if (mc.theWorld == null) {
            return;
        }
        if (event.getType() == EventType.SEND) {
            if (!event.isCancelled() && event.getPacket() instanceof C02PacketUseEntity) {
                C02PacketUseEntity use = (C02PacketUseEntity) event.getPacket();
                if (use.getAction() == C02PacketUseEntity.Action.ATTACK) {
                    noteAttack(use.getEntityFromWorld(mc.theWorld));
                }
            }
            return;
        }
        if (event.getPacket() instanceof S19PacketEntityStatus) {
            S19PacketEntityStatus status = (S19PacketEntityStatus) event.getPacket();
            if (status.getOpCode() != HURT) {
                return;
            }
            Entity entity = status.getEntity(mc.theWorld);
            if (entity == null) {
                return;
            }
            this.clock.hurt(entity.getEntityId(), System.currentTimeMillis());
        }
    }

    @EventTarget(Priority.HIGHEST)
    public void onTick(atlas.events.TickEvent event) {
        if (event.getType() == EventType.PRE) {
            Ping.watch();
        }
    }

    @EventTarget
    public void onSession(atlas.events.SessionEvent event) {
        if (event.getType() == atlas.events.SessionEvent.Type.START && event.serverChanged()) {
            clear();
        }
        if (event.getType() != atlas.events.SessionEvent.Type.WORLD) {
            this.clock.forgetTarget();
        }
    }

    void clear() {
        this.clock.clear();
    }

    void record(long delay) {
        this.clock.add(delay);
    }

    private void noteAttack(Entity entity) {
        if (entity != null) {
            this.clock.attack(entity.getEntityId(), System.currentTimeMillis());
        }
    }

    public static void noteAttackSent(Entity entity) {
        if (instance != null) {
            instance.noteAttack(entity);
        }
    }

    public long averageDelay() {
        long measured = this.measured();
        if (measured >= 0L) {
            return measured;
        }
        int tab = Ping.known();
        return tab >= 2 ? tab : Math.max(0L, this.clock.estimate());
    }

    public int expectedTicks() {
        return (int) (averageDelay() / 50L);
    }

    public long measured() {
        return this.clock.samples() < MIN_MEASURED ? -1L : this.clock.estimate();
    }

    public int samples() {
        return this.clock.samples();
    }

    public boolean vulnerable(EntityLivingBase target) {
        return target.hurtTime <= expectedTicks();
    }

    public static int ticks() {
        return instance == null ? 0 : instance.expectedTicks();
    }

    public static boolean canHurt(EntityLivingBase target) {
        return instance == null || instance.vulnerable(target);
    }
}
