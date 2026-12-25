package atlas.anticheat;

import atlas.event.EventTarget;
import atlas.event.types.EventType;
import atlas.events.LoadWorldEvent;
import atlas.events.TickEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.Map;

public class KillAuraCheck {
    private final Map<String, Long> lastAttackTime = new HashMap<>();
    private final Map<String, Integer> consecutiveHeadshots = new HashMap<>();
    private static final Minecraft mc = Minecraft.getMinecraft();

    @EventTarget
    public void onWorld(LoadWorldEvent event) {
        lastAttackTime.clear();
        consecutiveHeadshots.clear();
    }

    @EventTarget
    public void onClientTick(TickEvent event) {
        if (event.getType() == EventType.POST && mc.thePlayer != null && mc.theWorld != null) {
            World world = mc.theWorld;
            long currentTick = world.getTotalWorldTime();

            for (EntityPlayer player : world.playerEntities) {
                if (player == mc.thePlayer) continue;

                boolean isAttacking = (player.swingProgress > 0 && player.prevSwingProgress == 0);

                if (!isAttacking && consecutiveHeadshots.getOrDefault(player.getName(), 0) == 0) continue;

                if (hasNearbyPlayerTarget(player, world)) {
                    if (isAttacking) {
                        long lastAttack = lastAttackTime.getOrDefault(player.getName(), currentTick);
                        long timeSinceLastAttack = currentTick - lastAttack;

                        if (timeSinceLastAttack > 0 && timeSinceLastAttack < 3) {
                            CheatFlags.receiveSignal(player.getName(), "KillAura");
                        }

                        lastAttackTime.put(player.getName(), currentTick);

                        int headshots = consecutiveHeadshots.getOrDefault(player.getName(), 0);
                        headshots++;
                        consecutiveHeadshots.put(player.getName(), headshots);

                        if (headshots > 8) {
                            CheatFlags.receiveSignal(player.getName(), "KillAura");
                            consecutiveHeadshots.put(player.getName(), 0);
                        }
                    } else {
                        consecutiveHeadshots.put(player.getName(), 0);
                    }
                }
            }
        }
    }

    private boolean hasNearbyPlayerTarget(EntityPlayer player, World world) {
        double eyeX = player.posX;
        double eyeY = player.posY + player.getEyeHeight();
        double eyeZ = player.posZ;

        for (EntityPlayer target : world.playerEntities) {
            if (target == player || target.isDead) continue;

            double dx = target.posX - eyeX;
            double dy = target.posY + target.getEyeHeight() - eyeY;
            double dz = target.posZ - eyeZ;
            double distance = MathHelper.sqrt_double(dx * dx + dy * dy + dz * dz);
            if (distance < 6.0 && distance > 0.1) {
                return true;
            }
        }

        return false;
    }
}
