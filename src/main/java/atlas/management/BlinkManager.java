package atlas.management;

import atlas.enums.BlinkModules;
import atlas.event.EventTarget;
import atlas.event.types.EventType;
import atlas.event.types.Priority;
import atlas.events.LoadWorldEvent;
import atlas.events.PacketEvent;
import atlas.events.TickEvent;
import atlas.util.ActionLedger;
import atlas.util.PacketUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.network.Packet;
import net.minecraft.network.handshake.client.C00Handshake;
import net.minecraft.network.login.client.C00PacketLoginStart;
import net.minecraft.network.login.client.C01PacketEncryptionResponse;
import net.minecraft.network.play.client.C00PacketKeepAlive;
import net.minecraft.network.play.client.C01PacketChatMessage;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C09PacketHeldItemChange;
import net.minecraft.network.play.client.C0DPacketCloseWindow;
import net.minecraft.network.play.client.C0EPacketClickWindow;
import net.minecraft.network.play.client.C0FPacketConfirmTransaction;
import net.minecraft.network.status.client.C00PacketServerQuery;
import net.minecraft.network.status.client.C01PacketPing;

import java.util.Deque;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.function.BooleanSupplier;

public class BlinkManager {
    public static Minecraft mc = Minecraft.getMinecraft();

    public volatile BlinkModules blinkModule = BlinkModules.NONE;
    public volatile boolean blinking = false;
    public Deque<Packet<?>> blinkedPackets = new ConcurrentLinkedDeque<>();

    private volatile Thread releasing;

    private final Object queueLock = new Object();

    private volatile long blinkSince;

    private LastSent tickStart;
    private boolean movedThisTick;
    private LastSent holdStart;
    private boolean holdSprint;
    private boolean holdSneak;
    private volatile double[] pushed;
    private volatile boolean draining;
    private int drainPerTick;
    private long drainSince;

    private static final long LONGEST_DRAIN_MS = 60000L;

    public BlinkManager() {
        PacketHolds.register(() -> {
            int count = this.blinkedPackets.size();
            if (count == 0) {
                return null;
            }
            String owner = this.blinkModule.moduleName();
            return new PacketHolds.Hold("Blink/" + owner, PacketHolds.Direction.OUT, count, this.blinkSince,
                    "blink", "until " + owner + " ends it; all on a catch");
        }, new PacketHolds.Lease() {
            @Override
            public String owner() {
                BlinkModules owner = blinkModule;
                return owner == BlinkModules.NONE || draining ? null : owner.moduleName();
            }

            @Override
            public long ceilingMs() {
                return blinkModule.leaseMs();
            }

            @Override
            public void expire() {
                releaseAll();
            }
        });
    }

    private volatile int refusals;
    private volatile String lastRefusal = "";

    public void release(Packet<?> packet) {
        Thread before = this.releasing;
        this.releasing = Thread.currentThread();
        try {
            ActionLedger.note(this.blinkModule.moduleName(), "release");
            send(packet);
        } finally {
            this.releasing = before;
        }
    }

    public void releaseAsFirstAct(Packet<?> packet) {
        synchronized (this.queueLock) {
            for (Packet<?> held; isAnswer(held = this.blinkedPackets.peek()); ) {
                this.blinkedPackets.poll();
                release(held);
            }
            release(packet);
        }
    }

    private static boolean isAnswer(Packet<?> packet) {
        return packet instanceof C0FPacketConfirmTransaction || packet instanceof C00PacketKeepAlive;
    }

    public static volatile BooleanSupplier holdTransactions = () -> false;

    public boolean offerPacket(Packet<?> packet) {
        if (packet instanceof C03PacketPlayer) {
            this.movedThisTick = true;
        }
        if (this.releasing == Thread.currentThread() || this.blinkModule == BlinkModules.NONE || ConfirmOrder.mayPass(packet) || packet instanceof C01PacketChatMessage) {
            return false;
        } else if ((packet instanceof C0FPacketConfirmTransaction || packet instanceof C00PacketKeepAlive)
                && (holdTransactions.getAsBoolean() || this.blinkModule == BlinkModules.RHYTHM)) {
            return keep(packet);
        } else if (!"Client thread".equals(Thread.currentThread().getName())) {
            return false;
        } else if (packet instanceof C0FPacketConfirmTransaction || packet instanceof C00PacketKeepAlive) {
            return false;
        } else if (this.draining && packet instanceof C03PacketPlayer && !((C03PacketPlayer) packet).isMoving() && !((C03PacketPlayer) packet).getRotating()) {
            return true;
        } else {
            return keep(packet);
        }
    }

