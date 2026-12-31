package atlas.module.modules;

import atlas.Atlas;
import atlas.event.types.EventType;
import atlas.events.PacketEvent;
import atlas.management.PacketHolds;
import atlas.management.PacketHub;
import atlas.module.extra.LockedInventory;
import atlas.module.extra.PacketQueue;
import atlas.property.Property;
import atlas.util.ChatUtil;
import atlas.util.LateArrivals;
import atlas.util.KeyBindUtil;
import atlas.util.PacketUtil;
import atlas.util.Ping;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemAxe;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemBow;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemPickaxe;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.client.C09PacketHeldItemChange;
import net.minecraft.network.play.server.S00PacketKeepAlive;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.network.play.server.S23PacketBlockChange;
import net.minecraft.network.play.server.S32PacketConfirmTransaction;
import net.minecraft.util.BlockPos;

import java.util.LinkedHashMap;
import java.util.Map;

final class GhostWalk {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final String NAME = "FlyGhost";

    private static final long LIFE_MS = 1200L;
    private static final long LEAST_MS = 100L;

    private static final long LONGEST_MS = 40000L;

    private static final int LOCK_WAIT = 50;

    private final Fly fly;
    private static final class Held {
        final Packet<?> packet;
        final Object origin;

        Held(Packet<?> packet, Object origin) {
            this.packet = packet;
            this.origin = origin;
        }
    }

    private final LateArrivals<Held> held = new LateArrivals<Held>(System::currentTimeMillis);
    private volatile boolean on;

    private volatile boolean holding;
    private volatile long since;

    private volatile boolean fake;
    private volatile int other = -1;
    private int waiting;

    private volatile boolean late = true;
    private volatile boolean back;
    private volatile int blocks;

    private final java.util.Set<BlockPos> ghosts = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private volatile BlockPos first;
    private volatile String ending;

    private boolean borrowed;

    private volatile boolean realBlocks;

    GhostWalk(Fly fly) {
        this.fly = fly;
        PacketHub.registerIncoming(NAME, this.held::size, this::letAllGo);
        PacketHolds.register(() -> {
            int count = this.held.size();
            return count == 0 ? null : new PacketHolds.Hold(NAME, PacketHolds.Direction.IN, count, this.held.oldest(),
                    "everything comes in later, so that the blocks stand", LIFE_MS + "ms behind, less the connection; all on a correction");
        }, new PacketHolds.Lease() {
            @Override
            public String owner() {
                return fly.getName();
            }

            @Override
            public long ceilingMs() {
                return (late ? LIFE_MS : LONGEST_MS) + PacketHolds.LEASE_MARGIN_MS;
            }

            @Override
            public void expire() {
                letAllGo();
            }
        });
    }

    private void letAllGo() {
        this.letGo(0L);
    }

    private void letGo(final long delay) {
        this.held.round();
        PacketQueue.releaseInOrder(() -> this.held.next(delay), one -> one.packet, one -> one.origin);
    }

    private static long life() {
        return Math.max(LEAST_MS, LIFE_MS - Math.max(0, Ping.own()));
    }

    private static Scaffold scaffold() {
        return (Scaffold) Atlas.moduleManager.modules.get(Scaffold.class);
    }

