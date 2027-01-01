package atlas.module.extra;

import atlas.events.PacketEvent;
import atlas.management.PacketHolds;
import atlas.management.PacketHub;
import atlas.util.LateArrivals;
import net.minecraft.client.Minecraft;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.network.play.server.S12PacketEntityVelocity;
import net.minecraft.network.play.server.S21PacketChunkData;
import net.minecraft.network.play.server.S26PacketMapChunkBulk;
import net.minecraft.network.play.server.S27PacketExplosion;
import net.minecraft.network.play.server.S32PacketConfirmTransaction;
import net.minecraft.network.play.server.S39PacketPlayerAbilities;

import java.util.ArrayList;
import java.util.List;

public final class HeldArrivals {
    private static final Minecraft mc = Minecraft.getMinecraft();

    public static final long UNTIL_TOLD = Long.MAX_VALUE;
    private static final long AT_ONCE_MS = 10L;
    private static final int MOST = 6000;

    private static final class Held {
        final Packet<?> packet;
        final Object origin;

        Held(Packet<?> packet, Object origin) {
            this.packet = packet;
            this.origin = origin;
        }
    }

    private final String name;
    private final LateArrivals<Held> line = new LateArrivals<Held>(System::currentTimeMillis);
    private volatile boolean on;
    private volatile boolean closing;
    private volatile long delay;

    public HeldArrivals(String name, final String module, final long ceilingMs, final String what) {
        this.name = name;
        PacketHub.registerIncoming(name, this.line::size, this::letAllGo);
        PacketHolds.register(() -> {
            int count = this.line.size();
            return count == 0 ? null : new PacketHolds.Hold(name, PacketHolds.Direction.IN, count, this.line.oldest(), what,
                    this.delay == UNTIL_TOLD ? "when the move is over" : this.delay + "ms behind");
        }, new PacketHolds.Lease() {
            @Override
            public String owner() {
                return closing ? null : module;
            }

            @Override
            public long ceilingMs() {
                return ceilingMs + 2L * PacketHolds.LEASE_MARGIN_MS;
            }

            @Override
            public void expire() {
                end();
            }
        });
    }

    public void begin(long delay) {
        this.delay = delay;
        this.on = true;
    }

    public void closing() {
        this.closing = true;
    }

    public void delay(long delay) {
        this.delay = delay;
    }

    public boolean isOn() {
        return this.on;
    }

    public int size() {
        return this.line.size();
    }

    public boolean offer(PacketEvent event) {
        Packet<?> packet = event.getPacket();
        if (!this.on || event.isCancelled() || packet instanceof S21PacketChunkData || packet instanceof S26PacketMapChunkBulk) {
            return false;
        }
        if (mc.thePlayer == null || mc.theWorld == null || PacketQueue.endsWorld(packet)) {
            this.end();
            return false;
        }
        if (atlas.module.modules.PingFix.exempt(packet)) {
            return false;
        }
        if (this.line.size() >= MOST) {
            this.end();
            return false;
        }
        if (!PacketHub.take(event, this.name)) {
            if (!event.isCancelled() && this.line.size() > 0) {
                this.letAllGo();
            }
            return false;
        }
        this.line.add(new Held(packet, PacketQueue.originOf(event)), packet instanceof S32PacketConfirmTransaction);
        if (!this.on) {
            this.letAllGo();
        }
        return true;
    }

    private void letAllGo() {
        this.line.round();
        PacketQueue.releaseInOrder(() -> this.line.next(0L), one -> one.packet, one -> one.origin);
    }

    public void end() {
        this.closing = false;
        this.letAllGo();
        this.on = false;
        this.letAllGo();
        this.delay = 0L;
    }

    public void forget() {
        this.closing = false;
        this.on = false;
        this.line.clear();
    }

    public void pump() {
        if (this.delay == UNTIL_TOLD) {
            return;
        }
        final long wait = this.delay;
        this.line.round();
        PacketQueue.releaseInOrder(() -> this.line.next(wait), one -> one.packet, one -> one.origin);
    }

