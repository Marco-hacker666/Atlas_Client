package atlas.module.modules;

import atlas.event.EventTarget;
import atlas.event.types.EventType;
import atlas.event.types.Priority;
import atlas.events.MoveInputEvent;
import atlas.events.PacketEvent;
import atlas.events.RightClickMouseEvent;
import atlas.events.TickEvent;
import atlas.mixin.IAccessorMinecraft;
import atlas.module.Module;
import atlas.util.BlockUtil;
import atlas.util.DiagNotes;
import atlas.util.ItemUtil;
import atlas.util.RotationUtil;
import atlas.property.properties.BooleanProperty;
import atlas.property.properties.FloatProperty;
import atlas.property.properties.IntProperty;
import net.minecraft.block.Block;
import net.minecraft.block.BlockObsidian;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemFishingRod;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.MovingObjectPosition.MovingObjectType;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

public class FastPlace extends Module {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final DecimalFormat df = new DecimalFormat("0.0#", new DecimalFormatSymbols(Locale.US));
    private long delayMS = 0L;
    public final FloatProperty delay = new FloatProperty("delay", 1.0F, 1.0F, 3.0F);
    public final BooleanProperty blocksOnly = new BooleanProperty("blocks-only", true);
    public final BooleanProperty placeFix = new BooleanProperty("place-fix", true).alwaysOn();
    public final BooleanProperty skipObsidian = new BooleanProperty("skip-obsidian", true);
    public final BooleanProperty skipInteractable = new BooleanProperty("skip-interactable", true);

    public final BooleanProperty pauseOnCorrection = new BooleanProperty("pause-on-correction", true);

    public final BooleanProperty skipLanding = new BooleanProperty("skip-landing", true);

    public final IntProperty landingSteps = new IntProperty("landing-steps", 2, 1, 3, this.skipLanding::getValue);

    public final FloatProperty airDelay = new FloatProperty("air-delay", 1.0F, 1.0F, 3.0F);

    public final BooleanProperty walkOut = new BooleanProperty("walk-out", true);

    private static final int CORRECTION_TICKS = 3;
    private volatile boolean corrected;
    private int ticksSinceCorrection = 1000;
    private final FreshStack stack = new FreshStack();

    private static final int STUCK_TICKS = 40;
    private boolean walkingOut;
    private int tick;

    private boolean canPlace() {
        ItemStack stack = mc.thePlayer.getHeldItem();
        if (stack != null) {
            Item item = stack.getItem();
            if (item instanceof ItemFishingRod) {
                return false;
            }
            if (item instanceof ItemBlock) {
                Block block = ((ItemBlock) item).getBlock();
                if (skipObsidian.getValue() && block instanceof BlockObsidian) {
                    return false;
                }
                if (skipInteractable.getValue() && BlockUtil.isInteractable(block)) {
                    return false;
                }
                if (!(Boolean) this.placeFix.getValue()) {
                    return true;
                }
                MovingObjectPosition mop = RotationUtil.rayTrace(
                        mc.thePlayer.rotationYaw, mc.thePlayer.rotationPitch, mc.playerController.getBlockReachDistance(), 1.0F
                );
                return mop != null
                        && mop.typeOfHit == MovingObjectType.BLOCK
                        && ((ItemBlock) item).canPlaceBlockOnSide(mc.theWorld, mop.getBlockPos(), mop.sideHit, mc.thePlayer, stack);
            }
        }
        return !(Boolean) this.blocksOnly.getValue();
    }

    public FastPlace() {
        super("FastPlace", false);
    }

    @EventTarget
    public void onPacket(PacketEvent event) {
        if (this.isEnabled() && event.getType() == EventType.RECEIVE
                && event.getPacket() instanceof net.minecraft.network.play.server.S08PacketPlayerPosLook) {
            this.corrected = true;
        }
        if (this.isEnabled() && event.getType() == EventType.SEND && event.getPacket() instanceof C08PacketPlayerBlockPlacement) {
            C08PacketPlayerBlockPlacement packet = (C08PacketPlayerBlockPlacement) event.getPacket();
            ItemStack held = packet.getStack();
            if (packet.getPlacedBlockDirection() != 255 && held != null && held.getItem() instanceof ItemBlock) {
                BlockPos at = packet.getPosition().offset(EnumFacing.getFront(packet.getPlacedBlockDirection()));
                this.stack.placed(at.getX(), at.getY(), at.getZ(), this.tick);
            }
        }
    }

    private boolean wouldBeRefused() {
        MovingObjectPosition over = mc.objectMouseOver;
        if (!this.skipLanding.getValue() || over == null || over.typeOfHit != MovingObjectType.BLOCK || over.sideHit != EnumFacing.UP
                || mc.thePlayer.onGround || !ItemUtil.isHoldingBlock()) {
            return false;
        }
        BlockPos at = over.getBlockPos().up();
        EntityPlayerSP player = mc.thePlayer;
        return this.stack.refused(at.getX(), at.getY(), at.getZ(), this.tick, player.posX, player.posY, player.posZ,
                player.motionX, player.motionY, player.motionZ, player.width / 2.0, this.landingSteps.getValue());
    }

