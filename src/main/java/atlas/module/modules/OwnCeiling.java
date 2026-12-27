package atlas.module.modules;

import atlas.Atlas;
import atlas.event.types.EventType;
import atlas.events.PacketEvent;
import atlas.management.RotationHelper;
import atlas.mixin.IAccessorEntityLivingBase;
import atlas.mixin.IAccessorPlayerControllerMP;
import atlas.module.extra.HeldArrivals;
import atlas.module.extra.LockedInventory;
import atlas.sim.PlayerSim;
import atlas.sim.SimPlayer;
import atlas.sim.SimWorlds;
import atlas.util.Auras;
import atlas.util.ChatUtil;
import atlas.util.ItemUtil;
import atlas.util.MoveUtil;
import atlas.util.PacketUtil;
import atlas.util.Ping;
import atlas.util.RunningCeiling;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.client.C0APacketAnimation;
import net.minecraft.network.play.server.S23PacketBlockChange;
import net.minecraft.potion.Potion;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;

final class OwnCeiling implements RunningCeiling.World {
    private static final Minecraft mc = Minecraft.getMinecraft();

    private static final int PRIORITY = 3;
    private static final double REACH = 4.5;

    private static final int HOLD = 12;

    private final Speed module;
    private RunningCeiling run;
    private RunningCeiling.Out out;
    private PlayerSim.World world;
    private volatile int pulls;
    private int seen;
    private int slotBefore = -1;
    private int sinceBlock;
    private int used;
    private boolean told;

    private static final long ANSWER_MOST = 2500L;
    private static final long REFUSED_PAUSE = 4000L;
    private static final long PULLED_PAUSE = 1500L;
    private final java.util.Map<BlockPos, Long> laid = new java.util.concurrent.ConcurrentHashMap<BlockPos, Long>();
    private volatile boolean refused;
    private long pausedUntil;

    private static final int FIRST_LIFE = 1050;
    private static final int LIFE = 430;
    private final HeldArrivals hold = new HeldArrivals("SpeedCeiling", "Speed", FIRST_LIFE, "the ceiling stands until you are past it");
    private boolean ghost;
    private boolean swapped;
    private boolean wants;
    private int blocks;
    private int other;
    private long delay;

    OwnCeiling(Speed module) {
        this.module = module;
    }

    void pulledBack() {
        this.pulls++;
    }

    void stop() {
        this.ghostOver();
        if (this.wants) {
            this.wants = false;
            LockedInventory.want(this, false);
        }
        this.run = null;
        this.out = null;
        this.used = 0;
        this.told = false;
        this.takeBack();
    }

    private void takeBack() {
        if (this.slotBefore >= 0 && mc.thePlayer != null) {
            mc.thePlayer.inventory.currentItem = this.slotBefore;
        }
        this.slotBefore = -1;
    }

    void newWorld() {
        this.hold.forget();
        this.swapped = false;
        this.run = null;
        this.out = null;
    }

    void packet(PacketEvent event) {
        if (this.wants) {
            LockedInventory.packet(event);
        }
        if (event.getType() == EventType.RECEIVE) {
            if (event.getPacket() instanceof S23PacketBlockChange) {
                S23PacketBlockChange told = (S23PacketBlockChange) event.getPacket();
                Long at = this.laid.isEmpty() ? null : this.laid.remove(told.getBlockPosition());
                if (at != null && System.currentTimeMillis() - at < ANSWER_MOST && told.getBlockState().getBlock().getMaterial() == Material.air) {
                    this.refused = true;
                }
            }
            this.hold.offer(event);
        }
    }

    private void ghostOver() {
        if (this.swapped) {
            this.swapBack();
        }
        if (this.hold.isOn()) {
            this.hold.end();
        }
    }

    private void swapBack() {
        this.swapped = false;
        LockedInventory.swap(36 + this.blocks, this.other);
        LockedInventory.close();
        hand(this.blocks);
    }

    private static void hand(int slot) {
        mc.thePlayer.inventory.currentItem = slot;
        ((IAccessorPlayerControllerMP) mc.playerController).callSyncCurrentPlayItem();
    }

    private boolean ghostReady() {
        if (!this.wants) {
            this.wants = true;
            LockedInventory.want(this, true);
        }
        LockedInventory.tick();
        this.blocks = -1;
        for (int slot = 0; slot < 9 && this.blocks < 0; slot++) {
            ItemStack stack = mc.thePlayer.inventory.getStackInSlot(slot);
            if (ItemUtil.isBlock(stack) && stack.stackSize > 1 && ((ItemBlock) stack.getItem()).getBlock().isFullBlock()) {
                this.blocks = slot;
            }
        }
        this.other = GhostWalk.other();
        return this.blocks >= 0 && this.other >= 0 && LockedInventory.isLocked();
    }

