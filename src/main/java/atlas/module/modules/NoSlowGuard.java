package atlas.module.modules;

import atlas.event.types.EventType;
import atlas.events.AttackEvent;
import atlas.events.PacketEvent;
import atlas.events.RightClickMouseEvent;
import atlas.mixin.IAccessorEntityPlayerSP;
import atlas.util.GuardHold;
import atlas.util.ItemUtil;
import atlas.util.KeyBindUtil;
import atlas.util.PacketUtil;
import atlas.util.Ping;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.DataWatcher;
import net.minecraft.init.Blocks;
import net.minecraft.item.EnumAction;
import net.minecraft.item.ItemStack;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.client.C07PacketPlayerDigging;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.client.C0DPacketCloseWindow;
import net.minecraft.network.play.client.C0EPacketClickWindow;
import net.minecraft.network.play.client.C0FPacketConfirmTransaction;
import net.minecraft.network.play.client.C16PacketClientStatus;
import net.minecraft.network.play.server.S1CPacketEntityMetadata;
import net.minecraft.network.play.server.S30PacketWindowItems;
import net.minecraft.network.play.server.S32PacketConfirmTransaction;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;

final class NoSlowGuard {
    private static final Minecraft mc = Minecraft.getMinecraft();

    private static final int SLOT = 20;

    private final NoSlow module;
    private final GuardHold hold = new GuardHold();
    private boolean asked;
    private boolean still;
    private boolean raise;
    private boolean lowered;
    private boolean ours;
    private int slot = -1;
    private long lastWanted;
    private long raisedAt;
    private volatile boolean seenUp;

    NoSlowGuard(NoSlow module) {
        this.module = module;
    }

    boolean selected() {
        return this.module.isEnabled() && mc.thePlayer != null && ItemUtil.isHoldingSword() && !NoSlow.swordYields()
                && NoSlowResync.MODE.equals(this.module.modeFor(EnumAction.BLOCK));
    }

    boolean managing() {
        return this.hold.state() != GuardHold.State.DOWN;
    }

    boolean slows() {
        return this.hold.state() == GuardHold.State.SLOW && !this.raise;
    }

    void tick() {
        this.still = false;
        this.lowered = false;
        long now = System.currentTimeMillis();
        boolean selected = this.selected() && mc.currentScreen == null && !mc.thePlayer.isDead;
        if (this.slot != mc.thePlayer.inventory.currentItem) {
            this.slot = mc.thePlayer.inventory.currentItem;
            this.hold.dropped();
            this.raise = false;
        }
        boolean key = KeyBindUtil.isKeyDown(mc.gameSettings.keyBindUseItem.getKeyCode()) || mc.gameSettings.keyBindUseItem.isKeyDown();
        if (this.asked || this.managing() && (key || mc.thePlayer.hurtTime > 0)) {
            this.lastWanted = now;
        }
        boolean wanted = selected && (this.asked || this.managing() && now - this.lastWanted < this.module.guardHold.getValue());
        if (this.hold.state() == GuardHold.State.UP && wanted && !this.seenUp
                && now - this.raisedAt > Math.max(0, Ping.own()) + 200L) {
            this.hold.dropped();
        }
        if (!selected && !this.managing()) {
            this.asked = false;
            return;
        }
        switch (this.hold.beginTick(wanted)) {
            case OPEN:
                this.asked = false;
                this.still = true;
                PacketUtil.sendPacket(new C16PacketClientStatus(C16PacketClientStatus.EnumState.OPEN_INVENTORY_ACHIEVEMENT));
                break;
            case CLICK:
                short number = mc.thePlayer.inventoryContainer.getNextTransactionID(mc.thePlayer.inventory);
                this.hold.clicked(number);
                PacketUtil.sendPacket(new C0EPacketClickWindow(0, SLOT, 0, 5, new ItemStack(Blocks.stone), number));
                PacketUtil.sendPacket(new C0DPacketCloseWindow(0));
                this.raise = true;

                ((IAccessorEntityPlayerSP) mc.thePlayer).setPositionUpdateTicks(20);
                break;
            case RELEASE:
                this.lower();
                break;
            default:
        }
    }

