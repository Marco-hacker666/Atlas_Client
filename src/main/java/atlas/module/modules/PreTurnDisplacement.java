package atlas.module.modules;

import atlas.event.EventTarget;
import atlas.event.types.EventType;
import atlas.events.KeyEvent;
import atlas.events.Render2DEvent;
import atlas.events.TickEvent;
import atlas.management.RotationHelper;
import atlas.management.RotationState;
import atlas.mixin.IAccessorEntity;
import atlas.mixin.IAccessorEntityLivingBase;
import atlas.mixin.IAccessorEntityOtherPlayerMP;
import atlas.mixin.IAccessorKeyBinding;
import atlas.module.Module;
import atlas.module.ModuleBundle;
import atlas.property.properties.BooleanProperty;
import atlas.property.properties.ColorProperty;
import atlas.property.properties.FloatProperty;
import atlas.property.properties.IntProperty;
import atlas.property.properties.KeyProperty;
import atlas.property.properties.ModeProperty;
import atlas.sim.PlayerSim;
import atlas.sim.SimPlayer;
import atlas.util.ChatUtil;
import atlas.util.KeyBindUtil;
import atlas.util.KnockbackPath;
import atlas.util.RenderUtil;
import atlas.util.VanillaInput;
import com.google.common.base.Predicates;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityOtherPlayerMP;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EntitySelectors;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;

import java.util.List;

public class PreTurnDisplacement extends Module {
    private static final Minecraft mc = Minecraft.getMinecraft();

    private static final int LOOK_PRIORITY = 100;

    private static final long CLICK_PAUSE_MS = 250L;
    private static final int SLOTS = 6;
    private static final int COMPASS_RADIUS = 64;

    public final ModeProperty kind = new ModeProperty("kind", 0, new String[]{"Constant", "Dynamic"});
    public final IntProperty yawOffsetMin = new IntProperty("Yaw-offset-min", 80, -180, 180, this::constant);
    public final IntProperty yawOffsetMax = new IntProperty("Yaw-offset-max", 100, -180, 180, this::constant);
    public final IntProperty minFall = new IntProperty("Min-fall", 20, 0, 100, this::dynamic);
    public final IntProperty candidates = new IntProperty("Candidates", 16, 4, 36, this::dynamic);
    public final ModeProperty fallback = new ModeProperty("Fallback", 0, new String[]{"Constant", "None"}, this::dynamic);
    public final IntProperty fallbackYawMin = new IntProperty("Fallback-yaw-min", 80, -180, 180, this::fallbackConstant);
    public final IntProperty fallbackYawMax = new IntProperty("Fallback-yaw-max", 100, -180, 180, this::fallbackConstant);
    public final FloatProperty pitchOffsetMin = new FloatProperty("Pitch-offset-min", -5.0F, -90.0F, 90.0F);
    public final FloatProperty pitchOffsetMax = new FloatProperty("Pitch-offset-max", 5.0F, -90.0F, 90.0F);
    public final BooleanProperty forceAttack = new BooleanProperty("Force-attack", true);
    public final BooleanProperty onlyAuraTarget = new BooleanProperty("Only-aura-target", false);
    public final IntProperty maxHurtTime = new IntProperty("Max-hurt-time", 0, 0, 4);
    public final IntProperty keys = new IntProperty("Keys", 0, 0, SLOTS);
    public final KeyProperty key1 = new KeyProperty("Key-1", 0, () -> this.slotShown(0));
    public final FloatProperty key1Min = new FloatProperty("Key-1-min", 80.0F, -180.0F, 180.0F, () -> this.slotShown(0));
    public final FloatProperty key1Max = new FloatProperty("Key-1-max", 100.0F, -180.0F, 180.0F, () -> this.slotShown(0));
    public final KeyProperty key2 = new KeyProperty("Key-2", 0, () -> this.slotShown(1));
    public final FloatProperty key2Min = new FloatProperty("Key-2-min", 80.0F, -180.0F, 180.0F, () -> this.slotShown(1));
    public final FloatProperty key2Max = new FloatProperty("Key-2-max", 100.0F, -180.0F, 180.0F, () -> this.slotShown(1));
    public final KeyProperty key3 = new KeyProperty("Key-3", 0, () -> this.slotShown(2));
    public final FloatProperty key3Min = new FloatProperty("Key-3-min", 80.0F, -180.0F, 180.0F, () -> this.slotShown(2));
    public final FloatProperty key3Max = new FloatProperty("Key-3-max", 100.0F, -180.0F, 180.0F, () -> this.slotShown(2));
    public final KeyProperty key4 = new KeyProperty("Key-4", 0, () -> this.slotShown(3));
    public final FloatProperty key4Min = new FloatProperty("Key-4-min", 80.0F, -180.0F, 180.0F, () -> this.slotShown(3));
    public final FloatProperty key4Max = new FloatProperty("Key-4-max", 100.0F, -180.0F, 180.0F, () -> this.slotShown(3));
    public final KeyProperty key5 = new KeyProperty("Key-5", 0, () -> this.slotShown(4));
    public final FloatProperty key5Min = new FloatProperty("Key-5-min", 80.0F, -180.0F, 180.0F, () -> this.slotShown(4));
    public final FloatProperty key5Max = new FloatProperty("Key-5-max", 100.0F, -180.0F, 180.0F, () -> this.slotShown(4));
    public final KeyProperty key6 = new KeyProperty("Key-6", 0, () -> this.slotShown(5));
    public final FloatProperty key6Min = new FloatProperty("Key-6-min", 80.0F, -180.0F, 180.0F, () -> this.slotShown(5));
    public final FloatProperty key6Max = new FloatProperty("Key-6-max", 100.0F, -180.0F, 180.0F, () -> this.slotShown(5));
    public final BooleanProperty compass = new BooleanProperty("Compass", true);
    public final FloatProperty compassX = new FloatProperty("Compass-x", 50.0F, 0.0F, 100.0F, this.compass::getValue);
    public final FloatProperty compassY = new FloatProperty("Compass-y", 50.0F, 0.0F, 100.0F, this.compass::getValue);
    public final ColorProperty compassSelected = new ColorProperty("Compass-selected", 0xDC7DD3FC, this.compass::getValue);
    public final BooleanProperty debug = new BooleanProperty("Debug", false);

