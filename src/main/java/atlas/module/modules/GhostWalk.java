package atlas.module.modules;

import atlas.Atlas;
import atlas.event.types.EventType;
import atlas.events.PacketEvent;
import atlas.management.PacketHolds;
import atlas.module.extra.PacketQueue;
import atlas.property.Property;
import atlas.util.ChatUtil;
import atlas.util.KeyBindUtil;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.server.S00PacketKeepAlive;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.network.play.server.S23PacketBlockChange;
import net.minecraft.util.BlockPos;

import java.util.LinkedHashMap;
import java.util.Map;

final class GhostWalk {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final String NAME = "FlyGhost";

    private static final long LONGEST_MS = 40000L;

    private final Fly fly;
    private final PacketQueue held = new PacketQueue(NAME, true);
    private volatile boolean on;

    private volatile boolean holding;
    private volatile long since;

    private volatile BlockPos first;
    private volatile String ending;

    private boolean borrowed;

    private volatile boolean realBlocks;

    GhostWalk(Fly fly) {
        this.fly = fly;
        PacketHolds.register(() -> {
            int count = this.held.size();
            return count == 0 ? null : new PacketHolds.Hold(NAME, PacketHolds.Direction.IN, count, this.since,
                    "everything, for the blocks taken back", "when switched off, " + LONGEST_MS / 1000L + "s at most, on a correction");
        }, new PacketHolds.Lease() {
            @Override
            public String owner() {
                return fly.getName();
            }

            @Override
            public long ceilingMs() {
                return LONGEST_MS + PacketHolds.LEASE_MARGIN_MS;
            }

            @Override
            public void expire() {
                held.release();
            }
        });
    }

    private static Scaffold scaffold() {
        return (Scaffold) Atlas.moduleManager.modules.get(Scaffold.class);
    }

    private static boolean hasBlocks() {
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = mc.thePlayer.inventory.getStackInSlot(slot);
            if (stack != null && stack.getItem() instanceof ItemBlock) {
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
        this.say("GHOST_BLOCK only works where you can NOT place blocks. Where you can, use Scaffold.");
        Scaffold scaffold = scaffold();
        this.borrow(scaffold);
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

        this.held.releaseAndStop(() -> this.on = false);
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
        if (this.on) {
            this.ending = "";
        }
    }

    void tick() {
        if (this.borrowed) {
            scaffold().jumpBuildsUp.override(Property.Source.TRIAL, NAME, KeyBindUtil.isKeyDown(mc.gameSettings.keyBindJump.getKeyCode()) && mc.currentScreen == null);
        }
        if (this.on && this.holding && this.since > 0L && System.currentTimeMillis() - this.since > LONGEST_MS) {
            this.ending = "GHOST_BLOCK: time is up, the blocks are gone";
        }
        if (this.on && !hasBlocks()) {
            this.ending = "GHOST_BLOCK: no blocks left";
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

    void packet(PacketEvent event) {
        if (!this.on || event.isCancelled()) {
            return;
        }
        Packet<?> packet = event.getPacket();
        if (event.getType() == EventType.SEND) {
            if (this.since == 0L && packet instanceof C08PacketPlayerBlockPlacement
                    && ((C08PacketPlayerBlockPlacement) packet).getPlacedBlockDirection() != 255) {
                C08PacketPlayerBlockPlacement place = (C08PacketPlayerBlockPlacement) packet;
                this.first = place.getPosition().offset(net.minecraft.util.EnumFacing.getFront(place.getPlacedBlockDirection()));
                this.since = System.currentTimeMillis();
            }
            return;
        }
        if (event.getType() != EventType.RECEIVE || this.since == 0L || !this.holding) {
            return;
        }
        if (packet instanceof S08PacketPlayerPosLook || PacketQueue.endsWorld(packet)) {
            this.on = false;
            this.held.release();
            this.ending = packet instanceof S08PacketPlayerPosLook ? "GHOST_BLOCK: the server put you back" : "";
            return;
        }
        if (packet instanceof S00PacketKeepAlive) {
            return;
        }
        if (packet instanceof S23PacketBlockChange && this.first != null && this.first.equals(((S23PacketBlockChange) packet).getBlockPosition())) {
            IBlockState now = ((S23PacketBlockChange) packet).getBlockState();
            this.first = null;
            if (now != null && now.getBlock() != Blocks.air) {
                this.realBlocks = true;
                this.held.releaseAndStop(() -> this.holding = false);
                ChatUtil.sendFormatted(String.format("%s%s: &eblocks stay here, so this is plain bridging, nothing is held back&r", Atlas.clientName, this.fly.getName()));
                return;
            }
        }
        if (!this.held.hold(event) && !event.isCancelled()) {
            this.held.release();
            this.ending = "GHOST_BLOCK: too much to hold back";
        } else if (!this.on || !this.holding) {
            this.held.release();
        }
    }

    String suffix() {
        if (!this.on || this.since == 0L || !this.holding) {
            return this.realBlocks ? "Ghost: real blocks" : "Ghost";
        }
        return "&cGhost " + Math.max(0L, (LONGEST_MS - (System.currentTimeMillis() - this.since)) / 1000L) + "s";
    }
}