    private static boolean hasBlocks() {
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = mc.thePlayer.inventory.getStackInSlot(slot);
            if (stack != null && stack.stackSize > 0 && stack.getItem() instanceof ItemBlock) {
                return true;
            }
        }
        return false;
    }

    private void say(String what) {
        ChatUtil.sendFormatted(String.format("%s%s: &e%s&r", Atlas.clientName, this.fly.getName(), what));
    }

    void start() {
        this.ending = null;
        this.first = null;
        this.since = 0L;
        if (!hasBlocks()) {
            this.ending = "GHOST_BLOCK needs a block in the hotbar";
            return;
        }
        this.late = this.fly.ghostAnywhere.getValue();
        this.other = this.late ? other() : -1;
        this.fake = this.other >= 0;
        this.ghosts.clear();
        this.had = null;
        this.turning = 0;
        this.unanswered = false;
        this.back = false;
        this.waiting = this.fake ? LOCK_WAIT : 0;
        if (this.fake) {
            LockedInventory.want(this, true);
        } else if (!this.late) {
            this.say("GHOST_BLOCK, ghost-anywhere off: only where you can NOT place blocks, " + LONGEST_MS / 1000L + " seconds at most");
            this.borrow(scaffold());
        } else {
            this.say("no free hotbar slot, sword or tool to hide the first block with: only works where you can NOT place blocks");
            this.borrow(scaffold());
        }
        this.holding = true;
        this.on = true;
    }

    void stop() {
        this.first = null;
        this.since = 0L;
        if (this.borrowed) {
            this.borrowed = false;
            Scaffold scaffold = scaffold();
            if (scaffold.isLent()) {
                scaffold.setEnabled(false);
                scaffold.setLent(false);
            }
            for (Property<?> setting : settings(scaffold).keySet()) {
                setting.release(NAME);
            }
        }

        this.holding = false;
        this.letAllGo();
        this.on = false;
        this.letAllGo();
        if (this.back) {
            this.handBack();
        }
        LockedInventory.want(this, false);
        this.realBlocks = false;
    }

    private void borrow(Scaffold scaffold) {
        if (scaffold.isEnabled()) {
            return;
        }
        for (Map.Entry<Property<?>, Object> setting : settings(scaffold).entrySet()) {
            setting.getKey().override(Property.Source.TRIAL, NAME, setting.getValue());
        }
        this.borrowed = true;
        scaffold.setLent(true);
        scaffold.setEnabled(true);
    }

    private static Map<Property<?>, Object> settings(Scaffold scaffold) {
        Map<Property<?>, Object> settings = new LinkedHashMap<Property<?>, Object>();
        settings.put(scaffold.rotationMode, 4);
        settings.put(scaffold.moveFix, 1);
        settings.put(scaffold.sprintMode, 0);
        settings.put(scaffold.tower, 0);
        settings.put(scaffold.keepY, 0);
        settings.put(scaffold.multiplace, false);
        settings.put(scaffold.placement, 0);
        settings.put(scaffold.linePredict, 1);
        settings.put(scaffold.expand, 0);
        settings.put(scaffold.down, false);
        settings.put(scaffold.stabilize, false);
        settings.put(scaffold.safeWalk, true);
        settings.put(scaffold.eagle, false);
        settings.put(scaffold.jumpBuildsUp, false);
        settings.put(scaffold.swing, true);
        settings.put(scaffold.itemSpoof, false);
        return settings;
    }

    void newWorld() {
        this.held.clear();
        this.had = null;
        if (this.on) {
            this.ending = "";
        }
    }

    void tick() {
        if (this.borrowed) {
            scaffold().jumpBuildsUp.override(Property.Source.TRIAL, NAME, KeyBindUtil.isKeyDown(mc.gameSettings.keyBindJump.getKeyCode()) && mc.currentScreen == null);
        }
        if (this.on) {
            if (this.back) {
                this.handBack();
            }
            LockedInventory.tick();
            this.turning--;
            if (this.waiting > 0 || this.unanswered) {
                if (LockedInventory.isLocked()) {
                    this.unanswered = false;
                    this.waiting = 0;
                    this.turning = TURNS;
                    this.borrow(scaffold());
                } else if (this.unanswered) {
                    if (!pressed()) {
                        this.ending = "";
                    }
                } else if (--this.waiting == 0) {
                    this.unanswered = true;
                    this.say("GHOST_BLOCK: the server does not answer inventory clicks. It is asked again while you hold a key, let go to stop");
                }
            }
            if (!this.holding) {
                this.letAllGo();
            } else if (this.late) {
                this.letGo(life());
            } else if (this.since > 0L && System.currentTimeMillis() - this.since > LONGEST_MS) {
                this.ending = "GHOST_BLOCK: time is up, the blocks are gone";
            }
        }
        this.refill();
        if (this.on && !hasBlocks()) {
            boolean died = mc.thePlayer.isDead || mc.thePlayer.getHealth() <= 0.0F;
            this.ending = died || this.ghosts.isEmpty() ? "GHOST_BLOCK: your inventory was emptied, " + (this.ghosts.isEmpty() ? "before the first block stood"
                    : "after " + this.ghosts.size() + " blocks") + (died ? " (you died)" : " (did you fall?)") : "GHOST_BLOCK: no blocks left";
        }
        String why = this.ending;
        if (why != null) {
            this.ending = null;
            if (!why.isEmpty()) {
                this.say(why);
            }
            this.fly.setEnabled(false);
        }
    }

    static int other() {
        int best = -1;
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = mc.thePlayer.inventory.getStackInSlot(slot);
            if (stack == null) {
                return slot;
            }
            if (stack.getItem() instanceof ItemSword || stack.getItem() instanceof ItemPickaxe || stack.getItem() instanceof ItemAxe
                    || stack.getItem() instanceof ItemFood || stack.getItem() instanceof ItemBow) {
                best = slot;
            }
        }
        return best;
    }

    private void lay(PacketEvent event, C08PacketPlayerBlockPlacement place) {
        if (this.realBlocks) {
            return;
        }
        BlockPos laid = place.getPosition().offset(net.minecraft.util.EnumFacing.getFront(place.getPlacedBlockDirection()));
        if (this.since == 0L) {
            this.since = System.currentTimeMillis();
            this.first = this.fake ? null : laid;
        }
        if (this.fake && !this.ghosts.contains(place.getPosition())) {
            event.setCancelled(true);
            if (!LockedInventory.isLocked() || this.back) {
                return;
            }
            this.layHidden(place);
        }
        this.ghosts.add(laid);
        this.remember();
    }

    private ItemStack had;
    private int from;
    private int gone;

    private void remember() {
        if (this.had == null) {
            this.from = mc.thePlayer.inventory.currentItem;
            ItemStack stack = mc.thePlayer.inventory.getStackInSlot(this.from);
            this.had = stack != null && stack.getItem() instanceof ItemBlock ? stack.copy() : null;
            this.gone = 0;
        }
        this.gone++;
    }

    private void refill() {
        ItemStack had = this.had;
        if (had == null) {
            return;
        }
        this.had = null;
        if (mc.thePlayer.isDead || mc.thePlayer.getHealth() <= 0.0F) {
            return;
        }
        ItemStack now = mc.thePlayer.inventory.getStackInSlot(this.from);
        int left = now == null ? 0 : now.isItemEqual(had) ? now.stackSize : had.stackSize;
        if (left < had.stackSize && had.stackSize - left <= this.gone) {
            mc.thePlayer.inventory.setInventorySlotContents(this.from, had);
        }
    }

    private static final int TURNS = 8;
    private int turning;
    private boolean unanswered;

    private static boolean pressed() {
        return mc.gameSettings.keyBindForward.isKeyDown() || mc.gameSettings.keyBindBack.isKeyDown() || mc.gameSettings.keyBindLeft.isKeyDown()
                || mc.gameSettings.keyBindRight.isKeyDown();
    }

    void input() {
        if (!this.on || this.realBlocks || !this.ghosts.isEmpty() || this.waiting <= 0 && this.turning <= 0 && !this.unanswered || !mc.thePlayer.onGround) {
            return;
        }
        net.minecraft.util.MovementInput keys = mc.thePlayer.movementInput;
        if (keys.moveForward == 0.0F && keys.moveStrafe == 0.0F) {
            return;
        }
        double way = Math.toRadians(mc.thePlayer.rotationYaw) + Math.atan2(-keys.moveStrafe, keys.moveForward);
        double far = SLIDES * (Math.hypot(mc.thePlayer.motionX, mc.thePlayer.motionZ) + PUSH);
        net.minecraft.util.AxisAlignedBB there = mc.thePlayer.getEntityBoundingBox().offset(-Math.sin(way) * far, -0.5, Math.cos(way) * far);
        if (mc.theWorld.getCollidingBoundingBoxes(mc.thePlayer, there).isEmpty()) {
            keys.moveForward = 0.0F;
            keys.moveStrafe = 0.0F;
            keys.jump = false;
        }
    }

    private static final double SLIDES = 2.2;
    private static final double PUSH = 0.13;

    private void layHidden(C08PacketPlayerBlockPlacement place) {
        int blocks = mc.thePlayer.inventory.currentItem;
        PacketUtil.sendPacketNoEvent(new C09PacketHeldItemChange(this.other));
        LockedInventory.swap(36 + blocks, this.other);
        PacketUtil.sendPacketNoEvent(place);
        this.blocks = blocks;
        this.back = true;
    }

    private void handBack() {
        this.back = false;
        LockedInventory.swap(36 + this.blocks, this.other);
        LockedInventory.close();
        PacketUtil.sendPacketNoEvent(new C09PacketHeldItemChange(this.blocks));
    }

    boolean walks() {
        return this.on && LockedInventory.walks() && !LockedInventory.sprintTold();
    }

    void packet(PacketEvent event) {
        if (this.on) {
            LockedInventory.packet(event);
        }
        if (!this.on || event.isCancelled()) {
            return;
        }
        Packet<?> packet = event.getPacket();
        if (event.getType() == EventType.SEND) {
            if (packet instanceof C08PacketPlayerBlockPlacement && ((C08PacketPlayerBlockPlacement) packet).getPlacedBlockDirection() != 255) {
                this.lay(event, (C08PacketPlayerBlockPlacement) packet);
            }
            return;
        }
        if (event.getType() != EventType.RECEIVE || this.since == 0L || !this.holding) {
            return;
        }
        if (packet instanceof S08PacketPlayerPosLook || PacketQueue.endsWorld(packet)) {
            this.holding = false;
            this.letAllGo();
            this.ending = packet instanceof S08PacketPlayerPosLook ? "GHOST_BLOCK: the server put you back" : "";
            return;
        }
        if (atlas.management.ConfirmOrder.mayPass(packet)) {
            return;
        }
        if (packet instanceof S23PacketBlockChange && this.first != null && this.first.equals(((S23PacketBlockChange) packet).getBlockPosition())) {
            IBlockState now = ((S23PacketBlockChange) packet).getBlockState();
            this.first = null;
            if (now != null && now.getBlock() != Blocks.air) {
                this.realBlocks = true;
                this.holding = false;
                this.letAllGo();
                ChatUtil.sendFormatted(String.format("%s%s: &eblocks stay here, so this is plain bridging, nothing is held back&r", Atlas.clientName, this.fly.getName()));
                return;
            }
        }
        if (this.held.size() >= 4000 || !PacketHub.take(event, NAME)) {
            if (!event.isCancelled()) {
                this.letAllGo();
            }
            return;
        }
        this.held.add(new Held(packet, PacketQueue.originOf(event)), packet instanceof S32PacketConfirmTransaction);
        if (!this.on || !this.holding) {
            this.letAllGo();
        }
    }

    String suffix() {
        return this.realBlocks ? "Ghost: real blocks" : this.waiting > 0 ? "Ghost ..." : !this.on || this.since == 0L ? "Ghost"
                : this.late ? "&cGhost" : "&cGhost " + Math.max(0L, (LONGEST_MS - (System.currentTimeMillis() - this.since)) / 1000L) + "s";
    }
}
