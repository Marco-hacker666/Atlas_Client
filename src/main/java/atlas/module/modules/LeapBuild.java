package atlas.module.modules;

import atlas.event.types.EventType;
import atlas.events.PacketEvent;
import atlas.management.RotationHelper;
import atlas.mixin.IAccessorPlayerControllerMP;
import atlas.util.ItemUtil;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.server.S22PacketMultiBlockChange;
import net.minecraft.network.play.server.S23PacketBlockChange;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Places the few blocks a leap needs to start: a roof over his head, or a ladder at his feet. */
final class LeapBuild {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final int PRIORITY = 5;
    private static final float FULL_TURN = 360.0F;
    private static final double REACH = 4.4;
    private static final int LONGEST = 160;
    private static final double[] SPOTS = {0.5, 0.3, 0.7, 0.15, 0.85};
    private static final double MIDDLE = 0.12;
    private static final double STILL = 0.04;

    private static final class Step {
        private final BlockPos at;
        private final EnumFacing side;
        private final boolean ladder;
        /** Clicked, and what the server said to it. */
        private volatile boolean placed;
        private volatile boolean confirmed;

        private Step(BlockPos at, EnumFacing side, boolean ladder) {
            this.at = at;
            this.side = side;
            this.ladder = ladder;
        }

        private BlockPos against() {
            return this.at.offset(this.side.getOpposite());
        }
    }

    private final List<Step> steps = new CopyOnWriteArrayList<Step>();
    /** Each block only once the server has the one before: Hawk looks at a click before the server has done the last one. */
    private final boolean oneByOne;
    private volatile boolean busy;
    private boolean done;
    private String failed;
    private int ticks;
    private int slotBefore = -1;
    private boolean jump;
    private boolean steers;
    private float lookYaw;
    private BlockPos stand;
    /** Where he goes when everything stands. */
    private BlockPos goal;

    LeapBuild(boolean oneByOne) {
        this.oneByOne = oneByOne;
    }

    boolean busy() {
        return this.busy;
    }

    /** The server always tells what stands there after a click. Off the thread of the game. */
    void packet(PacketEvent event) {
        if (!this.busy || event.getType() != EventType.RECEIVE) {
            return;
        }
        if (event.getPacket() instanceof S23PacketBlockChange) {
            S23PacketBlockChange change = (S23PacketBlockChange) event.getPacket();
            this.told(change.getBlockPosition(), change.getBlockState().getBlock());
        } else if (event.getPacket() instanceof S22PacketMultiBlockChange) {
            for (S22PacketMultiBlockChange.BlockUpdateData change : ((S22PacketMultiBlockChange) event.getPacket()).getChangedBlocks()) {
                this.told(change.getPos(), change.getBlockState().getBlock());
            }
        }
    }

    private void told(BlockPos at, Block block) {
        for (Step step : this.steps) {
            if (step.placed && step.at.equals(at)) {
                step.confirmed = step.ladder ? block == Blocks.ladder : block.isFullBlock();
                step.placed = step.confirmed;
            }
        }
    }

    /** Everything stands, and the server had the time to say no. */
    boolean done() {
        return this.done;
    }

    String failed() {
        return this.failed;
    }

    static BlockPos feet() {
        return new BlockPos(MathHelper.floor_double(mc.thePlayer.posX), MathHelper.floor_double(mc.thePlayer.posY + 0.01), MathHelper.floor_double(mc.thePlayer.posZ));
    }

    private static boolean full(BlockPos at) {
        return mc.theWorld.getBlockState(at).getBlock().isFullBlock();
    }

    private static boolean empty(BlockPos at) {
        Block block = mc.theWorld.getBlockState(at).getBlock();
        return block.isReplaceable(mc.theWorld, at) && !block.getMaterial().isLiquid();
    }

