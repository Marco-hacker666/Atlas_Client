package atlas.module.modules;

import atlas.event.types.EventType;
import atlas.events.PacketEvent;
import atlas.management.Arbiter;
import atlas.management.LagGuard;
import atlas.management.PacketHolds;
import atlas.management.PacketHub;
import atlas.management.ServerSession;
import atlas.util.ActionLedger;
import atlas.module.extra.PacketQueue;
import atlas.util.PushStore;
import net.minecraft.client.Minecraft;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S00PacketKeepAlive;
import net.minecraft.network.play.server.S01PacketJoinGame;
import net.minecraft.network.play.server.S07PacketRespawn;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.network.play.server.S12PacketEntityVelocity;
import net.minecraft.network.play.server.S27PacketExplosion;
import net.minecraft.network.play.server.S32PacketConfirmTransaction;
import net.minecraft.network.play.server.S40PacketDisconnect;

import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

final class StoredKnockback {
    private static final Minecraft mc = Minecraft.getMinecraft();
    static final String NAME = "Fly";


    private static final Map<String, Integer> LIMITS = new ConcurrentHashMap<String, Integer>();

    private final Fly fly;
    private final PushStore<Held> store = new PushStore<Held>();

    private final Object lock = new Object();
    private volatile boolean on;

    private volatile Held lead;
    private static final long LEAD_WAIT_MS = 4L;
    private volatile int selfId = Integer.MIN_VALUE;
    private double startY;
    private boolean flown;

    private static final class Held {
        final Packet<?> packet;
        final Object origin;

        Held(PacketEvent event) {
            this.packet = event.getPacket();
            this.origin = PacketQueue.originOf(event);
        }
    }

    StoredKnockback(Fly fly) {
        this.fly = fly;
        PacketHub.registerIncoming(NAME, this.store::size, this::letAllGo);
        PacketHolds.register(() -> {
            int count = this.store.size();
            return count == 0 ? null : new PacketHolds.Hold(NAME, PacketHolds.Direction.IN, count, this.store.oldest(),
                    this.store.pushes() + " own knockback", "one at a time over a drop; at once on a correction");
        }, new PacketHolds.Lease() {
            @Override
            public String owner() {
                return NAME;
            }

            @Override
            public long ceilingMs() {
                return (chain != null && chain.stage() != FireballChain.Stage.OFF ? (int) chain.maxHold : fly.pushHoldMs()) + PacketHolds.LEASE_MARGIN_MS;
            }

            @Override
            public void expire() {
                letAllGo();
            }
        });
    }

    void start() {
        this.startY = mc.thePlayer == null ? 0.0 : mc.thePlayer.posY;
        this.flown = false;
        this.on = true;
        Arbiter.setPushOwner(NAME, true);
    }

    void stop() {
        if (!this.on && this.store.isEmpty()) {
            return;
        }

        if (PacketQueue.insideTaskRun()) {
            this.letAllGo();
            this.on = false;
            this.letAllGo();
        } else {
            synchronized (this.lock) {
                this.letAllGo();
                this.on = false;
            }
        }
        this.fly.bank.close();
        Arbiter.setCarried(NAME, false);
        Arbiter.setPushOwner(NAME, false);
    }

    void newWorld() {
        this.store.clear();
        this.lead = null;
        this.flown = false;
        Arbiter.setCarried(NAME, false);
    }

    private int limit() {
        if (this.chain != null && this.chain.stage() != FireballChain.Stage.OFF) {
            return 8;
        }
        Integer learnt = LIMITS.get(ServerSession.currentServerKey());
        return learnt == null ? this.fly.mostPushes() : Math.min(learnt, this.fly.mostPushes());
    }

    /** Another module saves him; the steps that are built to collect pushes are no reason to let them go. */
    private boolean othersCatch() {
        String catcher = Arbiter.catcher();
        return catcher != null && !Fly.BUILDS.equals(catcher);
    }

