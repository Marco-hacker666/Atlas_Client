package atlas.module.extra;

import atlas.event.types.EventType;
import atlas.events.PacketEvent;
import atlas.mixin.IAccessorEntityPlayerSP;
import atlas.util.InventoryLock;
import atlas.util.PacketUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C07PacketPlayerDigging;
import net.minecraft.network.play.client.C0BPacketEntityAction;
import net.minecraft.network.play.client.C0DPacketCloseWindow;
import net.minecraft.network.play.client.C0EPacketClickWindow;
import net.minecraft.network.play.client.C0FPacketConfirmTransaction;
import net.minecraft.network.play.client.C16PacketClientStatus;
import net.minecraft.network.play.server.S32PacketConfirmTransaction;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

public final class LockedInventory {
    private static final Minecraft mc = Minecraft.getMinecraft();

    private static final int OUTSIDE = -999;
    private static final InventoryLock LOCK = new InventoryLock();
    private static final Set<Object> WANTED = Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());
    private static boolean ours;
    private static boolean walk;
    private static int ticked = -1;
    private static volatile boolean attacked;
    private static volatile boolean dug;
    private static volatile boolean sprintTold;

    private LockedInventory() {
    }

    public static boolean isLocked() {
        return LOCK.isLocked();
    }

    public static boolean isAsked() {
        return LOCK.state() == InventoryLock.State.ASKED;
    }

    public static boolean walks() {
        return walk;
    }

    public static void want(Object who, boolean on) {
        if (on) {
            WANTED.add(who);
        } else if (WANTED.remove(who) && WANTED.isEmpty()) {
            unlock();
        }
    }

    public static void tick() {
        if (mc.thePlayer == null || ticked == mc.thePlayer.ticksExisted) {
            return;
        }
        ticked = mc.thePlayer.ticksExisted;
        LOCK.tick();
        walk = false;
        if (WANTED.isEmpty() || !LOCK.mayAsk() || mc.currentScreen != null || mc.thePlayer.isUsingItem() || mc.thePlayer.isDead
                || mc.thePlayer.openContainer != mc.thePlayer.inventoryContainer) {
            return;
        }
        if (sneaking()) {
            return;
        }
        walk = true;
        if (sprinting()) {
            return;
        }
        short number = number();
        LOCK.asked(number);
        send(new C0EPacketClickWindow(0, OUTSIDE, 0, 5, new ItemStack(Blocks.stone), number));
        close();
    }

    public static boolean sprinting() {
        return ((IAccessorEntityPlayerSP) mc.thePlayer).getServerSprintState();
    }

    public static boolean sneaking() {
        return mc.thePlayer.isSneaking() || ((IAccessorEntityPlayerSP) mc.thePlayer).getServerSneakState();
    }

    public static boolean attacked() {
        return attacked;
    }

    public static boolean dug() {
        return dug;
    }

    public static boolean sprintTold() {
        return sprintTold;
    }

    private static short number() {
        return mc.thePlayer.inventoryContainer.getNextTransactionID(mc.thePlayer.inventory);
    }

    public static void swap(int slot, int hotbar) {
        send(new C0EPacketClickWindow(0, slot, hotbar, 2, null, number()));
    }

    public static void close() {
        send(new C0DPacketCloseWindow(0));
    }

    private static void send(Packet<?> packet) {
        ours = true;
        try {
            PacketUtil.sendPacket(packet);
        } finally {
            ours = false;
        }
    }

    public static void packet(PacketEvent event) {
        if (event.isCancelled()) {
            return;
        }
        Packet<?> packet = event.getPacket();
        if (event.getType() == EventType.RECEIVE) {
            if (packet instanceof S32PacketConfirmTransaction) {
                S32PacketConfirmTransaction confirm = (S32PacketConfirmTransaction) packet;
                if (LOCK.answer(confirm.getWindowId(), confirm.getActionNumber(), confirm.func_148888_e())) {
                    event.setCancelled(true);
                }
            }
            return;
        }
        if (packet instanceof C03PacketPlayer) {
            attacked = false;
            dug = false;
            sprintTold = false;
        } else if (packet instanceof C02PacketUseEntity) {
            attacked |= ((C02PacketUseEntity) packet).getAction() == C02PacketUseEntity.Action.ATTACK;
        } else if (packet instanceof C07PacketPlayerDigging) {
            C07PacketPlayerDigging.Action action = ((C07PacketPlayerDigging) packet).getStatus();
            dug |= action == C07PacketPlayerDigging.Action.START_DESTROY_BLOCK || action == C07PacketPlayerDigging.Action.STOP_DESTROY_BLOCK
                    || action == C07PacketPlayerDigging.Action.ABORT_DESTROY_BLOCK;
        } else if (packet instanceof C0BPacketEntityAction) {
            C0BPacketEntityAction.Action action = ((C0BPacketEntityAction) packet).getAction();
            sprintTold |= action == C0BPacketEntityAction.Action.START_SPRINTING || action == C0BPacketEntityAction.Action.STOP_SPRINTING;
        }
        if (!ours && (packet instanceof C0EPacketClickWindow && ((C0EPacketClickWindow) packet).getWindowId() == 0
                || packet instanceof C16PacketClientStatus && ((C16PacketClientStatus) packet).getStatus() == C16PacketClientStatus.EnumState.OPEN_INVENTORY_ACHIEVEMENT)) {
            unlock();
        }
    }

    private static void unlock() {
        Short owed = LOCK.release();
        if (owed != null && mc.getNetHandler() != null) {
            send(new C0FPacketConfirmTransaction(0, owed, true));
        }
    }

    public static void newConnection() {
        LOCK.forget();
        walk = false;
    }
}