    private final KeyProperty[] slotKeys = {key1, key2, key3, key4, key5, key6};
    private final FloatProperty[] slotMins = {key1Min, key2Min, key3Min, key4Min, key5Min, key6Min};
    private final FloatProperty[] slotMaxs = {key1Max, key2Max, key3Max, key4Max, key5Max, key6Max};

    private final float[] slotAngle = new float[SLOTS];
    private final float[][] slotRolledFor = new float[SLOTS][];

    private int boundSlot = -1;
    private float boundOffset;
    private boolean displacing;
    private boolean pendingForceAttack;
    private float savedYaw;
    private float savedPitch;

    private float[] restoreLook;
    private long lastClickMs;

    public PreTurnDisplacement() {
        super("PreTurnDisplacement", false, true, "Turns the knockback yaw a tick before the hit, then hits");
    }

    private boolean constant() {
        return this.kind.getValue() == 0;
    }

    private boolean dynamic() {
        return this.kind.getValue() == 1;
    }

    private boolean fallbackConstant() {
        return this.dynamic() && this.fallback.getValue() == 0;
    }

    private boolean slotShown(int slot) {
        return this.keys.getValue() > slot;
    }

    @Override
    public void onDisabled() {
        this.boundSlot = -1;
        this.displacing = false;
        this.pendingForceAttack = false;
        this.restoreLook = null;
    }

    @EventTarget
    public void onTick(TickEvent event) {
        EntityPlayerSP player = mc.thePlayer;
        if (!this.isEnabled() || player == null || mc.theWorld == null) {
            return;
        }
        if (event.getType() == EventType.POST) {
            this.restoreLook = null;
            return;
        }
        if (this.displacing) {
            this.displacing = false;
            if (!Hitflick.standsAside()) {
                this.restoreLook = this.look(this.savedYaw, this.savedPitch);
            }
            return;
        }
        if (!player.isSprinting() || Hitflick.standsAside()) {
            return;
        }
        float[] base = baseLook(player);
        EntityLivingBase target = this.findTarget(base);
        if (target == null || target.hurtTime > this.maxHurtTime.getValue()) {
            return;
        }
        Vec3 predicted = predictedPosition(target);
        float yaw;
        if (this.boundSlot >= 0) {
            yaw = base[0] + this.boundOffset;
        } else {
            yaw = this.modeYaw(target, predicted, base[0]);
            if (Float.isNaN(yaw)) {
                return;
            }
        }
        Vec3 eyes = eyesNextTick(player, yaw);
        if (nearestPoint(eyes, target, predicted, player.height).distanceTo(eyes) > attackRange()) {
            return;
        }
        float pitch = (float) ((double) base[1]
                + KnockbackPath.rollDouble(this.pitchOffsetMin.getValue(), this.pitchOffsetMax.getValue()));
        if (this.look(yaw, pitch) == null) {
            return;
        }
        this.savedYaw = base[0];
        this.savedPitch = base[1];
        this.displacing = true;
        this.boundSlot = -1;
        if (this.debug.getValue()) {
            ChatUtil.sendFormatted("&7[&bPreTurn&7] Displaced knockback by: "
                    + KnockbackPath.turnedBy(player.posX, player.posZ, predicted.xCoord, predicted.zCoord, yaw));
        }
    }

