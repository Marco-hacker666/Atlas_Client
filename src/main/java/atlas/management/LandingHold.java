package atlas.management;

import atlas.Atlas;
import atlas.event.EventTarget;
import atlas.event.types.EventType;
import atlas.event.types.Priority;
import atlas.events.LoadWorldEvent;
import atlas.events.TickEvent;
import atlas.mixin.IAccessorNetworkManager;
import atlas.module.Module;
import atlas.module.modules.Clutch;
import atlas.module.modules.FastPlace;
import atlas.module.modules.Scaffold;
import atlas.util.ActionLedger;
import atlas.util.DiagNotes;
import io.netty.util.concurrent.Future;
import io.netty.util.concurrent.GenericFutureListener;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C00PacketKeepAlive;
import net.minecraft.network.play.client.C01PacketChatMessage;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.client.C0FPacketConfirmTransaction;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MathHelper;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

public final class LandingHold {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final LandingHold INSTANCE = new LandingHold();

    private static final long CEILING_MS = 400L;
    private static final int MOVES_A_TICK = 2;

    private static final int TOLD_TICKS = 14;

    private static final class Held {
        final Packet<?> packet;
        final GenericFutureListener<? extends Future<? super Void>>[] listeners;

        Held(Packet<?> packet, GenericFutureListener<? extends Future<? super Void>>[] listeners) {
            this.packet = packet;
            this.listeners = listeners;
        }
    }

    private final LandingWait wait = new LandingWait();
    private final ArrayDeque<Held> queue = new ArrayDeque<Held>();
    private boolean letting;
    private int tick;
    private int releaseAt;
    private long since;
    private int movesThisTick;

    private int drainedAt = -1000;
    private int lastWait = -1000;
    private int waits;
    private int corrected;

    private LandingHold() {
        PacketHolds.register(() -> {
            synchronized (this) {
                return this.queue.isEmpty() ? null : new PacketHolds.Hold("FastPlace", PacketHolds.Direction.OUT,
                        this.queue.size(), this.since, "landing on fresh blocks", "after 1-2 ticks");
            }
        }, new PacketHolds.Lease() {
            @Override
            public String owner() {
                return null;
            }

            @Override
            public long ceilingMs() {
                return CEILING_MS;
            }

            @Override
            public void expire() {
                LandingHold.this.letGo(Integer.MAX_VALUE);
            }
        });
    }

    public static LandingHold get() {
        return INSTANCE;
    }

    private static boolean on(Class<? extends Module> type) {
        Module module = Atlas.moduleManager == null ? null : Atlas.moduleManager.modules.get(type);
        return module != null && module.isEnabled();
    }

    private static boolean active() {
        if (mc.thePlayer == null || mc.theWorld == null || Atlas.moduleManager == null) {
            return false;
        }
        FastPlace place = (FastPlace) Atlas.moduleManager.modules.get(FastPlace.class);
        return place != null && place.landingWait.getValue() && (place.isEnabled() || on(Clutch.class)) && !on(Scaffold.class);
    }

    public static boolean takes(Packet<?> packet, GenericFutureListener<? extends Future<? super Void>>[] listeners) {
        try {
            return INSTANCE.take(packet, listeners);
        } catch (RuntimeException e) {
            System.err.println("[Atlas] LandingHold threw, nothing held:");
            e.printStackTrace();
            INSTANCE.letGo(Integer.MAX_VALUE);
            return false;
        }
    }

    private synchronized boolean take(Packet<?> packet, GenericFutureListener<? extends Future<? super Void>>[] listeners) {
        boolean step = packet instanceof C03PacketPlayer;
        if (!this.letting) {
            if (packet instanceof C00PacketKeepAlive || packet instanceof C01PacketChatMessage) {
                return false;
            }
            if (!this.queue.isEmpty()) {
                this.queue.add(new Held(packet, listeners));
                return true;
            }
            boolean ours = step && mc.isCallingFromMinecraftThread() && active();
            int ticks = !ours ? 0 : this.drainedAt == this.tick && this.movesThisTick >= MOVES_A_TICK ? 1
                    : ((C03PacketPlayer) packet).isOnGround() ? this.wait.ticks(under(mc.thePlayer), this.tick) : 0;
            if (ticks > 0) {
                if (this.drainedAt != this.tick) {
                    this.waits++;
                    this.lastWait = this.tick;
                    DiagNotes.note("Landing", "waits " + ticks + "t: landed on a fresh block on a fresh block at "
                            + MathHelper.floor_double(mc.thePlayer.posX) + "," + (MathHelper.floor_double(mc.thePlayer.posY - 0.01))
                            + "," + MathHelper.floor_double(mc.thePlayer.posZ));
                }
                ActionLedger.note("FastPlace", "held-send");
                this.releaseAt = this.tick + ticks;
                this.since = System.currentTimeMillis();
                this.queue.add(new Held(packet, listeners));
                return true;
            }
        }
        if (step) {
            this.movesThisTick++;
        } else if (packet instanceof C08PacketPlayerBlockPlacement) {
            this.placed((C08PacketPlayerBlockPlacement) packet);
        }
        return false;
    }

