package atlas.module.modules;

import atlas.event.types.EventType;
import atlas.events.PacketEvent;
import atlas.module.extra.HeldArrivals;
import atlas.util.Auras;
import net.minecraft.client.Minecraft;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;

final class KeptPotion {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final int BEFORE = 12;

    private final Speed module;
    private final HeldArrivals hold = new HeldArrivals("SpeedPotion", "Speed", 17000L, "the end of the speed potion waits");
    private long since;
    private boolean ran;
    private volatile boolean moved;

    KeptPotion(Speed module) {
        this.module = module;
    }

    void stop() {
        if (this.since != 0L) {
            this.since = 0L;
            this.hold.end();
        }
        this.ran = false;
    }

    void tick() {
        int keep = this.module.keepPotion.getValue();
        if (this.since != 0L) {
            if (this.moved || Auras.target() != null || mc.thePlayer.hurtTime > 0 || System.currentTimeMillis() - this.since > keep * 1000L) {
                this.stop();
            }
            return;
        }
        if (keep <= 0) {
            return;
        }
        PotionEffect speed = mc.thePlayer.getActivePotionEffect(Potion.moveSpeed);
        int left = speed == null ? 0 : speed.getDuration();
        if (left > BEFORE * 2) {
            this.ran = true;
        } else if (left <= 0) {
            this.ran = false;
        } else if (this.ran && left <= BEFORE && Auras.target() == null) {
            this.ran = false;
            this.moved = false;
            this.since = System.currentTimeMillis();
            this.hold.begin(HeldArrivals.UNTIL_TOLD);
        }
    }

    void packet(PacketEvent event) {
        if (event.getType() == EventType.RECEIVE) {
            if (event.getPacket() instanceof S08PacketPlayerPosLook) {
                this.moved = true;
            }
            this.hold.offer(event);
        }
    }
}
