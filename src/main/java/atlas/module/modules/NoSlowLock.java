package atlas.module.modules;

import atlas.event.types.EventType;
import atlas.events.PacketEvent;
import atlas.events.RightClickMouseEvent;
import atlas.module.extra.LockedInventory;
import atlas.util.ItemUtil;
import atlas.util.Ping;
import net.minecraft.client.Minecraft;
import net.minecraft.item.EnumAction;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C02PacketUseEntity;

final class NoSlowLock {
    static final String MODE = "Grim-Lock";
    private static final Minecraft mc = Minecraft.getMinecraft();

    private final NoSlow module;
    private boolean fast;

    private boolean wanted;
    private boolean again;

    private boolean clicked;
    private static final int SETTLE = 3;
    private volatile long usedAt;
    private boolean plainMeal;
    private long mealEnded;
    private volatile boolean seenUsing;

    NoSlowLock(NoSlow module) {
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

    boolean fast() {
        return this.fast;
    }

    boolean walks() {
        return (this.wanted || this.again || this.clicked || LockedInventory.walks()) && !LockedInventory.sprintTold();
    }

    void rightClick(RightClickMouseEvent event) {
        if (event.isCancelled() || !this.selected() || mc.thePlayer.isUsingItem() || !NoSlowResync.usable(mc.thePlayer.getHeldItem())) {
            return;
        }
        if (!LockedInventory.isLocked()) {
            if (LockedInventory.isAsked()) {
                event.setCancelled(true);
            }
            return;
        }
        if (LockedInventory.sneaking()) {
            this.wanted = false;
            return;
        }
        if (System.currentTimeMillis() - this.mealEnded < Math.max(0, Ping.own()) + 150L) {
            return;
        }
        event.setCancelled(true);
        if (LockedInventory.sprinting() || LockedInventory.attacked() || LockedInventory.dug()) {
            this.wanted = true;
            return;
        }
        this.use();
    }

    private void use() {
        int slot = this.other();
        this.wanted = false;
        if (slot < 0) {
            return;
        }
        LockedInventory.swap(slot, mc.thePlayer.inventory.currentItem);
        mc.playerController.sendUseItem(mc.thePlayer, mc.theWorld, mc.thePlayer.getHeldItem());
        LockedInventory.swap(slot, mc.thePlayer.inventory.currentItem);
        LockedInventory.close();
        this.fast = mc.thePlayer.isUsingItem();
        this.clicked = true;
        this.usedAt = System.currentTimeMillis();
        this.seenUsing = false;
    }

    private boolean serverStopped() {
        return !this.seenUsing && ItemUtil.isHoldingSword()
                && System.currentTimeMillis() - this.usedAt > Math.max(0, Ping.own()) + 150L + 50L * SETTLE;
    }

    void metadata(int entity, java.util.List<net.minecraft.entity.DataWatcher.WatchableObject> data) {
        if (mc.thePlayer == null || entity != mc.thePlayer.getEntityId() || data == null) {
            return;
        }
        for (net.minecraft.entity.DataWatcher.WatchableObject one : data) {
            if (one.getDataValueId() == 0 && one.getObject() instanceof Byte) {
                this.seenUsing = ((Byte) one.getObject() & 16) != 0;
            }
        }
    }

    private int other() {
        for (int slot = 9; slot < 36; slot++) {
            ItemStack stack = mc.thePlayer.inventory.getStackInSlot(slot);
            if (stack == null || stack.getItem() instanceof ItemBlock) {
                return slot;
            }
        }
        return -1;
    }

    void tick() {
        boolean selected = this.selected();

        LockedInventory.want(this, this.module.isEnabled() && (MODE.equals(this.module.swordMode.getModeString())
                || MODE.equals(this.module.foodMode.getModeString()) || MODE.equals(this.module.bowMode.getModeString())));
        LockedInventory.tick();
        this.clicked = false;
        if (this.wanted && !mc.gameSettings.keyBindUseItem.isKeyDown()) {
            this.wanted = false;
        }
        boolean using = mc.thePlayer.isUsingItem();
        if (!using) {
            if (this.plainMeal) {
                this.plainMeal = false;
                this.mealEnded = System.currentTimeMillis();
            }
            this.fast = false;
        } else if (!this.fast && !ItemUtil.isHoldingSword()) {
            this.plainMeal = true;
        }
        if (!selected || mc.thePlayer.isDead) {
            this.wanted = false;
            this.again = false;
        }
        if (this.fast && this.serverStopped()) {
            this.again = true;
        }
        if (this.again && selected && LockedInventory.isLocked()) {
            if (!mc.thePlayer.isUsingItem()) {
                this.again = false;
            } else if (LockedInventory.sneaking()) {
                this.again = false;
                this.fast = false;
            } else if (!LockedInventory.sprinting() && !LockedInventory.attacked() && !LockedInventory.dug()) {
                this.again = false;
                this.use();
            }
        }
    }

    void packet(PacketEvent event) {
        LockedInventory.packet(event);
        if (event.getType() == EventType.RECEIVE && event.getPacket() instanceof net.minecraft.network.play.server.S1CPacketEntityMetadata) {
            net.minecraft.network.play.server.S1CPacketEntityMetadata shown = (net.minecraft.network.play.server.S1CPacketEntityMetadata) event.getPacket();
            this.metadata(shown.getEntityId(), shown.func_149376_c());
        }
        if (event.isCancelled() || event.getType() != EventType.SEND) {
            return;
        }
        Packet<?> packet = event.getPacket();
        if (packet instanceof C02PacketUseEntity && ((C02PacketUseEntity) packet).getAction() == C02PacketUseEntity.Action.ATTACK && this.fast) {
            this.again = true;
        }
    }

    void stop() {
        LockedInventory.want(this, false);
        this.fast = false;
        this.wanted = false;
        this.again = false;
    }

    void forget() {
        LockedInventory.newConnection();
        this.fast = false;
        this.wanted = false;
        this.again = false;
    }
}