    private void placed(C08PacketPlayerBlockPlacement packet) {
        ItemStack stack = packet.getStack();
        if (packet.getPlacedBlockDirection() == 255 || stack == null || !(stack.getItem() instanceof ItemBlock)) {
            return;
        }
        BlockPos on = packet.getPosition();
        BlockPos at = on.offset(EnumFacing.getFront(packet.getPlacedBlockDirection()));
        this.wait.placed(cell(at), cell(on), this.tick);
    }

    private static LandingWait.Cell cell(BlockPos pos) {
        return new LandingWait.Cell(pos.getX(), pos.getY(), pos.getZ());
    }

    private static List<LandingWait.Cell> under(EntityPlayerSP player) {
        List<LandingWait.Cell> cells = new ArrayList<LandingWait.Cell>();
        AxisAlignedBB box = player.getEntityBoundingBox();
        int y = MathHelper.floor_double(box.minY - 0.01);
        for (int x = MathHelper.floor_double(box.minX); x <= MathHelper.floor_double(box.maxX - 1.0E-7); x++) {
            for (int z = MathHelper.floor_double(box.minZ); z <= MathHelper.floor_double(box.maxZ - 1.0E-7); z++) {
                Block block = mc.theWorld.getBlockState(new BlockPos(x, y, z)).getBlock();
                if (block.getMaterial() != Material.air && block.getMaterial().blocksMovement()) {
                    cells.add(new LandingWait.Cell(x, y, z));
                }
            }
        }
        return cells;
    }

    private synchronized void letGo(int steps) {
        if (this.queue.isEmpty()) {
            return;
        }
        if (mc.getNetHandler() == null) {
            this.queue.clear();
            return;
        }
        IAccessorNetworkManager link = (IAccessorNetworkManager) mc.getNetHandler().getNetworkManager();
        this.letting = true;
        int sent = 0;
        try {
            while (!this.queue.isEmpty()) {
                Held next = this.queue.peek();
                if (next.packet instanceof C03PacketPlayer && steps-- <= 0) {
                    break;
                }
                this.queue.poll();
                link.callDispatchPacket(next.packet, next.listeners);
                sent++;
            }
        } finally {
            this.letting = false;
            this.drainedAt = this.tick;
            this.since = System.currentTimeMillis();
        }
        if (sent > 0) {
            ActionLedger.note("FastPlace", "release", sent);
        }
    }

    public static void onCorrection() {
        INSTANCE.correction();
    }

    private synchronized void correction() {
        this.queue.removeIf(held -> !BlinkManager.outlivesCorrection(held.packet));
        this.letGo(Integer.MAX_VALUE);
        this.wait.clear();
        if (this.tick - this.lastWait <= TOLD_TICKS) {
            this.corrected++;
            DiagNotes.note("Landing", "corrected all the same, " + (this.tick - this.lastWait) + "t after the wait ("
                    + this.corrected + " of " + this.waits + ")");
            this.lastWait = -1000;
        }
    }

    @EventTarget(Priority.HIGHEST)
    public void onTick(TickEvent event) {
        if (event.getType() != EventType.PRE) {
            return;
        }
        synchronized (this) {
            this.tick++;
            this.movesThisTick = 0;
            if (!this.queue.isEmpty() && (this.tick >= this.releaseAt || !active())) {
                this.letGo(active() ? MOVES_A_TICK : Integer.MAX_VALUE);
                this.releaseAt = this.tick;
            }
        }
    }

    @EventTarget(Priority.HIGHEST)
    public void onWorld(LoadWorldEvent event) {
        synchronized (this) {
            this.queue.removeIf(held -> !(held.packet instanceof C0FPacketConfirmTransaction));
            if (event.getWorld() == null) {
                this.queue.clear();
            }
            this.letGo(Integer.MAX_VALUE);
            this.wait.clear();
            if (this.waits > 0) {
                DiagNotes.note("Landing", "this world: " + this.waits + " waits, " + this.corrected + " corrected all the same");
            }
            this.waits = 0;
            this.corrected = 0;
            this.lastWait = -1000;
        }
    }
}