    /** A block two above the ground over the place he stands on, held by what is there or by a post beside it. */
    boolean roof(BlockPos stand, EnumFacing ahead) {
        BlockPos roof = stand.up(2);
        List<Step> best = null;
        if (empty(roof) && empty(roof.up())) {
            for (EnumFacing side : EnumFacing.HORIZONTALS) {
                if (full(roof.offset(side))) {
                    best = new ArrayList<Step>();
                    break;
                }
            }
            for (EnumFacing side : EnumFacing.HORIZONTALS) {
                if (best != null && best.isEmpty() || side == ahead) {
                    continue;
                }
                List<Step> post = this.post(stand.offset(side), 3);
                if (post != null && (best == null || post.size() < best.size())) {
                    best = post;
                }
            }
        }
        if (best == null) {
            return this.fail("no room for a roof here");
        }
        BlockPos last = best.isEmpty() ? null : best.get(best.size() - 1).at;
        for (EnumFacing side : EnumFacing.HORIZONTALS) {
            if (last != null ? roof.offset(side).equals(last) : full(roof.offset(side))) {
                best.add(new Step(roof, side.getOpposite(), false));
                break;
            }
        }
        return this.begin(stand, best);
    }

    /** What is missing for a post this high, or null if something stands in its way. */
    private List<Step> post(BlockPos foot, int high) {
        List<Step> post = new ArrayList<Step>();
        for (int up = 0; up < high; up++) {
            BlockPos at = foot.up(up);
            if (full(at)) {
                post.clear();
            } else if (empty(at)) {
                post.add(new Step(at, EnumFacing.UP, false));
            } else {
                return null;
            }
        }
        return !post.isEmpty() && full(post.get(0).against()) ? post : null;
    }

    /**
     * A ladder in the place beside him, into which he walks once the server has it. Around his own feet the server might not know of
     * it yet when he already hangs in it.
     */
    boolean ladder(BlockPos stand, EnumFacing ahead) {
        List<Step> best = null;
        BlockPos into = null;
        for (EnumFacing side : new EnumFacing[]{ahead.getOpposite(), ahead.rotateY(), ahead.rotateYCCW(), ahead}) {
            BlockPos at = stand.offset(side);
            if (!empty(at) || !empty(at.up()) || !full(at.down())) {
                continue;
            }
            for (EnumFacing wall : new EnumFacing[]{side, side.rotateY(), side.rotateYCCW()}) {
                List<Step> steps = full(at.offset(wall)) ? new ArrayList<Step>() : this.post(at.offset(wall), 1);
                if (steps != null && (best == null || steps.size() + 1 < best.size())) {
                    steps.add(new Step(at, wall.getOpposite(), true));
                    best = steps;
                    into = at;
                }
            }
        }
        if (best == null) {
            return this.fail("no room for a ladder here: it needs two free blocks of ground beside you");
        }
        if (!this.begin(stand, best)) {
            return false;
        }
        this.goal = into;
        return true;
    }

    /** One block on the ground beside him. */
    boolean block(BlockPos stand, EnumFacing side) {
        List<Step> post = this.post(stand.offset(side), 1);
        return post == null ? this.fail("no room for a block here") : this.begin(stand, post);
    }

    private boolean fail(String why) {
        this.stop();
        this.failed = why;
        return false;
    }

    private boolean begin(BlockPos stand, List<Step> steps) {
        int blocks = 0;
        int ladders = 0;
        for (Step step : steps) {
            blocks += step.ladder ? 0 : 1;
            ladders += step.ladder ? 1 : 0;
        }
        if (count(false) < blocks) {
            return this.fail("not enough blocks in the hotbar, " + blocks + " are needed");
        }
        if (count(true) < ladders) {
            return this.fail("no ladder in the hotbar");
        }
        this.stop();
        this.stand = stand;
        this.goal = stand;
        this.steps.addAll(steps);
        this.busy = true;
        return true;
    }

    private static boolean fits(ItemStack stack, boolean ladder) {
        return ladder ? stack != null && stack.stackSize > 0 && stack.getItem() == Item.getItemFromBlock(Blocks.ladder) : ItemUtil.isBlock(stack);
    }