    public List<Packet<?>> packets() {
        List<Packet<?>> packets = new ArrayList<Packet<?>>();
        for (Held one : this.line.all()) {
            packets.add(one.packet);
        }
        return packets;
    }

    public long age() {
        long oldest = this.line.oldest();
        return oldest == 0L ? 0L : System.currentTimeMillis() - oldest;
    }

    public int olderThan(long ms) {
        return this.line.olderThan(ms);
    }

    public int whole(int count) {
        return this.line.whole(count, AT_ONCE_MS);
    }

    public void letGo(final int count) {
        final int[] left = {count};
        PacketQueue.releaseInOrder(() -> left[0]-- > 0 ? this.line.take() : null, one -> one.packet, one -> one.origin);
    }

    public static boolean isPush(Packet<?> packet) {
        if (packet instanceof S12PacketEntityVelocity) {
            return mc.thePlayer != null && ((S12PacketEntityVelocity) packet).getEntityID() == mc.thePlayer.getEntityId();
        }
        return packet instanceof S27PacketExplosion && (((S27PacketExplosion) packet).func_149149_c() != 0.0F
                || ((S27PacketExplosion) packet).func_149144_d() != 0.0F || ((S27PacketExplosion) packet).func_149147_e() != 0.0F);
    }

    public boolean hasPush() {
        for (Held one : this.line.all()) {
            if (isPush(one.packet)) {
                return true;
            }
        }
        return false;
    }

    public double pushUp() {
        double up = mc.thePlayer.motionY;
        for (Held one : this.line.all()) {
            if (one.packet instanceof S12PacketEntityVelocity && isPush(one.packet)) {
                up = ((S12PacketEntityVelocity) one.packet).getMotionY() / 8000.0;
            } else if (one.packet instanceof S27PacketExplosion) {
                up += ((S27PacketExplosion) one.packet).func_149144_d();
            }
        }
        return up;
    }

    public volatile boolean landingIsTheEnd;

    public boolean pumpBeforeFlightEnds() {
        List<Held> all = this.line.all();
        int confirm = -1;
        for (int i = 0; i < all.size(); i++) {
            Packet<?> packet = all.get(i).packet;
            if (packet instanceof S32PacketConfirmTransaction) {
                confirm = i;
            } else if (packet instanceof S39PacketPlayerAbilities && (!((S39PacketPlayerAbilities) packet).isAllowFlying() || this.landingIsTheEnd && !((S39PacketPlayerAbilities) packet).isFlying())) {
                this.letGo(confirm >= 0 ? confirm : i);
                return true;
            }
        }
        this.letGo(all.size());
        return false;
    }

    public double[] throughPullBack() {
        List<Held> all = this.line.all();
        int at = -1;
        for (int i = 0; i < all.size() && at < 0; i++) {
            if (all.get(i).packet instanceof S08PacketPlayerPosLook) {
                at = i;
            }
        }
        if (at < 0) {
            return null;
        }
        double[] push = new double[0];
        for (int i = 0; i <= at; i++) {
            this.letGo(1);
            if (all.get(i).packet instanceof S12PacketEntityVelocity && isPush(all.get(i).packet)) {
                push = new double[]{mc.thePlayer.motionX, mc.thePlayer.motionY, mc.thePlayer.motionZ};
            }
        }
        return push;
    }

    public void onePush() {
        List<Held> all = this.line.all();
        int push = -1;
        int count = all.size();
        for (int i = 0; i < all.size(); i++) {
            Packet<?> packet = all.get(i).packet;
            if (push < 0) {
                push = isPush(packet) ? i : -1;
            } else if (isPush(packet)) {
                count = i;
                break;
            } else if (packet instanceof S32PacketConfirmTransaction) {
                count = i + 1;
                break;
            }
        }
        this.letGo(count);
    }
}