    void tick(boolean may) {
        this.out = null;
        boolean back = this.swapped;
        if (!back) {
            this.hold.pump();
        }
        if (++this.sinceBlock > HOLD) {
            this.takeBack();
        }
        if (!may || mc.currentScreen != null || mc.thePlayer.isUsingItem() || Auras.target() != null || !SimPlayer.supported(mc.thePlayer)
                || RotationHelper.askedByOther(this, PRIORITY)) {
            this.ghostOver();
            this.run = null;
            this.used = 0;
            return;
        }
        boolean ghosts = this.module.ceilingGhost.getValue();
        if (this.run == null || ghosts != this.ghost) {
            this.ghostOver();
            this.ghost = ghosts;
            this.run = new RunningCeiling();
            this.run.ghost = ghosts;
            this.run.sway = !ghosts;
            this.run.firstPostLow = !ghosts;
        }
        if (!ghosts && this.wants) {
            this.wants = false;
            LockedInventory.want(this, false);
        }
        boolean ready = ghosts && this.ghostReady();
        if (ghosts && !this.run.isUp() && this.hold.isOn() && !back) {
            this.hold.end();
        }
        if (this.pulls != this.seen) {
            this.seen = this.pulls;
            this.run.pulledBack();
            this.pausedUntil = System.currentTimeMillis() + PULLED_PAUSE;
        }
        if (this.refused) {
            this.refused = false;
            this.laid.clear();
            this.run.pulledBack();
            this.pausedUntil = System.currentTimeMillis() + REFUSED_PAUSE;
        }
        int stock = ghosts ? ready ? 99 : 0 : Math.min(this.stock(), this.module.ceilingBlocks.getValue() - this.used);
        boolean paused = System.currentTimeMillis() < this.pausedUntil;
        if (paused) {
            stock = 0;
        }
        if (ghosts && (this.blocks < 0 || this.other < 0) && !this.told) {
            this.told = true;
            ChatUtil.sendFormatted(String.format("%s%s: &e%s&r", Atlas.clientName, this.module.getName(), this.blocks < 0 ? "a stack of full blocks in the hotbar is needed" : "a free hotbar slot, a sword or a tool is needed too"));
        } else if (!ghosts && !paused && stock <= 5 && !this.told) {
            this.told = true;
            ChatUtil.sendFormatted(String.format("%s%s: &e%s&r", Atlas.clientName, this.module.getName(), this.used > 0 ? "out of blocks for the ceiling" : "a stack of blocks in the hotbar is needed for the ceiling"));
        }
        this.world = SimWorlds.cached(SimPlayer.world(mc.theWorld, mc.thePlayer));
        RunningCeiling.Out next = this.run.tick(this, mc.thePlayer.posX, mc.thePlayer.posY, mc.thePlayer.posZ, mc.thePlayer.onGround,
                mc.thePlayer.isSprinting(), RotationHelper.serverYaw(), -way(), stock);
        float[] look = RotationHelper.request(this, next.yaw, next.pitch, PRIORITY, RotationHelper.MOVE_LOOK, false, RotationHelper.NO_LIMIT,
                RotationHelper.NO_LIMIT);
        if (back) {
            this.swapBack();
        }
        if (look == null) {
            if (next.click != null) {
                this.run.missed();
            }
            return;
        }
        this.out = next;
        if (ghosts && next.ready) {
            if (this.slotBefore < 0) {
                this.slotBefore = mc.thePlayer.inventory.currentItem;
            }
            this.sinceBlock = 0;
            hand(this.other);
        }
        if (next.click != null && !this.click(next, look)) {
            this.run.missed();
        }
    }

    private static float way() {
        return MoveUtil.adjustYaw(mc.thePlayer.rotationYaw, MoveUtil.getForwardValue(), MoveUtil.getLeftValue());
    }

    private boolean click(RunningCeiling.Out next, float[] look) {
        int slot = this.ghost ? this.blocks : this.slot();
        if (slot < 0) {
            return false;
        }
        BlockPos at = new BlockPos(next.click[0], next.click[1], next.click[2]);
        EnumFacing face = EnumFacing.getFront(next.face);
        Vec3 eye = mc.thePlayer.getPositionEyes(1.0F);
        double yaw = Math.toRadians(look[0]);
        double pitch = Math.toRadians(look[1]);
        Vec3 end = eye.addVector(-Math.sin(yaw) * Math.cos(pitch) * REACH, -Math.sin(pitch) * REACH, Math.cos(yaw) * Math.cos(pitch) * REACH);
        MovingObjectPosition over = mc.theWorld.rayTraceBlocks(eye, end);
        if (over == null || !at.equals(over.getBlockPos()) || over.sideHit != face) {
            return false;
        }
        if (this.ghost) {
            this.layGhost(next, at, face, over.hitVec);
            return true;
        }
        if (mc.thePlayer.inventory.currentItem != slot) {
            if (this.slotBefore < 0) {
                this.slotBefore = mc.thePlayer.inventory.currentItem;
            }
            mc.thePlayer.inventory.currentItem = slot;
        }
        ItemStack held = mc.thePlayer.inventory.getStackInSlot(slot);
        if (!mc.playerController.onPlayerRightClick(mc.thePlayer, mc.theWorld, held, at, face, over.hitVec)) {
            return false;
        }
        mc.thePlayer.swingItem();
        this.sinceBlock = 0;
        if (this.laid.size() > 200) {
            this.laid.clear();
        }
        this.laid.put(at.offset(face), System.currentTimeMillis());
        this.used++;
        return true;
    }