    private static int count(boolean ladder) {
        int count = 0;
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = mc.thePlayer.inventory.getStackInSlot(slot);
            count += fits(stack, ladder) ? stack.stackSize : 0;
        }
        return count;
    }

    private static int slot(boolean ladder) {
        for (int slot = 0; slot < 9; slot++) {
            if (fits(mc.thePlayer.inventory.getStackInSlot(slot), ladder)) {
                return slot;
            }
        }
        return -1;
    }

    void stop() {
        if (this.slotBefore >= 0 && mc.thePlayer != null) {
            mc.thePlayer.inventory.currentItem = this.slotBefore;
        }
        this.slotBefore = -1;
        this.steps.clear();
        this.busy = this.done = this.jump = this.steers = false;
        this.failed = null;
        this.ticks = 0;
    }

    void newWorld() {
        this.slotBefore = -1;
        this.stop();
    }

    /** Whether it has been placed already. */
    private static boolean stands(Step step) {
        return step.ladder ? mc.theWorld.getBlockState(step.at).getBlock() == Blocks.ladder : full(step.at);
    }

    /** Start of a tick. */
    void tick() {
        this.jump = false;
        this.steers = false;
        if (!this.busy) {
            return;
        }
        if (++this.ticks > LONGEST) {
            this.fail("could not place the blocks");
            return;
        }
        if (mc.currentScreen != null) {
            this.fail("stopped");
            return;
        }
        Step step = null;
        for (Step next : this.steps) {
            if (!stands(next)) {
                step = next;
                break;
            }
            if (this.oneByOne && next.placed && !next.confirmed) {
                return;
            }
        }
        if (step == null) {
            for (Step last : this.steps) {
                if (last.placed && !last.confirmed) {
                    return;
                }
            }
            this.stand = this.goal;
            if (mc.thePlayer.onGround && this.settled()) {
                this.stop();
                this.done = true;
            }
            return;
        }
        if (mc.thePlayer.onGround && !this.settled()) {
            return;
        }
        Vec3 spot = spot(step);
        if (spot == null) {
            // the top of the second block is higher than his eyes
            this.jump = mc.thePlayer.onGround && step.side == EnumFacing.UP;
            this.look(this.towards(step), 50.0F);
            return;
        }
        if (RotationHelper.isApplied(this) && this.click(step)) {
            return;
        }
        Vec3 way = spot.subtract(mc.thePlayer.getPositionEyes(1.0F));
        this.look((float) -Math.toDegrees(Math.atan2(way.xCoord, way.zCoord)) + (this.ticks % 2 == 0 ? 0.3F : 0.0F),
                (float) -Math.toDegrees(Math.atan2(way.yCoord, Math.hypot(way.xCoord, way.zCoord))));
    }

    /** His keys count from this look then. */
    private void look(float yaw, float pitch) {
        this.lookYaw = yaw;
        this.steers = RotationHelper.request(this, yaw, pitch, PRIORITY, RotationHelper.MOVE_LOOK, false, RotationHelper.NO_LIMIT, FULL_TURN) != null;
    }

    private float towards(Step step) {
        return (float) -Math.toDegrees(Math.atan2(step.at.getX() + 0.5 - mc.thePlayer.posX, step.at.getZ() + 0.5 - mc.thePlayer.posZ));
    }

    /** A place on the side to click that he can see from here. */
    private static Vec3 spot(Step step) {
        BlockPos against = step.against();
        Vec3 eye = mc.thePlayer.getPositionEyes(1.0F);
        for (double a : SPOTS) {
            for (double b : SPOTS) {
                Vec3 spot = new Vec3(against.getX() + along(step.side.getFrontOffsetX(), a), against.getY() + (step.side.getFrontOffsetY() != 0 ? 1.0 : b),
                        against.getZ() + along(step.side.getFrontOffsetZ(), step.side.getFrontOffsetX() != 0 ? a : b));
                if (spot.distanceTo(eye) <= REACH && meets(eye, eye.add(spot.subtract(eye).normalize()), spot.distanceTo(eye) + 0.2, step)) {
                    return spot;
                }
            }
        }
        return null;
    }

    private static double along(int offset, double part) {
        return offset > 0 ? 1.0 : offset < 0 ? 0.0 : part;
    }

    private static boolean meets(Vec3 eye, Vec3 one, double far, Step step) {
        Vec3 way = one.subtract(eye);
        return meets(mc.theWorld.rayTraceBlocks(eye, eye.addVector(way.xCoord * far, way.yCoord * far, way.zCoord * far), false, false, true), step);
    }

    private static boolean meets(MovingObjectPosition hit, Step step) {
        return hit != null && hit.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK && step.against().equals(hit.getBlockPos()) && hit.sideHit == step.side;
    }

    private boolean click(Step step) {
        double yaw = Math.toRadians(RotationHelper.serverYaw());
        double pitch = Math.toRadians(RotationHelper.serverPitch());
        Vec3 eye = mc.thePlayer.getPositionEyes(1.0F);
        double across = Math.cos(pitch) * REACH;
        MovingObjectPosition hit = mc.theWorld.rayTraceBlocks(eye, eye.addVector(-Math.sin(yaw) * across, -Math.sin(pitch) * REACH, Math.cos(yaw) * across), false,
                false, true);
        int slot = slot(step.ladder);
        if (!meets(hit, step) || slot < 0 || this.inTheWay(step.at)) {
            return false;
        }
        if (this.slotBefore < 0) {
            this.slotBefore = mc.thePlayer.inventory.currentItem;
        }
        mc.thePlayer.inventory.currentItem = slot;
        ((IAccessorPlayerControllerMP) mc.playerController).callSyncCurrentPlayItem();
        // the answer can be there before this returns
        step.confirmed = false;
        step.placed = true;
        if (!mc.playerController.onPlayerRightClick(mc.thePlayer, mc.theWorld, mc.thePlayer.getHeldItem(), hit.getBlockPos(), hit.sideHit, hit.hitVec)) {
            step.placed = false;
            return false;
        }
        mc.thePlayer.swingItem();
        return true;
    }

    private boolean inTheWay(BlockPos at) {
        return mc.thePlayer.getEntityBoundingBox().intersectsWith(new AxisAlignedBB(at, at.add(1, 1, 1)));
    }

    private boolean settled() {
        return this.offMiddle() <= MIDDLE && Math.hypot(mc.thePlayer.motionX, mc.thePlayer.motionZ) <= STILL;
    }

    private double offMiddle() {
        return Math.max(Math.abs(this.stand.getX() + 0.5 - mc.thePlayer.posX), Math.abs(this.stand.getZ() + 0.5 - mc.thePlayer.posZ));
    }

    /** Stays on, or walks to, the middle of his block. */
    void input() {
        if (!this.busy) {
            return;
        }
        float ahead = 0.0F;
        float left = 0.0F;
        double x = MathHelper.clamp_double((this.stand.getX() + 0.5 - mc.thePlayer.posX) * 0.3, -0.12, 0.12) - mc.thePlayer.motionX;
        double z = MathHelper.clamp_double((this.stand.getZ() + 0.5 - mc.thePlayer.posZ) * 0.3, -0.12, 0.12) - mc.thePlayer.motionZ;
        double size = Math.hypot(x, z);
        if (this.offMiddle() > MIDDLE * 0.6 && size > 0.015) {
            double yaw = Math.toRadians(this.steers ? this.lookYaw : mc.thePlayer.rotationYaw);
            double forward = (z * Math.cos(yaw) - x * Math.sin(yaw)) / size;
            double side = (x * Math.cos(yaw) + z * Math.sin(yaw)) / size;
            ahead = Math.abs(forward) > 0.38 ? (float) Math.signum(forward) : 0.0F;
            left = Math.abs(side) > 0.38 ? (float) Math.signum(side) : 0.0F;
        }
        // the last bit slowly, which only somebody who sneaks can do
        boolean near = this.offMiddle() < 0.5;
        mc.thePlayer.movementInput.moveForward = ahead * (near ? 0.3F : 1.0F);
        mc.thePlayer.movementInput.moveStrafe = left * (near ? 0.3F : 1.0F);
        mc.thePlayer.movementInput.sneak = near && (ahead != 0.0F || left != 0.0F);
        mc.thePlayer.movementInput.jump = this.jump;
    }
}