    private float[] look(float yaw, float pitch) {
        return RotationHelper.request(this, yaw, pitch, LOOK_PRIORITY, RotationHelper.MOVE_LOOK, true,
                RotationHelper.NO_LIMIT, RotationHelper.NO_LIMIT);
    }

    public static void beforeClicks() {
        PreTurnDisplacement module = ModuleBundle.of(PreTurnDisplacement.class);
        if (module != null && module.isEnabled() && mc.thePlayer != null && mc.theWorld != null) {
            module.onClicks();
        }
    }

    private void onClicks() {
        int clicks = ((IAccessorKeyBinding) mc.gameSettings.keyBindAttack).getPressTime();
        if (clicks > 0) {
            this.lastClickMs = System.currentTimeMillis();
        }
        if (this.pendingForceAttack) {
            MovingObjectPosition over = this.restoreLook != null
                    ? VanillaInput.pick(this.restoreLook[0], this.restoreLook[1]) : mc.objectMouseOver;
            if (over != null && over.entityHit instanceof EntityLivingBase && clicks == 0 && this.forceAttack.getValue()) {
                VanillaInput.pressAttack(over);
            }
            this.pendingForceAttack = false;
        }
        if (this.displacing) {
            this.pendingForceAttack = true;
        }
    }

    @EventTarget
    public void onKey(KeyEvent event) {
        if (!this.isEnabled() || mc.theWorld == null || mc.thePlayer == null || event.getKey() == 0) {
            return;
        }
        for (int slot = 0; slot < this.keys.getValue(); slot++) {
            if (event.getKey() == this.slotKeys[slot].getValue()) {
                if (this.boundSlot == slot) {
                    this.boundSlot = -1;
                } else {
                    this.boundSlot = slot;
                    this.boundOffset = (float) KnockbackPath.rollDouble(this.slotMins[slot].getValue(),
                            this.slotMaxs[slot].getValue());
                    this.slotAngle[slot] = this.boundOffset;
                    this.slotRolledFor[slot] = this.slotRange(slot);
                }
                break;
            }
        }
    }

    private float modeYaw(EntityLivingBase target, Vec3 predicted, float baseYaw) {
        if (this.constant()) {
            return MathHelper.wrapAngleTo180_float(baseYaw
                    + (float) KnockbackPath.rollInt(this.yawOffsetMin.getValue(), this.yawOffsetMax.getValue()));
        }
        EntityPlayerSP player = mc.thePlayer;
        final net.minecraft.world.World world = mc.theWorld;
        float yaw = KnockbackPath.bestYaw((x, y, z) -> !world.isAirBlock(new BlockPos(x, y, z)),
                player.posX, player.posZ, predicted.xCoord, predicted.yCoord, predicted.zCoord,
                target.motionX, target.motionY, target.motionZ, target.width,
                this.candidates.getValue(), this.minFall.getValue());
        if (!Float.isNaN(yaw)) {
            return yaw;
        }
        if (this.fallback.getValue() != 0) {
            return Float.NaN;
        }
        return MathHelper.wrapAngleTo180_float(baseYaw
                + (float) KnockbackPath.rollInt(this.fallbackYawMin.getValue(), this.fallbackYawMax.getValue()));
    }

    private EntityLivingBase findTarget(float[] base) {
        if (this.onlyAuraTarget.getValue()) {
            return atlas.util.Auras.target();
        }
        if (System.currentTimeMillis() - this.lastClickMs < CLICK_PAUSE_MS) {
            return null;
        }
        Entity pointed = pointedEntity(base[0], base[1], 4.0, 4.5);
        if (!(pointed instanceof EntityLivingBase)) {
            return null;
        }
        EntityLivingBase aura = atlas.util.Auras.target();
        return aura != null ? aura : (EntityLivingBase) pointed;
    }