    /** A kept push has been used and he has not landed since. */
    /** In the air at the end of a flight, with no push left to catch him. */
    boolean comingDown() {
        boolean chained = this.chain != null && this.chain.stage() != FireballChain.Stage.OFF;
        return this.on && this.store.pushes() == 0 && (chained ? this.chain.stage() == FireballChain.Stage.FLY || this.chain.stage() == FireballChain.Stage.LAND : this.flown);
    }

    int kept() {
        return this.store.pushes();
    }

    /** When the first push that is kept came in, 0 with none. */
    long oldestPush() {
        java.util.List<double[]> kept = this.store.list();
        return kept.isEmpty() ? 0L : (long) kept.get(0)[0];
    }

    boolean flown() {
        return this.flown;
    }

    String suffix() {
        String count = (this.store.pushes() > 0 ? "&c" : "") + this.store.pushes() + "/" + this.limit();
        java.util.List<double[]> kept = this.store.list();
        if (kept.isEmpty() || mc.thePlayer == null) {
            // a pull-back stops the store for a while, or for the whole world after two of them: say so instead of silently keeping nothing
            return LagGuard.capMs(NAME) <= 0L ? count + " paused" : count;
        }
        atlas.util.PushForecast there = this.forecast();
        double left = (Math.min(this.fly.pushHoldMs(), LagGuard.capMs(NAME)) - (System.currentTimeMillis() - (long) kept.get(0)[0])) / 1000.0;
        return count + String.format(" ~%.0fm -%.0f hearts %.1fs", there.blocks, this.fly.landsInWater() ? 0.0 : Math.ceil(there.damage / 2.0), Math.max(0.0, left));
    }

    atlas.util.PushForecast forecast() {
        return atlas.util.PushForecast.of(this.store.list(), mc.thePlayer.rotationYaw);
    }

    /** While the world stands still the last fireball hangs in front of the crosshair, although the server has long blown it up: click what is behind it. */
    void seeThrough() {
        if (this.on && !this.store.isEmpty() && mc.objectMouseOver != null && mc.objectMouseOver.entityHit instanceof net.minecraft.entity.projectile.EntityFireball) {
            mc.objectMouseOver = mc.thePlayer.rayTrace(mc.playerController.getBlockReachDistance(), 1.0F);
        }
    }

    void packet(PacketEvent event) {
        this.keep(event);
        if (!this.on && (!this.store.isEmpty() || this.lead != null)) {
            this.letAllGo();
        }
    }

    private static final long SILENT_MS = 260L;
    private volatile long lastArrival = System.currentTimeMillis();

