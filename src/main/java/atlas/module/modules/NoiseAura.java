package atlas.module.modules;

import atlas.event.EventTarget;
import atlas.event.types.EventType;
import atlas.event.types.Priority;
import atlas.events.LoadWorldEvent;
import atlas.events.TickEvent;
import atlas.events.UpdateEvent;
import atlas.management.RotationHelper;
import atlas.mixin.IAccessorMinecraft;
import atlas.mixin.IAccessorPlayerControllerMP;
import atlas.module.Module;
import atlas.module.extra.aura.Angles;
import atlas.module.extra.aura.ClickPatterns;
import atlas.module.extra.aura.Drawn;
import atlas.module.extra.aura.Hysteresis;
import atlas.module.extra.aura.UNoiseEngine;
import atlas.property.FloatRange;
import atlas.property.properties.BooleanProperty;
import atlas.property.properties.FloatProperty;
import atlas.property.properties.IntProperty;
import atlas.property.properties.ModeProperty;
import atlas.util.RotationEngine;
import atlas.util.RotationUtil;
import atlas.util.TeamUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.boss.EntityDragon;
import net.minecraft.entity.boss.EntityWither;
import net.minecraft.entity.monster.EntityMob;
import net.minecraft.entity.monster.EntitySlime;
import net.minecraft.entity.passive.EntityAnimal;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.item.ItemTool;
import net.minecraft.potion.Potion;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public class NoiseAura extends Module {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final String P = "";

    public final Drawn preAimRange = new Drawn("pre-aim-range", 6.0F, 6.0F, 0.0F, 15.0F, null);
    public final FloatProperty range = new FloatProperty("range", 3.0F, 3.0F, 6.0F);
    public final ModeProperty rangeMode = new ModeProperty("range-mode", 0, new String[]{"SIMPLE", "HAZE", "INTERVAL", "DUAL"});
    public final FloatProperty hazeAdd = new FloatProperty("haze-add", 0.5F, 0.0F, 1.0F, () -> this.rangeMode.getValue() == 1);
    public final FloatProperty hazeMax = new FloatProperty("haze-max", 4.5F, 3.0F, 6.0F, () -> this.rangeMode.getValue() == 1);
    public final ModeProperty intervalAction = new ModeProperty("interval-count", 0, new String[]{"ATTACKS", "SWINGS"},
            () -> this.rangeMode.getValue() == 2);
    public final IntProperty interval = new IntProperty("interval", 2, 1, 10, () -> this.rangeMode.getValue() == 2);
    public final FloatProperty rangeAtInterval = new FloatProperty("interval-range", 3.0F, 3.0F, 6.0F, () -> this.rangeMode.getValue() == 2);
    public final FloatProperty minReachIntervalHit = new FloatProperty("interval-min-reach", 4.0F, 3.0F, 6.0F, () -> this.rangeMode.getValue() == 2);
    public final IntProperty intervalHurtTime = new IntProperty("interval-hurt-time", 2, 0, 9, () -> this.rangeMode.getValue() == 2);
    public final FloatRange dualRange = new FloatRange("dual-range", 3.0F, 3.7F, 3.0F, 6.0F, () -> this.rangeMode.getValue() == 3);
    public final IntProperty extendedChance = new IntProperty("extended-chance", 50, 0, 100, () -> this.rangeMode.getValue() == 3);

    public final BooleanProperty players = new BooleanProperty("players", true);
    public final BooleanProperty mobs = new BooleanProperty("mobs", false);
    public final BooleanProperty animals = new BooleanProperty("animals", false);
    public final BooleanProperty teams = new BooleanProperty("teams", true);
    public final BooleanProperty botCheck = new BooleanProperty("bot-check", true);
    public final BooleanProperty throughWalls = new BooleanProperty("through-walls", false);
    public final FloatProperty yawFov = new FloatProperty("yaw-fov", 180.0F, 0.0F, 180.0F);
    public final FloatProperty pitchFov = new FloatProperty("pitch-fov", 180.0F, 0.0F, 180.0F);
    public final IntProperty targetDelay = new IntProperty("target-delay", 0, 0, 1000);
    public final Drawn targetLoseDelay = new Drawn("target-lose-delay", 0.0F, 0.0F, 0.0F, 1000.0F, null);
    public final BooleanProperty weaponsOnly = new BooleanProperty("weapons-only", false);

    public final ModeProperty engine = new ModeProperty("engine", 1, new String[]{"PLAIN", "UNOISE3"});
    public final ModeProperty aimPoint = new ModeProperty("aim-point", 1, new String[]{"HEAD", "BEST_HIT", "NEAREST_HIT"});
    public final IntProperty hitboxVertical = new IntProperty("hitbox-vertical", 100, 1, 100, () -> this.aimPoint.getValue() != 0);
    public final IntProperty hitboxHorizontal = new IntProperty("hitbox-horizontal", 100, 1, 100, () -> this.aimPoint.getValue() != 0);
    public final FloatRange yawSpeed = new FloatRange("yaw-speed", 30.0F, 50.0F, 1.0F, 180.0F, () -> this.engine.getValue() == 0);
    public final FloatRange pitchSpeed = new FloatRange("pitch-speed", 30.0F, 50.0F, 1.0F, 180.0F, () -> this.engine.getValue() == 0);
    public final FloatRange yawAcceleration = new FloatRange("yaw-acceleration", 15.0F, 20.0F, 1.0F, 180.0F, () -> this.engine.getValue() == 0);
    public final FloatRange pitchAcceleration = new FloatRange("pitch-acceleration", 15.0F, 20.0F, 1.0F, 180.0F, () -> this.engine.getValue() == 0);
    public final ModeProperty randomize = new ModeProperty("randomize", 0, new String[]{"NONE", "BASIC"}, () -> this.engine.getValue() == 0);
    public final ModeProperty randomType = new ModeProperty("random-type", 1, new String[]{"RANDOM", "SECURE", "GAUSSIAN", "SINE"},
            () -> this.engine.getValue() == 0 && this.randomize.getValue() == 1);
    public final FloatProperty randomStrength = new FloatProperty("random-strength", 1.25F, 0.01F, 5.0F,
            () -> this.engine.getValue() == 0 && this.randomize.getValue() == 1);
    public final UNoiseEngine noise = new UNoiseEngine(() -> this.engine.getValue() == 1);
    public final BooleanProperty stopInsideTarget = new BooleanProperty("stop-inside-target", false);
    public final BooleanProperty moveFix = new BooleanProperty("move-fix", true);
    public final BooleanProperty noRotation = new BooleanProperty("no-rotation", false);

    public final ClickPatterns clicks = new ClickPatterns(P, () -> true);
    public final IntProperty cpsLimit = new IntProperty("cps-limit", 15, 1, 40);
    public final ModeProperty attackMode = new ModeProperty("attack-mode", 0, new String[]{"LEGIT", "PACKET", "MULTI"});
    public final IntProperty maxTargets = new IntProperty("max-targets", 10, 1, 20, () -> this.attackMode.getValue() == 2);
    public final BooleanProperty preHit = new BooleanProperty("pre-hit", true);
    public final Drawn preHitRange = new Drawn("pre-hit-range", 6.0F, 6.0F, 3.0F, 8.0F, this.preHit::getValue);
    public final Drawn preHitFovYaw = new Drawn("pre-hit-fov-yaw", 50.0F, 60.0F, 0.0F, 180.0F, this.preHit::getValue);
    public final Drawn preHitFovPitch = new Drawn("pre-hit-fov-pitch", 50.0F, 60.0F, 0.0F, 180.0F, this.preHit::getValue);
    public final BooleanProperty missClick = new BooleanProperty("miss-click", false);
    public final IntProperty missClickChance = new IntProperty("miss-click-chance", 5, 0, 100, this.missClick::getValue);
    public final BooleanProperty perfectHit = new BooleanProperty("perfect-hit", true);
    public final BooleanProperty critFix = new BooleanProperty("crit-fix", true);
    public final IntProperty critFixChance = new IntProperty("crit-fix-chance", 100, 0, 100, this.critFix::getValue);
    public final BooleanProperty doubleClickFirstHit = new BooleanProperty("double-first-hit", true);
    public final BooleanProperty reduceIfUnhittable = new BooleanProperty("reduce-cps-if-unhittable", false);
    public final BooleanProperty noSwing = new BooleanProperty("no-swing", false);
    public final BooleanProperty keepSprint = new BooleanProperty("keep-sprint", false);

    public final ModeProperty blockMode = new ModeProperty("block-mode", 0, new String[]{"NONE", "CONSTANT", "CONSTANT2", "PRE",
            "POST", "UNBLOCK_ON_HIT", "UNBLOCK_ON_HIT2", "SPAM", "SLOW_SPAM", "OLD_HYPIXEL", "HYPIXEL", "AAC_OLD", "LEGIT"});
    public final BooleanProperty smartBlock = new BooleanProperty("smart-block", true, () -> this.blockMode.getValue() != 0);
    public final BooleanProperty interactBlock = new BooleanProperty("interact-block", true, () -> this.blockMode.getValue() != 0);
    public final BooleanProperty onlyRightClickBlock = new BooleanProperty("only-right-click-block", false, () -> this.blockMode.getValue() != 0);
    public final BooleanProperty onlyWhileSwinging = new BooleanProperty("only-while-swinging", false, () -> this.blockMode.getValue() != 0);
    public final BooleanProperty onlyWhileHurt = new BooleanProperty("only-while-hurt", false, () -> this.blockMode.getValue() != 0);
    public final IntProperty unblockAac = new IntProperty("unblock-aac", 4, 0, 10, () -> this.blockMode.getValue() == 11);

    private static final int BLOCK_NONE = 0;
    private static final int BLOCK_CONSTANT = 1;
    private static final int BLOCK_CONSTANT2 = 2;
    private static final int BLOCK_PRE = 3;
    private static final int BLOCK_POST = 4;
    private static final int BLOCK_UNBLOCK_ON_HIT = 5;
    private static final int BLOCK_UNBLOCK_ON_HIT2 = 6;
    private static final int BLOCK_SPAM = 7;
    private static final int BLOCK_SLOW_SPAM = 8;
    private static final int BLOCK_OLD_HYPIXEL = 9;
    private static final int BLOCK_HYPIXEL = 10;
    private static final int BLOCK_AAC_OLD = 11;
    private static final int BLOCK_LEGIT = 12;

    private final Hysteresis preAimTracker = new Hysteresis();
    private final Hysteresis preHitTracker = new Hysteresis();
    private final Hysteresis preHitYawTracker = new Hysteresis();
    private final Hysteresis preHitPitchTracker = new Hysteresis();

    private EntityLivingBase target;
    private EntityLivingBase previousTarget;
    private EntityLivingBase lastValidTarget;
    private long targetSwitchAt;
    private long targetLostAt;
    private float[] rotation;
    private boolean rotating;
    private double currentRange = 3.0;
    private long lastHazeHit;
    private int intervalActions;
    private boolean extendedDual;
    private boolean critLanded;
    private boolean firstHitReady = true;
    private long lastFirstHitCheck;
    private int ticksSinceBlockAttack;
    private boolean blocking;
    private float lastYawSpeed;
    private float lastPitchSpeed;
    private final List<Long> recentClicks = new ArrayList<Long>();
    private long lastDamagedAt;

    public NoiseAura() {
        super("NoiseAura", false);
    }

    public EntityLivingBase getTarget() {
        return this.isEnabled() ? this.target : null;
    }

    public float attackReach() {
        return (float) this.currentRange;
    }

    @Override
    public void onEnabled() {
        this.preAimTracker.reset(this.preAimRange);
        this.preHitTracker.reset(this.preHitRange);
        this.preHitYawTracker.reset(this.preHitFovYaw);
        this.preHitPitchTracker.reset(this.preHitFovPitch);
        this.target = null;
        this.previousTarget = null;
        this.lastValidTarget = null;
        this.rotation = null;
        this.currentRange = this.range.getValue();
        this.clicks.reset();
        this.noise.reset();
        this.firstHitReady = true;
        this.critLanded = false;
    }

    @Override
    public void onDisabled() {
        this.target = null;
        if (this.rotating) {
            RotationHelper.handBack();
        }
        this.rotating = false;
        if (this.blocking) {
            this.unblock();
        }
        this.clicks.holding = false;
    }

    @EventTarget(whenDisabled = true)
    public void onLoadWorld(LoadWorldEvent event) {
        this.target = null;
        this.previousTarget = null;
        this.lastValidTarget = null;
        this.noise.reset();
    }

    @Override
    public String[] getSuffix() {
        return new String[]{this.engine.getModeString(), String.format("%.2f", this.currentRange)};
    }

    private boolean valid(EntityLivingBase e) {
        if (e == mc.thePlayer || e.isDead || e.deathTime > 0 || e.getHealth() <= 0.0F) {
            return false;
        }
        if (e instanceof EntityPlayer) {
            EntityPlayer p = (EntityPlayer) e;
            if (!this.players.getValue() || TeamUtil.isFriend(p)) {
                return false;
            }
            if (this.teams.getValue() && TeamUtil.isSameTeam(p)) {
                return false;
            }
            return !this.botCheck.getValue() || !TeamUtil.isBot(p);
        }
        if (e instanceof EntityMob || e instanceof EntitySlime || e instanceof EntityDragon || e instanceof EntityWither) {
            return this.mobs.getValue();
        }
        return e instanceof EntityAnimal && this.animals.getValue();
    }

    private static Vec3 eyes() {
        return mc.thePlayer.getPositionEyes(1.0F);
    }

    private static double boxDistance(Entity e) {
        double grow = e.getCollisionBorderSize();
        AxisAlignedBB box = e.getEntityBoundingBox().expand(grow, grow, grow);
        Vec3 eyes = eyes();
        return eyes.distanceTo(Angles.nearest(eyes, box));
    }

    private boolean inFov(EntityLivingBase e, float yaw, float pitch) {
        Vec3 eyes = eyes();
        Vec3 closest = Angles.nearest(eyes, e.getEntityBoundingBox());
        double dy = Angles.distance(MathHelper.wrapAngleTo180_double(Angles.yawTo(eyes, closest)), MathHelper.wrapAngleTo180_double(yaw));
        double dp = Math.abs(Angles.pitchTo(eyes, closest) - pitch);
        return dy <= this.yawFov.getValue() && dp <= this.pitchFov.getValue();
    }

    private List<EntityLivingBase> targetsWithin(double distance, float yaw, float pitch) {
        List<EntityLivingBase> out = new ArrayList<EntityLivingBase>();
        for (Entity entity : mc.theWorld.loadedEntityList) {
            if (!(entity instanceof EntityLivingBase)) {
                continue;
            }
            EntityLivingBase e = (EntityLivingBase) entity;
            if (!this.valid(e) || boxDistance(e) > distance || !this.inFov(e, yaw, pitch)) {
                continue;
            }
            if (!this.throughWalls.getValue() && !mc.thePlayer.canEntityBeSeen(e)) {
                continue;
            }
            out.add(e);
        }
        out.sort((a, b) -> Double.compare(boxDistance(a), boxDistance(b)));
        return out;
    }

    private boolean holdsWeapon() {
        ItemStack held = mc.thePlayer.getHeldItem();
        return !this.weaponsOnly.getValue() || held != null && (held.getItem() instanceof ItemSword || held.getItem() instanceof ItemTool);
    }

    private Vec3 aimPointOf(EntityLivingBase e, float yaw, float pitch) {
        if (this.aimPoint.getValue() == 0) {
            return new Vec3(e.posX, e.posY + e.getEyeHeight(), e.posZ);
        }
        double grow = e.getCollisionBorderSize();
        AxisAlignedBB box = e.getEntityBoundingBox().expand(grow, grow, grow);
        double w = box.maxX - box.minX;
        double h = box.maxY - box.minY;
        double sw = w * this.hitboxHorizontal.getValue() / 100.0;
        double sh = h * this.hitboxVertical.getValue() / 100.0;
        box = box.expand((sw - w) / 2.0, (sh - h) / 2.0, (sw - w) / 2.0);
        Vec3 eyes = eyes();
        if (this.aimPoint.getValue() == 1) {
            return Angles.nearest(eyes, box);
        }
        double distance = eyes.distanceTo(new Vec3((box.minX + box.maxX) / 2.0, (box.minY + box.maxY) / 2.0, (box.minZ + box.maxZ) / 2.0));
        Vec3 dir = RotationEngine.direction(yaw, pitch);
        return Angles.nearest(eyes, box).equals(eyes) ? eyes : clampTo(box, eyes.addVector(dir.xCoord * distance, dir.yCoord * distance, dir.zCoord * distance));
    }

    private static Vec3 clampTo(AxisAlignedBB box, Vec3 point) {
        return new Vec3(MathHelper.clamp_double(point.xCoord, box.minX, box.maxX),
                MathHelper.clamp_double(point.yCoord, box.minY, box.maxY),
                MathHelper.clamp_double(point.zCoord, box.minZ, box.maxZ));
    }

    private float randomOffset(float other) {
        float s = this.randomStrength.getValue();
        ThreadLocalRandom r = ThreadLocalRandom.current();
        switch (this.randomType.getValue()) {
            case 0:
                return (float) r.nextDouble(-s, s);
            case 2:
                return (float) (r.nextGaussian() * s);
            case 3:
                return (float) (r.nextDouble(1.0, 2.0) * s * Math.sin(other * Math.PI));
            default:
                return (float) ((new java.security.SecureRandom().nextDouble() * 2.0 - 1.0) * s);
        }
    }

    private static float stepAngle(float from, float to, float max) {
        float d = MathHelper.wrapAngleTo180_float(to - from);
        return from + MathHelper.clamp_float(d, -max, max);
    }

    private float[] plainTurn(float yaw, float pitch, float toYaw, float toPitch) {
        float maxYaw = this.yawSpeed.random();
        float maxPitch = this.pitchSpeed.random();
        float accelYaw = this.yawAcceleration.random();
        float accelPitch = this.pitchAcceleration.random();
        double midYaw = (this.yawAcceleration.low() + this.yawAcceleration.high()) / 2.0;
        double midPitch = (this.pitchAcceleration.low() + this.pitchAcceleration.high()) / 2.0;
        float dYaw = stepAngle(yaw, toYaw, 180.0F) - yaw;
        float dPitch = stepAngle(pitch, toPitch, 180.0F) - pitch;
        double needYaw = Math.abs(dYaw / Math.max(this.lastYawSpeed, 1.0));
        double brakeYaw = Math.abs(this.lastYawSpeed / midYaw);
        float speedYaw = MathHelper.clamp_float(Math.abs(this.lastYawSpeed) + (needYaw > brakeYaw ? accelYaw : -accelYaw), 0.0F, maxYaw);
        double needPitch = Math.abs(dPitch / Math.max(this.lastPitchSpeed, 1.0));
        double brakePitch = Math.abs(this.lastPitchSpeed / midPitch);
        float speedPitch = MathHelper.clamp_float(Math.abs(this.lastPitchSpeed) + (needPitch > brakePitch ? accelPitch : -accelPitch), 0.0F, maxPitch);
        float newYaw = stepAngle(yaw, toYaw, speedYaw);
        float newPitch = stepAngle(pitch, toPitch, speedPitch);
        this.lastYawSpeed = Math.abs(newYaw - yaw);
        this.lastPitchSpeed = Math.abs(newPitch - pitch);
        if (this.randomize.getValue() == 1) {
            newYaw += this.randomOffset(newPitch);
            newPitch += this.randomOffset(newYaw);
        }
        return new float[]{newYaw, MathHelper.clamp_float(newPitch, -90.0F, 90.0F)};
    }

    private float[] computeRotation(EntityLivingBase t) {
        float yaw = RotationHelper.serverYaw();
        float pitch = RotationHelper.serverPitch();
        Vec3 eyes = eyes();
        Vec3 point = this.aimPointOf(t, yaw, pitch);
        float toYaw = (float) Angles.yawTo(eyes, point);
        float toPitch = (float) Angles.pitchTo(eyes, point);
        float[] out;
        if (this.engine.getValue() == 1) {
            out = this.noise.rotate(t, yaw, pitch, toYaw, toPitch);
        } else {
            out = this.plainTurn(yaw, pitch, toYaw, toPitch);
        }
        if (this.stopInsideTarget.getValue() && point.xCoord == eyes.xCoord && point.zCoord == eyes.zCoord) {
            out[0] = yaw;
            if (point.yCoord == eyes.yCoord) {
                out[1] = pitch;
            }
        }
        // the engine works in [-180, 180] but the sent yaw is continuous (the camera's yaw is never wrapped):
        // keep the turn the short way from the last sent yaw, or the packet would jump a whole 360
        out[0] = yaw + MathHelper.wrapAngleTo180_float(out[0] - yaw);
        float[] fixed = RotationUtil.gcd(new float[]{out[0], out[1]}, new float[]{yaw, pitch});
        return new float[]{fixed[0], MathHelper.clamp_float(fixed[1], -90.0F, 90.0F)};
    }

    private EntityLivingBase rayCast(float yaw, float pitch, double distance) {
        Vec3 eyes = eyes();
        Vec3 dir = RotationEngine.direction(yaw, pitch);
        Vec3 end = eyes.addVector(dir.xCoord * distance, dir.yCoord * distance, dir.zCoord * distance);
        MovingObjectPosition block = mc.theWorld.rayTraceBlocks(eyes, end, false, true, false);
        double limit = block != null && block.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK && !this.throughWalls.getValue()
                ? eyes.distanceTo(block.hitVec) : distance;
        EntityLivingBase best = null;
        double bestDistance = limit;
        for (Entity entity : mc.theWorld.loadedEntityList) {
            // the entities the game's own crosshair can land on: what is in the way takes the hit, as with a click
            if (!(entity instanceof EntityLivingBase) || entity == mc.thePlayer || !entity.canBeCollidedWith()) {
                continue;
            }
            double grow = entity.getCollisionBorderSize();
            AxisAlignedBB box = entity.getEntityBoundingBox().expand(grow, grow, grow);
            if (box.isVecInside(eyes)) {
                return (EntityLivingBase) entity;
            }
            MovingObjectPosition hit = box.calculateIntercept(eyes, end);
            if (hit != null) {
                double d = eyes.distanceTo(hit.hitVec);
                if (d < bestDistance) {
                    bestDistance = d;
                    best = (EntityLivingBase) entity;
                }
            }
        }
        return best;
    }

    @EventTarget(Priority.HIGH)
    public void onTick(TickEvent event) {
        if (event.getType() != EventType.PRE || mc.thePlayer == null || mc.theWorld == null) {
            return;
        }
        this.noise.record();
        this.clicks.tick(this.target != null && this.lookingAtTarget());
        this.updateTrackers();
        this.selectTarget();
        if (this.target == null || mc.currentScreen != null) {
            if (this.rotating) {
                RotationHelper.handBack();
            }
            this.rotating = false;
            this.rotation = null;
            this.noise.reset();
            this.clicks.reset();
            this.firstHitReady = true;
            if (this.blocking) {
                this.unblock();
            }
            return;
        }
        this.rotation = this.noRotation.getValue() ? null : this.computeRotation(this.target);
        if (this.rotation != null) {
            // through RotationHelper: its move fix keeps walking on the camera's direction (the silent move
            // fix), and a module with a higher priority keeps the look it asked for
            this.rotation = RotationHelper.request(this, this.rotation[0], this.rotation[1], 1,
                    this.moveFix.getValue() ? RotationHelper.MOVE_FIX : RotationHelper.MOVE_CAMERA, false,
                    RotationHelper.NO_LIMIT, 360.0F);
            if (this.rotation == null) {
                // another module owns the look this tick: hitting along our own look would not match it.
                // A block this module raised is still let go if blocking is no longer wanted.
                this.hit = null;
                this.releaseUnwantedBlock();
                return;
            }
            this.rotating = true;
        }
        this.updateRange();
        this.combat();
        if (this.blockMode.getValue() == BLOCK_PRE) {
            this.block();
        }
    }

    private void updateTrackers() {
        EntityLivingBase t = this.target;
        this.preHitTracker.update(t, this.previousTarget, this.preHitRange, t == null ? 0.0 : boxDistance(t));
        this.preAimTracker.update(t, this.previousTarget, this.preAimRange, t == null ? 0.0 : boxDistance(t));
        float[] diff = t == null ? new float[]{0.0F, 0.0F} : this.angleTo(t, mc.thePlayer.rotationYaw, mc.thePlayer.rotationPitch);
        this.preHitYawTracker.update(t, this.previousTarget, this.preHitFovYaw, Math.abs(diff[0]));
        this.preHitPitchTracker.update(t, this.previousTarget, this.preHitFovPitch, Math.abs(diff[1]));
    }

    private float[] angleTo(EntityLivingBase t, float yaw, float pitch) {
        Vec3 eyes = eyes();
        Vec3 closest = Angles.nearest(eyes, t.getEntityBoundingBox());
        return new float[]{MathHelper.wrapAngleTo180_float((float) Angles.yawTo(eyes, closest) - yaw),
                (float) Angles.pitchTo(eyes, closest) - pitch};
    }

    private void selectTarget() {
        this.previousTarget = this.target;
        this.target = null;
        if (!this.holdsWeapon() || this.scaffolding()) {
            return;
        }
        float yaw = RotationHelper.serverYaw();
        float pitch = RotationHelper.serverPitch();
        double aim = Math.max(this.preAimTracker.threshold(), this.currentRange);
        List<EntityLivingBase> found = this.targetsWithin(aim, yaw, pitch);
        EntityLivingBase chosen = found.isEmpty() ? null : found.get(0);
        long now = System.currentTimeMillis();
        if (chosen != null) {
            this.targetLostAt = now;
            this.targetLoseDelay.next();
        } else if (this.lastValidTarget != null && !this.lastValidTarget.isDead
                && now - this.targetLostAt < this.targetLoseDelay.lastInt()
                && boxDistance(this.lastValidTarget) < this.preAimTracker.threshold()) {
            chosen = this.lastValidTarget;
        }
        if (chosen != null && this.previousTarget != null && chosen != this.previousTarget && this.targetDelay.getValue() > 0) {
            if (now - this.targetSwitchAt < this.targetDelay.getValue() + ThreadLocalRandom.current().nextLong(0L, 60L)) {
                chosen = this.previousTarget.isDead ? chosen : this.previousTarget;
            } else {
                this.targetSwitchAt = now;
            }
        }
        this.lastValidTarget = chosen;
        this.target = chosen;
    }

    /** Scaffold turns the look to its blocks, so the aura stands down while it runs (as the original does). */
    private boolean scaffolding() {
        Module scaffold = atlas.Atlas.moduleManager == null ? null
                : atlas.Atlas.moduleManager.getModule(Scaffold.class);
        return scaffold != null && scaffold.isEnabled();
    }

    private void updateRange() {
        EntityLivingBase t = this.target;
        switch (this.rangeMode.getValue()) {
            case 1:
                if (t.hurtTime == 10) {
                    this.currentRange = Math.min(this.currentRange + this.hazeAdd.getValue(), this.hazeMax.getValue());
                    this.lastHazeHit = System.currentTimeMillis();
                }
                if (t != this.previousTarget || System.currentTimeMillis() - this.lastHazeHit > 1000L) {
                    this.currentRange = this.range.getValue();
                }
                break;
            case 2:
                this.currentRange = this.range.getValue();
                if (this.intervalActions >= this.interval.getValue() && t.hurtTime <= this.intervalHurtTime.getValue()
                        && boxDistance(t) > this.minReachIntervalHit.getValue() && mc.thePlayer.getDistanceToEntity(t) < 6.0F) {
                    this.currentRange = this.rangeAtInterval.getValue();
                    this.intervalActions = 0;
                }
                break;
            case 3:
                this.currentRange = this.extendedDual ? this.dualRange.high() : this.dualRange.low();
                if (t.hurtTime == 9) {
                    this.extendedDual = ThreadLocalRandom.current().nextInt(100) < this.extendedChance.getValue();
                }
                break;
            default:
                this.currentRange = this.range.getValue();
        }
    }

    private float lookYaw() {
        return this.rotation != null ? this.rotation[0] : mc.thePlayer.rotationYaw;
    }

    private float lookPitch() {
        return this.rotation != null ? this.rotation[1] : mc.thePlayer.rotationPitch;
    }

    private EntityLivingBase hit;

    private boolean lookingAtTarget() {
        return this.hit != null;
    }

    private boolean canAttack() {
        if (mc.thePlayer.getDistanceToEntity(this.target) >= 6.0F && this.currentRange > 5.0) {
            return false;
        }
        if (this.hit != null) {
            return !(this.hit instanceof EntityPlayer) || this.valid(this.hit);
        }
        if (!this.preHit.getValue()) {
            return false;
        }
        if (boxDistance(this.target) > this.preHitTracker.threshold()) {
            return false;
        }
        float[] diff = this.angleTo(this.target, this.lookYaw(), this.lookPitch());
        return Math.abs(diff[0]) <= this.preHitYawTracker.threshold() && Math.abs(diff[1]) <= this.preHitPitchTracker.threshold();
    }

    private boolean critPossible() {
        EntityPlayerSP p = mc.thePlayer;
        return p.fallDistance > 0.0F && !p.onGround && !p.isOnLadder() && !p.isInWater()
                && !p.isPotionActive(Potion.blindness) && p.ridingEntity == null;
    }

    private boolean reduceHits() {
        return this.reduceIfUnhittable.getValue() && this.target.hurtTime == 0
                && System.currentTimeMillis() - this.lastDamagedAt > 75L && System.currentTimeMillis() - this.lastDamagedAt < 225L;
    }

    private int clickCount(boolean attackable) {
        if (!attackable) {
            this.clicks.reset();
            return 0;
        }
        if (this.target.hurtTime == 10) {
            this.critLanded = false;
            this.lastDamagedAt = System.currentTimeMillis();
        }
        int n;
        if (this.perfectHit.getValue() && this.hit != null && (this.hit.hurtTime == 0 || this.hit.hurtTime == 1) && !this.reduceHits()) {
            n = 1;
        } else {
            n = this.clicks.clicks(this.hit != null);
            if (this.reduceHits()) {
                n = 0;
            }
        }
        long now = System.currentTimeMillis();
        this.recentClicks.removeIf(at -> now - at > 1000L);
        if (this.recentClicks.size() + n > this.cpsLimit.getValue()) {
            n = Math.max(0, this.cpsLimit.getValue() - this.recentClicks.size());
        }
        if (n == 0 && this.critFix.getValue() && this.hit != null
                && ThreadLocalRandom.current().nextInt(100) < this.critFixChance.getValue()
                && !this.critLanded && this.critPossible()) {
            n = 1;
        }
        return n;
    }

    private void combat() {
        double reach = this.currentRange;
        this.hit = this.rayCast(this.lookYaw(), this.lookPitch(), reach);
        boolean attackable = this.canAttack();
        int n = this.clickCount(attackable);
        int mode = this.blockMode.getValue();
        boolean sword = mc.thePlayer.getHeldItem() != null && mc.thePlayer.getHeldItem().getItem() instanceof ItemSword;
        if (mode == BLOCK_NONE || !sword || !this.canBlock()) {
            if (this.blocking) {
                this.unblock();
            }
            if (!mc.thePlayer.isUsingItem()) {
                this.attack(n);
            }
            this.ticksSinceBlockAttack++;
            return;
        }
        switch (mode) {
            case BLOCK_CONSTANT:
                this.attack(n);
                this.block();
                break;
            case BLOCK_CONSTANT2:
                this.attack(n);
                if (!mc.thePlayer.isUsingItem()) {
                    this.block();
                }
                break;
            case BLOCK_UNBLOCK_ON_HIT:
                if (n > 0) {
                    this.unblock();
                    this.attack(n);
                }
                this.block();
                break;
            case BLOCK_UNBLOCK_ON_HIT2:
                if (n > 0) {
                    this.unblock();
                    this.attack(n);
                }
                if (!mc.thePlayer.isUsingItem()) {
                    this.block();
                }
                break;
            case BLOCK_SPAM:
                this.unblock();
                this.attack(n);
                break;
            case BLOCK_SLOW_SPAM:
                if (mc.thePlayer.ticksExisted % 2 == 0) {
                    this.unblock();
                }
                this.block();
                this.attack(n);
                break;
            case BLOCK_OLD_HYPIXEL:
                if (mc.thePlayer.hurtTime > 0) {
                    if (!mc.thePlayer.isUsingItem()) {
                        this.block();
                    }
                    this.attack(n);
                } else if (mc.thePlayer.isUsingItem()) {
                    this.unblock();
                } else {
                    this.attack(n);
                }
                break;
            case BLOCK_HYPIXEL:
                if (mc.thePlayer.hurtTime > 0) {
                    if (!mc.thePlayer.isUsingItem()) {
                        this.block();
                    }
                } else {
                    this.unblock();
                }
                this.attack(n);
                break;
            case BLOCK_AAC_OLD:
                if ((this.target.hurtTime == 0 && this.ticksSinceBlockAttack > 4 || this.target.hurtTime == this.unblockAac.getValue())
                        && this.hit != null) {
                    this.unblock();
                    // the forced click is the original's left click on the crosshair entity, which it skips for a
                    // protected player: a friend (or other excluded player) in the way is not hit
                    this.attack(attackable ? Math.max(1, n) : 0);
                    this.block();
                    this.ticksSinceBlockAttack = 0;
                } else if (!mc.thePlayer.isUsingItem()) {
                    this.block();
                }
                break;
            case BLOCK_LEGIT:
                if (mc.thePlayer.isUsingItem()) {
                    this.unblock();
                } else if (n > 0) {
                    this.attack(1);
                    this.block();
                }
                break;
            default:
                this.attack(n);
        }
        this.ticksSinceBlockAttack++;
    }

    private boolean canBlock() {
        if (this.onlyRightClickBlock.getValue() && !mc.gameSettings.keyBindUseItem.isKeyDown()) {
            return false;
        }
        if (this.onlyWhileSwinging.getValue() && !mc.thePlayer.isSwingInProgress) {
            return false;
        }
        if (this.onlyWhileHurt.getValue() && mc.thePlayer.hurtTime == 0) {
            return false;
        }
        if (!this.smartBlock.getValue()) {
            return true;
        }
        EntityLivingBase t = this.target;
        if (t == null || t.getHeldItem() == null) {
            return false;
        }
        double toUs = Math.toDegrees(Math.atan2(mc.thePlayer.posZ - t.posZ, mc.thePlayer.posX - t.posX)) - 90.0;
        boolean facing = Angles.distance(MathHelper.wrapAngleTo180_double(t.getRotationYawHead()), MathHelper.wrapAngleTo180_double(toUs)) < 100.0;
        return facing && (t.getHeldItem().getItem() instanceof ItemSword || t.getHeldItem().getItem() instanceof ItemTool);
    }

    private void block() {
        ItemStack held = mc.thePlayer.getHeldItem();
        if (held == null || !(held.getItem() instanceof ItemSword) || !this.canBlock()) {
            return;
        }
        // the block is this module's only when it starts the item use: a block the player raised is theirs
        boolean alreadyUsing = mc.thePlayer.isUsingItem();
        if (this.interactBlock.getValue()) {
            ((IAccessorMinecraft) mc).callRightClickMouse();
        } else {
            mc.playerController.sendUseItem(mc.thePlayer, mc.theWorld, held);
        }
        if (!alreadyUsing && mc.thePlayer.isUsingItem()) {
            this.blocking = true;
        }
    }

    /** Lets go of a block this module raised once blocking is off (mode NONE, no sword, or not allowed now). */
    private void releaseUnwantedBlock() {
        if (!this.blocking) {
            return;
        }
        ItemStack held = mc.thePlayer.getHeldItem();
        boolean sword = held != null && held.getItem() instanceof ItemSword;
        if (this.blockMode.getValue() == BLOCK_NONE || !sword || !this.canBlock()) {
            this.unblock();
        }
    }

    private void unblock() {
        if (mc.thePlayer != null && mc.thePlayer.isUsingItem()) {
            mc.playerController.onStoppedUsingItem(mc.thePlayer);
        }
        this.blocking = false;
    }

    private void attack(int n) {
        if (n <= 0) {
            return;
        }
        if (this.attackMode.getValue() == 2) {
            List<EntityLivingBase> all = this.targetsWithin(this.preAimTracker.threshold(), this.lookYaw(), this.lookPitch());
            if (!all.isEmpty()) {
                this.swing();
            }
            int hits = 0;
            for (int i = 0; i < all.size() && i < this.maxTargets.getValue(); i++) {
                if (boxDistance(all.get(i)) <= this.currentRange) {
                    this.hitEntity(all.get(i));
                    hits++;
                }
            }
            this.recentClicks.add(System.currentTimeMillis());
            // interval range counts the swing or the attacks sent, as the original counts its outgoing packets
            if (this.rangeMode.getValue() == 2) {
                this.intervalActions += this.intervalAction.getValue() == 1 ? (all.isEmpty() ? 0 : 1) : hits;
            }
            return;
        }
        boolean miss = this.missClick.getValue() && ThreadLocalRandom.current().nextInt(100) > 99 - this.missClickChance.getValue();
        if (this.hit != null && this.doubleClickFirstHit.getValue() && this.firstHitReady
                && this.clicks.pattern.getValue() != ClickPatterns.DEVIATION) {
            this.click(miss);
            this.firstHitReady = false;
        }
        if (this.hit != null) {
            this.lastFirstHitCheck = System.currentTimeMillis();
        } else if (System.currentTimeMillis() - this.lastFirstHitCheck > 1500L) {
            this.firstHitReady = true;
        }
        while (n-- > 0) {
            this.click(miss);
        }
    }

    private void click(boolean miss) {
        this.recentClicks.add(System.currentTimeMillis());
        if (this.rangeMode.getValue() == 2 && this.intervalAction.getValue() == 1) {
            this.intervalActions++;
        }
        EntityLivingBase victim = this.hit;
        if (victim == null && this.attackMode.getValue() == 1 && boxDistance(this.target) <= this.currentRange) {
            victim = this.target;
        }
        if (miss || victim == null) {
            this.swing();
            return;
        }
        if (this.critPossible()) {
            this.critLanded = true;
        }
        this.swing();
        this.hitEntity(victim);
        if (this.rangeMode.getValue() == 2 && this.intervalAction.getValue() == 0) {
            this.intervalActions++;
        }
    }

    private void swing() {
        if (this.noSwing.getValue()) {
            mc.getNetHandler().addToSendQueue(new net.minecraft.network.play.client.C0APacketAnimation());
        } else {
            mc.thePlayer.swingItem();
        }
    }

    private void hitEntity(Entity victim) {
        ((IAccessorPlayerControllerMP) mc.playerController).callSyncCurrentPlayItem();
        double motionX = mc.thePlayer.motionX;
        double motionZ = mc.thePlayer.motionZ;
        boolean sprinting = mc.thePlayer.isSprinting();
        mc.playerController.attackEntity(mc.thePlayer, victim);
        if (this.keepSprint.getValue()) {
            mc.thePlayer.motionX = motionX;
            mc.thePlayer.motionZ = motionZ;
            mc.thePlayer.setSprinting(sprinting);
        }
    }

    @EventTarget(Priority.LOW)
    public void onUpdate(UpdateEvent event) {
        if (mc.thePlayer == null) {
            return;
        }
        if (event.getType() == EventType.POST) {
            this.noise.noteSent(event.getYaw(), event.getPitch());
            // not with a screen open: the tick already let the block go there, and the game does not use items
            int mode = this.blockMode.getValue();
            if (this.target != null && mc.currentScreen == null && (mode == BLOCK_POST || mode == BLOCK_SPAM)) {
                this.block();
            }
            return;
        }
    }
}