    private static float[] baseLook(EntityPlayerSP player) {
        if (RotationState.isActived()) {
            return new float[]{RotationHelper.serverYaw(), RotationHelper.serverPitch()};
        }
        return new float[]{player.rotationYaw, player.rotationPitch};
    }

    private static double attackRange() {
        if (atlas.util.Auras.target() != null) {
            return atlas.util.Auras.attackRange(3.0F);
        }
        Module reach = atlas.Atlas.moduleManager == null ? null : atlas.Atlas.moduleManager.modules.get(Reach.class);
        if (reach != null && reach.isEnabled()) {
            return Reach.effectiveRange();
        }
        return mc.playerController.isInCreativeMode() ? 4.5 : 3.0;
    }

    static Vec3 predictedPosition(EntityLivingBase target) {
        if (target instanceof EntityOtherPlayerMP) {
            IAccessorEntityOtherPlayerMP other = (IAccessorEntityOtherPlayerMP) target;
            int steps = other.getIncrements();
            if (steps > 0) {
                return new Vec3(target.posX + (other.getTargetX() - target.posX) / (double) steps,
                        target.posY + (other.getTargetY() - target.posY) / (double) steps,
                        target.posZ + (other.getTargetZ() - target.posZ) / (double) steps);
            }
            return new Vec3(target.posX, target.posY, target.posZ);
        }
        IAccessorEntityLivingBase living = (IAccessorEntityLivingBase) target;
        int steps = living.getNewPosRotationIncrements();
        if (steps > 0) {
            return new Vec3(target.posX + (living.getNewPosX() - target.posX) / (double) steps,
                    target.posY + (living.getNewPosY() - target.posY) / (double) steps,
                    target.posZ + (living.getNewPosZ() - target.posZ) / (double) steps);
        }
        return new Vec3(target.posX, target.posY, target.posZ);
    }

    private static Vec3 eyesNextTick(EntityPlayerSP player, float yaw) {
        if (!SimPlayer.supported(player)) {
            return player.getPositionEyes(1.0F);
        }
        SimPlayer.Snapshot now = SimPlayer.snapshot(player, PlayerSim.Stage.START);
        PlayerSim.Input input = now.input;
        input.yaw = yaw;
        input.forward = player.movementInput.moveForward;
        input.strafe = player.movementInput.moveStrafe;
        input.jump = player.movementInput.jump;
        input.sneak = player.movementInput.sneak;
        now.sim.tick(now.world, input);
        return new Vec3(now.sim.x(), now.sim.y() + (double) player.getEyeHeight(), now.sim.z());
    }

    static Vec3 nearestPoint(Vec3 eyes, EntityLivingBase target, Vec3 at, float height) {
        float half = target.width / 2.0F;
        float border = target.getCollisionBorderSize();
        AxisAlignedBB box = new AxisAlignedBB(at.xCoord - (double) half, at.yCoord, at.zCoord - (double) half,
                at.xCoord + (double) half, at.yCoord + (double) height, at.zCoord + (double) half)
                .expand((double) border, (double) border, (double) border);
        return new Vec3(MathHelper.clamp_double(eyes.xCoord, box.minX, box.maxX),
                MathHelper.clamp_double(eyes.yCoord, box.minY, box.maxY),
                MathHelper.clamp_double(eyes.zCoord, box.minZ, box.maxZ));
    }

    private static Entity pointedEntity(float yaw, float pitch, double entityReach, double blockReach) {
        EntityPlayerSP player = mc.thePlayer;
        double reach = Math.max(blockReach, entityReach);
        Vec3 eyes = player.getPositionEyes(1.0F);
        Vec3 look = ((IAccessorEntity) player).callGetVectorForRotation(pitch, yaw);
        Vec3 end = eyes.addVector(look.xCoord * reach, look.yCoord * reach, look.zCoord * reach);
        MovingObjectPosition block = mc.theWorld.rayTraceBlocks(eyes, end, false, false, true);
        double blockDistance = block != null ? block.hitVec.distanceTo(eyes) : reach;
        List<Entity> near = mc.theWorld.getEntitiesInAABBexcluding(player,
                player.getEntityBoundingBox().addCoord(look.xCoord * reach, look.yCoord * reach, look.zCoord * reach)
                        .expand(1.0, 1.0, 1.0),
                Predicates.and(EntitySelectors.NOT_SPECTATING, Entity::canBeCollidedWith));
        Entity pointed = null;
        Vec3 pointedAt = null;
        double nearest = blockDistance;
        for (Entity entity : near) {
            float border = entity.getCollisionBorderSize();
            AxisAlignedBB box = entity.getEntityBoundingBox().expand(border, border, border);
            MovingObjectPosition hit = box.calculateIntercept(eyes, end);
            if (box.isVecInside(eyes)) {
                if (nearest >= 0.0) {
                    pointed = entity;
                    pointedAt = hit == null ? eyes : hit.hitVec;
                    nearest = 0.0;
                }
            } else if (hit != null) {
                double distance = eyes.distanceTo(hit.hitVec);
                if (distance < nearest || nearest == 0.0) {
                    if (entity != player.ridingEntity) {
                        pointed = entity;
                        pointedAt = hit.hitVec;
                        nearest = distance;
                    } else if (nearest == 0.0) {
                        pointed = entity;
                        pointedAt = hit.hitVec;
                    }
                }
            }
        }
        if (pointed != null && reach > 3.0 && pointedAt.distanceTo(eyes) > entityReach) {
            return null;
        }
        return pointed != null && (nearest < blockDistance || block == null) ? pointed : null;
    }

