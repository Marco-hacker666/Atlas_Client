package atlas.module.modules;

import atlas.event.EventTarget;
import atlas.event.types.EventType;
import atlas.event.types.Priority;
import atlas.events.TickEvent;
import atlas.module.Module;
import atlas.property.properties.BooleanProperty;
import atlas.property.properties.FloatProperty;
import net.minecraft.client.Minecraft;
import net.minecraft.util.AxisAlignedBB;

/**
 * From the feet up the side of a wall is a hair thinner than it really is. Whoever leans on it therefore stands on the upper edge of the block below: forward alone holds on, forward and jump climbs.
 */
public class WallClimb extends Module {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static volatile WallClimb instance;

    public final FloatProperty jumpHeight = new FloatProperty("jump-height", 0.55F, 0.42F, 0.6F);
    /** In ten-thousandths of a block. */
    public final FloatProperty lean = new FloatProperty("lean", 1.0F, 0.1F, 10.0F);
    public final BooleanProperty onlyAfterFalling = new BooleanProperty("only-after-falling", false);
    public final FloatProperty fallFirst = new FloatProperty("fall-first", 3.0F, 1.0F, 30.0F, this.onlyAfterFalling::getValue);
    private volatile boolean leaning;
    private boolean hanging;

    public WallClimb() {
        super("WallClimb", false, false, "Hold on to walls and climb them.");
        instance = this;
    }

    /** For every full or partial block box the player collides with; everybody else meets the blocks as they are. */
    public static AxisAlignedBB shape(net.minecraft.world.World world, net.minecraft.entity.Entity who, AxisAlignedBB box) {
        WallClimb climb = instance;
        // what ends at or below the feet stays whole, or there would be nothing to stand on; everything higher has to keep the player out
        if (box == null || climb == null || !climb.leaning || mc.thePlayer == null || who != mc.thePlayer || world != mc.theWorld || box.maxY <= mc.thePlayer.posY) {
            return box;
        }
        double by = climb.lean.getValue() / 10000.0;
        return box.contract(by, 0.0, by);
    }

    @EventTarget(Priority.LOW)
    public void onTick(TickEvent event) {
        if (event.getType() != EventType.PRE) {
            return;
        }
        if (mc.thePlayer == null || mc.theWorld == null || !this.isEnabled() || mc.thePlayer.isInWater() || mc.thePlayer.isOnLadder() || mc.thePlayer.capabilities.isFlying) {
            this.leaning = this.hanging = false;
            return;
        }
        boolean pushing = mc.gameSettings.keyBindForward.isKeyDown() && mc.thePlayer.isCollidedHorizontally;
        if (!pushing) {
            this.hanging = false;
        } else if (!this.hanging) {
            this.hanging = !this.onlyAfterFalling.getValue() || mc.thePlayer.fallDistance >= this.fallFirst.getValue();
        }
        // pressing on is what makes the wall noticed, so the shape has to be thin already while walking up to it
        this.leaning = this.hanging || mc.gameSettings.keyBindForward.isKeyDown() && !this.onlyAfterFalling.getValue();
    }

    /** The height of a jump, when it starts from a wall. */
    public static float jump(float usual) {
        WallClimb climb = instance;
        return climb != null && climb.leaning && climb.hanging && mc.thePlayer.isCollidedHorizontally ? Math.max(usual, climb.jumpHeight.getValue()) : usual;
    }

    @Override
    public void onDisabled() {
        this.leaning = this.hanging = false;
    }
}
