package atlas.management;

import atlas.event.EventTarget;
import atlas.event.types.EventType;
import atlas.event.types.Priority;
import atlas.events.PacketEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemFireball;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;

public final class FireballCooldown {
    private static volatile long last;

    public static volatile int length = 1500;
    private static final int LATE = 80;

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