    private float[] slotRange(int slot) {
        return new float[]{this.slotMins[slot].getValue(), this.slotMaxs[slot].getValue()};
    }

    private float slotAngle(int slot) {
        float[] range = this.slotRange(slot);
        float[] rolledFor = this.slotRolledFor[slot];
        if (rolledFor == null || rolledFor[0] != range[0] || rolledFor[1] != range[1]) {
            this.slotAngle[slot] = (float) KnockbackPath.rollDouble(range[0], range[1]);
            this.slotRolledFor[slot] = range;
        }
        return this.slotAngle[slot];
    }

    @EventTarget
    public void onRender2D(Render2DEvent event) {
        if (!this.isEnabled() || !this.compass.getValue() || mc.thePlayer == null) {
            return;
        }
        ScaledResolution sr = new ScaledResolution(mc);
        int cx = (int) (32.0 + (double) (sr.getScaledWidth() - 64) * (double) this.compassX.getValue() / 100.0);
        int cy = (int) (32.0 + (double) (sr.getScaledHeight() - 64) * (double) this.compassY.getValue() / 100.0);
        GlStateManager.pushMatrix();
        GlStateManager.translate((float) cx, (float) cy, 0.0F);
        GlStateManager.scale(1.0 / (double) sr.getScaleFactor(), 1.0 / (double) sr.getScaleFactor(), 1.0);
        boolean ring = false;
        for (int slot = 0; slot < this.keys.getValue(); slot++) {
            int keyCode = this.slotKeys[slot].getValue();
            if (keyCode <= 0) {
                continue;
            }
            if (!ring) {
                RenderUtil.drawRoundedRectOutline(-COMPASS_RADIUS, -COMPASS_RADIUS, 2 * COMPASS_RADIUS,
                        2 * COMPASS_RADIUS, COMPASS_RADIUS, 2.0F, 0xFFD3D3D3, true, true, true, true);
                ring = true;
            }
            float angle = this.slotAngle(slot);
            double radians = Math.toRadians(angle);
            int x = (int) Math.round(COMPASS_RADIUS * Math.sin(radians));
            int y = (int) Math.round(-COMPASS_RADIUS * Math.cos(radians));
            boolean picked = this.boundSlot == slot && this.boundOffset == angle;
            RenderUtil.drawRoundedRect((float) (x - 18), (float) (y - 18), 36.0F, 36.0F, 6.0F, 0xEB14171C);
            RenderUtil.drawRoundedRectOutline((float) (x - 20), (float) (y - 20), 40.0F, 40.0F, 6.0F, 4.0F,
                    picked ? this.compassSelected.getValue() : 0xFF303030, true, true, true, true);
            String name = KeyBindUtil.getKeyName(keyCode).toUpperCase();
            if (name.length() > 5) {
                name = name.substring(0, 5);
            }
            int width = mc.fontRendererObj.getStringWidth(name);
            float scale = width <= 16 ? 2.0F : 1.0F;
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            GlStateManager.pushMatrix();
            GlStateManager.translate((float) x, (float) y, 0.0F);
            GlStateManager.scale(scale, scale, 1.0F);
            mc.fontRendererObj.drawString(name,
                    scale == 1.0F ? (float) ((int) ((float) (-width) / 2.0F + 0.5F)) : (float) (-width) / 2.0F + 0.5F,
                    scale == 1.0F ? -3.0F : -3.5F, 0xFFF3F6FB, false);
            GlStateManager.popMatrix();
        }
        GlStateManager.popMatrix();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }
}