    private void lower() {
        this.ours = true;
        PacketUtil.sendPacket(new C07PacketPlayerDigging(C07PacketPlayerDigging.Action.RELEASE_USE_ITEM, BlockPos.ORIGIN, EnumFacing.DOWN));
        this.ours = false;
        this.lowered = true;
    }

    void afterStep() {
        if (this.raise) {
            this.raise = false;
            this.raisedAt = System.currentTimeMillis();
            PacketUtil.sendPacket(new C08PacketPlayerBlockPlacement(mc.thePlayer.inventory.getCurrentItem()));
        }
    }

    void input() {
        if (this.still) {
            mc.thePlayer.movementInput.moveForward = 0.0F;
            mc.thePlayer.movementInput.moveStrafe = 0.0F;
            mc.thePlayer.movementInput.jump = false;
        }
    }

    void rightClick(RightClickMouseEvent event) {
        if (event.isCancelled() || !this.selected()) {
            return;
        }
        event.setCancelled(true);
        this.asked = true;
    }

    void attack(AttackEvent event) {
        GuardHold.State now = this.hold.state();
        if (now == GuardHold.State.OPEN || now == GuardHold.State.SLOW || this.lowered) {
            event.setCancelled(true);
        } else if (now == GuardHold.State.UP) {
            this.lastWanted = System.currentTimeMillis();
        }
    }

    void packet(PacketEvent event) {
        Packet<?> packet = event.getPacket();
        if (event.getType() == EventType.SEND) {
            if (event.isCancelled()) {
                return;
            }
            if (packet instanceof C0FPacketConfirmTransaction && ((C0FPacketConfirmTransaction) packet).getWindowId() == 0) {
                this.hold.answered(((C0FPacketConfirmTransaction) packet).getUid());
            } else if (packet instanceof C02PacketUseEntity && this.managing()) {
                this.lastWanted = System.currentTimeMillis();
            } else if (packet instanceof C07PacketPlayerDigging && !this.ours
                    && ((C07PacketPlayerDigging) packet).getStatus() == C07PacketPlayerDigging.Action.RELEASE_USE_ITEM) {
                this.hold.dropped();
            }
            return;
        }
        if (event.isCancelled()) {
            return;
        }
        if (packet instanceof S32PacketConfirmTransaction) {
            S32PacketConfirmTransaction confirm = (S32PacketConfirmTransaction) packet;
            if (confirm.getWindowId() == 0 && !confirm.func_148888_e()) {
                this.hold.refusal(confirm.getActionNumber());
            }
        } else if (packet instanceof S30PacketWindowItems) {
            if (((S30PacketWindowItems) packet).func_148911_c() == 0) {
                this.hold.items();
            }
        } else if (packet instanceof S1CPacketEntityMetadata) {
            S1CPacketEntityMetadata shown = (S1CPacketEntityMetadata) packet;
            if (mc.thePlayer == null || shown.getEntityId() != mc.thePlayer.getEntityId() || shown.func_149376_c() == null) {
                return;
            }
            for (DataWatcher.WatchableObject one : shown.func_149376_c()) {
                if (one.getDataValueId() == 0 && one.getObject() instanceof Byte) {
                    this.seenUp = ((Byte) one.getObject() & 16) != 0;
                }
            }
        }
    }

    void stop() {
        if (mc.thePlayer != null && mc.getNetHandler() != null && !this.raise
                && (this.hold.state() == GuardHold.State.UP || this.hold.state() == GuardHold.State.SLOW)) {
            this.lower();
        } else if (this.hold.state() == GuardHold.State.OPEN && mc.thePlayer != null) {
            PacketUtil.sendPacket(new C0DPacketCloseWindow(0));
        }
        this.hold.dropped();
        this.raise = false;
        this.asked = false;
        this.still = false;
    }

    void newWorld() {
        this.hold.reset();
        this.raise = false;
        this.asked = false;
        this.seenUp = false;
    }
}