    private void layGhost(RunningCeiling.Out next, BlockPos at, EnumFacing face, Vec3 hit) {
        int trip = Math.max(0, Ping.own());
        if (next.start == 0) {
            this.delay = Math.max(100, FIRST_LIFE - trip);
            this.hold.begin(this.delay);
            hand(this.other);
            LockedInventory.swap(36 + this.blocks, this.other);
            this.swapped = true;
        } else if (mc.thePlayer.inventory.currentItem != this.blocks) {
            hand(this.blocks);
        }
        ItemStack stack = mc.thePlayer.inventory.getStackInSlot(this.blocks);
        PacketUtil.sendPacketNoEvent(new C0APacketAnimation());
        PacketUtil.sendPacketNoEvent(new C08PacketPlayerBlockPlacement(at, face.getIndex(), stack, (int) ((hit.xCoord - at.getX()) * 16.0) / 16.0F,
                (int) ((hit.yCoord - at.getY()) * 16.0) / 16.0F, (int) ((hit.zCoord - at.getZ()) * 16.0) / 16.0F));
        mc.theWorld.setBlockState(at.offset(face), ((ItemBlock) stack.getItem()).getBlock().getDefaultState());
        this.sinceBlock = 0;
        int least = Math.max(150, LIFE - trip);
        if (next.start < 0 && this.run.since > 3 && this.delay > least) {
            this.delay = Math.max(least, this.delay - 40);
            this.hold.delay(this.delay);
        }
    }

    private static int spare() {
        return Math.max(5, 2 + Math.max(0, Ping.own()) / 60);
    }

    private static boolean usable(int slot) {
        ItemStack stack = mc.thePlayer.inventory.getStackInSlot(slot);
        return ItemUtil.isBlock(stack) && stack.stackSize > spare();
    }

    private int slot() {
        int held = mc.thePlayer.inventory.currentItem;
        if (usable(held)) {
            return held;
        }
        for (int slot = 0; slot < 9; slot++) {
            if (usable(slot)) {
                return slot;
            }
        }
        return -1;
    }

    private int stock() {
        int all = 0;
        for (int slot = 0; slot < 9; slot++) {
            if (usable(slot)) {
                all += mc.thePlayer.inventory.getStackInSlot(slot).stackSize - spare();
            }
        }
        return all;
    }

    void input() {
        if (this.out == null) {
            return;
        }
        mc.thePlayer.movementInput.moveForward = this.out.forward;
        mc.thePlayer.movementInput.moveStrafe = this.out.strafe;
        mc.thePlayer.movementInput.jump = this.out.jump;
        mc.thePlayer.movementInput.sneak = false;
    }

    void step() {
        if (this.out == null) {
            return;
        }
        if (this.out.jump) {
            ((IAccessorEntityLivingBase) mc.thePlayer).setJumpTicks(0);
        }
        boolean sprint = this.out.sprint && !(this.wants && LockedInventory.walks()) && mc.thePlayer.movementInput.moveForward >= 0.8F && !mc.thePlayer.isCollidedHorizontally
                && !mc.thePlayer.isPotionActive(Potion.blindness);
        if (sprint != mc.thePlayer.isSprinting()) {
            mc.thePlayer.setSprinting(sprint);
        }
    }

    @Override
    public boolean solid(int x, int y, int z) {
        BlockPos at = new BlockPos(x, y, z);
        return !mc.theWorld.getBlockState(at).getBlock().isReplaceable(mc.theWorld, at);
    }

    @Override
    public double[][] ahead(float yaw, int ticks, boolean jumpFirst) {
        PlayerSim sim = SimPlayer.state(mc.thePlayer);
        sim.jumpTicks = 0;
        PlayerSim.Input keys = new PlayerSim.Input();
        keys.yaw = yaw;
        keys.forward = 1.0F;
        keys.sprint = true;
        double[][] path = new double[ticks][];
        for (int i = 0; i < ticks; i++) {
            keys.jump = jumpFirst && i == 0;
            sim.stage = PlayerSim.Stage.START;
            sim.tick(this.world, keys);
            path[i] = new double[]{sim.x(), sim.y(), sim.z(), sim.onGround ? 1.0 : 0.0, sim.collidedHorizontally ? 1.0 : 0.0};
        }
        return path;
    }

    String state() {
        return this.run == null ? "off" : this.run.starts + " starts, " + this.run.hops + " hops, " + this.run.placed + " blocks, lost " + this.run.lost;
    }
}
