package atlas.util;

import atlas.mixin.IAccessorEntityPlayerSP;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.network.play.client.C0BPacketEntityAction;
import net.minecraft.network.play.client.C0BPacketEntityAction.Action;

public final class SprintPackets {
    private static final Minecraft mc = Minecraft.getMinecraft();

    private SprintPackets() {
    }

    public static void restart(int times) {
        EntityPlayerSP player = mc.thePlayer;
        if (player == null || player.sendQueue == null) {
            return;
        }
        IAccessorEntityPlayerSP told = (IAccessorEntityPlayerSP) player;
        for (Action action : plan(told.getServerSprintState(), times)) {
            player.sendQueue.addToSendQueue(new C0BPacketEntityAction(player, action));
        }
        told.setServerSprintState(true);
    }

    static Action[] plan(boolean sprinting, int times) {
        java.util.List<Action> out = new java.util.ArrayList<Action>();
        boolean now = sprinting;
        for (int i = 0; i < times; i++) {
            if (now) {
                out.add(Action.STOP_SPRINTING);
            }
            out.add(Action.START_SPRINTING);
            now = true;
        }
        return out.toArray(new Action[0]);
    }
}
