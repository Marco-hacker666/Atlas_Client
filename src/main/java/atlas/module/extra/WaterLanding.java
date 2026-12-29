package atlas.module.extra;

import atlas.management.RotationHelper;
import atlas.mixin.IAccessorPlayerControllerMP;
import atlas.sim.PlayerSim;
import atlas.sim.SimPlayer;
import atlas.util.PacketUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;

public final class WaterLanding {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final int PRIORITY = 95;

    private static final float FULL_TURN = 360.0F;

    private static final double HARMLESS = 4.0;
    private static final int SOON = 3;
    private static final int LATEST = 2;

    private static final double REACH = 4.8;

    private static final double LAST_REACH = 4.95;
    private static final int BACK_AFTER = 3;
    private static final double SERVER_REACH = 5.0;

    private BlockPos ground;
    private Vec3 aim;
    private int slot;
    private int slotBefore = -1;
    private int since;
    private boolean poured;

    public static int bucket() {
        if (mc.thePlayer == null || mc.theWorld == null || mc.theWorld.provider.doesWaterVaporize()) {
            return -1;
        }
        for (int i = 0; i < 9; i++) {
            ItemStack stack = mc.thePlayer.inventory.getStackInSlot(i);
            if (stack != null && stack.getItem() == Items.water_bucket) {
                return i;
            }
        }
        return -1;
    }

    public boolean busy() {
        return this.slotBefore >= 0;
    }

    public void tick(boolean comingDown) {
        if (mc.thePlayer == null) {
            this.newWorld();
            return;
        }
        if (this.slotBefore >= 0) {
            this.since++;
        }
        if (this.aim != null) {
            boolean wanted = comingDown && mc.currentScreen == null;
            boolean done = wanted && this.pour();
            this.aim = null;
            if (done) {
                return;
            }
            if (!wanted) {
                this.close();
            }
        }
        if (this.slotBefore >= 0 && this.since > BACK_AFTER && (mc.thePlayer.onGround || !comingDown || this.since > 20)) {
            this.close();
        }
        if (this.poured && mc.thePlayer.onGround) {
            this.poured = false;
        }
        if (!comingDown || this.poured || mc.thePlayer.onGround || mc.thePlayer.motionY >= 0.0 || mc.thePlayer.isInWater() || mc.currentScreen != null) {
            return;
        }
        int bucket = bucket();
        if (bucket >= 0) {
            this.look(bucket);
        }
    }

    private void look(int bucket) {
        if (!SimPlayer.supported(mc.thePlayer)) {
            return;
        }
        SimPlayer.Snapshot now = SimPlayer.snapshot(mc.thePlayer, PlayerSim.Stage.START);
        PlayerSim sim = now.sim;
        double fallen = mc.thePlayer.fallDistance;
        Vec3 eye = null;
        for (int n = 1; n <= SOON; n++) {
            double before = sim.y();
            sim.tick(now.world, now.input);
            if (sim.inWater) {
                return;
            }
            fallen += Math.max(0.0, before - sim.y());
            if (n == 1) {
                eye = new Vec3(sim.x(), sim.y() + mc.thePlayer.getEyeHeight(), sim.z());
            }
            if (sim.onGround) {
                if (n >= LATEST && fallen >= HARMLESS) {
                    this.choose(bucket, eye, sim.x(), sim.y(), sim.z(), n == LATEST ? LAST_REACH : REACH);
                }
                return;
            }
        }
    }

