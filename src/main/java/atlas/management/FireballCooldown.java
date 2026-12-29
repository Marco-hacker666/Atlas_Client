package atlas.management;

import atlas.event.EventTarget;
import atlas.event.types.EventType;
import atlas.event.types.Priority;
import atlas.events.PacketEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemFireball;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;

/** Remembers the last fireball that left, whoever threw it: by hand, a long jump or the fireball chain. Always listening, also while every module is off. */
public final class FireballCooldown {
    private static volatile long last;
    /** Milliseconds; 0 = the server has none. Clicks inside the cooldown are refused by the server and do not start a new one. */
    public static volatile int length = 1500;
    private static final int LATE = 80;

    /** A little longer than the cooldown itself, because the way to the server is not always equally long. */
    public static long left() {
        return length <= 0 ? 0L : Math.max(0L, last + length + LATE - System.currentTimeMillis());
    }

    @EventTarget(Priority.LOWEST)
    public void onPacket(PacketEvent event) {
        if (event.getType() != EventType.SEND || event.isCancelled() || !(event.getPacket() instanceof C08PacketPlayerBlockPlacement) || Minecraft.getMinecraft().thePlayer == null) {
            return;
        }
        ItemStack held = Minecraft.getMinecraft().thePlayer.getHeldItem();
        if (held != null && held.getItem() instanceof ItemFireball && left() == 0L) {
            last = System.currentTimeMillis();
        }
    }
}