    private boolean keep(Packet<?> packet) {
        BlinkModules owner;
        synchronized (this.queueLock) {
            owner = this.blinkModule;
            if (owner == BlinkModules.NONE) {
                return false;
            }
            this.blinkedPackets.offer(packet);
        }
        ActionLedger.note(owner.moduleName(), "held-send");
        return true;
    }

    private void end() {
        this.end(packet -> false);
    }

    private int end(java.util.function.Predicate<Packet<?>> goes) {
        synchronized (this.queueLock) {
            int count = 0;
            Thread before = this.releasing;
            this.releasing = Thread.currentThread();
            try {
                for (Packet<?> packet; (packet = this.blinkedPackets.poll()) != null; count++) {
                    if (goes.test(packet) && connected()) {
                        send(packet);
                    }
                }
            } finally {
                this.releasing = before;
                this.blinking = false;
                this.draining = false;
                this.blinkModule = BlinkModules.NONE;
            }
            return count;
        }
    }

    public boolean setBlinkState(boolean state, BlinkModules module) {
        if (module == BlinkModules.NONE) {
            return false;
        }
        if (state) {
            if (this.blinkModule != module && !LagGuard.mayHold(module.moduleName(), false, null)) {
                this.refusals++;
                this.lastRefusal = module.name() + " refused by LagGuard";
                return false;
            }
            if (Arbiter.catching()) {
                Arbiter.yielded(module.name());
                return false;
            }
            if (this.draining && this.blinkModule != module) {
                releaseAll();
            }
            if (this.blinkModule != BlinkModules.NONE && this.blinkModule != module) {
                this.refusals++;
                this.lastRefusal = module.name() + " refused, " + this.blinkModule.name() + " holds";
                return false;
            }
            if (this.blinkModule != module) {
                this.blinkSince = System.currentTimeMillis();
            }
            if (this.blinkModule != module) {
                this.holdStart = this.movedThisTick || this.tickStart == null ? LastSent.now() : this.tickStart;
                this.holdSprint = mc != null && mc.thePlayer != null && ((atlas.mixin.IAccessorEntityPlayerSP) mc.thePlayer).getServerSprintState();
                this.holdSneak = mc != null && mc.thePlayer != null && ((atlas.mixin.IAccessorEntityPlayerSP) mc.thePlayer).getServerSneakState();
                this.pushed = null;
                this.draining = false;
            }
            this.blinkModule = module;
            this.blinking = true;
        } else {
            if(blinkModule != module){
                return false;
            }
            releaseAll();
        }
        return true;
    }

    private void releaseAll() {
        BlinkModules module = this.blinkModule;

        if (!connected()) {
            end();
            return;
        }
        synchronized (this.queueLock) {
            if (!this.blinkedPackets.isEmpty()) {
                ActionLedger.note(module.moduleName(), "release", this.blinkedPackets.size());
            }
            Thread before = this.releasing;
            this.releasing = Thread.currentThread();
            try {
                for (Packet<?> packet; (packet = this.blinkedPackets.poll()) != null; ) {
                    send(packet);
                }
            } finally {
                this.releasing = before;
            }
            end();
        }
    }

    public boolean takeBack(BlinkModules module) {
        if (this.blinkModule != module || this.draining || this.holdStart == null || mc.thePlayer == null) {
            return false;
        }
        ActionLedger.note(module.moduleName(), "taken back", this.blinkedPackets.size());
        synchronized (this.queueLock) {
            Thread before = this.releasing;
            this.releasing = Thread.currentThread();
            try {
                for (Packet<?> packet; (packet = this.blinkedPackets.poll()) != null; ) {
                    if (outlivesTakeBack(packet) && connected()) {
                        send(packet);
                    }
                }
            } finally {
                this.releasing = before;
            }
            end();
        }
        this.holdStart.restore(this.pushed, this.holdSprint, this.holdSneak);
        return true;
    }

    static boolean outlivesTakeBack(Packet<?> packet) {
        return packet instanceof C0FPacketConfirmTransaction || packet instanceof C00PacketKeepAlive || packet instanceof C09PacketHeldItemChange
                || packet instanceof C0EPacketClickWindow || packet instanceof C0DPacketCloseWindow;
    }

    public boolean drain(BlinkModules module, int first, int perTick) {
        if (this.blinkModule != module) {
            return false;
        }
        this.draining = true;
        this.drainSince = System.currentTimeMillis();
        this.drainPerTick = Math.max(1, perTick);
        this.letOut(first);
        return true;
    }