    private void choose(int bucket, Vec3 eye, double x, double top, double z, double reach) {
        int floor = MathHelper.floor_double(top - 0.01);
        double[][] corners = {{0.0, 0.0}, {0.25, 0.25}, {0.25, -0.25}, {-0.25, 0.25}, {-0.25, -0.25}};
        for (double[] corner : corners) {
            BlockPos at = new BlockPos(x + corner[0], floor, z + corner[1]);
            if (!mc.theWorld.getBlockState(at).getBlock().isFullBlock() || !mc.theWorld.isAirBlock(at.up())) {
                continue;
            }
            double dx = MathHelper.clamp_double(x + corner[0], at.getX() + 0.12, at.getX() + 0.88);
            double dz = MathHelper.clamp_double(z + corner[1], at.getZ() + 0.12, at.getZ() + 0.88);
            Vec3 target = new Vec3(dx, floor + 1.0, dz);
            Vec3 way = target.subtract(eye);
            if (way.lengthVector() > reach) {
                continue;
            }
            MovingObjectPosition hit = mc.theWorld.rayTraceBlocks(eye, eye.addVector(way.xCoord * 1.05, way.yCoord * 1.05, way.zCoord * 1.05), true, false, false);
            if (hit == null || !at.equals(hit.getBlockPos()) || hit.sideHit != EnumFacing.UP) {
                continue;
            }
            if (!this.ask(way)) {
                return;
            }
            this.ground = at;
            this.aim = target;
            this.slot = bucket;
            if (this.slotBefore < 0) {
                this.slotBefore = mc.thePlayer.inventory.currentItem;
            }
            this.since = 0;
            hand(bucket);
            return;
        }
    }

    private boolean aimed() {
        double yaw = Math.toRadians(RotationHelper.serverYaw());
        double pitch = Math.toRadians(RotationHelper.serverPitch());
        double across = Math.cos(pitch) * SERVER_REACH;
        Vec3 eye = mc.thePlayer.getPositionEyes(1.0F);
        MovingObjectPosition hit = mc.theWorld.rayTraceBlocks(eye, eye.addVector(-Math.sin(yaw) * across, -Math.sin(pitch) * SERVER_REACH, Math.cos(yaw) * across),
                true, false, false);
        return hit != null && this.ground.equals(hit.getBlockPos()) && hit.sideHit == EnumFacing.UP;
    }

    private boolean pour() {
        Vec3 target = this.aim;
        ItemStack stack = mc.thePlayer.inventory.getStackInSlot(this.slot);
        if (stack == null || stack.getItem() != Items.water_bucket || mc.thePlayer.inventory.currentItem != this.slot || !RotationHelper.isApplied(this)
                || !this.aimed()) {
            return false;
        }

        PacketUtil.sendPacket(new C08PacketPlayerBlockPlacement(this.ground, EnumFacing.UP.getIndex(), stack, (float) (target.xCoord - this.ground.getX()),
                1.0F, (float) (target.zCoord - this.ground.getZ())));
        PacketUtil.sendPacket(new C08PacketPlayerBlockPlacement(stack));
        mc.theWorld.setBlockState(this.ground.up(), Blocks.flowing_water.getDefaultState());
        mc.thePlayer.inventory.setInventorySlotContents(this.slot, new ItemStack(Items.bucket));
        this.poured = true;

        SimPlayer.Snapshot now = SimPlayer.snapshot(mc.thePlayer, PlayerSim.Stage.START);
        now.sim.tick(now.world, now.input);
        this.ask(target.subtract(new Vec3(now.sim.x(), now.sim.y() + mc.thePlayer.getEyeHeight(), now.sim.z())));
        return true;
    }

    private boolean ask(Vec3 way) {
        float yaw = (float) -Math.toDegrees(Math.atan2(way.xCoord, way.zCoord));
        float pitch = (float) -Math.toDegrees(Math.atan2(way.yCoord, Math.hypot(way.xCoord, way.zCoord)));
        return RotationHelper.request(this, yaw, pitch, PRIORITY, RotationHelper.MOVE_FIX, false, RotationHelper.NO_LIMIT, FULL_TURN) != null;
    }

    private static void hand(int slot) {
        mc.thePlayer.inventory.currentItem = slot;
        ((IAccessorPlayerControllerMP) mc.playerController).callSyncCurrentPlayItem();
    }

    public void close() {
        this.aim = null;
        if (this.slotBefore >= 0 && mc.thePlayer != null && mc.thePlayer.inventory.currentItem == this.slot) {
            hand(this.slotBefore);
        }
        this.slotBefore = -1;
    }

    public void newWorld() {
        this.aim = null;
        this.slotBefore = -1;
        this.poured = false;
    }
}
