package atlas.module.modules;

import atlas.event.types.EventType;
import atlas.events.PacketEvent;
import atlas.events.RightClickMouseEvent;
import atlas.mixin.IAccessorEntityPlayer;
import atlas.util.KeyBindUtil;
import atlas.util.PacketUtil;
import atlas.util.ResyncOrder;
import net.minecraft.client.Minecraft;
import net.minecraft.init.Blocks;
import net.minecraft.item.EnumAction;
import net.minecraft.item.ItemStack;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C0DPacketCloseWindow;
import net.minecraft.network.play.client.C0EPacketClickWindow;
import net.minecraft.network.play.client.C0FPacketConfirmTransaction;
import net.minecraft.network.play.client.C16PacketClientStatus;
import net.minecraft.network.play.server.S2FPacketSetSlot;
import net.minecraft.network.play.server.S30PacketWindowItems;
import net.minecraft.network.play.server.S32PacketConfirmTransaction;

final class NoSlowResync {
    static final String MODE = "Intave-Resync";
    private static final Minecraft mc = Minecraft.getMinecraft();

    private static final int SLOT = 20;

    private enum Stage { NONE, OPEN, CLICKED, USING }

    private final NoSlow module;
    private final ResyncOrder order = new ResyncOrder();
    private Stage stage = Stage.NONE;
    private int slot;

    private boolean justOpened;
    private boolean fast;

    NoSlowResync(NoSlow module) {
        this.module = module;
    }

    boolean selected() {
        ItemStack held = mc.thePlayer == null ? null : mc.thePlayer.getHeldItem();
        if (!this.module.isEnabled() || held == null) {
            return false;
        }
        EnumAction action = held.getItemUseAction();
        return MODE.equals(this.module.modeFor(action)) && (action != EnumAction.BLOCK || !NoSlow.swordYields());
    }

    boolean managing() {
        return this.stage != Stage.NONE;
    }

    boolean fast() {
        return this.fast;
    }

    void update(boolean before) {
        if (before) {
            this.fast = this.stage == Stage.USING && !this.order.slowedStep();
            if (this.stage == Stage.OPEN && !this.justOpened) {
                this.click();
            }
        } else if (this.stage == Stage.CLICKED) {
            this.use();
        }
    }

    void rightClick(RightClickMouseEvent event) {
        if (event.isCancelled() || !this.selected()) {
            return;
        }
        ItemStack held = mc.thePlayer.getHeldItem();
        if (mc.thePlayer.isUsingItem() || !usable(held)) {
            return;
        }
        event.setCancelled(true);
        this.stage = Stage.OPEN;
        this.justOpened = true;
        this.slot = mc.thePlayer.inventory.currentItem;
        PacketUtil.sendPacket(new C16PacketClientStatus(C16PacketClientStatus.EnumState.OPEN_INVENTORY_ACHIEVEMENT));
    }

    static boolean usable(ItemStack held) {
        EnumAction action = held.getItemUseAction();
        if (action == EnumAction.EAT) {
            return mc.thePlayer.canEat(held.getItem() == net.minecraft.init.Items.golden_apple);
        }
        return action != EnumAction.BOW || mc.thePlayer.capabilities.isCreativeMode || mc.thePlayer.inventory.hasItem(net.minecraft.init.Items.arrow);
    }

    void input() {
        if (this.stage == Stage.OPEN) {
            mc.thePlayer.movementInput.moveForward = 0.0F;
            mc.thePlayer.movementInput.moveStrafe = 0.0F;
            mc.thePlayer.movementInput.jump = false;
            mc.thePlayer.setSprinting(false);
        }
    }

    void tick() {
        this.justOpened = false;
        if (this.stage == Stage.NONE) {
            return;
        }
        if (mc.thePlayer.isDead || mc.thePlayer.inventory.currentItem != this.slot || !this.selected() || mc.currentScreen != null
                || mc.thePlayer.openContainer != mc.thePlayer.inventoryContainer) {
            if (this.stage == Stage.OPEN) {
                PacketUtil.sendPacket(new C0DPacketCloseWindow(0));
            }
            this.stop();
            return;
        }
        if (this.stage == Stage.USING) {
            this.keepUsing();
            if (!mc.thePlayer.isUsingItem()) {
                this.stop();
            }
        }
    }

    private void click() {
        short number = mc.thePlayer.inventoryContainer.getNextTransactionID(mc.thePlayer.inventory);
        this.order.begin(number);
        PacketUtil.sendPacket(new C0EPacketClickWindow(0, SLOT, 0, 5, new ItemStack(Blocks.stone), number));
        PacketUtil.sendPacket(new C0DPacketCloseWindow(0));
        this.stage = Stage.CLICKED;
    }

    private void use() {
        ItemStack held = mc.thePlayer.getHeldItem();
        if (held == null || !KeyBindUtil.isKeyDown(mc.gameSettings.keyBindUseItem.getKeyCode()) && !mc.gameSettings.keyBindUseItem.isKeyDown()) {
            this.stop();
            return;
        }
        mc.playerController.sendUseItem(mc.thePlayer, mc.theWorld, held);
        if (!mc.thePlayer.isUsingItem()) {
            this.stop();
            return;
        }
        this.stage = Stage.USING;
    }

    private void keepUsing() {
        ItemStack held = mc.thePlayer.getHeldItem();
        IAccessorEntityPlayer player = (IAccessorEntityPlayer) mc.thePlayer;
        ItemStack used = player.getItemInUse();
        if (held != null && used != null && held != used && held.isItemEqual(used)) {
            player.setItemInUse(held);
        }
    }

    void packet(PacketEvent event) {
        Packet<?> packet = event.getPacket();
        if (event.getType() == EventType.SEND) {
            if (packet instanceof C0FPacketConfirmTransaction && !event.isCancelled()) {
                this.order.confirmationOut(((C0FPacketConfirmTransaction) packet).getWindowId(), ((C0FPacketConfirmTransaction) packet).getUid());
            }
            return;
        }
        if (event.isCancelled()) {
            return;
        }
        if (packet instanceof S32PacketConfirmTransaction) {
            S32PacketConfirmTransaction confirm = (S32PacketConfirmTransaction) packet;
            this.order.confirmationIn(confirm.getWindowId(), confirm.getActionNumber(), confirm.func_148888_e());
        } else if (packet instanceof S30PacketWindowItems) {
            this.order.inventoryIn(((S30PacketWindowItems) packet).func_148911_c());
        }
    }

    void stop() {
        this.stage = Stage.NONE;
        this.fast = false;
        this.order.end();
    }
}