    public boolean isDraining() {
        return this.draining;
    }

    private void letOut(int moves) {
        for (Packet<?> packet; (packet = this.blinkedPackets.peek()) != null && (moves > 0 || !(packet instanceof C03PacketPlayer)); ) {
            this.blinkedPackets.poll();
            release(packet);
            if (packet instanceof C03PacketPlayer) {
                moves--;
            }
        }
        if (countMovement() == 0L) {
            releaseAll();
            if (mc != null && mc.thePlayer != null) {
                ((atlas.mixin.IAccessorEntityPlayerSP) mc.thePlayer).setPositionUpdateTicks(20);
            }
        }
    }

    static boolean outlivesCorrection(Packet<?> packet) {
        return !(packet instanceof C03PacketPlayer) && !(packet instanceof C02PacketUseEntity);
    }

    public void discardHeld() {
        Packet<?> packet;
        while ((packet = this.blinkedPackets.poll()) != null) {
            if (outlivesCorrection(packet) && connected()) {
                release(packet);
            }
        }
    }

    public void abortForSetback() {
        if (this.blinkModule == BlinkModules.NONE) {
            return;
        }
        BlinkModules module = this.blinkModule;
        ActionLedger.note(module.moduleName(), "dropped on a correction", this.end(packet -> outlivesCorrection(packet)));
    }

    public BlinkModules getBlinkingModule() {
        return this.blinkModule;
    }

    public int refusals() {
        return this.refusals;
    }

    public String lastRefusal() {
        return this.lastRefusal;
    }

    protected boolean connected() {
        Minecraft minecraft = Minecraft.getMinecraft();
        return minecraft != null && minecraft.getNetHandler() != null;
    }

    protected void send(Packet<?> packet) {
        PacketUtil.sendPacketNoEvent(packet);
    }

    public long countMovement() {
        return this.blinkedPackets.stream().filter(packet -> packet instanceof C03PacketPlayer).count();
    }

    public boolean isBlinking() {
        return blinking;
    }

    @EventTarget
    public void onPacket(PacketEvent event) {
        if (event.getType() == EventType.RECEIVE && this.draining && event.getPacket() instanceof net.minecraft.network.play.server.S08PacketPlayerPosLook) {
            mc.addScheduledTask(() -> {
                if (this.draining) {
                    this.abortForSetback();
                }
            });
        }
        if (event.getType() == EventType.SEND && event.getPacket() instanceof C03PacketPlayer && !this.blinking) {
            this.movedThisTick = true;
        }
        if (event.getType() == EventType.RECEIVE && this.blinking && !this.draining && mc.thePlayer != null && event.getPacket() instanceof net.minecraft.network.play.server.S12PacketEntityVelocity) {
            net.minecraft.network.play.server.S12PacketEntityVelocity push = (net.minecraft.network.play.server.S12PacketEntityVelocity) event.getPacket();
            if (push.getEntityID() == mc.thePlayer.getEntityId()) {
                this.pushed = new double[]{push.getMotionX() / 8000.0, push.getMotionY() / 8000.0, push.getMotionZ() / 8000.0};
            }
        }
        if (event.getPacket() instanceof C00Handshake
                || event.getPacket() instanceof C00PacketLoginStart
                || event.getPacket() instanceof C00PacketServerQuery
                || event.getPacket() instanceof C01PacketPing
                || event.getPacket() instanceof C01PacketEncryptionResponse) {
            this.setBlinkState(false, this.blinkModule);
        }
    }

    @EventTarget(Priority.HIGHEST)
    public void onWorldLoad(LoadWorldEvent event) {
        dropForWorldChange(event.getWorld() != null);
    }

    public void dropForWorldChange(boolean sendReplies) {
        this.end(packet -> sendReplies && (packet instanceof C0FPacketConfirmTransaction || packet instanceof C00PacketKeepAlive));
    }

    @EventTarget
    public void onTick(TickEvent event) {
        if (event.getType() == EventType.PRE && !this.blinking) {
            this.tickStart = LastSent.now();
            this.movedThisTick = false;
        }
        if (event.getType() == EventType.POST) {
            if (this.draining) {
                this.letOut(System.currentTimeMillis() - this.drainSince > LONGEST_DRAIN_MS ? Integer.MAX_VALUE : this.drainPerTick);
            }
            if (mc.thePlayer.isDead) {
                this.setBlinkState(false, this.blinkModule);
            }
        }
    }
}