    private void keep(PacketEvent event) {
        if (event.getType() == EventType.RECEIVE) {
            this.lastArrival = System.currentTimeMillis();
        }
        if (!this.on || event.getType() != EventType.RECEIVE || event.isCancelled() || mc.thePlayer == null || mc.isSingleplayer()) {
            return;
        }
        Packet<?> packet = event.getPacket();
        if (packet instanceof S08PacketPlayerPosLook || packet instanceof S07PacketRespawn || packet instanceof S01PacketJoinGame
                || packet instanceof S40PacketDisconnect) {
            this.letAllGo();
            return;
        }
        boolean velocity = packet instanceof S12PacketEntityVelocity && ((S12PacketEntityVelocity) packet).getEntityID() == this.selfId;
        boolean blast = packet instanceof S27PacketExplosion && pushes((S27PacketExplosion) packet);
        if (packet instanceof S00PacketKeepAlive) {
            synchronized (this.lock) {
                if (this.store.isEmpty()) {
                    this.passLead();
                    if (PacketHub.take(event, NAME)) {
                        this.letGo(new Held(event));
                    }
                    return;
                }
            }
        }
        if (!velocity && !blast && !(packet instanceof S32PacketConfirmTransaction) && this.store.isEmpty()) {
            if (this.lead != null) {
                synchronized (this.lock) {
                    this.passLead();
                }
            }
            return;
        }
        synchronized (this.lock) {
            long now = System.currentTimeMillis();
            if (this.store.isEmpty()) {
                if (packet instanceof S32PacketConfirmTransaction) {
                    this.wait(event);
                    return;
                }
                if (velocity) {
                    S12PacketEntityVelocity v = (S12PacketEntityVelocity) packet;
                    if (this.store.kindOf(v.getMotionX() / 8000.0, v.getMotionY() / 8000.0, v.getMotionZ() / 8000.0) != PushStore.Kind.PUSH) {
                        this.passLead();
                        return;
                    }
                }
                if (this.othersCatch()) {
                    this.passLead();
                    return;
                }
            }
            if (!PacketHub.take(event, NAME)) {
                if (!event.isCancelled() && !PingFix.exempt(packet)) {
                    this.letAllGo();
                }
                return;
            }
            if (this.lead != null) {
                this.store.behind(this.lead, now);
                this.lead = null;
            }
            Held held = new Held(event);
            if (blast) {
                S27PacketExplosion b = (S27PacketExplosion) packet;
                this.store.blast(held, b.func_149149_c(), b.func_149144_d(), b.func_149147_e(), now);
            } else if (velocity) {
                S12PacketEntityVelocity v = (S12PacketEntityVelocity) packet;
                int before = this.store.velocities();
                PushStore.Kind kind = this.store.velocity(held, v.getMotionX() / 8000.0, v.getMotionY() / 8000.0, v.getMotionZ() / 8000.0, now);
                if (kind == PushStore.Kind.SPOILED) {
                    LIMITS.merge(ServerSession.currentServerKey(), Math.max(1, before), Math::min);
                }
            } else {
                this.store.behind(held, now);
                return;
            }
            ActionLedger.note(NAME, "held-self");
            while (this.store.pushes() > this.limit()) {
                this.handOver(this.store::next);
            }
        }
    }

    private void wait(PacketEvent event) {
        this.passLead();
        if (this.othersCatch() || LagGuard.capMs(NAME) <= 0L || !PacketHub.take(event, NAME)) {
            return;
        }
        final Held transaction = new Held(event);
        this.lead = transaction;
        mc.getNetHandler().getNetworkManager().channel().eventLoop().schedule(() -> {
            synchronized (this.lock) {
                if (this.lead == transaction) {
                    this.passLead();
                }
            }
        }, LEAD_WAIT_MS, java.util.concurrent.TimeUnit.MILLISECONDS);
    }

    private void passLead() {
        Held waited = this.lead;
        if (waited != null) {
            this.lead = null;
            this.letGo(waited);
        }
    }

    private static boolean pushes(S27PacketExplosion packet) {
        return packet.func_149149_c() != 0.0F || packet.func_149144_d() != 0.0F || packet.func_149147_e() != 0.0F;
    }

    /** Set while the fireball chain decides when to let go. */
    FireballChain chain;

    FireballChain.Store asStore() {
        return new FireballChain.Store() {
            @Override public int pushes() { return StoredKnockback.this.store.pushes(); }
            @Override public long quiet() { return System.currentTimeMillis() - StoredKnockback.this.lastArrival; }
            @Override public List<double[]> list() { return StoredKnockback.this.store.list(); }
            @Override public void releaseOne() { Arbiter.setCarried(NAME, true); StoredKnockback.this.letOneGo(); }
            @Override public void releaseAll() { StoredKnockback.this.letAllGo(); Arbiter.setCarried(NAME, false); }
        };
    }