    @EventTarget(Priority.LOWEST)
    public void onMoveInput(MoveInputEvent event) {
        if (!this.isEnabled() || mc.thePlayer == null || mc.theWorld == null || mc.thePlayer.movementInput == null) {
            return;
        }
        EntityPlayerSP player = mc.thePlayer;
        boolean was = this.walkingOut;
        this.walkingOut = false;
        if (!this.walkOut.getValue() || this.ticksSinceCorrection > STUCK_TICKS || player.noClip || player.capabilities.isFlying) {
            return;
        }
        FlickPlan.Ground ground = (x, y, z) -> {
            BlockPos at = new BlockPos(x, y, z);
            Block block = mc.theWorld.getBlockState(at).getBlock();
            return block.getMaterial().blocksMovement() && block.getCollisionBoundingBox(mc.theWorld, at, mc.theWorld.getBlockState(at)) != null;
        };
        double half = player.width / 2.0;
        if (!WalkOut.inside(ground, player.posX, player.posY, player.posZ, half)) {
            if (was) {
                DiagNotes.note("FastPlace", String.format("out of the block at %.2f %.2f %.2f, %dt after the last pull-back", player.posX,
                        player.posY, player.posZ, this.ticksSinceCorrection));
            }
            return;
        }
        if (atlas.management.Arbiter.catching()) {
            atlas.management.Arbiter.yielded(this.getName());
            return;
        }
        this.walkingOut = true;
        double radians = Math.toRadians(player.rotationYaw);
        double[] way = WalkOut.way(ground, player.posX, player.posY, player.posZ, half, -Math.sin(radians), Math.cos(radians));
        if (!was) {
            DiagNotes.note("FastPlace", String.format("put back into a block at %.2f %.2f %.2f: %s", player.posX, player.posY, player.posZ,
                    way == null ? "no way out by walking" : String.format("walks out %+.0f %+.0f", way[0], way[1])));
        }
        player.movementInput.jump = false;
        if (way != null) {
            float[] keys = WalkOut.keys(way, player.rotationYaw);
            player.movementInput.moveForward = keys[0];
            player.movementInput.moveStrafe = keys[1];
        }
    }

    public boolean correcting() {
        return this.pauseOnCorrection.getValue() && this.ticksSinceCorrection <= CORRECTION_TICKS;
    }

    @EventTarget
    public void onRightClick(RightClickMouseEvent event) {
        if (!this.isEnabled() || mc.thePlayer == null || mc.theWorld == null) {
            return;
        }
        if (stopsClick(correcting(), ItemUtil.isHoldingBlock(), opensSomething())) {
            event.setCancelled(true);
        } else if (wouldBeRefused()) {
            event.setCancelled(true);

            this.delayMS = 0L;
            BlockPos on = mc.objectMouseOver.getBlockPos();
            DiagNotes.note("FastPlace", String.format("left out the block on %d,%d,%d: %.2f over it, falling %.2f", on.getX(), on.getY(),
                    on.getZ(), mc.thePlayer.posY - on.getY() - 2.0, mc.thePlayer.motionY));
        }
    }

    static boolean stopsClick(boolean correcting, boolean holdingBlock, boolean opensSomething) {
        return correcting && holdingBlock && !opensSomething;
    }

    private static boolean opensSomething() {
        MovingObjectPosition over = mc.objectMouseOver;
        if (over == null || over.typeOfHit != MovingObjectType.BLOCK || mc.thePlayer.isSneaking()) {
            return false;
        }
        Block block = mc.theWorld.getBlockState(over.getBlockPos()).getBlock();
        return BlockUtil.isInteractable(block) && !(block instanceof net.minecraft.block.BlockFence);
    }

    @EventTarget
    public void onTick(TickEvent event) {
        if (this.isEnabled() && event.getType() == EventType.PRE) {
            this.tick++;
            if (this.corrected) {
                this.corrected = false;
                this.ticksSinceCorrection = 0;
            } else if (this.ticksSinceCorrection < 1000) {
                this.ticksSinceCorrection++;
            }
            if (correcting() && ItemUtil.isHoldingBlock()) {
                IAccessorMinecraft accessor = (IAccessorMinecraft) mc;
                if (accessor.getRightClickDelayTimer() < 2) {
                    accessor.setRightClickDelayTimer(2);
                }
                return;
            }
            int rightClickDelayTimer = ((IAccessorMinecraft) mc).getRightClickDelayTimer();
            if (rightClickDelayTimer == 4) {
                this.delayMS = this.delayMS + (long) (50.0F * (mc.thePlayer != null && !mc.thePlayer.onGround ? this.airDelay : this.delay).getValue());
            }
            if (this.delayMS > 0L) {
                this.delayMS = this.delayMS - 50;
            }
            if (this.delayMS <= 0L && rightClickDelayTimer > 1 && this.canPlace()) {
                ((IAccessorMinecraft) mc).setRightClickDelayTimer(0);
            }
        }
    }

    @Override
    public void onDisabled() {
        this.delayMS = 0L;
        this.stack.clear();
    }

    @Override
    public String[] getSuffix() {
        return new String[]{df.format(this.delay.getValue())};
    }
}
