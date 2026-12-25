package atlas.module.modules;

import atlas.event.EventTarget;
import atlas.event.types.EventType;
import atlas.events.PacketEvent;
import atlas.events.RightClickMouseEvent;
import atlas.events.TickEvent;
import atlas.mixin.IAccessorMinecraft;
import atlas.module.Module;
import atlas.util.BlockUtil;
import atlas.util.ItemUtil;
import atlas.util.RotationUtil;
import atlas.property.properties.BooleanProperty;
import atlas.property.properties.FloatProperty;
import net.minecraft.block.Block;
import net.minecraft.block.BlockObsidian;
import net.minecraft.client.Minecraft;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemFishingRod;
import net.minecraft.item.ItemStack;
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

    public final BooleanProperty landingWait = new BooleanProperty("landing-wait", true);

    private static final int CORRECTION_TICKS = 3;
    private volatile boolean corrected;
    private int ticksSinceCorrection = 1000;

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
    }

    public boolean correcting() {
        return this.pauseOnCorrection.getValue() && this.ticksSinceCorrection <= CORRECTION_TICKS;
    }

    @EventTarget
    public void onRightClick(RightClickMouseEvent event) {
        if (this.isEnabled() && mc.thePlayer != null && mc.theWorld != null
                && stopsClick(correcting(), ItemUtil.isHoldingBlock(), opensSomething())) {
            event.setCancelled(true);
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
                this.delayMS = this.delayMS + (long) (50.0F * this.delay.getValue());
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
    }

    @Override
    public String[] getSuffix() {
        return new String[]{df.format(this.delay.getValue())};
    }
}