    void tick() {
        this.selfId = mc.thePlayer.getEntityId();
        if (this.on && this.chain != null && this.chain.stage() != FireballChain.Stage.OFF) {
            if (!mc.thePlayer.isDead && !this.othersCatch()) {
                this.chain.tick();
                return;
            }
            // lets everything go; below is what follows from it
            this.chain.stop(mc.thePlayer.isDead ? "you died" : "stopped for " + Arbiter.catcher());
        }
        if (!this.on) {
            return;
        }
        if (mc.thePlayer.isDead || this.othersCatch()) {
            this.fly.bank.close();
            if (this.othersCatch() && !this.store.isEmpty()) {
                Arbiter.yielded(NAME);
            }
            this.letAllGo();
            Arbiter.setCarried(NAME, false);
            return;
        }
        if (mc.thePlayer.onGround) {
            this.fly.bank.normal();
            if (this.store.pushes() > 0 && this.fly.standsStill()) {
                this.fly.bank.save();
            }
            this.startY = mc.thePlayer.posY;
            Arbiter.setCarried(NAME, false);
            if (this.flown && this.store.pushes() == 0) {
                this.flown = false;
                this.letAllGo();
                if (this.fly.autoDisable.getValue()) {
                    this.fly.setEnabled(false);
                    return;
                }
            }
        } else {
            boolean over = overDrop();
            if (over && !this.store.isEmpty()) {
                this.fly.bank.spend();
            } else {
                this.fly.bank.normal();
            }
            if (this.flown && this.store.pushes() == 0 && !this.store.isEmpty() && this.fly.bank.saved() < 1.0) {
                this.letAllGo();
            }
            Arbiter.setCarried(NAME, over && this.store.pushes() > 0);
            if (over && this.store.pushes() > 0 && PushStore.due(mc.thePlayer.posY, mc.thePlayer.motionY, this.startY)) {
                this.letOneGo();
                this.flown = true;
                Arbiter.setCarried(NAME, this.store.pushes() > 0);
            }
        }
        long oldest = this.store.oldest();
        if (oldest > 0L && System.currentTimeMillis() - oldest > Math.min(this.fly.pushHoldMs(), LagGuard.capMs(NAME))) {
            if (this.store.pushes() > 0) {
                this.letOneGo();
            } else {
                this.letAllGo();
            }
        }
    }

    private boolean overDrop() {
        return mc.theWorld.getCollidingBoundingBoxes(mc.thePlayer, mc.thePlayer.getEntityBoundingBox().addCoord(0.0, -this.fly.pushDrop(), 0.0)).isEmpty();
    }

    private void letOneGo() {
        synchronized (this.lock) {
            long oldest = this.store.oldest();
            LagGuard.pushLetGo(NAME, oldest == 0L ? 0L : System.currentTimeMillis() - oldest);
            // what comes after the last push waits until he has landed, as long as saved time is left; but a server that has
            // stopped sending waits for the answers, and there may be more pushes to come
            boolean sends = System.currentTimeMillis() - this.lastArrival < SILENT_MS;
            this.handOver(sends && this.fly.bank.saved() >= 1.0 ? () -> this.store.next(held -> held.packet instanceof S32PacketConfirmTransaction) : this.store::next);
        }
        if (this.store.isEmpty()) {
            this.fly.bank.close();
        }
    }

    private void letAllGo() {
        if (PacketQueue.insideTaskRun()) {
            this.handOver(this.store::all);
            this.passLead();
            return;
        }
        synchronized (this.lock) {
            this.handOver(this.store::all);
            this.passLead();
        }
    }

    private void letGo(Held one) {
        this.handOver(() -> java.util.Collections.singletonList(one));
    }

    private void handOver(final Supplier<List<Held>> taken) {
        int n = PacketQueue.releaseInOrder(new Supplier<Held>() {
            private Iterator<Held> packets;

            @Override
            public Held get() {
                if (this.packets == null) {
                    this.packets = taken.get().iterator();
                }
                return this.packets.hasNext() ? this.packets.next() : null;
            }
        }, held -> held.packet, held -> held.origin);
        if (n > 1) {
            ActionLedger.note(NAME, "release-self", n);
        }
    }
}
