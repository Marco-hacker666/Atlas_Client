package atlas.util;

import atlas.mixin.IAccessorPlayerControllerMP;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.multiplayer.PlayerControllerMP;
import net.minecraft.network.play.client.C07PacketPlayerDigging;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;

public final class EndedUse {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final EndedUse STATE = new EndedUse();

    private boolean using;
    private Object owner;

    private int slot = -1;

    public static void beforeTick(EntityPlayerSP player) {
        STATE.before(player.isUsingItem());
    }

    public static void afterTick(EntityPlayerSP player) {
        if (mc.playerController != null) {
            STATE.after(player, player.isUsingItem(), player.inventory.currentItem,
                    ((IAccessorPlayerControllerMP) mc.playerController).getCurrentPlayerItem());
        }
    }

    public static void beforeSlot(PlayerControllerMP controller) {
        EntityPlayerSP player = mc.thePlayer;
        if (player != null && STATE.owed(player, player.inventory.currentItem,
                ((IAccessorPlayerControllerMP) controller).getCurrentPlayerItem()) && player.sendQueue != null) {
            player.sendQueue.addToSendQueue(new C07PacketPlayerDigging(
                    C07PacketPlayerDigging.Action.RELEASE_USE_ITEM, BlockPos.ORIGIN, EnumFacing.DOWN));
        }
    }

    void before(boolean isUsing) {
        this.using = isUsing;
    }

    void after(Object player, boolean isUsing, int held, int told) {
        if (this.using && !isUsing && held != told) {
            this.owner = player;
            this.slot = told;
        }
        this.using = false;
    }

    boolean owed(Object player, int held, int told) {
        boolean owed = this.slot != -1 && this.owner == player && this.slot == told && held == told;
        this.slot = -1;
        this.owner = null;
        return owed;
    }
}
