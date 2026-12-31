package atlas.module.modules;

import atlas.event.EventTarget;
import atlas.event.types.EventType;
import atlas.event.types.Priority;
import atlas.events.MoveInputEvent;
import atlas.events.TickEvent;
import atlas.events.UpdateEvent;
import atlas.lb.aiming.AimFeed;
import atlas.lb.aiming.AimLibrary;
import atlas.lb.aiming.AngleSmooth;
import atlas.lb.aiming.NoiseAim;
import atlas.lb.aiming.ReactionAim;
import atlas.lb.aiming.RecordedAim;
import atlas.lb.aiming.AuraRotations;
import atlas.lb.aiming.PointTracker;
import atlas.lb.aiming.Rotation;
import atlas.management.RotationHelper;
import atlas.lb.clicking.Clicker;
import atlas.lb.combat.AuraRules;
import atlas.lb.combat.TargetTracker;
import atlas.mixin.IAccessorEntity;
import atlas.mixin.IAccessorMinecraft;
import atlas.mixin.IAccessorPlayerControllerMP;
import atlas.module.Module;
import atlas.property.FloatRange;
import atlas.property.IntRange;
import atlas.property.properties.BooleanProperty;
import atlas.property.properties.ColorProperty;
import atlas.property.properties.FloatProperty;
import atlas.property.properties.IntProperty;
import atlas.property.properties.ModeProperty;
import atlas.property.properties.PercentProperty;
import atlas.property.properties.TextProperty;
import atlas.util.ItemUtil;
import atlas.util.KeyBindUtil;
import atlas.util.MoveUtil;
import atlas.util.PacketUtil;
import atlas.util.PlayerUtil;
import atlas.util.RotationUtil;
import atlas.util.TeamUtil;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityOtherPlayerMP;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.boss.EntityDragon;
import net.minecraft.entity.boss.EntityWither;
import net.minecraft.entity.monster.EntityIronGolem;
import net.minecraft.entity.monster.EntityMob;
import net.minecraft.entity.monster.EntitySilverfish;
import net.minecraft.entity.monster.EntitySlime;
import net.minecraft.entity.passive.EntityAnimal;
import net.minecraft.entity.passive.EntityBat;
import net.minecraft.entity.passive.EntitySquid;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C0DPacketCloseWindow;
import net.minecraft.network.play.client.C16PacketClientStatus;
import net.minecraft.potion.Potion;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.WorldSettings;

import java.util.ArrayList;
import java.util.List;

// GPL-3.0, net.ccbluex.liquidbounce.features.module.modules.combat.killaura).

public class KillAuraLB extends Module {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final long CLICK_MEMORY_MS = 250L;

    public final ModeProperty technique = new ModeProperty("Technique", 0, new String[]{"Human", "Constant"});
    public final IntProperty minCps = new IntProperty("MinCPS", 11, 1, 20);
    public final IntProperty maxCps = new IntProperty("MaxCPS", 14, 1, 20);
    public final IntRange cps = IntRange.of(this.minCps, this.maxCps);
    public final IntProperty maxPerTick = new IntProperty("MaxPerTick", 2, 1, 5);
    public final BooleanProperty missCooldown = new BooleanProperty("MissCooldown", true);

    public final BooleanProperty nearMisses = new BooleanProperty("NearMiss", true);
    public final IntProperty nearMissRate = new IntProperty("NearMiss-Rate", 7, 4, 15, this.nearMisses::getValue);

    public final FloatProperty rangeIncrease = new FloatProperty("RangeIncrease", 0.0F, 0.0F, 5.0F);

    public final FloatProperty rangeDrift = new FloatProperty("RangeDrift", 0.0F, 0.0F, 0.5F);
    private final atlas.lb.combat.ReachDrift reachDrift = new atlas.lb.combat.ReachDrift(new java.util.Random());

    public final BooleanProperty lagAware = new BooleanProperty("LagAware", true);
    public final FloatProperty lagMargin = new FloatProperty("LagAware-Margin", 0.05F, 0.0F, 0.3F, this.lagAware::getValue);
    public final IntProperty lagMaxLead = new IntProperty("LagAware-MaxLead", 6, 0, 10, this.lagAware::getValue);
    public final FloatProperty throughWallsRange = new FloatProperty("ThroughWallsRange", 0.0F, 0.0F, 8.0F);
    public final FloatRange scanRangeIncrease = new FloatRange("ScanRangeIncrease", 2.0F, 3.0F, 0.0F, 7.0F);

    public final FloatProperty targetFov = new FloatProperty("TargetFOV", 180.0F, 0.0F, 180.0F);
    public final IntProperty hurtTime = new IntProperty("HurtTime", 10, 0, 10);
    public final ModeProperty priority = new ModeProperty("Priority", 0,
            new String[]{"Health", "Distance", "Direction", "HurtTime", "Age"});
    public final ModeProperty thenBy = new ModeProperty("ThenBy", 0,
            new String[]{"None", "Health", "Distance", "Direction", "HurtTime", "Age"});
    public final BooleanProperty playersFirst = new BooleanProperty("PlayersFirst", true);
    public final BooleanProperty players = new BooleanProperty("Players", true);
    public final BooleanProperty mobs = new BooleanProperty("Mobs", true);
    public final BooleanProperty animals = new BooleanProperty("Animals", false);
    public final BooleanProperty golems = new BooleanProperty("Golems", false);
    public final BooleanProperty silverfish = new BooleanProperty("Silverfish", false);
    public final BooleanProperty bosses = new BooleanProperty("Bosses", false);
    public final BooleanProperty teams = new BooleanProperty("Teams", true);
    public final BooleanProperty botCheck = new BooleanProperty("BotCheck", true);

    public final ModeProperty angleSmooth = new ModeProperty("AngleSmooth", 0,
            new String[]{"Linear", "Sigmoid", "Interpolation", "Acceleration", "AimAssist", "Tracking", "Noise",
                    "Noise-React", "Recorded"});

    private static final int SMOOTH_AIMASSIST = 4;

    private static final int SMOOTH_TRACKING = 5;

    private static final int SMOOTH_NOISE = 6;
    private static final int SMOOTH_REACT = 7;
    private static final int SMOOTH_RECORDED = 8;
    public final FloatRange noiseSpeed = new FloatRange("Noise-AimSpeed", 18.0F, 26.0F, 1.0F, 90.0F,
            () -> this.angleSmooth.getValue() == SMOOTH_NOISE);
    public final FloatProperty noiseAcceleration = new FloatProperty("Noise-Acceleration", 6.0F, 0.5F, 40.0F,
            () -> this.angleSmooth.getValue() == SMOOTH_NOISE);
    public final PercentProperty noiseResponse = new PercentProperty("Noise-Response", 45, 5, 100,
            () -> this.angleSmooth.getValue() == SMOOTH_NOISE);
    public final FloatProperty noiseSpreadYaw = new FloatProperty("Noise-SpreadYaw", 2.0F, 0.0F, 10.0F,
            () -> this.angleSmooth.getValue() == SMOOTH_NOISE);
    public final FloatProperty noiseSpreadPitch = new FloatProperty("Noise-SpreadPitch", 1.2F, 0.0F, 10.0F,
            () -> this.angleSmooth.getValue() == SMOOTH_NOISE);
    public final FloatProperty noiseScale = new FloatProperty("Noise-Scale", 0.08F, 0.01F, 0.5F,
            () -> this.angleSmooth.getValue() == SMOOTH_NOISE);
    public final PercentProperty noiseSway = new PercentProperty("Noise-SpeedSway", 25, 0, 100,
            () -> this.angleSmooth.getValue() == SMOOTH_NOISE);
    public final IntRange reactDelay = new IntRange("React-DelayTicks", 2, 4, 0, 10,
            () -> this.angleSmooth.getValue() == SMOOTH_REACT);
    public final FloatProperty reactStiffness = new FloatProperty("React-Stiffness", 0.22F, 0.02F, 1.0F,
            () -> this.angleSmooth.getValue() == SMOOTH_REACT);
    public final FloatProperty reactDamping = new FloatProperty("React-Damping", 0.72F, 0.05F, 1.0F,
            () -> this.angleSmooth.getValue() == SMOOTH_REACT);
    public final PercentProperty reactPrediction = new PercentProperty("React-Prediction", 60, 0, 100,
            () -> this.angleSmooth.getValue() == SMOOTH_REACT);
    public final FloatProperty reactTremor = new FloatProperty("React-Tremor", 0.12F, 0.0F, 1.0F,
            () -> this.angleSmooth.getValue() == SMOOTH_REACT);
    public final FloatRange reactMaxTurn = new FloatRange("React-MaxTurn", 25.0F, 40.0F, 1.0F, 180.0F,
            () -> this.angleSmooth.getValue() == SMOOTH_REACT);
    public final FloatProperty recordedFollow = new FloatProperty("Recorded-Follow", 4.0F, 0.5F, 15.0F,
            () -> this.angleSmooth.getValue() == SMOOTH_RECORDED);
    public final PercentProperty recordedStrength = new PercentProperty("Recorded-Strength", 100, 10, 100,
            () -> this.angleSmooth.getValue() == SMOOTH_RECORDED);

    public final BooleanProperty recordedUseAuraData = new BooleanProperty("Recorded-UseAuraData", true,
            () -> this.angleSmooth.getValue() == SMOOTH_RECORDED);

    public final BooleanProperty recordedAutoRecord = new BooleanProperty("Recorded-AutoRecord", true,
            () -> this.angleSmooth.getValue() == SMOOTH_RECORDED);
    public final FloatProperty trackingYawP = new FloatProperty("Tracking-YawP", 0.35F, 0.05F, 1.0F,
            () -> this.usesTracking());
    public final FloatProperty trackingPitchP = new FloatProperty("Tracking-PitchP", 0.25F, 0.05F, 1.0F,
            () -> this.usesTracking());
    public final FloatProperty trackingIntegral = new FloatProperty("Tracking-Integral", 0.04F, 0.0F, 0.3F,
            () -> this.usesTracking());
    public final FloatProperty trackingLeak = new FloatProperty("Tracking-IntegralLeak", 0.8F, 0.0F, 0.98F,
            () -> this.usesTracking());
    public final FloatProperty trackingFeedForward = new FloatProperty("Tracking-FeedForward", 0.9F, 0.0F, 1.5F,
            () -> this.usesTracking());
    public final PercentProperty trackingGainVariance = new PercentProperty("Tracking-GainVariance", 20, 0, 50,
            () -> this.usesTracking());
    public final FloatProperty trackingOnTarget = new FloatProperty("Tracking-OnTargetZone", 1.5F, 0.0F, 10.0F,
            () -> this.usesTracking());
    public final FloatRange trackingMaxYaw = new FloatRange("Tracking-MaxYawTurn", 30.0F, 45.0F, 1.0F, 180.0F,
            () -> this.usesTracking());
    public final FloatRange trackingMaxPitch = new FloatRange("Tracking-MaxPitchTurn", 15.0F, 25.0F, 1.0F, 90.0F,
            () -> this.usesTracking());
    public final FloatRange linearHorizontal = new FloatRange("HorizontalTurnSpeed", 180.0F, 180.0F, 0.0F, 180.0F,
            () -> this.angleSmooth.getValue() == 0);
    public final FloatRange linearVertical = new FloatRange("VerticalTurnSpeed", 180.0F, 180.0F, 0.0F, 180.0F,
            () -> this.angleSmooth.getValue() == 0);
    public final FloatRange sigmoidHorizontal = new FloatRange("Sigmoid-HorizontalTurnSpeed", 180.0F, 180.0F, 0.0F, 180.0F,
            () -> this.angleSmooth.getValue() == 1);
    public final FloatRange sigmoidVertical = new FloatRange("Sigmoid-VerticalTurnSpeed", 180.0F, 180.0F, 0.0F, 180.0F,
            () -> this.angleSmooth.getValue() == 1);
    public final FloatProperty sigmoidSteepness = new FloatProperty("Sigmoid-Steepness", 10.0F, 0.0F, 20.0F,
            () -> this.angleSmooth.getValue() == 1);
    public final FloatProperty sigmoidMidpoint = new FloatProperty("Sigmoid-Midpoint", 0.3F, 0.0F, 1.0F,
            () -> this.angleSmooth.getValue() == 1);
    public final IntRange interpHorizontal = new IntRange("HorizontalSpeed", 80, 85, 1, 100,
            () -> this.angleSmooth.getValue() == 2);
    public final IntRange interpVertical = new IntRange("VerticalSpeed", 20, 25, 1, 100,
            () -> this.angleSmooth.getValue() == 2);
    public final IntRange interpDirectionChange = new IntRange("DirectionChangeFactor", 95, 100, 0, 100,
            () -> this.angleSmooth.getValue() == 2);
    public final FloatProperty interpMidpoint = new FloatProperty("Interpolation-Midpoint", 0.35F, 0.0F, 1.0F,
            () -> this.angleSmooth.getValue() == 2);
    public final FloatRange yawAcceleration = new FloatRange("YawAcceleration", 20.0F, 25.0F, 1.0F, 180.0F,
            () -> this.angleSmooth.getValue() == 3);
    public final FloatRange pitchAcceleration = new FloatRange("PitchAcceleration", 20.0F, 25.0F, 1.0F, 180.0F,
            () -> this.angleSmooth.getValue() == 3);
    public final BooleanProperty dynamicAccel = new BooleanProperty("DynamicAccel", false,
            () -> this.angleSmooth.getValue() == 3);
    public final FloatProperty coefDistance = new FloatProperty("CoefDistance", -1.393F, -2.0F, 2.0F,
            () -> this.angleSmooth.getValue() == 3 && this.dynamicAccel.getValue());
    public final FloatRange yawCrosshairAccel = new FloatRange("YawCrosshairAccel", 17.0F, 20.0F, 1.0F, 180.0F,
            () -> this.angleSmooth.getValue() == 3 && this.dynamicAccel.getValue());
    public final FloatRange pitchCrosshairAccel = new FloatRange("PitchCrosshairAccel", 17.0F, 20.0F, 1.0F, 180.0F,
            () -> this.angleSmooth.getValue() == 3 && this.dynamicAccel.getValue());
    public final BooleanProperty accelerationError = new BooleanProperty("AccelerationError", true,
            () -> this.angleSmooth.getValue() == 3);
    public final FloatProperty yawAccelError = new FloatProperty("YawAccelError", 0.1F, 0.01F, 1.0F,
            () -> this.angleSmooth.getValue() == 3 && this.accelerationError.getValue());
    public final FloatProperty pitchAccelError = new FloatProperty("PitchAccelError", 0.1F, 0.01F, 1.0F,
            () -> this.angleSmooth.getValue() == 3 && this.accelerationError.getValue());
    public final BooleanProperty constantError = new BooleanProperty("ConstantError", true,
            () -> this.angleSmooth.getValue() == 3);
    public final FloatProperty yawConstantError = new FloatProperty("YawConstantError", 0.1F, 0.01F, 1.0F,
            () -> this.angleSmooth.getValue() == 3 && this.constantError.getValue());
    public final FloatProperty pitchConstantError = new FloatProperty("PitchConstantError", 0.1F, 0.01F, 1.0F,
            () -> this.angleSmooth.getValue() == 3 && this.constantError.getValue());
    public final BooleanProperty sigmoidDeceleration = new BooleanProperty("SigmoidDeceleration", false,
            () -> this.angleSmooth.getValue() == 3);
    public final FloatProperty decelSteepness = new FloatProperty("Deceleration-Steepness", 10.0F, 0.0F, 20.0F,
            () -> this.angleSmooth.getValue() == 3 && this.sigmoidDeceleration.getValue());
    public final FloatProperty decelMidpoint = new FloatProperty("Deceleration-Midpoint", 0.3F, 0.0F, 1.0F,
            () -> this.angleSmooth.getValue() == 3 && this.sigmoidDeceleration.getValue());
    public final BooleanProperty shortStop = new BooleanProperty("ShortStop", false);
    public final PercentProperty shortStopRate = new PercentProperty("ShortStop-Rate", 3, 1, 25, this.shortStop::getValue);
    public final IntRange shortStopDuration = new IntRange("ShortStop-Duration", 1, 2, 1, 5, this.shortStop::getValue);
    public final BooleanProperty fail = new BooleanProperty("Fail", false);
    public final IntProperty failRate = new IntProperty("Fail-Rate", 3, 1, 100, this.fail::getValue);
    public final FloatProperty failFactor = new FloatProperty("Fail-Factor", 0.04F, 0.01F, 0.99F, this.fail::getValue);
    public final FloatRange failHorizontal = new FloatRange("Fail-StrengthHorizontal", 5.0F, 10.0F, 1.0F, 90.0F, this.fail::getValue);
    public final FloatRange failVertical = new FloatRange("Fail-StrengthVertical", 0.0F, 2.0F, 0.0F, 90.0F, this.fail::getValue);
    public final IntRange failTransition = new IntRange("Fail-TransitionInDuration", 1, 4, 0, 20, this.fail::getValue);
    public final ModeProperty movementCorrection = new ModeProperty("MovementCorrection", 2,
            new String[]{"Off", "Strict", "Silent", "ChangeLook"});
    public final FloatProperty resetThreshold = new FloatProperty("ResetThreshold", 2.0F, 1.0F, 180.0F);
    public final IntProperty ticksUntilReset = new IntProperty("TicksUntilReset", 5, 1, 30);
    private static final int TIMING_ON_TICK = 2;
    public final ModeProperty rotationTiming = new ModeProperty("RotationTiming", 0, new String[]{"Normal", "Snap", "OnTick"});
    public final BooleanProperty aimThroughWalls = new BooleanProperty("ThroughWalls", false);
    public final BooleanProperty lazyRotation = new BooleanProperty("LazyRotation", false);

    public final BooleanProperty exemptHead = new BooleanProperty("ExemptHead", false);
    public final BooleanProperty exemptBody = new BooleanProperty("ExemptBody", false);
    public final BooleanProperty exemptFeet = new BooleanProperty("ExemptFeet", false);
    public final BooleanProperty exemptBest = new BooleanProperty("ExemptBestHitVector", false);
    public final FloatProperty exemptBestVertical = new FloatProperty("ExemptBest-Vertical", 0.2F, 0.0F, 1.0F, this.exemptBest::getValue);
    public final FloatProperty exemptBestHorizontal = new FloatProperty("ExemptBest-Horizontal", 0.1F, 0.0F, 1.0F, this.exemptBest::getValue);
    public final BooleanProperty pointGaussian = new BooleanProperty("Gaussian", false);
    public final FloatRange gaussYaw = new FloatRange("Gaussian-YawOffset", 0.0F, 0.0F, 0.0F, 1.0F, this.pointGaussian::getValue);
    public final FloatRange gaussPitch = new FloatRange("Gaussian-PitchOffset", 0.0F, 0.0F, 0.0F, 1.0F, this.pointGaussian::getValue);
    public final PercentProperty gaussChance = new PercentProperty("Gaussian-Chance", 100, this.pointGaussian::getValue);
    public final FloatRange gaussSpeed = new FloatRange("Gaussian-Speed", 0.1F, 0.2F, 0.01F, 1.0F, this.pointGaussian::getValue);
    public final FloatProperty gaussTolerance = new FloatProperty("Gaussian-Tolerance", 0.05F, 0.01F, 0.1F, this.pointGaussian::getValue);
    public final BooleanProperty pointLazy = new BooleanProperty("Lazy", false);
    public final FloatRange lazyThreshold = new FloatRange("Lazy-Threshold", 0.1F, 0.2F, 0.01F, 0.4F, this.pointLazy::getValue);
    public final BooleanProperty pointDelay = new BooleanProperty("Delay", false);
    public final IntRange delayTicks = new IntRange("Delay-Ticks", 2, 4, 0, 5, this.pointDelay::getValue);

    public final BooleanProperty requireClick = new BooleanProperty("Require-Click", false);
    public final BooleanProperty requireWeapon = new BooleanProperty("Require-Weapon", false);
    public final BooleanProperty requireEmptyHand = new BooleanProperty("Require-EmptyHand", false);
    public final BooleanProperty requireVanillaName = new BooleanProperty("Require-VanillaName", false);
    public final BooleanProperty requireNotBreaking = new BooleanProperty("Require-NotBreaking", false);

    public final ModeProperty raycast = new ModeProperty("Raycast", 2, new String[]{"None", "Enemy", "All"});

    private static final int PATH_PACKET = 0;
    private static final int PATH_INPUT = 2;
    public final ModeProperty attackPath = new ModeProperty("AttackPath", 2, new String[]{"Packet", "Vanilla", "Input"});
    public final ModeProperty criticals = new ModeProperty("Criticals", 0, new String[]{"Smart", "Ignore", "Always"});
    public final BooleanProperty keepSprint = new BooleanProperty("KeepSprint", true,
            () -> this.attackPath.getValue() == PATH_PACKET);
    public final BooleanProperty ignoreOpenInventory = new BooleanProperty("IgnoreOpenInventory", true, () -> !inputPath());
    public final BooleanProperty simulateInventoryClosing = new BooleanProperty("SimulateInventoryClosing", true,
            () -> !inputPath() && this.ignoreOpenInventory.getValue());

    public final BooleanProperty autoBlocking = new BooleanProperty("AutoBlocking", false);
    public final ModeProperty blockMode = new ModeProperty("BlockMode", 1, new String[]{"Basic", "Interact", "Fake",
            "Helper", "Auto", "Lag", "Predict", "Manual", "Slinky", "Full", "Yuri", "Rhythm", "Raven", "Crab"},
            this.autoBlocking::getValue)

            .retire("Full", "Auto", "Lag", "Predict")

            .retire("Slinky", "Crab");

    private static final int[] AUTOBLOCK_MODES = {0, 1, 2, 4, 5, 6, 7, 8, -1, 9, 10};
    private static final int FIRST_AUTOBLOCK_MODE = 3;
    private final java.util.function.BooleanSupplier lbBlocking =
            () -> this.autoBlocking.getValue() && this.blockMode.getValue() < FIRST_AUTOBLOCK_MODE;
    public final BooleanProperty simulateVanillaUse = new BooleanProperty("SimulateVanillaUse", true, this.lbBlocking);

    public final ModeProperty unblockMode = new ModeProperty("UnblockMode", 0, new String[]{"StopUsingItem", "ChangeSlot", "None"},
            this.lbBlocking);
    public final IntRange reblock = new IntRange("Reblock", 0, 0, 0, 3, this.lbBlocking);
    public final IntRange pauseOnUnblock = new IntRange("PauseOnUnblock", 0, 0, 0, 3, this.lbBlocking);
    public final PercentProperty blockChance = new PercentProperty("AutoBlock-Chance", 100, this.lbBlocking);
    public final IntProperty blockBlink = new IntProperty("Blink", 0, 0, 10, this.lbBlocking);
    public final BooleanProperty prioritizeBlocking = new BooleanProperty("PrioritizeBlocking", true, this.lbBlocking);
    public final BooleanProperty onScanRange = new BooleanProperty("OnScanRange", true, this.lbBlocking);
    public final BooleanProperty onlyWhenInDanger = new BooleanProperty("OnlyWhenInDanger", false, this.lbBlocking);

    public final IntProperty blockHurtTime = new IntProperty("BlockHurtTime", 6, 0, 10,
            () -> this.lbBlocking.getAsBoolean() && this.blockMode.getValue() < 2);
    public final FloatProperty dangerTolerance = new FloatProperty("Danger-Tolerance", 0.3F, 0.0F, 1.0F,
            () -> this.lbBlocking.getAsBoolean() && this.onlyWhenInDanger.getValue());
    public final FloatRange dangerForceActive = new FloatRange("Danger-ForceActiveRange", 0.0F, 1.0F, 0.0F, 6.0F,
            () -> this.lbBlocking.getAsBoolean() && this.onlyWhenInDanger.getValue());

    private static final int BLOCK_RHYTHM = 11;
    private final java.util.function.BooleanSupplier rhythmShown =
            () -> this.autoBlocking.getValue() && this.blockMode.getValue() == BLOCK_RHYTHM;
    public final IntProperty rhythmMinHold = new IntProperty("Rhythm-MinHold", 2, 1, 5, this.rhythmShown);
    public final IntProperty rhythmPatience = new IntProperty("Rhythm-Patience", 3, 0, 10, this.rhythmShown);

    public final IntProperty rhythmGuard = new IntProperty("Rhythm-Guard", 2, 1, 10, this.rhythmShown);
    public final FloatProperty rhythmEnemyReach = new FloatProperty("Rhythm-EnemyReach", 3.3F, 3.0F, 4.5F, this.rhythmShown);
    public final FloatProperty rhythmAimTolerance = new FloatProperty("Rhythm-AimTolerance", 0.3F, 0.0F, 1.0F, this.rhythmShown);
    public final BooleanProperty rhythmOnlyClicking = new BooleanProperty("Rhythm-OnlyWhenClicking", true, this.rhythmShown);
    public final BooleanProperty rhythmLag = new BooleanProperty("Rhythm-Lag", true, this.rhythmShown);

    public final BooleanProperty rhythmFreeRaise = new BooleanProperty("Rhythm-FreeRaise", false, this.rhythmShown);
    public final IntProperty rhythmLagMax = new IntProperty("Rhythm-LagMax", 5, 1, 10,
            () -> this.rhythmShown.getAsBoolean() && this.rhythmLag.getValue());
    public final BooleanProperty rhythmLog = new BooleanProperty("Rhythm-Log", true, this.rhythmShown);

    public final IntProperty attackOnDamage = new IntProperty("AttackOnDamage", 0, 0, 4);
    public final BooleanProperty noAirSprintHit = new BooleanProperty("NoAirSprintHit", false);

    private final DamageHits damageHits = new DamageHits();
    public final BooleanProperty failSwing = new BooleanProperty("FailSwing", false);
    public final FloatRange failSwingRange = new FloatRange("FailSwing-AdditionalRange", 2.5F, 3.0F, 0.0F, 10.0F, this.failSwing::getValue);
    public final ModeProperty notifyWhenFail = new ModeProperty("NotifyWhenFail", 1, new String[]{"None", "Box", "Sound"},
            this.failSwing::getValue);
    public final IntProperty notifyFade = new IntProperty("Notify-Fade", 4, 1, 10,
            () -> this.failSwing.getValue() && this.notifyWhenFail.getValue() == 1);
    public final ColorProperty notifyColor = new ColorProperty("Notify-Color", 0xFFB348,
            () -> this.failSwing.getValue() && this.notifyWhenFail.getValue() == 1);
    public final BooleanProperty notifyRainbow = new BooleanProperty("Notify-Rainbow", false,
            () -> this.failSwing.getValue() && this.notifyWhenFail.getValue() == 1);
    public final FloatProperty notifyVolume = new FloatProperty("Notify-Volume", 50.0F, 0.0F, 100.0F,
            () -> this.failSwing.getValue() && this.notifyWhenFail.getValue() == 2);
    public final FloatProperty notifyPitch = new FloatProperty("Notify-Pitch", 0.8F, 0.0F, 2.0F,
            () -> this.failSwing.getValue() && this.notifyWhenFail.getValue() == 2);

    public final BooleanProperty fightBot = new BooleanProperty("FightBot", false);
    public final FloatProperty opponentRange = new FloatProperty("OpponentRange", 3.0F, 0.1F, 10.0F, this.fightBot::getValue);
    public final FloatProperty dangerousYaw = new FloatProperty("DangerousYaw", 55.0F, 0.0F, 90.0F, this.fightBot::getValue);
    public final BooleanProperty runawayOnCooldown = new BooleanProperty("RunawayOnCooldown", true, this.fightBot::getValue);
    public final FloatProperty fightBotRange = new FloatProperty("FightBot-Range", 50.0F, 10.0F, 100.0F, this.fightBot::getValue);
    public final BooleanProperty visibleOnly = new BooleanProperty("VisibleOnly", true, this.fightBot::getValue);
    public final BooleanProperty notWhenVoid = new BooleanProperty("NotWhenVoid", true, this.fightBot::getValue);
    public final BooleanProperty leader = new BooleanProperty("Leader", false, this.fightBot::getValue);
    public final TextProperty leaderName = new TextProperty("Leader-Username", "",
            () -> this.fightBot.getValue() && this.leader.getValue());
    public final FloatProperty leaderRadius = new FloatProperty("Leader-Radius", 5.0F, 2.0F, 10.0F,
            () -> this.fightBot.getValue() && this.leader.getValue());
    public final BooleanProperty autoJump = new BooleanProperty("Auto-Jump", true, this.fightBot::getValue);
    public final BooleanProperty autoSwim = new BooleanProperty("Auto-Swim", true, this.fightBot::getValue);
    public final BooleanProperty autoSprint = new BooleanProperty("Auto-Sprint", true, this.fightBot::getValue);

    public final BooleanProperty rangeIndicator = new BooleanProperty("RangeIndicator", false);
    public final ModeProperty indicatorColorMode = new ModeProperty("Indicator-ColorMode", 0,
            new String[]{"Static", "Rainbow", "Distance"}, this.rangeIndicator::getValue);
    public final ColorProperty idleColor = new ColorProperty("Indicator-IdleColor", 0xFF3232, this.rangeIndicator::getValue);
    public final IntProperty idleAlpha = new IntProperty("Indicator-IdleAlpha", 80, 0, 255, this.rangeIndicator::getValue);
    public final ColorProperty activeColor = new ColorProperty("Indicator-ActiveColor", 0x32FF32, this.rangeIndicator::getValue);
    public final IntProperty activeAlpha = new IntProperty("Indicator-ActiveAlpha", 80, 0, 255, this.rangeIndicator::getValue);
    public final BooleanProperty indicatorOutline = new BooleanProperty("Indicator-Outline", true, this.rangeIndicator::getValue);
    public final IntProperty outlineAlpha = new IntProperty("Indicator-OutlineAlpha", 120, 0, 255,
            () -> this.rangeIndicator.getValue() && this.indicatorOutline.getValue());
    public final BooleanProperty pulseAnimation = new BooleanProperty("Indicator-Pulse", false, this.rangeIndicator::getValue);
    public final FloatProperty pulseSpeed = new FloatProperty("Indicator-PulseSpeed", 2.0F, 0.5F, 5.0F,
            () -> this.rangeIndicator.getValue() && this.pulseAnimation.getValue());
    public final FloatProperty pulseIntensity = new FloatProperty("Indicator-PulseIntensity", 0.15F, 0.05F, 0.5F,
            () -> this.rangeIndicator.getValue() && this.pulseAnimation.getValue());
    public final BooleanProperty fadeAnimation = new BooleanProperty("Indicator-Fade", true, this.rangeIndicator::getValue);
    public final FloatProperty fadeSpeed = new FloatProperty("Indicator-FadeSpeed", 0.1F, 0.01F, 0.5F,
            () -> this.rangeIndicator.getValue() && this.fadeAnimation.getValue());
    public final IntProperty wallRangeAlpha = new IntProperty("Indicator-WallRangeAlpha", 0, 0, 255, this.rangeIndicator::getValue);
    public final IntProperty scanRangeAlpha = new IntProperty("Indicator-ScanRangeAlpha", 0, 0, 255, this.rangeIndicator::getValue);
    public final IntProperty opponentRangeAlpha = new IntProperty("Indicator-OpponentRangeAlpha", 0, 0, 255, this.rangeIndicator::getValue);
    public final BooleanProperty hideWhenDead = new BooleanProperty("Indicator-HideWhenDead", true, this.rangeIndicator::getValue);
    public final BooleanProperty hideWhenSpectator = new BooleanProperty("Indicator-HideWhenSpectator", true, this.rangeIndicator::getValue);
    public final BooleanProperty hideInVehicle = new BooleanProperty("Indicator-HideInVehicle", false, this.rangeIndicator::getValue);
    public final BooleanProperty respectInventory = new BooleanProperty("Indicator-RespectInventorySetting", true, this.rangeIndicator::getValue);
    public final BooleanProperty indicatorCovered = new BooleanProperty("Indicator-CanBeCovered", false, this.rangeIndicator::getValue);

    public final BooleanProperty targetRender = new BooleanProperty("TargetRender", true);
    public final ModeProperty targetRenderMode = new ModeProperty("TargetRender-Mode", 0,
            new String[]{"Legacy", "Circle", "GlowingCircle", "Ghost"}, this.targetRender::getValue);
    public final ColorProperty targetColor = new ColorProperty("TargetRender-Color", 0x007CFF, this.targetRender::getValue);
    public final IntProperty targetAlpha = new IntProperty("TargetRender-Alpha", 100, 0, 255, this.targetRender::getValue);
    public final FloatProperty targetSize = new FloatProperty("TargetRender-Size", 0.5F, 0.1F, 2.0F,
            () -> this.targetRender.getValue() && (this.targetRenderMode.getValue() == 0 || this.targetRenderMode.getValue() == 3));
    public final FloatProperty targetHeight = new FloatProperty("TargetRender-Height", 0.1F, 0.02F, 2.0F,
            () -> this.targetRender.getValue() && this.targetRenderMode.getValue() == 0);
    public final FloatProperty targetYOffset = new FloatProperty("TargetRender-ExtraYOffset", 0.1F, 0.0F, 1.0F,
            () -> this.targetRender.getValue() && this.targetRenderMode.getValue() == 0);
    public final FloatProperty targetRadius = new FloatProperty("TargetRender-Radius", 0.85F, 0.1F, 2.0F,
            () -> this.targetRender.getValue() && (this.targetRenderMode.getValue() == 1 || this.targetRenderMode.getValue() == 2));
    public final FloatProperty targetInnerRadius = new FloatProperty("TargetRender-InnerRadius", 0.0F, 0.0F, 2.0F,
            () -> this.targetRender.getValue() && this.targetRenderMode.getValue() == 1);
    public final FloatProperty glowHeight = new FloatProperty("TargetRender-GlowHeight", 0.3F, -1.0F, 1.0F,
            () -> this.targetRender.getValue() && this.targetRenderMode.getValue() == 2);
    public final IntProperty ghostLength = new IntProperty("TargetRender-Length", 25, 15, 40,
            () -> this.targetRender.getValue() && this.targetRenderMode.getValue() == 3);

    private final Clicker clicker = new Clicker();

    private final atlas.humanize.Humanizer humanizer = new atlas.humanize.Humanizer(atlas.humanize.Humanizer.CONSUMER_LIQUIDBOUNCE);

    private atlas.humanize.Humanizer.Verdict verdict;

    private boolean reacted = true;
    private final atlas.lb.combat.NearMiss nearMiss = new atlas.lb.combat.NearMiss();

    private boolean nearMissPending;

    private int nearMissWaits;

    private boolean nearMissAimed;
    private int angularTarget = -1;
    private float lastYawToTarget = Float.NaN;
    private final AuraRotations rotations = new AuraRotations();
    private final PointTracker pointTracker = new PointTracker();
    private final TargetTracker<EntityLivingBase> targetTracker = new TargetTracker<EntityLivingBase>();
    private final AngleSmooth.Linear linear = new AngleSmooth.Linear();
    private final AngleSmooth.Sigmoid sigmoid = new AngleSmooth.Sigmoid();
    private final AngleSmooth.Interpolation interpolation = new AngleSmooth.Interpolation();
    private final AngleSmooth.Acceleration acceleration = new AngleSmooth.Acceleration();
    private final AngleSmooth.AimAssist aimAssistSmooth = new AngleSmooth.AimAssist();
    private final AngleSmooth.Tracking tracking = new AngleSmooth.Tracking();
    private final NoiseAim noiseAim = new NoiseAim();
    private final ReactionAim reactionAim = new ReactionAim();
    private final RecordedAim recordedAim = new RecordedAim();

    private volatile int recordingsRead;

    private boolean autoRecordAsked;

    private EntityLivingBase trackedTarget;
    private float scanAddition = -1.0F;
    private long lastAttackKeyAt;

    int waitTicks;

    private boolean enforcedBlocking;
    private boolean blockVisual;
    private boolean hasBlockedSinceAttack;
    private boolean inDanger;
    private int reblockTicks = -1;
    private int pauseOnUnblockTicks = -1;
    private final atlas.lb.combat.BlockBlink blockHold = new atlas.lb.combat.BlockBlink();
    private boolean blinking;

    private final atlas.lb.combat.RhythmBlock rhythm = new atlas.lb.combat.RhythmBlock();
    private final RhythmLog rhythmLogger = new RhythmLog();

    private int rhythmTick;

    private atlas.lb.combat.RhythmBlock.Decision rhythmDecision;
    private atlas.lb.combat.RhythmBlock.Input rhythmInput;
    private boolean rhythmDecided;

    private boolean rhythmOwnsKey;
    private boolean rhythmRunning;

    private float failSwingAddition = -1.0F;
    private final List<double[]> failedHits = new ArrayList<double[]>();
    private int failedHitsIncrement;

    private float colorFactor;

    public KillAuraLB() {
        super("LiquidAura", false, false, "LiquidBounce's KillAura");

        AimFeed.listen(this.recordedAim::addLive);
        this.clicker.setEnforced(tick -> tick == 0 && (damageHitDue() || hitOwed()));
    }

    private boolean damageHitDue() {
        return this.damageHits.due(System.currentTimeMillis());
    }

    @EventTarget(Priority.HIGHEST)
    public void onKnockbackTaken(atlas.events.PacketEvent event) {
        if (this.isEnabled()) {
            this.damageHits.onPacket(event, this.attackOnDamage.getValue());
        }
    }

    private static final int PLACE_YIELD_TICKS = 10;
    private static final float PLACE_LOOK_TOLERANCE = 5.0F;
    private int placeYieldTicks;

    @EventTarget
    public void onRightClickPlace(atlas.events.RightClickMouseEvent event) {
        if (!this.isEnabled() || mc.thePlayer == null || event.isCancelled()) {
            return;
        }
        ItemStack held = mc.thePlayer.getHeldItem();
        if (held == null || !(held.getItem() instanceof net.minecraft.item.ItemBlock)) {
            return;
        }
        this.placeYieldTicks = PLACE_YIELD_TICKS;
        this.rotations.expire();
        Rotation sent = this.serverLook;
        if (sent != null && this.rotations.current() != null) {
            float[] d = sent.deltaTo(new Rotation(mc.thePlayer.rotationYaw, mc.thePlayer.rotationPitch));
            if (Math.abs(d[0]) > PLACE_LOOK_TOLERANCE || Math.abs(d[1]) > PLACE_LOOK_TOLERANCE) {
                event.setCancelled(true);
            }
        }
    }

    public EntityLivingBase getTarget() {
        return this.targetTracker.target();
    }

    public EntityLivingBase targetWithin(double beyondReach) {
        EntityLivingBase target = this.targetTracker.target();
        return target != null && target.isEntityAlive() && mc.thePlayer != null
                && RotationUtil.distanceToBox(target, mc.thePlayer.getPositionEyes(1.0F)) <= interactionRange() + beyondReach
                ? target : null;
    }

    public boolean isAttackAllowed() {
        return mc.thePlayer != null && !shouldPauseCombat() && this.placeYieldTicks <= 0 && requirementsMet();
    }

    private static boolean shouldPauseCombat() {
        if (atlas.management.Arbiter.catching()) {
            atlas.management.Arbiter.yielded("Silent Aura");
            return true;
        }
        Module scaffold = atlas.Atlas.moduleManager.modules.get(Scaffold.class);
        if (scaffold != null && scaffold.isEnabled()) {
            return true;
        }
        BedNuker bedNuker = (BedNuker) atlas.Atlas.moduleManager.modules.get(BedNuker.class);
        if (bedNuker != null && bedNuker.isEnabled() && bedNuker.isReady()) {
            return true;
        }
        AutoHeal autoHeal = (AutoHeal) atlas.Atlas.moduleManager.modules.get(AutoHeal.class);
        return autoHeal != null && autoHeal.isEnabled() && autoHeal.isSwitching();
    }

    public atlas.humanize.Humanizer humanizer() {
        return this.humanizer;
    }

    public float reach() {
        return interactionRange();
    }

    public boolean isAuraBlocking() {
        if (rhythmSelected()) {
            return this.rhythmOwnsKey && mc.thePlayer != null && mc.thePlayer.isUsingItem() && ItemUtil.isHoldingSword();
        }
        if (delegatesBlock()) {
            return noSlowServerBlocking() && ItemUtil.isHoldingSword();
        }
        return this.enforcedBlocking && ItemUtil.isHoldingSword();
    }

    public boolean isBlockVisual() {
        return this.blockVisual && this.autoBlocking.getValue() && ItemUtil.isHoldingSword();
    }

    private void stopAutoRecord() {
        this.autoRecordAsked = false;
        TellyRecorder recorder = atlas.Atlas.moduleManager == null ? null
                : (TellyRecorder) atlas.Atlas.moduleManager.modules.get(TellyRecorder.class);
        if (recorder != null) {
            recorder.stopForAura();
        }
    }

    private boolean usesTracking() {
        return this.angleSmooth.getValue() == SMOOTH_TRACKING || this.angleSmooth.getValue() == SMOOTH_RECORDED;
    }

    private void applyTracking() {
        this.tracking.yawP = this.trackingYawP.getValue();
        this.tracking.pitchP = this.trackingPitchP.getValue();
        this.tracking.integral = this.trackingIntegral.getValue();
        this.tracking.leak = this.trackingLeak.getValue();
        this.tracking.feedForward = this.trackingFeedForward.getValue();
        this.tracking.gainVariance = this.trackingGainVariance.getValue() / 100.0F;
        this.tracking.onTargetZone = this.trackingOnTarget.getValue();
        this.tracking.maxYawMin = this.trackingMaxYaw.low();
        this.tracking.maxYawMax = this.trackingMaxYaw.high();
        this.tracking.maxPitchMin = this.trackingMaxPitch.low();
        this.tracking.maxPitchMax = this.trackingMaxPitch.high();
    }

    private void readRecordings() {
        if (this.recordingsRead != 0) {
            return;
        }
        this.recordingsRead = 1;
        Thread reader = new Thread(() -> {
            AimLibrary library = AimLibrary.load(new java.io.File("./config/Atlas/recordings/"));
            this.recordedAim.setLibrary(library);
            this.recordingsRead = 2;
            final String text = library.size() == 0
                    ? "Recorded: no aim recordings yet (Recorder, record-combat). Using Tracking until there are."
                    : "Recorded: " + library.size() + " ticks of your aim loaded.";
            mc.addScheduledTask(() -> atlas.util.ChatUtil.sendFormatted(atlas.Atlas.clientName + "&7" + text));
        }, "Atlas-AimLibrary");
        reader.setDaemon(true);
        reader.start();
    }

    @Override
    public void onDisabled() {
        if (this.recordingsRead == 2) {
            this.recordingsRead = 0;
        }
        stopAutoRecord();
        this.damageHits.clear();
        if (mc.thePlayer != null) {
            stopBlocking(false);
        }
        lbLetGo();

        rhythmEndHold("off");
        rhythmLetGo(mc.currentScreen == null);
        this.rhythm.reset();
        if (this.rhythmRunning) {
            this.rhythmRunning = false;
            this.rhythmLogger.stop();
        }
        BlockHit autoBlock = (BlockHit) atlas.Atlas.moduleManager.modules.get(BlockHit.class);
        if (autoBlock != null) {
            autoBlock.driveFromAura(-1);
        }
        setBlink(false);
        this.hasBlockedSinceAttack = false;
        this.inDanger = false;
        this.targetTracker.reset();
        this.humanizer.reset();
        this.reacted = true;
        this.verdict = null;

        this.rotations.expire();
        this.pointTracker.reset();
        this.failedHits.clear();
        this.failedHitsIncrement = 0;
    }

    @EventTarget
    public void onWorld(atlas.events.LoadWorldEvent event) {
        this.damageHits.clear();
        this.serverSamples.clear();
        this.rotations.reset();
        this.enforcedBlocking = false;
        this.swordUpThere = false;
        this.blockVisual = false;
        setBlink(false);

        this.rhythmHolding = false;
        this.enemySwings.clear();
        rhythmLetGo(true);
        this.rhythm.reset();
        if (this.rhythmRunning) {
            this.rhythmRunning = false;
            this.rhythmLogger.stop();
        }
    }

    private boolean swordUpThere;

    private void followSword(atlas.events.PacketEvent event) {
        if (event.getType() != EventType.SEND || event.isCancelled()) {
            return;
        }
        net.minecraft.network.Packet<?> packet = event.getPacket();
        if (packet instanceof net.minecraft.network.play.client.C08PacketPlayerBlockPlacement) {
            net.minecraft.network.play.client.C08PacketPlayerBlockPlacement use =
                    (net.minecraft.network.play.client.C08PacketPlayerBlockPlacement) packet;
            if (use.getPlacedBlockDirection() == 255 && use.getStack() != null && use.getStack().getItem() instanceof ItemSword) {
                this.swordUpThere = true;
            }
        } else if (packet instanceof net.minecraft.network.play.client.C09PacketHeldItemChange
                || packet instanceof net.minecraft.network.play.client.C07PacketPlayerDigging
                && ((net.minecraft.network.play.client.C07PacketPlayerDigging) packet).getStatus()
                == net.minecraft.network.play.client.C07PacketPlayerDigging.Action.RELEASE_USE_ITEM) {
            this.swordUpThere = false;
        }
    }

    @EventTarget
    public void onPacket(atlas.events.PacketEvent event) {
        followSword(event);
        if (event.getType() == EventType.SEND && !event.isCancelled() && event.getPacket() instanceof C02PacketUseEntity
                && ((C02PacketUseEntity) event.getPacket()).getAction() == C02PacketUseEntity.Action.ATTACK) {
            this.lbLastAttackTick = this.rhythmTick;
            this.nearMiss.attacked();
        }
        if (this.isEnabled() && event.getType() == EventType.SEND && !event.isCancelled()
                && event.getPacket() instanceof C02PacketUseEntity
                && ((C02PacketUseEntity) event.getPacket()).getAction() == C02PacketUseEntity.Action.ATTACK
                && rhythmSelected() && mc.theWorld != null) {
            EntityLivingBase target = this.targetTracker.target();
            Entity hit = ((C02PacketUseEntity) event.getPacket()).getEntityFromWorld(mc.theWorld);
            if (target != null && hit == target) {
                boolean due = this.rhythmDecision != null && this.rhythmInput != null
                        && this.rhythmInput.tick == this.rhythmTick && this.rhythmDecision.wait <= 0;
                this.rhythm.attackSent(this.rhythmTick);
                if (this.rhythmRunning && this.rhythmLog.getValue()) {
                    this.rhythmLogger.attack(this.rhythmTick, target.getName(), target.hurtTime,
                            this.rhythmDecision == null ? 99 : this.rhythmDecision.wait,
                            this.rhythmDecision == null ? rttTicks() : this.rhythmDecision.rtt, due);
                }
            }
        }
        if (this.isEnabled() && event.getType() == EventType.SEND
                && event.getPacket() instanceof net.minecraft.network.play.client.C09PacketHeldItemChange
                && this.enforcedBlocking) {
            this.blockVisual = false;
            this.enforcedBlocking = false;
        }
    }

    private void applySettings() {
        this.linear.horizontalMin = this.linearHorizontal.low();
        this.linear.horizontalMax = this.linearHorizontal.high();
        this.linear.verticalMin = this.linearVertical.low();
        this.linear.verticalMax = this.linearVertical.high();
        this.sigmoid.horizontalMin = this.sigmoidHorizontal.low();
        this.sigmoid.horizontalMax = this.sigmoidHorizontal.high();
        this.sigmoid.verticalMin = this.sigmoidVertical.low();
        this.sigmoid.verticalMax = this.sigmoidVertical.high();
        this.sigmoid.steepness = this.sigmoidSteepness.getValue();
        this.sigmoid.midpoint = this.sigmoidMidpoint.getValue();
        this.interpolation.horizontalMin = this.interpHorizontal.low();
        this.interpolation.horizontalMax = this.interpHorizontal.high();
        this.interpolation.verticalMin = this.interpVertical.low();
        this.interpolation.verticalMax = this.interpVertical.high();
        this.interpolation.directionChangeMin = this.interpDirectionChange.low();
        this.interpolation.directionChangeMax = this.interpDirectionChange.high();
        this.interpolation.midpoint = this.interpMidpoint.getValue();
        this.acceleration.yawAccelMin = this.yawAcceleration.low();
        this.acceleration.yawAccelMax = this.yawAcceleration.high();
        this.acceleration.pitchAccelMin = this.pitchAcceleration.low();
        this.acceleration.pitchAccelMax = this.pitchAcceleration.high();
        this.acceleration.dynamicAccel = this.dynamicAccel.getValue();
        this.acceleration.coefDistance = this.coefDistance.getValue();
        this.acceleration.yawCrosshairMin = this.yawCrosshairAccel.low();
        this.acceleration.yawCrosshairMax = this.yawCrosshairAccel.high();
        this.acceleration.pitchCrosshairMin = this.pitchCrosshairAccel.low();
        this.acceleration.pitchCrosshairMax = this.pitchCrosshairAccel.high();
        this.acceleration.accelerationError = this.accelerationError.getValue();
        this.acceleration.yawAccelError = this.yawAccelError.getValue();
        this.acceleration.pitchAccelError = this.pitchAccelError.getValue();
        this.acceleration.constantError = this.constantError.getValue();
        this.acceleration.yawConstantError = this.yawConstantError.getValue();
        this.acceleration.pitchConstantError = this.pitchConstantError.getValue();
        this.acceleration.sigmoidDeceleration = this.sigmoidDeceleration.getValue();
        this.acceleration.steepness = this.decelSteepness.getValue();
        this.acceleration.midpoint = this.decelMidpoint.getValue();
        switch (this.angleSmooth.getValue()) {
            case 1:
                this.rotations.smooth = this.sigmoid;
                break;
            case 2:
                this.rotations.smooth = this.interpolation;
                break;
            case 3:
                this.rotations.smooth = this.acceleration;
                break;
            case SMOOTH_AIMASSIST: {
                AimAssist assist = aimAssist();
                if (assist != null) {
                    this.aimAssistSmooth.horizontalSpeed = assist.hSpeed.getValue();
                    this.aimAssistSmooth.verticalSpeed = assist.vSpeed.getValue();
                    this.aimAssistSmooth.smoothing = assist.smoothing.getValue() / 100.0F;
                    this.aimAssistSmooth.strafeIncrease = assist.strafeIncrease.getValue();
                }
                float strafe = mc.thePlayer == null ? 0.0F : mc.thePlayer.movementInput.moveStrafe;
                this.aimAssistSmooth.strafeSide = strafe > 0.0F ? 1 : (strafe < 0.0F ? -1 : 0);
                this.rotations.smooth = this.aimAssistSmooth;
                break;
            }
            case SMOOTH_TRACKING:
                applyTracking();
                this.rotations.smooth = this.tracking;
                break;
            case SMOOTH_NOISE:
                this.noiseAim.speedMin = this.noiseSpeed.low();
                this.noiseAim.speedMax = this.noiseSpeed.high();
                this.noiseAim.acceleration = this.noiseAcceleration.getValue();
                this.noiseAim.response = this.noiseResponse.getValue() / 100.0F;
                this.noiseAim.spreadYaw = this.noiseSpreadYaw.getValue();
                this.noiseAim.spreadPitch = this.noiseSpreadPitch.getValue();
                this.noiseAim.scale = this.noiseScale.getValue();
                this.noiseAim.sway = this.noiseSway.getValue() / 100.0F;
                this.rotations.smooth = this.noiseAim;
                break;
            case SMOOTH_REACT:
                this.reactionAim.delayMin = this.reactDelay.low();
                this.reactionAim.delayMax = this.reactDelay.high();
                this.reactionAim.stiffness = this.reactStiffness.getValue();
                this.reactionAim.damping = this.reactDamping.getValue();
                this.reactionAim.prediction = this.reactPrediction.getValue() / 100.0F;
                this.reactionAim.tremor = this.reactTremor.getValue();
                this.reactionAim.maxTurnYaw = this.reactMaxTurn.high();
                this.reactionAim.maxTurnPitch = Math.min(this.reactMaxTurn.low(), 90.0F);
                this.rotations.smooth = this.reactionAim;
                break;
            case SMOOTH_RECORDED:
                readRecordings();
                this.recordedAim.follow = this.recordedFollow.getValue();
                this.recordedAim.strength = this.recordedStrength.getValue() / 100.0F;
                this.recordedAim.useAuraData = this.recordedUseAuraData.getValue();

                applyTracking();
                this.recordedAim.fallback = this.tracking;
                this.rotations.smooth = this.recordedAim;
                if (this.recordedAutoRecord.getValue() && !this.autoRecordAsked) {
                    this.autoRecordAsked = true;
                    TellyRecorder recorder = (TellyRecorder) atlas.Atlas.moduleManager.modules.get(TellyRecorder.class);
                    if (recorder != null) {
                        recorder.startForAura();
                    }
                }
                break;
            default:
                this.rotations.smooth = this.linear;
        }
        if (this.autoRecordAsked && (this.angleSmooth.getValue() != SMOOTH_RECORDED || !this.recordedAutoRecord.getValue())) {
            stopAutoRecord();
        }
        this.rotations.movementCorrection = this.movementCorrection.getValue();
        this.rotations.resetThreshold = this.resetThreshold.getValue();
        this.rotations.ticksUntilReset = this.ticksUntilReset.getValue();
        this.rotations.shortStopOn = this.shortStop.getValue();
        this.rotations.shortStopRate = this.shortStopRate.getValue();
        this.rotations.shortStopMin = this.shortStopDuration.low();
        this.rotations.shortStopMax = this.shortStopDuration.high();
        this.rotations.failOn = this.fail.getValue();
        this.rotations.failRate = this.failRate.getValue();
        this.rotations.failFactor = this.failFactor.getValue();
        this.rotations.failHorizontalMin = this.failHorizontal.low();
        this.rotations.failHorizontalMax = this.failHorizontal.high();
        this.rotations.failVerticalMin = this.failVertical.low();
        this.rotations.failVerticalMax = this.failVertical.high();
        this.rotations.failTransitionMin = this.failTransition.low();
        this.rotations.failTransitionMax = this.failTransition.high();

        this.pointTracker.exemptParts = (this.exemptHead.getValue() ? PointTracker.PART_HEAD : 0)
                | (this.exemptBody.getValue() ? PointTracker.PART_BODY : 0)
                | (this.exemptFeet.getValue() ? PointTracker.PART_FEET : 0);
        this.pointTracker.exemptBest = this.exemptBest.getValue();
        this.pointTracker.exemptBestVertical = this.exemptBestVertical.getValue();
        this.pointTracker.exemptBestHorizontal = this.exemptBestHorizontal.getValue();
        this.pointTracker.gaussianOn = this.pointGaussian.getValue();
        this.pointTracker.gaussYawMin = this.gaussYaw.low();
        this.pointTracker.gaussYawMax = this.gaussYaw.high();
        this.pointTracker.gaussPitchMin = this.gaussPitch.low();
        this.pointTracker.gaussPitchMax = this.gaussPitch.high();
        this.pointTracker.gaussChance = this.gaussChance.getValue();
        this.pointTracker.gaussSpeedMin = this.gaussSpeed.low();
        this.pointTracker.gaussSpeedMax = this.gaussSpeed.high();
        this.pointTracker.gaussTolerance = this.gaussTolerance.getValue();
        this.pointTracker.lazyOn = this.pointLazy.getValue();
        this.pointTracker.lazyMin = this.lazyThreshold.low();
        this.pointTracker.lazyMax = this.lazyThreshold.high();
        this.pointTracker.delayOn = this.pointDelay.getValue();
        this.pointTracker.delayMin = this.delayTicks.low();
        this.pointTracker.delayMax = this.delayTicks.high();

        this.targetTracker.fov = this.targetFov.getValue();
        this.targetTracker.maxHurtTime = this.hurtTime.getValue();
        this.targetTracker.typeFirst = this.playersFirst.getValue();
        this.targetTracker.priorities = new int[]{this.priority.getValue() + 1, this.thenBy.getValue()};
        if (this.scanAddition < 0.0F) {
            this.scanAddition = this.scanRangeIncrease.random();
        }
    }

    private static AimAssist aimAssist() {
        Module module = atlas.Atlas.moduleManager == null ? null : atlas.Atlas.moduleManager.modules.get(AimAssist.class);
        return module instanceof AimAssist ? (AimAssist) module : null;
    }

    private PointTracker.Point aimAssistPoint(EntityLivingBase entity, Vec3 eyes, Rotation from) {
        AimAssist assist = aimAssist();
        float lead = assist == null ? 1.0F : assist.lead.getValue();
        boolean multipoint = assist == null || assist.multipoint.getValue();
        AxisAlignedBB box = hitBox(entity);
        if (lead > 0.0F) {
            box = box.offset((entity.posX - entity.lastTickPosX) * lead, 0.0, (entity.posZ - entity.lastTickPosZ) * lead);
        }
        Vec3 point;
        if (multipoint) {
            point = atlas.util.RotationEngine.nearestOnBox(atlas.util.RotationEngine.aimBox(box, 0.15, 0.05, 0.85),
                    eyes, from.yaw, from.pitch);
        } else {
            double height = box.maxY - box.minY;
            double y = Math.max(box.minY + 0.05 * height, Math.min(box.minY + 0.75 * height, eyes.yCoord));
            point = new Vec3((box.minX + box.maxX) / 2.0, y, (box.minZ + box.maxZ) / 2.0);
        }
        return new PointTracker.Point(new double[]{point.xCoord, point.yCoord, point.zCoord}, box(box));
    }

    private float interactionRange() {
        return AuraRules.interactionRange(this.rangeIncrease.getValue()) - this.reachDrift.cut();
    }

    private float wallsRange() {
        return Math.min(this.throughWallsRange.getValue(), interactionRange());
    }

    private float scanRange() {
        return AuraRules.scanRange(interactionRange(), wallsRange(), this.scanAddition);
    }

    @EventTarget(Priority.HIGHEST)
    public void onTick(TickEvent event) {
        if (!this.isEnabled() || event.getType() != EventType.PRE || mc.thePlayer == null) {
            return;
        }
        this.rhythmTick++;
        this.hoverTicks = AuraRules.hovers(mc.thePlayer.onGround, mc.thePlayer.motionY, mc.thePlayer.fallDistance)
                ? this.hoverTicks + 1 : 0;
        applySettings();
        sampleServerPositions();
        if (this.placeYieldTicks > 0) {
            this.placeYieldTicks--;
        }
        BlockHit autoBlock = (BlockHit) atlas.Atlas.moduleManager.modules.get(BlockHit.class);
        if (autoBlock != null) {
            autoBlock.driveFromAura(autoBlockModuleMode());
        }
        atlas.humanize.HumanProfile human = this.humanizer.profile();
        int clickTechnique = human != null && human.humanClicks ? Clicker.TECHNIQUE_ATLAS_HUMAN : this.technique.getValue();
        this.clicker.tick(clickTechnique, this.cps.low(), this.cps.high(), this.maxPerTick.getValue(),
                System.currentTimeMillis());
        this.rotations.gameTick();
        if (mc.gameSettings.keyBindAttack.isKeyDown()) {
            this.lastAttackKeyAt = System.currentTimeMillis();
        }

        this.inDanger = this.lbBlocking.getAsBoolean() && this.onlyWhenInDanger.getValue() && isInDanger();
        setBlink(this.blockHold.tick(this.lbBlocking.getAsBoolean() ? this.blockBlink.getValue() : 0, isBlockVisual(),
                this.enforcedBlocking));
        Rotation sent = null;
        if (inputPath()) {
            this.inputTarget = think();
            updateDrift();
            this.inputRotation = this.inputTarget != null ? this.ask(this.inputTarget) : null;
            this.inputThought = true;
            sent = this.inputRotation != null ? this.inputRotation
                    : new Rotation(mc.thePlayer.rotationYaw, mc.thePlayer.rotationPitch);
            if (this.targetTracker.target() != null && !this.attackPaused) {
                atlas.util.VanillaInput.fighting(pick(sent));
            }
            if (this.attackPending) {
                this.attackPending = false;
                attackPhase(sent);
            }
        }
        rhythmApply(sent);
        if (this.lbOwnsKey) {
            if (!lbKeyBlock() || !this.enforcedBlocking || mc.currentScreen != null || !ItemUtil.isHoldingSword()) {
                lbLetGo();
                this.enforcedBlocking = false;
            } else {
                atlas.util.VanillaInput.useOver(lbUseOver());
            }
        }
    }

    private Rotation inputRotation;

    private Rotation inputTarget;
    private boolean inputThought;

    private boolean inputPath() {
        return this.attackPath.getValue() == PATH_INPUT && this.rotationTiming.getValue() != TIMING_ON_TICK || rhythmSelected();
    }

    private void setBlink(boolean on) {
        if (on != this.blinking) {
            this.blinking = on;
            atlas.Atlas.blinkManager.setBlinkState(on, atlas.enums.BlinkModules.AUTO_BLOCK);
        }
    }

    @EventTarget(value = Priority.LOW, whenDisabled = true)
    public void onUpdate(UpdateEvent event) {
        if (event.getType() != EventType.PRE || mc.thePlayer == null || mc.theWorld == null) {
            return;
        }
        if (!this.isEnabled()) {
            if (this.rhythmOwnsKey || this.rhythmHolding) {
                rhythmEndHold("off");
                rhythmLetGo(mc.currentScreen == null);
            }

            if (this.rotations.current() != null) {
                Rotation back = this.rotations.update(new Rotation(mc.thePlayer.rotationYaw, mc.thePlayer.rotationPitch),
                        RotationUtil.gcd());
                if (back != null) {
                    this.ask(back);
                }
            }
            return;
        }
        if (inputPath()) {
            if (this.inputThought) {
                this.inputThought = false;

                applyRotation(event, this.inputTarget);
            }
            return;
        }
        Rotation thought = think();
        updateDrift();
        applyRotation(event, thought);
    }

    private int driftTick = -1;

    private void updateDrift() {
        if (this.driftTick == this.rhythmTick || mc.thePlayer == null) {
            return;
        }
        this.driftTick = this.rhythmTick;
        EntityLivingBase target = this.targetTracker.target();
        this.reachDrift.update(AuraRules.interactionRange(this.rangeIncrease.getValue()), this.rangeDrift.getValue(),
                target, target == null ? 0.0 : RotationUtil.distanceToBox(target, mc.thePlayer.getPositionEyes(1.0F)));
    }

    private Rotation think() {
        if (this.waitTicks > 0) {
            this.waitTicks--;
        }
        Rotation player = new Rotation(mc.thePlayer.rotationYaw, mc.thePlayer.rotationPitch);
        boolean shut = mc.currentScreen instanceof GuiContainer && (inputPath() || !this.ignoreOpenInventory.getValue());
        boolean dead = mc.thePlayer.isDead || mc.thePlayer.getHealth() <= 0.0F || mc.thePlayer.isSpectator();
        boolean paused = shouldPauseCombat() || this.placeYieldTicks > 0;
        this.verdict = null;
        this.nearMissAimed = false;
        this.rotations.speedScale = 1.0F;
        EntityLivingBase previousTarget = this.targetTracker.target();
        if (previousTarget != null && this.clicker.isClickTick() && this.humanizer.profile() != null
                && RotationUtil.distanceToBox(previousTarget, mc.thePlayer.getPositionEyes(1.0F)) <= interactionRange()) {
            this.verdict = this.humanizer.click(situation(previousTarget), System.currentTimeMillis());
            if (this.verdict != null && this.verdict.land && this.humanizer.dropClick()) {
                this.verdict = new atlas.humanize.Humanizer.Verdict(false, atlas.humanize.Misses.Style.SKIP);
            }
        }
        if (previousTarget == null || !this.nearMisses.getValue() || this.verdict != null && !this.verdict.land) {
            this.nearMissPending = false;
        } else if (!this.nearMissPending && this.clicker.isClickTick()
                && RotationUtil.distanceToBox(previousTarget, mc.thePlayer.getPositionEyes(1.0F)) <= interactionRange()) {
            this.nearMissPending = this.nearMiss.due(this.nearMissRate.getValue(), immune(previousTarget));
            this.nearMissWaits = 0;
        }
        if (shut || dead || !requirementsMet()) {
            this.targetTracker.reset();
        } else if (!paused) {
            updateTarget();
        } else if (this.targetTracker.target() != null && !shouldBeAttacked(this.targetTracker.target())) {
            this.targetTracker.reset();
        }
        if (this.targetTracker.target() != this.trackedTarget) {
            this.trackedTarget = this.targetTracker.target();
            this.tracking.reseed();
        }

        Rotation rotation = shut ? this.rotations.current()
                : this.rotations.update(player, RotationUtil.gcd());
        boolean held = this.heldLook != null;
        if (held) {
            rotation = this.rotations.hold(this.heldLook);
            this.heldLook = null;
        }
        this.attackPending = !dead && !held;
        this.attackPaused = paused;
        return rotation;
    }

    private void applyRotation(UpdateEvent event, Rotation rotation) {
        if (rotation != null) {
            Rotation sent = this.ask(rotation);
            if (this.rotations.movementCorrection == AuraRotations.CORRECTION_CHANGE_LOOK) {
                mc.thePlayer.rotationYaw = sent.yaw;
                mc.thePlayer.rotationPitch = sent.pitch;
            }
            mc.thePlayer.rotationYawHead = sent.yaw;
            mc.thePlayer.renderYawOffset = sent.yaw;
        }
    }

    private Rotation ask(Rotation target) {
        int correction = this.rotations.movementCorrection;
        int move = correction == AuraRotations.CORRECTION_OFF ? RotationHelper.MOVE_CAMERA
                : correction == AuraRotations.CORRECTION_SILENT ? RotationHelper.MOVE_FIX : RotationHelper.MOVE_LOOK;
        float[] look = RotationHelper.request(this, target.yaw, target.pitch, 1, move, false, RotationHelper.NO_LIMIT);
        if (look == null) {
            return target;
        }
        return this.rotations.hold(new Rotation(look[0], look[1]));
    }

    private boolean attackPending;
    private boolean attackPaused;

    private Rotation serverLook;

    private Rotation heldLook;

    @EventTarget(whenDisabled = true)
    public void onUpdatePost(UpdateEvent event) {
        if (event.getType() == EventType.POST) {
            this.serverLook = new Rotation(event.getYaw(), event.getPitch());
        }
    }

    public boolean canCounterHit() {
        EntityLivingBase target = this.targetTracker.target();
        return mc.thePlayer != null && target != null && !mc.thePlayer.isUsingItem() && !shouldPauseCombat()
                && this.placeYieldTicks <= 0
                && requirementsMet() && lagOk(target)
                && RotationUtil.distanceToBox(target, mc.thePlayer.getPositionEyes(1.0F)) <= VANILLA_REACH;
    }

    public boolean counterHit() {
        if (!this.isEnabled() || this.serverLook == null || !mc.thePlayer.isSprinting() || !canCounterHit()
                || atlas.management.TickActions.any(atlas.management.TickActions.DIG | atlas.management.TickActions.USE)) {
            return false;
        }
        EntityLivingBase target = this.targetTracker.target();

        Rotation look = inputPath() && this.inputRotation != null ? this.inputRotation : this.serverLook;
        if (lookingAt(target, look, VANILLA_REACH, 0.0) == null) {
            return false;
        }
        Entity hit = clickAlong(look, null);
        if (hit == null) {
            return false;
        }
        if (!inputPath()) {
            this.heldLook = look;
        }
        if (this.humanizer.profile() != null) {
            this.humanizer.landed(System.currentTimeMillis());
        }
        return true;
    }

    private static final double VANILLA_REACH = 3.0;

    private final java.util.Map<Integer, java.util.ArrayDeque<double[]>> serverSamples =
            new java.util.HashMap<Integer, java.util.ArrayDeque<double[]>>();
    private static final int SAMPLES = 4;
    private static final int SAMPLE_MAX_AGE = 10;

    private void sampleServerPositions() {
        int tick = mc.thePlayer.ticksExisted;
        java.util.Set<Integer> seen = new java.util.HashSet<Integer>();
        for (EntityPlayer p : mc.theWorld.playerEntities) {
            if (!(p instanceof EntityOtherPlayerMP) || mc.thePlayer.getDistanceSqToEntity(p) > 100.0) {
                continue;
            }
            seen.add(p.getEntityId());
            java.util.ArrayDeque<double[]> q = this.serverSamples.get(p.getEntityId());
            if (q == null) {
                q = new java.util.ArrayDeque<double[]>();
                this.serverSamples.put(p.getEntityId(), q);
            }
            double x = p.serverPosX / 32.0;
            double y = p.serverPosY / 32.0;
            double z = p.serverPosZ / 32.0;
            double[] last = q.peekLast();
            if (last == null || last[1] != x || last[2] != y || last[3] != z) {
                q.addLast(new double[]{tick, x, y, z});
            }
            while (q.size() > SAMPLES || !q.isEmpty() && tick - q.peekFirst()[0] > SAMPLE_MAX_AGE && q.size() > 1) {
                q.pollFirst();
            }
        }
        this.serverSamples.keySet().retainAll(seen);
    }

    private double[] predictedBox(Entity entity) {
        double[] at = predictedPosition(entity);
        if (at == null) {
            return null;
        }
        return atlas.lb.combat.LagCompensation.offset(box(hitBox(entity)), at[0] - entity.posX, at[1] - entity.posY,
                at[2] - entity.posZ);
    }

    private double[] predictedPosition(Entity entity) {
        if (LongBackTrack.shows(entity)) {
            return null;
        }
        java.util.ArrayDeque<double[]> q = this.serverSamples.get(entity.getEntityId());
        if (q == null || q.isEmpty()) {
            return null;
        }
        double[][] samples = q.toArray(new double[0][]);
        double[] last = samples[samples.length - 1];

        double[] velocity = mc.thePlayer.ticksExisted - last[0] > 3 ? new double[]{0.0, 0.0, 0.0}
                : atlas.lb.combat.LagCompensation.velocity(samples);
        double lead = atlas.lb.combat.LagCompensation.leadTicks(atlas.util.Ping.own(), this.lagMaxLead.getValue());
        return atlas.lb.combat.LagCompensation.predict(new double[]{last[1], last[2], last[3]}, velocity, lead);
    }

    private boolean lagOk(Entity entity) {
        if (!this.lagAware.getValue() || !(entity instanceof EntityOtherPlayerMP)) {
            return true;
        }
        double[] predicted = predictedBox(entity);
        if (predicted == null) {
            return true;
        }
        Vec3 e = mc.thePlayer.getPositionEyes(1.0F);
        double[] eyes = {e.xCoord, e.yCoord, e.zCoord};
        return atlas.lb.combat.LagCompensation.bothInReach(eyes, box(hitBox(entity)), predicted, interactionRange(),
                atlas.lb.combat.LagCompensation.margin(atlas.util.Ping.own(), this.lagMargin.getValue()));
    }

    private double[] sharedBox(Entity entity) {
        double[] predicted = this.lagAware.getValue() && entity instanceof EntityOtherPlayerMP ? predictedBox(entity) : null;
        return predicted == null ? null : atlas.lb.combat.LagCompensation.overlap(box(hitBox(entity)), predicted);
    }

    public void afterRotations(UpdateEvent event) {
        if (!this.attackPending || inputPath()) {
            return;
        }
        this.attackPending = false;
        if (!this.isEnabled() || mc.thePlayer == null || mc.theWorld == null) {
            return;
        }
        Rotation sent = event.isRotated() ? new Rotation(event.getNewYaw(), event.getNewPitch())
                : new Rotation(mc.thePlayer.rotationYaw, mc.thePlayer.rotationPitch);
        attackPhase(sent);
    }

    private void attackPhase(Rotation sent) {
        if (this.attackPaused) {
            stopBlocking(false);
            return;
        }
        EntityLivingBase target = this.targetTracker.target();
        if (target == null) {
            boolean unblocked = stopBlocking(false);
            if (this.failSwing.getValue() && requirementsMet()) {
                if (unblocked && this.pauseOnUnblockTicks > 0) {
                    this.waitTicks = this.pauseOnUnblockTicks;
                } else {
                    dealWithFakeSwing(null);
                }
            }
            return;
        }
        if (!requirementsMet()) {
            return;
        }
        Rotation aim = null;
        if (this.rotationTiming.getValue() == 2) {
            Object[] found = findRotation(target, interactionRange(), wallsRange());
            aim = found == null ? null : (Rotation) found[0];
        }
        if (aim == null) {
            aim = sent;
        }
        Entity crosshair = target;
        if (this.raycast.getValue() != 0) {
            Entity hit = entityInCrosshair(interactionRange(), aim, this.raycast.getValue() == 1);
            if (hit != null) {
                crosshair = hit;
            }
        }
        if (crosshair instanceof EntityLivingBase && crosshair != target && shouldBeAttacked((EntityLivingBase) crosshair)) {
            this.targetTracker.setTarget((EntityLivingBase) crosshair);
        }
        if (this.waitTicks <= 0 && this.reacted) {
            attackTarget(crosshair, aim);
        }
    }

    @EventTarget
    public void onMove(MoveInputEvent event) {
        if (!this.isEnabled() || mc.thePlayer == null) {
            return;
        }
        if (this.fightBot.getValue()) {
            fightBotInput();
        }
    }

    private void fightBotInput() {
        double px = mc.thePlayer.posX;
        double pz = mc.thePlayer.posZ;
        double[] goal = null;
        boolean leaderFar = false;
        if (this.leader.getValue() && !this.leaderName.getValue().isEmpty()) {
            for (EntityPlayer player : mc.theWorld.playerEntities) {
                if (player != mc.thePlayer && this.leaderName.getValue().equals(player.getName())) {
                    goal = atlas.lb.combat.FightBotPlanner.leaderPosition(player.posX, player.posZ,
                            this.leaderRadius.getValue(), px, pz);
                    leaderFar = Math.hypot(goal[0] - px, goal[1] - pz) > this.leaderRadius.getValue();
                    break;
                }
            }
        }
        EntityLivingBase target = this.targetTracker.target();
        boolean jumpForTarget = false;
        if (goal == null && target != null) {
            double distance = Math.hypot(target.posX - px, target.posZ - pz);
            double range = Math.min(interactionRange(), distance);
            float required = atlas.lb.combat.FightBotPlanner.yawTo(px, pz, target.posX, target.posZ);

            float requiredFromTarget = atlas.lb.combat.FightBotPlanner.yawTo(target.posX, target.posZ, px, pz);
            boolean outOfDistance = distance > this.opponentRange.getValue();
            boolean outOfDanger = atlas.lb.combat.FightBotPlanner.outOfDanger(target.rotationYaw, requiredFromTarget,
                    this.dangerousYaw.getValue());
            jumpForTarget = outOfDistance && !outOfDanger;
            if (this.runawayOnCooldown.getValue() && atlas.lb.combat.FightBotPlanner.backsOff(distance, interactionRange(),
                    atlas.management.HitTimer.canHurt(target))) {
                goal = atlas.lb.combat.FightBotPlanner.runawayPosition(px, pz, requiredFromTarget, range);
            } else {
                final double y = mc.thePlayer.posY;
                goal = atlas.lb.combat.FightBotPlanner.attackPosition(target.posX, target.posZ, target.rotationYaw,
                        range, this.dangerousYaw.getValue(), px, pz, (x, z) -> collidesAt(x, y, z));
            }
        }
        if (goal == null) {
            return;
        }
        int[] keys = atlas.lb.combat.FightBotPlanner.directionalInput(goal[0] - px, goal[1] - pz,
                mc.thePlayer.rotationYaw, 20.0F);
        float scale = mc.thePlayer.movementInput.sneak ? 0.3F : 1.0F;
        mc.thePlayer.movementInput.moveForward = keys[0] * scale;
        mc.thePlayer.movementInput.moveStrafe = keys[1] * scale;
        if (this.autoSwim.getValue() && mc.thePlayer.isInWater()
                || this.autoJump.getValue() && mc.thePlayer.isCollidedHorizontally
                || jumpForTarget || leaderFar) {
            mc.thePlayer.movementInput.jump = true;
        }
        if (this.autoSprint.getValue() && (keys[0] != 0 || keys[1] != 0)) {
            mc.thePlayer.setSprinting(true);
        }
    }

    private static boolean collidesAt(double x, double y, double z) {
        AxisAlignedBB box = mc.thePlayer.getEntityBoundingBox()
                .offset(x - mc.thePlayer.posX, y - mc.thePlayer.posY, z - mc.thePlayer.posZ);
        return !mc.theWorld.getCollidingBoundingBoxes(mc.thePlayer, box).isEmpty();
    }

    private void updateTarget() {
        float interaction = interactionRange();
        List<TargetTracker.Candidate<EntityLivingBase>> all = new ArrayList<TargetTracker.Candidate<EntityLivingBase>>();
        Vec3 eyes = mc.thePlayer.getPositionEyes(1.0F);
        Vec3 look = mc.thePlayer.getLook(1.0F);
        for (Entity entity : mc.theWorld.loadedEntityList) {
            if (!(entity instanceof EntityLivingBase) || !shouldBeAttacked((EntityLivingBase) entity)) {
                continue;
            }
            EntityLivingBase living = (EntityLivingBase) entity;
            double distance = RotationUtil.distanceToBox(living, eyes);
            Vec3 to = new Vec3(living.posX - eyes.xCoord, living.posY + living.height / 2.0 - eyes.yCoord,
                    living.posZ - eyes.zCoord).normalize();
            all.add(new TargetTracker.Candidate<EntityLivingBase>(living, living instanceof EntityPlayer,
                    living instanceof EntityMob || living instanceof EntitySlime, atlas.util.TeamUtil.shownHealth(living),
                    distance * distance, look.dotProduct(to), living.hurtTime, living.ticksExisted));
        }
        List<TargetTracker.Candidate<EntityLivingBase>> sorted = this.targetTracker.targets(all);
        double maximum = sorted.isEmpty() || this.targetTracker.closestSquaredEnemyDistance() > interaction * interaction
                ? scanRange() : interaction;
        List<TargetTracker.Candidate<EntityLivingBase>> inRange = new ArrayList<TargetTracker.Candidate<EntityLivingBase>>();
        List<TargetTracker.Candidate<EntityLivingBase>> beyond = new ArrayList<TargetTracker.Candidate<EntityLivingBase>>();
        for (TargetTracker.Candidate<EntityLivingBase> candidate : sorted) {
            if (candidate.distanceSq > maximum * maximum) {
                continue;
            }
            (candidate.distanceSq <= interaction * interaction ? inRange : beyond).add(candidate);
        }
        inRange.addAll(beyond);
        for (TargetTracker.Candidate<EntityLivingBase> candidate : inRange) {
            if (processTarget(candidate.entity, (float) maximum, wallsRange())) {
                this.targetTracker.setTarget(candidate.entity);
                return;
            }
        }
        this.humanizer.noTarget(System.currentTimeMillis());
        this.reacted = true;
        if (this.fightBot.getValue()) {
            this.targetTracker.reset();
            for (TargetTracker.Candidate<EntityLivingBase> candidate : sorted) {
                EntityLivingBase entity = candidate.entity;
                if (candidate.distanceSq > this.fightBotRange.getValue() * this.fightBotRange.getValue()) {
                    continue;
                }
                if (this.visibleOnly.getValue() && !mc.thePlayer.canEntityBeSeen(entity)) {
                    continue;
                }
                if (this.notWhenVoid.getValue() && overVoid(entity)) {
                    continue;
                }
                this.targetTracker.setTarget(entity);
                break;
            }
            this.rotations.request(fightBotRotation(), 0.0, false);
        } else {
            this.targetTracker.reset();
        }
    }

    private static boolean overVoid(Entity entity) {
        AxisAlignedBB box = entity.getEntityBoundingBox();
        return mc.theWorld.getCollidingBoundingBoxes(entity, box.addCoord(0.0, -box.minY - 1.0, 0.0)).isEmpty();
    }

    private Rotation fightBotRotation() {
        float yaw = atlas.lb.combat.FightBotPlanner.movementYaw(mc.thePlayer.rotationYaw,
                mc.thePlayer.movementInput.moveForward, mc.thePlayer.movementInput.moveStrafe);
        EntityLivingBase target = this.targetTracker.target();
        if (target == null) {
            return new Rotation(yaw, 0.0F);
        }
        Vec3 eyes = mc.thePlayer.getPositionEyes(1.0F);
        AxisAlignedBB box = target.getEntityBoundingBox();
        Rotation look = Rotation.fromVector((box.minX + box.maxX) / 2 - eyes.xCoord, (box.minY + box.maxY) / 2 - eyes.yCoord,
                (box.minZ + box.maxZ) / 2 - eyes.zCoord);
        return new Rotation(yaw, look.pitch);
    }

    private boolean processTarget(EntityLivingBase entity, float range, float wallsRange) {
        Object[] found = findRotation(entity, range, wallsRange);
        if (found == null) {
            return false;
        }
        Rotation rotation = (Rotation) found[0];
        Rotation from = this.rotations.current() != null ? this.rotations.current()
                : new Rotation(mc.thePlayer.rotationYaw, mc.thePlayer.rotationPitch);
        if (!this.humanizer.reacted(entity.getEntityId(), System.currentTimeMillis())) {
            this.reacted = false;
            return true;
        }
        this.reacted = true;
        int ticks = this.rotations.calculateTicks(from, rotation);
        if (this.rotationTiming.getValue() == 1 && !this.clicker.willClickAt(Math.max(1, ticks))) {
            return true;
        }
        if (this.rotationTiming.getValue() == 2 && ticks <= 1) {
            return true;
        }
        double distance = RotationUtil.distanceToBox(entity, mc.thePlayer.getPositionEyes(1.0F));
        boolean onCrosshair = lookingAt(entity, from, Math.max(3.0, distance), Math.max(3.0, distance)) != null;
        Rotation aim = humanAim(entity, from, rotation, distance);
        if (this.nearMissPending) {
            Rotation off = nearMissLook(entity, from);
            if (off != null) {
                aim = off;
                this.nearMissAimed = true;
            } else {
                this.nearMissPending = false;
            }
        }
        this.rotations.request(aim, distance, onCrosshair);
        return true;
    }

    private Rotation humanAim(EntityLivingBase entity, Rotation from, Rotation rotation, double distance) {
        if (this.humanizer.profile() == null) {
            return rotation;
        }
        Vec3 eyes = mc.thePlayer.getPositionEyes(1.0F);
        AxisAlignedBB box = hitBox(entity);
        Rotation middle = Rotation.fromVector((box.minX + box.maxX) / 2 - eyes.xCoord, (box.minY + box.maxY) / 2 - eyes.yCoord,
                (box.minZ + box.maxZ) / 2 - eyes.zCoord);
        float angular = 0.0F;
        if (this.angularTarget == entity.getEntityId() && !Float.isNaN(this.lastYawToTarget)) {
            angular = Math.abs(Rotation.angleDifference(middle.yaw, this.lastYawToTarget));
        }
        this.angularTarget = entity.getEntityId();
        this.lastYawToTarget = middle.yaw;
        float[] turn = from.deltaTo(rotation);
        atlas.humanize.AimError.Adjust adjust = this.humanizer.aim(turn[0], turn[1], angular);
        if (adjust == null) {
            return rotation;
        }
        this.rotations.speedScale = adjust.speed;
        if (this.verdict != null && this.verdict.miss == atlas.humanize.Misses.Style.AIM_OFF) {
            float[] off = this.humanizer.aimOff(distance, (box.maxX - box.minX) / 2, (box.maxY - box.minY) / 2);
            return new Rotation(middle.yaw + off[0], middle.pitch + off[1]);
        }
        if (adjust.lapsing) {
            return from;
        }
        return new Rotation(rotation.yaw + adjust.yaw, rotation.pitch + adjust.pitch);
    }

    private static boolean immune(EntityLivingBase target) {
        return target.hurtResistantTime > target.maxHurtResistantTime / 2.0F;
    }

    private static Vec3 lookVector(Rotation rotation) {
        float yaw = MathHelper.cos(-rotation.yaw * 0.017453292F - (float) Math.PI);
        float yawSin = MathHelper.sin(-rotation.yaw * 0.017453292F - (float) Math.PI);
        float pitchCos = -MathHelper.cos(-rotation.pitch * 0.017453292F);
        float pitchSin = MathHelper.sin(-rotation.pitch * 0.017453292F);
        return new Vec3(yawSin * pitchCos, pitchSin, yaw * pitchCos);
    }

    private Rotation nearMissLook(EntityLivingBase entity, Rotation from) {
        Vec3 eyes = mc.thePlayer.getPositionEyes(1.0F);
        AxisAlignedBB box = entity.getEntityBoundingBox();
        int side = atlas.lb.combat.NearMiss.sideOf(eyes, box, lookVector(from));
        Vec3 point = this.nearMiss.aimPoint(eyes, box, side);
        if (point == null) {
            return null;
        }
        Rotation look = Rotation.fromVector(point.xCoord - eyes.xCoord, point.yCoord - eyes.yCoord, point.zCoord - eyes.zCoord);
        return new Rotation(from.yaw + Rotation.angleDifference(look.yaw, from.yaw), look.pitch);
    }

    private boolean nearMissClick(Entity target, Rotation rotation) {
        if (!(target instanceof EntityLivingBase) || !this.clicker.isClickTick() || !canAttackNow(target)
                || mc.thePlayer.isUsingItem()) {
            return false;
        }
        if (!this.nearMissAimed) {
            return false;
        }
        Vec3 eyes = mc.thePlayer.getPositionEyes(1.0F);
        if (!atlas.lb.combat.NearMiss.isNearMiss(eyes, lookVector(rotation), target.getEntityBoundingBox())) {
            if (++this.nearMissWaits > 3) {
                this.nearMissPending = false;
                return false;
            }
            if (lookingAt(target, rotation, interactionRange(), wallsRange()) != null) {
                return false;
            }

            this.clicker.click(this::missOk, () -> false);
            return true;
        }
        this.nearMissPending = false;
        prepareForAttack(rotation, () -> {
            mc.thePlayer.swingItem();
            if (this.missCooldown.getValue() && mc.playerController.isNotCreative()) {
                ((IAccessorMinecraft) mc).setLeftClickCounter(10);
            }
            this.nearMiss.missed();
            return true;
        });
        return true;
    }

    private atlas.humanize.Accuracy.Situation situation(EntityLivingBase target) {
        atlas.humanize.Accuracy.Situation s = new atlas.humanize.Accuracy.Situation();
        s.distance = RotationUtil.distanceToBox(target, mc.thePlayer.getPositionEyes(1.0F));
        double lx = target.posX - mc.thePlayer.posX;
        double lz = target.posZ - mc.thePlayer.posZ;
        double length = Math.max(1.0E-6, Math.hypot(lx, lz));
        double vx = target.posX - target.lastTickPosX;
        double vz = target.posZ - target.lastTickPosZ;
        s.targetLateralSpeed = Math.abs(vx * -lz + vz * lx) / length;
        s.targetAirborne = !target.onGround;
        s.selfAirborne = !mc.thePlayer.onGround;
        s.ticksSinceHurt = mc.thePlayer.hurtTime > 0 ? Math.max(0, mc.thePlayer.maxHurtTime - mc.thePlayer.hurtTime) : -1;
        s.targetHealth = target.getHealth();
        return s;
    }

    private void humanMiss(Entity target, Rotation rotation, atlas.humanize.Misses.Style style) {
        long now = System.currentTimeMillis();
        if (style == atlas.humanize.Misses.Style.SKIP) {
            this.clicker.click(this::missOk, () -> false);
            this.humanizer.missed(style, now);
            return;
        }
        final boolean stillOn = lookingAt(target, rotation, interactionRange(), wallsRange()) != null;
        prepareForAttack(rotation, () -> {
            mc.thePlayer.swingItem();
            atlas.humanize.HumanProfile p = this.humanizer.profile();
            if (!stillOn && p != null && p.missCooldown && mc.playerController.isNotCreative()) {
                ((IAccessorMinecraft) mc).setLeftClickCounter(10);
            }
            this.humanizer.missed(stillOn ? atlas.humanize.Misses.Style.SWING_ONLY : style, now);
            return true;
        });
    }

    private boolean shouldBeAttacked(EntityLivingBase entity) {
        if (entity == mc.thePlayer || entity == mc.thePlayer.ridingEntity || entity.isDead || entity.deathTime > 0
                || entity.worldObj != mc.theWorld || entity == mc.getRenderViewEntity()) {
            return false;
        }
        if (entity instanceof EntityOtherPlayerMP) {
            EntityPlayer player = (EntityPlayer) entity;
            return this.players.getValue() && TargetFilter.accepts(player) && !TeamUtil.isFriend(player)
                    && (!this.teams.getValue() || !TeamUtil.isSameTeam(player))
                    && (!this.botCheck.getValue() || !TeamUtil.isBot(player));
        }
        if (entity instanceof EntityPlayer) {
            return false;
        }
        if (entity instanceof EntityDragon || entity instanceof EntityWither) {
            return this.bosses.getValue();
        }
        if (entity instanceof EntitySilverfish) {
            return this.silverfish.getValue() && (!this.teams.getValue() || !TeamUtil.hasTeamColor(entity));
        }
        if (entity instanceof EntityMob || entity instanceof EntitySlime) {
            return this.mobs.getValue();
        }
        if (entity instanceof EntityIronGolem) {
            return this.golems.getValue() && (!this.teams.getValue() || !TeamUtil.hasTeamColor(entity));
        }
        if (entity instanceof EntityAnimal || entity instanceof EntityBat || entity instanceof EntitySquid
                || entity instanceof EntityVillager) {
            return this.animals.getValue();
        }
        return false;
    }

    private static AxisAlignedBB hitBox(Entity entity) {
        double border = entity.getCollisionBorderSize();
        return entity.getEntityBoundingBox().expand(border, border, border);
    }

    private static double[] box(AxisAlignedBB b) {
        return new double[]{b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ};
    }

    private Object[] findRotation(EntityLivingBase entity, float range, float wallsRange) {
        Vec3 eyes = mc.thePlayer.getPositionEyes(1.0F);
        if (this.lazyRotation.getValue()) {
            Rotation current = this.rotations.current() != null ? this.rotations.current()
                    : new Rotation(mc.thePlayer.rotationYaw, mc.thePlayer.rotationPitch);
            Vec3 hit = lookingAt(entity, current, range, wallsRange);
            if (hit != null) {
                return new Object[]{current, hit};
            }
        }
        if (this.angleSmooth.getValue() == SMOOTH_AIMASSIST) {
            Rotation from = this.rotations.current() != null ? this.rotations.current()
                    : new Rotation(mc.thePlayer.rotationYaw, mc.thePlayer.rotationPitch);
            return rotationTo(eyes, aimAssistPoint(entity, eyes, from), range, wallsRange);
        }
        double[] from = {eyes.xCoord, eyes.yCoord, eyes.zCoord};
        double[] shared = sharedBox(entity);
        Object[] found = shared == null ? null
                : rotationTo(eyes, this.pointTracker.findPoint(from, shared), range, wallsRange);
        return found != null ? found
                : rotationTo(eyes, this.pointTracker.findPoint(from, box(hitBox(entity))), range, wallsRange);
    }

    private Object[] rotationTo(Vec3 eyes, PointTracker.Point point, float range, float wallsRange) {
        Object[] found = raytraceBox(eyes, point, range, wallsRange);
        if (found == null && this.aimThroughWalls.getValue()) {
            found = raytraceBox(eyes, point, range, range);
        }
        return found;
    }

    private Object[] raytraceBox(Vec3 eyes, PointTracker.Point point, float range, float wallsRange) {
        Rotation preferred = Rotation.fromVector(point.pos[0] - eyes.xCoord, point.pos[1] - eyes.yCoord,
                point.pos[2] - eyes.zCoord);
        AxisAlignedBB box = new AxisAlignedBB(point.box[0], point.box[1], point.box[2], point.box[3], point.box[4],
                point.box[5]);
        Vec3 best = new Vec3(point.pos[0], point.pos[1], point.pos[2]);
        if (reach(eyes, best, box, range, wallsRange) == REACH_NONE) {
            best = null;
            int bestReach = REACH_NONE;
            float bestDiff = Float.MAX_VALUE;
            double[] from = {eyes.xCoord, eyes.yCoord, eyes.zCoord};
            List<double[]> spots = PointTracker.pointsToTry(from, point.box);
            for (double[] p : spots) {
                Vec3 spot = new Vec3(p[0], p[1], p[2]);
                int reach = reach(eyes, spot, box, range, wallsRange);
                if (reach == REACH_NONE || reach < bestReach) {
                    continue;
                }
                float diff = Rotation.fromVector(p[0] - from[0], p[1] - from[1], p[2] - from[2]).deltaLengthTo(preferred);
                if (reach > bestReach || diff < bestDiff) {
                    bestReach = reach;
                    bestDiff = diff;
                    best = spot;
                }
            }
        }
        if (best == null) {
            return null;
        }
        Rotation rotation = Rotation.fromVector(best.xCoord - eyes.xCoord, best.yCoord - eyes.yCoord, best.zCoord - eyes.zCoord);
        return new Object[]{rotation, best};
    }

    private static final int REACH_NONE = 0;
    private static final int REACH_THROUGH_WALLS = 1;
    private static final int REACH_SEEN = 2;

    private int reach(Vec3 eyes, Vec3 spot, AxisAlignedBB box, float range, float wallsRange) {
        Vec3 skin = spot;
        if (box.isVecInside(eyes)) {
            skin = eyes;
        } else {
            MovingObjectPosition hit = box.calculateIntercept(eyes, eyes.addVector((spot.xCoord - eyes.xCoord) * 2.0,
                    (spot.yCoord - eyes.yCoord) * 2.0, (spot.zCoord - eyes.zCoord) * 2.0));
            if (hit != null) {
                skin = hit.hitVec;
            }
        }
        double distance = eyes.distanceTo(skin);
        if (distance > range) {
            return REACH_NONE;
        }
        if (sees(eyes, skin)) {
            return REACH_SEEN;
        }
        return distance <= wallsRange ? REACH_THROUGH_WALLS : REACH_NONE;
    }

    private boolean sees(Vec3 eyes, Vec3 spot) {
        return mc.theWorld.rayTraceBlocks(eyes, spot, false, !vanillaPath(), false) == null;
    }

    private Vec3 lookingAt(Entity entity, Rotation rotation, double range, double wallsRange) {
        Vec3 eyes = mc.thePlayer.getPositionEyes(1.0F);
        AxisAlignedBB box = hitBox(entity);
        if (box.isVecInside(eyes)) {
            return eyes;
        }
        Vec3 look = ((IAccessorEntity) mc.thePlayer).callGetVectorForRotation(rotation.pitch, rotation.yaw);
        Vec3 end = eyes.addVector(look.xCoord * range, look.yCoord * range, look.zCoord * range);
        MovingObjectPosition hit = box.calculateIntercept(eyes, end);
        if (hit == null) {
            return null;
        }
        double distance = eyes.distanceTo(hit.hitVec);
        if (distance > range) {
            return null;
        }
        if (distance > wallsRange && !sees(eyes, hit.hitVec)) {
            return null;
        }
        return hit.hitVec;
    }

    private Entity entityInCrosshair(double range, Rotation rotation, boolean enemiesOnly) {
        Vec3 eyes = mc.thePlayer.getPositionEyes(1.0F);
        Vec3 look = ((IAccessorEntity) mc.thePlayer).callGetVectorForRotation(rotation.pitch, rotation.yaw);
        Vec3 end = eyes.addVector(look.xCoord * range, look.yCoord * range, look.zCoord * range);
        AxisAlignedBB sweep = mc.thePlayer.getEntityBoundingBox()
                .addCoord(look.xCoord * range, look.yCoord * range, look.zCoord * range).expand(1.0, 1.0, 1.0);
        Entity nearest = null;
        double best = range + 1.0E-3;
        for (Entity entity : mc.theWorld.getEntitiesWithinAABBExcludingEntity(mc.thePlayer, sweep)) {
            if (!entity.canBeCollidedWith()) {
                continue;
            }
            if (enemiesOnly && !(entity instanceof EntityLivingBase && shouldBeAttacked((EntityLivingBase) entity))) {
                continue;
            }
            if (entity instanceof EntityPlayer && TeamUtil.isFriend((EntityPlayer) entity)) {
                continue;
            }
            AxisAlignedBB box = hitBox(entity);
            double distance;
            if (box.isVecInside(eyes)) {
                distance = 0.0;
            } else {
                MovingObjectPosition hit = box.calculateIntercept(eyes, end);
                if (hit == null) {
                    continue;
                }
                distance = eyes.distanceTo(hit.hitVec);
            }
            if (distance < best) {
                best = distance;
                nearest = entity;
            }
        }
        return nearest;
    }

    private boolean requirementsMet() {
        ItemStack held = mc.thePlayer.getHeldItem();
        boolean weapon = held != null && (held.getItem() instanceof ItemSword
                || EnchantmentHelper.getKnockbackModifier(mc.thePlayer) > 0);
        int required = (this.requireClick.getValue() ? AuraRules.REQUIRE_CLICK : 0)
                | (this.requireWeapon.getValue() ? AuraRules.REQUIRE_WEAPON : 0)
                | (this.requireEmptyHand.getValue() ? AuraRules.REQUIRE_EMPTY_HAND : 0)
                | (this.requireVanillaName.getValue() ? AuraRules.REQUIRE_VANILLA_NAME : 0)
                | (this.requireNotBreaking.getValue() ? AuraRules.REQUIRE_NOT_BREAKING : 0);
        boolean clicked = mc.gameSettings.keyBindAttack.isKeyDown()
                || System.currentTimeMillis() - this.lastAttackKeyAt <= CLICK_MEMORY_MS;
        return AuraRules.requirementsMet(required, clicked, weapon, held == null,
                held == null || !held.hasDisplayName(),
                ((IAccessorPlayerControllerMP) mc.playerController).getIsHittingBlock());
    }

    private boolean holdsClick(Entity target) {
        HitSelect hitSelect = (HitSelect) atlas.Atlas.moduleManager.modules.get(HitSelect.class);
        if (damageHitDue()) {
            if (hitSelect != null) {
                hitSelect.passForcedHit();
            }
            return false;
        }
        if (this.noAirSprintHit.getValue() && !mc.thePlayer.onGround && mc.thePlayer.isSprinting()) {
            return true;
        }
        return hitSelect != null && target instanceof net.minecraft.entity.EntityLivingBase
                && hitSelect.dropsAuraHit((net.minecraft.entity.EntityLivingBase) target);
    }

    private void attackTarget(Entity target, Rotation rotation) {
        if (this.nearMissPending && nearMissClick(target, rotation)) {
            return;
        }
        if (rhythmSelected()) {
            this.verdict = null;
            rhythmAttack(target, rotation);
            return;
        }
        makeSeemBlock();
        Vec3 hit = lookingAt(target, rotation, interactionRange(), wallsRange());
        Vec3 eyes = mc.thePlayer.getPositionEyes(1.0F);
        boolean inRange = hit != null && eyes.distanceTo(hit) <= interactionRange();
        if (!inRange) {
            this.owedUntil = Integer.MIN_VALUE;
        } else if (!hitOwed() && !lagOk(target)) {
            if (this.clicker.ticksSinceLastClick() >= reblockTicks()) {
                startBlocking();
            }
            return;
        }
        if (inRange && this.clicker.isClickTick() && holdsClick(target)) {
            this.verdict = null;
            this.clicker.click(this::missOk, () -> false);
            return;
        }
        if (inRange && this.lbOwnsKey && mc.thePlayer.isUsingItem() && this.clicker.isClickTick()
                && !lbWorthLowering(target)) {
            this.verdict = null;
            this.clicker.click(this::missOk, () -> false);
            return;
        }
        atlas.humanize.Humanizer.Verdict verdict = this.verdict;
        this.verdict = null;
        if (verdict != null && this.clicker.isClickTick() && canAttackNow(target)
                && RotationUtil.distanceToBox(target, eyes) <= interactionRange()) {
            if (!verdict.land) {
                humanMiss(target, rotation, verdict.miss);
                return;
            }
            if (!inRange) {
                long now = System.currentTimeMillis();
                prepareForAttack(rotation, () -> {
                    if (vanillaPath()) {
                        if (clickAlong(rotation, target) == target) {
                            this.humanizer.landed(now);
                        } else {
                            this.humanizer.unlucky(now);
                        }
                        return true;
                    }
                    mc.thePlayer.swingItem();
                    this.humanizer.unlucky(now);
                    return true;
                });
                return;
            }
        }
        if (!inRange) {
            if (this.lbBlocking.getAsBoolean() && this.onScanRange.getValue()
                    && RotationUtil.distanceToBox(target, eyes) <= scanRange()) {
                if (this.clicker.ticksSinceLastClick() >= reblockTicks()) {
                    startBlocking();
                }
                return;
            }
            boolean unblocked = stopBlocking(false);
            if (unblocked && pauseTicks() > 0) {
                this.waitTicks = this.pauseOnUnblockTicks;
            } else if (this.failSwing.getValue()) {
                dealWithFakeSwing(target);
            }
            return;
        }
        if (this.clicker.isClickTick() && canAttackNow(target) && !isPrioritizingBlocking()) {
            prepareForAttack(rotation, () -> {
                if (!canAttackNow(target)) {
                    return false;
                }
                if (vanillaPath()) {
                    Entity clicked = clickAlong(rotation, target);
                    if (this.humanizer.profile() != null) {
                        if (clicked != null) {
                            this.humanizer.landed(System.currentTimeMillis());
                        } else {
                            this.humanizer.unlucky(System.currentTimeMillis());
                        }
                    }
                    if (clicked == null) {
                        return true;
                    }
                } else {
                    attackEntity(target);
                    if (this.humanizer.profile() != null) {
                        this.humanizer.landed(System.currentTimeMillis());
                    }
                }
                this.damageHits.spend();
                this.owedUntil = Integer.MIN_VALUE;
                if (this.humanizer.doubleClick()) {
                    if (vanillaPath()) {
                        clickAlong(rotation, target);
                    } else {
                        attackEntity(target);
                    }
                }
                this.scanAddition = this.scanRangeIncrease.random();
                this.failSwingAddition = this.failSwingRange.random();
                this.failedHitsIncrement = 0;
                this.hasBlockedSinceAttack = false;
                return true;
            });
        } else if (this.clicker.ticksSinceLastClick() >= reblockTicks()) {
            startBlocking();
        }
    }

    private boolean rhythmSelected() {
        return this.autoBlocking.getValue() && this.blockMode.getValue() == BLOCK_RHYTHM;
    }

    public static boolean rhythmRuns() {
        if (mc.thePlayer == null || atlas.Atlas.moduleManager == null) {
            return false;
        }
        KillAuraLB aura = atlas.module.ModuleBundle.of(KillAuraLB.class);
        return aura != null && aura.isEnabled() && aura.rhythmSelected() && ItemUtil.isHoldingSword();
    }

    private static int rttTicks() {
        int ping = atlas.util.Ping.own();
        return ping < 0 ? 2 : Math.min(10, Math.round(ping / 50.0F));
    }

    private void rhythmAttack(Entity target, Rotation rotation) {
        if (!(target instanceof EntityLivingBase) || !shouldBeAttacked((EntityLivingBase) target)) {
            EntityLivingBase tracked = this.targetTracker.target();
            decideRhythm(tracked, false, tracked != null && inReachSoon(tracked));
            return;
        }
        EntityLivingBase living = (EntityLivingBase) target;
        MovingObjectPosition over = reachFor(target, rotation, pick(rotation));
        Vec3 eyes = mc.thePlayer.getPositionEyes(1.0F);
        boolean onTarget = over != null && over.typeOfHit == MovingObjectPosition.MovingObjectType.ENTITY
                && over.entityHit == target && eyes.distanceTo(over.hitVec) <= interactionRange();

        boolean reachNow = onTarget && mc.currentScreen == null && vanillaTakesClick() && lagOk(target)
                && canAttackNow(target) && this.reacted;
        boolean reachSoon = inReachSoon(target);
        atlas.lb.combat.RhythmBlock.Decision d = decideRhythm(living, reachNow, reachSoon);
        if (!d.hitNow) {
            return;
        }
        atlas.util.VanillaInput.pressAttack(over);
        if (this.humanizer.profile() != null) {
            this.humanizer.landed(System.currentTimeMillis());
        }
        this.scanAddition = this.scanRangeIncrease.random();
        this.failSwingAddition = this.failSwingRange.random();
        this.failedHitsIncrement = 0;
        this.hasBlockedSinceAttack = false;
    }

    private static boolean vanillaTakesClick() {
        Module noHitDelay = atlas.module.ModuleBundle.of(NoHitDelay.class);
        return noHitDelay != null && noHitDelay.isEnabled() || ((IAccessorMinecraft) mc).getLeftClickCounter() <= 1;
    }

    @EventTarget
    public void onRhythmLeftClick(atlas.events.LeftClickMouseEvent event) {
        if (this.isEnabled() && rhythmSelected() && !event.isCancelled() && atlas.util.VanillaInput.isFighting()
                && !atlas.util.VanillaInput.ownClick() && ItemUtil.isHoldingSword()) {
            event.setCancelled(true);
        }
    }

    private atlas.lb.combat.RhythmBlock.Decision decideRhythm(EntityLivingBase target, boolean reachNow,
                                                             boolean reachSoon) {
        atlas.lb.combat.RhythmBlock.Input in = new atlas.lb.combat.RhythmBlock.Input();
        in.tick = this.rhythmTick;
        in.sword = ItemUtil.isHoldingSword();
        in.using = mc.thePlayer.isUsingItem();
        in.targetId = target == null ? -1 : target.getEntityId();
        in.targetHurt = target == null ? 0 : target.hurtTime;
        in.reachNow = reachNow;
        in.reachSoon = reachSoon;
        in.threat = threatened();
        in.enemyNear = this.rhythmEnemyNear;
        in.selfHurt = mc.thePlayer.hurtTime;
        in.rtt = rttTicks();
        this.rhythm.minHold = this.rhythmMinHold.getValue();
        this.rhythm.patience = this.rhythmPatience.getValue();
        this.rhythm.guard = this.rhythmGuard.getValue();
        this.rhythmInput = in;
        this.rhythmDecision = this.rhythm.tick(in);
        this.rhythmDecided = true;
        return this.rhythmDecision;
    }

    private boolean rhythmEnemyNear;

    private double rhythmNearest = Double.MAX_VALUE;

    private final java.util.Map<Integer, Integer> enemySwings = new java.util.HashMap<Integer, Integer>();
    private static final int SWING_MEMORY = 8;

    private boolean threatened() {
        double reach = this.rhythmEnemyReach.getValue();
        double around = (reach + 6.0) * (reach + 6.0);
        AxisAlignedBB b = mc.thePlayer.getEntityBoundingBox();
        double[] body = {b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ};
        double[] grown = atlas.lb.combat.RhythmDanger.expand(body, this.rhythmAimTolerance.getValue());
        double nearest = Double.MAX_VALUE;
        boolean threat = false;
        boolean near = false;
        for (Entity entity : mc.theWorld.loadedEntityList) {
            if (!(entity instanceof EntityLivingBase) || entity == mc.thePlayer
                    || mc.thePlayer.getDistanceSqToEntity(entity) > around
                    || !shouldBeAttacked((EntityLivingBase) entity)) {
                continue;
            }
            EntityLivingBase enemy = (EntityLivingBase) entity;
            if (enemy.isSwingInProgress) {
                this.enemySwings.put(enemy.getEntityId(), this.rhythmTick);
            }
            double eye = enemy.getEyeHeight();
            double[] look = atlas.lb.combat.RhythmDanger.look(enemy.rotationYawHead, enemy.rotationPitch);
            double[] eyes = {enemy.posX, enemy.posY + eye, enemy.posZ};
            double distance = atlas.lb.combat.LagCompensation.distanceToBox(eyes, body);
            boolean aimed = atlas.lb.combat.RhythmDanger.lookHits(eyes, look, reach, grown);
            double[] ahead = enemy instanceof EntityOtherPlayerMP ? predictedPosition(enemy) : null;
            if (ahead != null) {
                double[] eyesAhead = {ahead[0], ahead[1] + eye, ahead[2]};
                distance = Math.min(distance, atlas.lb.combat.LagCompensation.distanceToBox(eyesAhead, body));
                aimed |= atlas.lb.combat.RhythmDanger.lookHits(eyesAhead, look, reach, grown);
            }
            nearest = Math.min(nearest, distance);
            if (distance <= reach) {
                near = true;
            }

            boolean clicking = !(enemy instanceof EntityPlayer) || !this.rhythmOnlyClicking.getValue()
                    || atlas.lb.combat.RhythmDanger.clicking(this.enemySwings.getOrDefault(enemy.getEntityId(),
                    atlas.lb.combat.RhythmDanger.NEVER), this.rhythmTick, SWING_MEMORY);
            if (aimed && clicking) {
                threat = true;
            }
        }
        final int now = this.rhythmTick;
        this.enemySwings.values().removeIf(tick -> now - tick > 100);
        this.rhythmNearest = nearest;
        this.rhythmEnemyNear = near;
        return threat;
    }

    private boolean inReachSoon(Entity target) {
        double range = interactionRange();
        return distanceIn(target, 0) <= range || distanceIn(target, 1) <= range;
    }

    private double distanceIn(Entity target, int ticks) {
        return distanceIn(target, box(hitBox(target)), ticks);
    }

    private double distanceIn(Entity target, double[] box, double ticks) {
        Vec3 e = mc.thePlayer.getPositionEyes(1.0F);
        double[] eyes = {e.xCoord, e.yCoord, e.zCoord};
        double[] then = atlas.lb.combat.LagCompensation.offset(box,
                (target.posX - target.lastTickPosX - mc.thePlayer.motionX) * ticks, 0.0,
                (target.posZ - target.lastTickPosZ - mc.thePlayer.motionZ) * ticks);
        return atlas.lb.combat.LagCompensation.distanceToBox(eyes, then);
    }

    private void rhythmApply(Rotation sent) {
        this.rhythmFreeTick = false;
        boolean decided = this.rhythmDecided;
        this.rhythmDecided = false;
        if (!rhythmSelected()) {
            rhythmEndHold("mode");
            rhythmLetGo(mc.currentScreen == null);
            if (this.rhythmRunning) {
                this.rhythmRunning = false;
                this.rhythmLogger.stop();
            }
            return;
        }
        int use = mc.gameSettings.keyBindUseItem.getKeyCode();
        boolean running = mc.currentScreen == null && !KeyBindUtil.isKeyDown(use) && !this.attackPaused
                && mc.thePlayer.getHealth() > 0.0F && !mc.thePlayer.isSpectator() && requirementsMet();
        if (!running) {
            rhythmEndHold("paused");
            rhythmLetGo(mc.currentScreen == null);
            return;
        }
        if (!decided) {
            decideRhythm(null, false, false);
        }
        atlas.lb.combat.RhythmBlock.Decision d = this.rhythmDecision;
        if (this.rhythmHolding && atlas.Atlas.blinkManager.getBlinkingModule() != atlas.enums.BlinkModules.RHYTHM) {
            this.rhythmHolding = false;
        }
        if (this.rhythmHolding && !atlas.management.LagGuard.mayHold("Silent Aura", false, null)) {
            rhythmEndHold("guard");
        }
        if (this.rhythmHolding) {
            if (!d.key) {
                rhythmEndHold("lowered");
            } else if (this.rhythmTick - this.rhythmHoldSince >= this.rhythmLagMax.getValue()) {
                rhythmEndHold("max");
            }
        }
        boolean wasOwned = this.rhythmOwnsKey;
        if (d.key) {
            if (!mc.thePlayer.isUsingItem()) {
                this.rhythmFreeTick = this.rhythmFreeRaise.getValue() && !this.grimUnslowedLast;

                Rotation look = sent != null ? sent : new Rotation(mc.thePlayer.rotationYaw, mc.thePlayer.rotationPitch);
                atlas.util.VanillaInput.fighting(pick(look));
            }
            KeyBindUtil.setKeyBindState(use, true);
            if (d.raise) {
                KeyBindUtil.pressKeyOnce(use);
            }
            this.rhythmOwnsKey = true;
        } else if (this.rhythmOwnsKey) {
            KeyBindUtil.setKeyBindState(use, false);
            this.rhythmOwnsKey = false;
        }
        if (this.rhythmLog.getValue()) {
            if (!this.rhythmRunning) {
                this.rhythmLogger.start("ping " + atlas.util.Ping.own() + " minHold " + this.rhythmMinHold.getValue()
                        + " patience " + this.rhythmPatience.getValue() + " guard " + this.rhythmGuard.getValue()
                        + " enemyReach " + this.rhythmEnemyReach.getValue() + " aimTolerance "
                        + this.rhythmAimTolerance.getValue() + " onlyClicking " + this.rhythmOnlyClicking.getValue()
                        + " lag " + this.rhythmLag.getValue() + "/" + this.rhythmLagMax.getValue()
                        + " freeRaise " + this.rhythmFreeRaise.getValue()
                        + " reach " + interactionRange() + " lagAware " + this.lagAware.getValue());
            }
            EntityLivingBase target = this.targetTracker.target();
            atlas.lb.combat.RhythmBlock.Input in = this.rhythmInput;
            this.rhythmLogger.tick(this.rhythmTick, in.using && in.sword, in.threat, in.selfHurt,
                    mc.thePlayer.getHealth() + mc.thePlayer.getAbsorptionAmount(), d.rtt, atlas.util.Ping.own(),
                    d.raise, wasOwned && !d.key, target == null ? -1 : target.getEntityId(),
                    target == null ? 0 : target.hurtTime, this.rhythmNearest);
        }
        this.rhythmRunning = true;
    }

    private boolean rhythmHolding;
    private int rhythmHoldSince;

    private boolean rhythmFreeTick;

    private boolean grimUnslowedLast;

    public static boolean rhythmUnslowed() {
        KillAuraLB aura = atlas.module.ModuleBundle.of(KillAuraLB.class);
        return aura != null && aura.isEnabled() && (aura.rhythmHolding
                && atlas.Atlas.blinkManager.getBlinkingModule() == atlas.enums.BlinkModules.RHYTHM || aura.rhythmFreeTick);
    }

    @EventTarget
    public void onRhythmTickEnd(TickEvent event) {
        if (event.getType() == EventType.POST && this.isEnabled() && mc.thePlayer != null) {
            if (!this.rhythmHolding && mc.thePlayer.isUsingItem() && ItemUtil.isHoldingSword()) {
                this.grimUnslowedLast = this.rhythmFreeTick;
                if (this.rhythmLog.getValue() && this.rhythmRunning) {
                    this.rhythmLogger.usingTick(this.rhythmFreeTick);
                }
            }
            this.rhythmFreeTick = false;
        }
        if (event.getType() != EventType.POST || !this.isEnabled() || mc.thePlayer == null || this.rhythmHolding
                || !rhythmSelected() || !this.rhythmLag.getValue() || !this.rhythmOwnsKey || mc.currentScreen != null
                || !mc.thePlayer.isUsingItem() || !ItemUtil.isHoldingSword()) {
            return;
        }
        if (atlas.Atlas.blinkManager.setBlinkState(true, atlas.enums.BlinkModules.RHYTHM)) {
            this.rhythmHolding = true;
            this.rhythmHoldSince = this.rhythmTick;
        }
    }

    private void rhythmEndHold(String why) {
        if (!this.rhythmHolding) {
            return;
        }
        this.rhythmHolding = false;
        atlas.management.BlinkManager blink = atlas.Atlas.blinkManager;
        if (blink.getBlinkingModule() != atlas.enums.BlinkModules.RHYTHM) {
            return;
        }
        int packets = blink.blinkedPackets.size();
        long moves = blink.countMovement();
        if (mc.thePlayer != null && mc.thePlayer.isUsingItem()) {
            net.minecraft.network.play.client.C07PacketPlayerDigging release =
                    new net.minecraft.network.play.client.C07PacketPlayerDigging(
                            net.minecraft.network.play.client.C07PacketPlayerDigging.Action.RELEASE_USE_ITEM,
                            net.minecraft.util.BlockPos.ORIGIN, net.minecraft.util.EnumFacing.DOWN);
            blink.releaseAsFirstAct(release);
            atlas.management.TickActions.noteDirect(release);
            mc.thePlayer.stopUsingItem();
        }
        blink.setBlinkState(false, atlas.enums.BlinkModules.RHYTHM);
        if (this.rhythmLog.getValue() && this.rhythmRunning) {
            this.rhythmLogger.hold(this.rhythmTick - this.rhythmHoldSince, (int) moves, packets, why);
        }
    }

    private void rhythmLetGo(boolean touchKey) {
        if (this.rhythmOwnsKey) {
            if (touchKey && mc.gameSettings != null) {
                KeyBindUtil.updateKeyState(mc.gameSettings.keyBindUseItem.getKeyCode());
            }
            this.rhythmOwnsKey = false;
        }
        this.rhythm.released(this.rhythmTick);
    }

    private int reblockTicks() {
        if (this.reblockTicks < 0) {
            this.reblockTicks = this.reblock.random();
        }
        return this.reblockTicks;
    }

    private int pauseTicks() {
        if (this.pauseOnUnblockTicks < 0) {
            this.pauseOnUnblockTicks = this.pauseOnUnblock.random();
        }
        return this.pauseOnUnblockTicks;
    }

    private int autoBlockModuleMode() {
        int m = this.blockMode.getValue() - FIRST_AUTOBLOCK_MODE;
        return this.autoBlocking.getValue() && m >= 0 && m < AUTOBLOCK_MODES.length ? AUTOBLOCK_MODES[m] : -1;
    }

    private void makeSeemBlock() {
        if (this.lbBlocking.getAsBoolean()) {
            this.blockVisual = true;
        }
    }

    private boolean blockingServerside() {
        return this.enforcedBlocking || mc.thePlayer.isBlocking() || delegatesBlock() && noSlowServerBlocking();
    }

    private static NoSlow noSlow() {
        return atlas.Atlas.moduleManager == null ? null : (NoSlow) atlas.Atlas.moduleManager.modules.get(NoSlow.class);
    }

    private boolean delegatesBlock() {
        NoSlow noSlow = noSlow();
        return this.lbBlocking.getAsBoolean() && noSlow != null && noSlow.hitWindowTakesAura();
    }

    private static boolean noSlowServerBlocking() {
        NoSlow noSlow = noSlow();
        return noSlow != null && noSlow.hitWindowServerBlocking();
    }

    public boolean wantsServerBlock() {
        return this.isEnabled() && this.lbBlocking.getAsBoolean() && this.blockVisual && ItemUtil.isHoldingSword()
                && this.targetTracker.target() != null;
    }

    public int ticksUntilClick() {
        return this.targetTracker.target() == null ? 20 : this.clicker.ticksUntilClick();
    }

    private boolean isPrioritizingBlocking() {
        if (mc.thePlayer.isUsingItem()) {
            this.hasBlockedSinceAttack = true;
        }
        if (!this.lbBlocking.getAsBoolean() || !this.prioritizeBlocking.getValue() || this.blockMode.getValue() == 2
                || !ItemUtil.isHoldingSword()) {
            return false;
        }
        return !this.hasBlockedSinceAttack && (!this.onlyWhenInDanger.getValue() || this.inDanger);
    }

    private boolean lbOwnsKey;

    private int lbLoweredAt = Integer.MIN_VALUE;

    private int lbHurtSeen;
    private int lbHurtGate = -1;

    private int lbHurtGate() {
        int setting = this.blockHurtTime.getValue();
        int hurt = mc.thePlayer.hurtTime;
        if (setting >= 10) {
            this.lbHurtSeen = hurt;
            return 10;
        }
        if (this.lbHurtGate < 0 || hurt > this.lbHurtSeen) {
            java.util.Random random = java.util.concurrent.ThreadLocalRandom.current();
            double scaled = setting * Math.max(0.82, Math.min(1.22, Math.exp(random.nextGaussian() * 0.10)));
            int whole = (int) scaled;
            this.lbHurtGate = Math.min(9, whole + (random.nextDouble() < scaled - whole ? 1 : 0));
        }
        this.lbHurtSeen = hurt;
        return this.lbHurtGate;
    }

    private int lbLastAttackTick = Integer.MIN_VALUE / 2;

    private static final int LOWERING_TICKS = 2;
    private static final double LOWERING_MARGIN = 0.1;

    private boolean staysInReach(Entity target) {
        if (distanceIn(target, LOWERING_TICKS) > interactionRange() - LOWERING_MARGIN) {
            return false;
        }
        double[] ahead = this.lagAware.getValue() && target instanceof EntityOtherPlayerMP ? predictedBox(target) : null;
        if (ahead == null) {
            return true;
        }
        double most = interactionRange() - atlas.lb.combat.LagCompensation.margin(atlas.util.Ping.own(), this.lagMargin.getValue());
        double lead = atlas.lb.combat.LagCompensation.leadTicks(atlas.util.Ping.own(), this.lagMaxLead.getValue());
        return distanceIn(target, ahead, LOWERING_TICKS) <= most
                && distanceIn(target, box(hitBox(target)), LOWERING_TICKS + lead) <= most;
    }

    private boolean lbWorthLowering(Entity target) {
        if (!(target instanceof EntityLivingBase)) {
            return true;
        }
        EntityLivingBase living = (EntityLivingBase) target;
        if (!staysInReach(target)) {
            return false;
        }
        int since = this.rhythmTick - this.lbLastAttackTick;
        int back = Math.max(3, Math.round(atlas.util.Ping.own() / 50.0F) + 2);
        if (since < back && living.hurtTime == 0) {
            return false;
        }
        return since >= 10 || atlas.management.HitTimer.canHurt(living);
    }

    private static int lbJitter() {
        double roll = Math.random();
        return roll < 0.55 ? 0 : roll < 0.85 ? 1 : 2;
    }

    private boolean lbKeyBlock() {
        return inputPath() && this.lbBlocking.getAsBoolean() && this.blockMode.getValue() < 2;
    }

    private MovingObjectPosition lbUseOver() {
        Rotation look = this.inputRotation != null ? this.inputRotation
                : new Rotation(mc.thePlayer.rotationYaw, mc.thePlayer.rotationPitch);
        MovingObjectPosition over = this.blockMode.getValue() == 1 ? pick(look) : null;
        if (over != null && over.typeOfHit == MovingObjectPosition.MovingObjectType.ENTITY
                && over.entityHit instanceof EntityLivingBase
                && shouldBeAttacked((EntityLivingBase) over.entityHit)) {
            return over;
        }
        Vec3 eyes = mc.thePlayer.getPositionEyes(1.0F);
        return new MovingObjectPosition(MovingObjectPosition.MovingObjectType.MISS, eyes, null, null);
    }

    private void lbLetGo() {
        if (this.lbOwnsKey) {
            this.lbOwnsKey = false;
            if (mc.gameSettings != null) {
                if (mc.currentScreen == null) {
                    KeyBindUtil.updateKeyState(mc.gameSettings.keyBindUseItem.getKeyCode());
                }
            }
        }
    }

    private void letBlinkOut() {
        this.blockHold.letOut();
        setBlink(false);
    }

    private int owedUntil = Integer.MIN_VALUE;

    private boolean hitOwed() {
        return this.owedUntil >= this.rhythmTick;
    }

    private boolean startBlocking() {
        if (!this.lbBlocking.getAsBoolean()) {
            return false;
        }
        if (this.onlyWhenInDanger.getValue() && !this.inDanger) {
            stopBlocking(false);
            return false;
        }
        if (this.blockMode.getValue() < 2 && mc.thePlayer.hurtTime > lbHurtGate()) {
            stopBlocking(false);
            return false;
        }
        if (mc.thePlayer.isUsingItem()) {
            this.hasBlockedSinceAttack = true;
            return false;
        }
        if (this.lbLoweredAt == this.rhythmTick && lbKeyBlock() || hitOwed()) {
            return false;
        }
        if (Math.random() * 100.0 >= this.blockChance.getValue()) {
            return false;
        }
        ItemStack held = mc.thePlayer.getHeldItem();
        if (held == null || !(held.getItem() instanceof ItemSword)) {
            return false;
        }
        if (this.blockMode.getValue() == 2) {
            this.blockVisual = true;
            return false;
        }
        if (delegatesBlock()) {
            this.blockVisual = true;
            this.hasBlockedSinceAttack = true;
            this.reblockTicks = this.reblock.random();
            return false;
        }
        letBlinkOut();
        if (lbKeyBlock()) {

            int use = mc.gameSettings.keyBindUseItem.getKeyCode();
            atlas.util.VanillaInput.useOver(lbUseOver());
            KeyBindUtil.setKeyBindState(use, true);
            KeyBindUtil.pressKeyOnce(use);
            this.lbOwnsKey = true;

            this.reblockTicks = this.reblock.random() + lbJitter();
            this.enforcedBlocking = true;
            this.hasBlockedSinceAttack = true;
            this.blockVisual = true;
            return true;
        }
        if (this.blockMode.getValue() == 1) {
            Rotation rotation = this.rotations.current() != null ? this.rotations.current()
                    : new Rotation(mc.thePlayer.rotationYaw, mc.thePlayer.rotationPitch);
            Entity facing = this.raycast.getValue() == 0 ? null
                    : entityInCrosshair(interactionRange(), rotation, this.raycast.getValue() == 1);
            if (facing != null) {
                Vec3 at = lookingAt(facing, rotation, interactionRange() + 1.0, 0.0);
                MovingObjectPosition onEntity = new MovingObjectPosition(facing,
                        at != null ? at : new Vec3(facing.posX, facing.posY + facing.height / 2.0, facing.posZ));
                if (mc.playerController.isPlayerRightClickingOnEntity(mc.thePlayer, facing, onEntity)
                        || mc.playerController.interactWithEntitySendPacket(mc.thePlayer, facing)) {
                    this.reblockTicks = this.reblock.random();
                    return false;
                }
            }
        }
        useItem(held);
        this.reblockTicks = this.reblock.random();
        this.enforcedBlocking = true;
        this.hasBlockedSinceAttack = true;
        this.blockVisual = true;
        return true;
    }

    private void useItem(ItemStack held) {
        if (this.simulateVanillaUse.getValue()) {
            mc.playerController.sendUseItem(mc.thePlayer, mc.theWorld, held);
        } else {
            PacketUtil.sendPacket(new net.minecraft.network.play.client.C08PacketPlayerBlockPlacement(held));
            mc.thePlayer.setItemInUse(held, held.getMaxItemUseDuration());
        }
    }

    private boolean stopBlocking(boolean pauses) {
        if (rhythmSelected() && !this.enforcedBlocking) {
            this.blockVisual = false;
            return false;
        }
        if (autoBlockModuleMode() >= 0 && !this.enforcedBlocking) {
            this.blockVisual = false;
            return false;
        }
        if (delegatesBlock() && !this.enforcedBlocking) {
            if (!pauses) {
                this.blockVisual = false;
            }
            return false;
        }
        if (this.lbOwnsKey) {
            if (pauses && this.unblockMode.getValue() == 2) {
                return false;
            }
            if (!pauses) {
                this.blockVisual = false;
            }
            this.pauseOnUnblockTicks = this.pauseOnUnblock.random() + lbJitter();
            if (this.unblockMode.getValue() == 1 && mc.thePlayer.isUsingItem()) {
                int slot = mc.thePlayer.inventory.currentItem;
                PacketUtil.sendPacket(new net.minecraft.network.play.client.C09PacketHeldItemChange((slot + 1) % 9));
                PacketUtil.sendPacket(new net.minecraft.network.play.client.C09PacketHeldItemChange(slot));
                mc.thePlayer.stopUsingItem();
            }
            lbLetGo();
            if (this.swordUpThere && !mc.thePlayer.isUsingItem()) {
                mc.playerController.onStoppedUsingItem(mc.thePlayer);
            }
            this.lbLoweredAt = this.rhythmTick;
            this.enforcedBlocking = false;
            return true;
        }
        if (!pauses) {
            this.blockVisual = false;
            if (mc.gameSettings.keyBindUseItem.isKeyDown()) {
                return false;
            }
        }
        if (!this.enforcedBlocking && !mc.thePlayer.isBlocking()) {
            return false;
        }
        this.pauseOnUnblockTicks = this.pauseOnUnblock.random();
        switch (this.unblockMode.getValue()) {
            case 1: {
                int slot = mc.thePlayer.inventory.currentItem;
                PacketUtil.sendPacket(new net.minecraft.network.play.client.C09PacketHeldItemChange((slot + 1) % 9));
                PacketUtil.sendPacket(new net.minecraft.network.play.client.C09PacketHeldItemChange(slot));
                mc.thePlayer.stopUsingItem();
                this.enforcedBlocking = false;
                return true;
            }
            case 2:
                if (pauses) {
                    return false;
                }
                mc.playerController.onStoppedUsingItem(mc.thePlayer);
                this.enforcedBlocking = false;
                return true;
            default:
                mc.playerController.onStoppedUsingItem(mc.thePlayer);
                this.enforcedBlocking = false;
                return true;
        }
    }

    private boolean isInDanger() {
        float interaction = interactionRange();
        Vec3 ours = mc.thePlayer.getPositionEyes(1.0F);
        AxisAlignedBB tolerated = mc.thePlayer.getEntityBoundingBox().expand(this.dangerTolerance.getValue(),
                this.dangerTolerance.getValue(), this.dangerTolerance.getValue());
        for (EntityPlayer enemy : mc.theWorld.playerEntities) {
            if (!shouldBeAttacked(enemy) || RotationUtil.distanceToBox(enemy, ours) > interaction) {
                continue;
            }
            Vec3 eyes = enemy.getPositionEyes(1.0F);
            Vec3 look = enemy.getLook(1.0F);
            Vec3 end = eyes.addVector(look.xCoord * interaction, look.yCoord * interaction, look.zCoord * interaction);
            MovingObjectPosition hit = tolerated.calculateIntercept(eyes, end);
            if (hit == null) {
                continue;
            }
            double distance = eyes.distanceTo(hit.hitVec);
            if (distance >= this.dangerForceActive.low() && distance <= this.dangerForceActive.high()
                    || distance <= wallsRange()
                    || distance <= interaction && mc.theWorld.rayTraceBlocks(eyes, hit.hitVec, false, true, false) == null) {
                return true;
            }
        }
        return false;
    }

    private void dealWithFakeSwing(Entity target) {
        if (!this.failSwing.getValue() || !canAttackNow(null)) {
            return;
        }
        if (this.failSwingAddition < 0.0F) {
            this.failSwingAddition = this.failSwingRange.random();
        }
        double range = interactionRange() + this.failSwingAddition;
        Vec3 eyes = mc.thePlayer.getPositionEyes(1.0F);
        Entity entity = target;
        if (entity == null) {
            double best = Double.MAX_VALUE;
            for (Entity e : mc.theWorld.loadedEntityList) {
                if (e instanceof EntityLivingBase && shouldBeAttacked((EntityLivingBase) e)) {
                    double d = RotationUtil.distanceToBox(e, eyes);
                    if (d <= range && d < best) {
                        best = d;
                        entity = e;
                    }
                }
            }
        }
        if (entity == null || entity.isDead || RotationUtil.distanceToBox(entity, eyes) > range) {
            return;
        }
        MovingObjectPosition over = mc.objectMouseOver;
        boolean onBlock = over != null && over.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK
                && !mc.theWorld.isAirBlock(over.getBlockPos());
        if (over != null && over.typeOfHit == MovingObjectPosition.MovingObjectType.ENTITY
                || !onBlock && over != null && over.typeOfHit != MovingObjectPosition.MovingObjectType.MISS) {
            return;
        }
        makeSeemBlock();
        final Entity swungAt = entity;
        prepareForAttack(null, () -> {
            if (onBlock) {
                mc.playerController.clickBlock(over.getBlockPos(), over.sideHit);
            } else if (mc.playerController.isNotCreative()) {
                ((IAccessorMinecraft) mc).setLeftClickCounter(10);
            }
            mc.thePlayer.swingItem();
            notifyForFailedHit(swungAt);
            return true;
        });
    }

    private void notifyForFailedHit(Entity entity) {
        this.failedHitsIncrement++;
        if (this.notifyWhenFail.getValue() == 1) {
            Vec3 eyes = mc.thePlayer.getPositionEyes(1.0F);
            AxisAlignedBB box = entity.getEntityBoundingBox();
            double center = eyes.distanceTo(new Vec3((box.minX + box.maxX) / 2, (box.minY + box.maxY) / 2, (box.minZ + box.maxZ) / 2));
            Rotation rotation = this.rotations.current() != null ? this.rotations.current()
                    : new Rotation(mc.thePlayer.rotationYaw, mc.thePlayer.rotationPitch);
            Vec3 look = ((IAccessorEntity) mc.thePlayer).callGetVectorForRotation(rotation.pitch, rotation.yaw);
            this.failedHits.add(new double[]{eyes.xCoord + look.xCoord * center, eyes.yCoord + look.yCoord * center,
                    eyes.zCoord + look.zCoord * center, System.currentTimeMillis()});
        } else if (this.notifyWhenFail.getValue() == 2) {
            mc.thePlayer.playSound("random.click", this.notifyVolume.getValue() / 100.0F, this.notifyPitch.getValue());
        }
    }

    @EventTarget
    public void onRender3D(atlas.events.Render3DEvent event) {
        if (!this.isEnabled() || mc.thePlayer == null || mc.theWorld == null) {
            return;
        }
        atlas.mixin.IAccessorRenderManager view = (atlas.mixin.IAccessorRenderManager) mc.getRenderManager();
        double vx = view.getRenderPosX();
        double vy = view.getRenderPosY();
        double vz = view.getRenderPosZ();
        float partial = event.getPartialTicks();
        long now = System.currentTimeMillis();
        renderFailedHits(vx, vy, vz, now);
        renderRangeIndicator(vx, vy, vz, partial, now);
        renderTarget(vx, vy, vz, partial, now);
    }

    private void renderFailedHits(double vx, double vy, double vz, long now) {
        if (this.failedHits.isEmpty()) {
            return;
        }
        if (!this.failSwing.getValue() || this.notifyWhenFail.getValue() != 1) {
            this.failedHits.clear();
            return;
        }
        long fadeMs = this.notifyFade.getValue() * 1000L;
        this.failedHits.removeIf(hit -> now - (long) hit[3] >= fadeMs);
        int base = this.notifyRainbow.getValue() ? atlas.lb.render.AuraRender.rainbow(now) : 0xFF000000 | this.notifyColor.getValue();
        atlas.lb.render.AuraRender.begin(true);
        for (double[] hit : this.failedHits) {
            int fade = (int) (255 * (1.0 - (now - (long) hit[3]) / (double) fadeMs));
            int color = atlas.lb.render.AuraRender.withAlpha(base, fade);
            double x = hit[0] - vx;
            double y = hit[1] - vy;
            double z = hit[2] - vz;
            atlas.lb.render.AuraRender.box(x, y, z, x + 0.05, y + 0.05, z + 0.05, color, color);
        }
        atlas.lb.render.AuraRender.end();
    }

    private void renderRangeIndicator(double vx, double vy, double vz, float partial, long now) {
        if (!this.rangeIndicator.getValue()) {
            return;
        }
        if (this.hideWhenDead.getValue() && mc.thePlayer.getHealth() <= 0.0F
                || this.hideWhenSpectator.getValue() && mc.thePlayer.isSpectator()
                || this.hideInVehicle.getValue() && mc.thePlayer.ridingEntity != null
                || this.respectInventory.getValue() && !this.ignoreOpenInventory.getValue()
                && mc.currentScreen instanceof GuiContainer) {
            return;
        }
        EntityLivingBase target = this.targetTracker.target();
        float goal = target != null ? 1.0F : 0.0F;
        this.colorFactor = this.fadeAnimation.getValue()
                ? this.colorFactor + (goal - this.colorFactor) * this.fadeSpeed.getValue() : goal;
        float maxRange = interactionRange();
        float pulse = this.pulseAnimation.getValue()
                ? (float) Math.sin(now / 1000.0F * this.pulseSpeed.getValue() * Math.PI * 2) * this.pulseIntensity.getValue() * maxRange
                : 0.0F;
        int idle = atlas.lb.render.AuraRender.withAlpha(this.idleColor.getValue(), this.idleAlpha.getValue());
        int active = atlas.lb.render.AuraRender.withAlpha(this.activeColor.getValue(), this.activeAlpha.getValue());
        int fill;
        switch (this.indicatorColorMode.getValue()) {
            case 1:
                fill = atlas.lb.render.AuraRender.withAlpha(atlas.lb.render.AuraRender.rainbow(now), this.idleAlpha.getValue());
                break;
            case 2: {
                float distance = target == null ? maxRange : (float) RotationUtil.distanceToBox(target, mc.thePlayer.getPositionEyes(1.0F));
                fill = atlas.lb.render.AuraRender.lerp(active, idle, distance / Math.max(0.01F, maxRange));
                break;
            }
            default:
                fill = atlas.lb.render.AuraRender.lerp(idle, active, this.colorFactor);
        }
        int outline = this.indicatorOutline.getValue() ? (this.outlineAlpha.getValue() << 24) | 0xFFFFFF : 0;
        double x = mc.thePlayer.lastTickPosX + (mc.thePlayer.posX - mc.thePlayer.lastTickPosX) * partial - vx;
        double y = mc.thePlayer.lastTickPosY + (mc.thePlayer.posY - mc.thePlayer.lastTickPosY) * partial - vy + 0.001;
        double z = mc.thePlayer.lastTickPosZ + (mc.thePlayer.posZ - mc.thePlayer.lastTickPosZ) * partial - vz;
        atlas.lb.render.AuraRender.begin(this.indicatorCovered.getValue());
        atlas.lb.render.AuraRender.disc(x, y, z, 0.0, Math.max(0.0F, maxRange + pulse), fill, outline, 90);
        if (this.wallRangeAlpha.getValue() > 0 && wallsRange() < maxRange) {
            atlas.lb.render.AuraRender.ring(x, y, z, wallsRange() + pulse * 0.5F, (this.wallRangeAlpha.getValue() << 24) | 0xFFA500, 1.5F, 90);
        }
        if (this.scanRangeAlpha.getValue() > 0) {
            atlas.lb.render.AuraRender.ring(x, y, z, scanRange(), (this.scanRangeAlpha.getValue() << 24) | 0x6464FF, 1.5F, 90);
        }
        if (this.opponentRangeAlpha.getValue() > 0 && target != null) {
            atlas.lb.render.AuraRender.ring(x, y, z, 3.0, (this.opponentRangeAlpha.getValue() << 24) | 0xFF0000, 1.5F, 90);
        }
        atlas.lb.render.AuraRender.end();
    }

    private void renderTarget(double vx, double vy, double vz, float partial, long now) {
        EntityLivingBase target = this.targetTracker.target();
        if (!this.targetRender.getValue() || target == null) {
            return;
        }
        double x = target.lastTickPosX + (target.posX - target.lastTickPosX) * partial - vx;
        double y = target.lastTickPosY + (target.posY - target.lastTickPosY) * partial - vy;
        double z = target.lastTickPosZ + (target.posZ - target.lastTickPosZ) * partial - vz;
        int color = atlas.lb.render.AuraRender.withAlpha(this.targetColor.getValue(), this.targetAlpha.getValue());
        int outline = atlas.lb.render.AuraRender.withAlpha(this.targetColor.getValue(), 255);
        atlas.lb.render.AuraRender.begin(true);
        switch (this.targetRenderMode.getValue()) {
            case 1:
                atlas.lb.render.AuraRender.disc(x, y + 0.01, z, this.targetInnerRadius.getValue(), this.targetRadius.getValue(),
                        color, outline, 60);
                break;
            case 2:
                atlas.lb.render.AuraRender.ring(x, y + 0.01, z, this.targetRadius.getValue(), outline, 2.0F, 60);
                atlas.lb.render.AuraRender.glow(x, y + 0.01, z, this.targetRadius.getValue(), this.glowHeight.getValue(),
                        color, atlas.lb.render.AuraRender.withAlpha(color, 0), 60);
                break;
            case 3:
                atlas.lb.render.AuraRender.ghost(x, y, z, target.width, target.height, this.targetSize.getValue(), outline,
                        this.ghostLength.getValue(), now);
                break;
            default: {
                double half = this.targetSize.getValue() / 2.0;
                double top = y + target.height + this.targetYOffset.getValue();
                atlas.lb.render.AuraRender.box(x - half, top, z - half, x + half, top + this.targetHeight.getValue(), z + half,
                        color, outline);
            }
        }
        atlas.lb.render.AuraRender.end();
    }

    private boolean missOk() {
        return !(this.missCooldown.getValue() && ((IAccessorMinecraft) mc).getLeftClickCounter() > 0);
    }

    private boolean canAttackNow(Entity target) {
        if (target != null && !criticalAllows()) {
            return false;
        }
        boolean inventory = mc.currentScreen instanceof GuiContainer;
        return !(inventory && !this.ignoreOpenInventory.getValue() && !this.simulateInventoryClosing.getValue());
    }

    private int hoverTicks;

    private boolean hovering() {
        Module fly = atlas.Atlas.moduleManager == null ? null : atlas.Atlas.moduleManager.modules.get(Fly.class);
        return fly != null && fly.isEnabled() || this.hoverTicks > AuraRules.HOVER_TICKS;
    }

    private boolean criticalAllows() {
        boolean blocked = hovering() || mc.thePlayer.isOnLadder() || mc.thePlayer.isInWater() || mc.thePlayer.isInLava()
                || mc.thePlayer.isPotionActive(Potion.blindness) || mc.thePlayer.ridingEntity != null
                || mc.thePlayer.capabilities.isFlying
                || mc.theWorld.isMaterialInBB(mc.thePlayer.getEntityBoundingBox(), Material.web);
        return AuraRules.criticalAllows(this.criticals.getValue(), mc.thePlayer.onGround,
                mc.gameSettings.keyBindJump.isKeyDown(), mc.thePlayer.motionY, mc.thePlayer.fallDistance, blocked,
                landingTick());
    }

    private int landingTick() {
        double motion = mc.thePlayer.onGround ? AuraRules.JUMP_MOTION : mc.thePlayer.motionY;
        AxisAlignedBB box = mc.thePlayer.getEntityBoundingBox();
        double offset = 0.0;
        for (int tick = 0; tick < 30; tick++) {
            AxisAlignedBB moved = box.offset(0.0, offset + motion, 0.0);
            if (motion < 0.0 && !mc.theWorld.getCollidingBoundingBoxes(mc.thePlayer, moved).isEmpty()) {
                return tick;
            }
            offset += motion;
            motion = (motion - 0.08) * 0.98;
        }
        return -1;
    }

    private void prepareForAttack(Rotation rotation, atlas.lb.clicking.ClickPlan.Attempt attempt) {
        if (!this.clicker.canExecuteClickNow(missOk()) || inputPath() && mc.currentScreen != null) {
            return;
        }

        if (atlas.management.TickActions.any(atlas.management.TickActions.DIG | atlas.management.TickActions.USE)) {
            return;
        }
        if (blockingServerside()) {
            if (delegatesBlock() && !this.enforcedBlocking) {
                NoSlow noSlow = noSlow();
                if (noSlow != null) {
                    noSlow.hitWindowPostponed();
                }
                return;
            }
            if (autoBlockModuleMode() >= 0 && !this.enforcedBlocking) {
                return;
            }

            if (!this.autoBlocking.getValue()) {
                return;
            }
            if (this.unblockMode.getValue() != 2 && stopBlocking(true)) {
                int pause = Math.max(0, pauseTicks());
                if (pause > 0 || this.lbLoweredAt == this.rhythmTick) {
                    this.owedUntil = this.rhythmTick + pause + 1;
                }
                if (pause > 0) {
                    this.waitTicks = pause;
                    return;
                }
            }
        } else if (mc.thePlayer.isUsingItem()) {
            return;
        }
        if (atlas.management.TickActions.any(atlas.management.TickActions.DIG) || this.lbLoweredAt == this.rhythmTick) {
            return;
        }
        boolean closeInventory = this.simulateInventoryClosing.getValue() && mc.currentScreen instanceof GuiInventory;
        if (closeInventory) {
            PacketUtil.sendPacket(new C0DPacketCloseWindow(mc.thePlayer.inventoryContainer.windowId));
        }
        boolean onTick = this.rotationTiming.getValue() == 2 && rotation != null;
        if (onTick) {
            PacketUtil.sendPacket(new C03PacketPlayer.C06PacketPlayerPosLook(mc.thePlayer.posX,
                    mc.thePlayer.getEntityBoundingBox().minY, mc.thePlayer.posZ, rotation.yaw, rotation.pitch,
                    mc.thePlayer.onGround));
        }
        this.clicker.click(this::missOk, attempt);
        if (onTick) {
            PacketUtil.sendPacket(new C03PacketPlayer.C06PacketPlayerPosLook(mc.thePlayer.posX,
                    mc.thePlayer.getEntityBoundingBox().minY, mc.thePlayer.posZ, mc.thePlayer.rotationYaw,
                    mc.thePlayer.rotationPitch, mc.thePlayer.onGround));
        }

        if (reblockTicks() == 0 && (!inputPath() || lbKeyBlock())) {
            startBlocking();
        }
        if (closeInventory) {
            PacketUtil.sendPacket(new C16PacketClientStatus(C16PacketClientStatus.EnumState.OPEN_INVENTORY_ACHIEVEMENT));
        }
    }

    private boolean vanillaPath() {
        return this.attackPath.getValue() >= 1;
    }

    private Entity clickAlong(Rotation rotation, Entity target) {
        return inputPath() ? inputClick(rotation, target) : vanillaClick(rotation, target);
    }

    private MovingObjectPosition reachFor(Entity target, Rotation rotation, MovingObjectPosition over) {
        if (target == null || over != null && over.typeOfHit == MovingObjectPosition.MovingObjectType.ENTITY) {
            return over;
        }
        Vec3 hit = lookingAt(target, rotation, interactionRange(), wallsRange());
        if (hit == null) {
            return over;
        }
        boolean blocked = over != null && over.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK;
        return AuraRules.reachesFurther(blocked, mc.thePlayer.getPositionEyes(1.0F).distanceTo(hit), wallsRange())
                ? new MovingObjectPosition(target, hit) : over;
    }

    private Entity inputClick(Rotation rotation, Entity target) {
        if (mc.currentScreen != null) {
            return null;
        }
        MovingObjectPosition over = reachFor(target, rotation, pick(rotation));
        Entity hit = over != null && over.typeOfHit == MovingObjectPosition.MovingObjectType.ENTITY ? over.entityHit : null;
        if (hit instanceof EntityPlayer && atlas.util.TeamUtil.isFriend((EntityPlayer) hit)) {
            return null;
        }
        if (over != null && over.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK) {
            return null;
        }
        atlas.util.VanillaInput.pressAttack(over);
        return hit;
    }

    private MovingObjectPosition pick(Rotation rotation) {
        return atlas.util.VanillaInput.pick(rotation.yaw, rotation.pitch);
    }

    private Entity vanillaClick(Rotation rotation, Entity target) {
        net.minecraft.client.entity.EntityPlayerSP p = mc.thePlayer;
        MovingObjectPosition saved = mc.objectMouseOver;
        Entity savedPointed = mc.pointedEntity;
        float yaw = p.rotationYaw;
        float pitch = p.rotationPitch;
        float head = p.rotationYawHead;
        float prevYaw = p.prevRotationYaw;
        float prevPitch = p.prevRotationPitch;
        float prevHead = p.prevRotationYawHead;
        p.rotationYaw = p.prevRotationYaw = rotation.yaw;
        p.rotationYawHead = p.prevRotationYawHead = rotation.yaw;
        p.rotationPitch = p.prevRotationPitch = rotation.pitch;
        try {
            mc.entityRenderer.getMouseOver(1.0F);
        } finally {
            p.rotationYaw = yaw;
            p.rotationPitch = pitch;
            p.rotationYawHead = head;
            p.prevRotationYaw = prevYaw;
            p.prevRotationPitch = prevPitch;
            p.prevRotationYawHead = prevHead;
        }
        MovingObjectPosition over = reachFor(target, rotation, mc.objectMouseOver);
        mc.objectMouseOver = over;
        Entity hit = over != null && over.typeOfHit == MovingObjectPosition.MovingObjectType.ENTITY ? over.entityHit : null;
        try {
            if (hit instanceof EntityPlayer && atlas.util.TeamUtil.isFriend((EntityPlayer) hit)) {
                return null;
            }
            if (over != null && over.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK) {
                return null;
            }
            ((IAccessorMinecraft) mc).callClickMouse();
            return hit;
        } finally {
            mc.objectMouseOver = saved;
            mc.pointedEntity = savedPointed;
        }
    }

    private void attackEntity(Entity target) {
        ((IAccessorPlayerControllerMP) mc.playerController).callSyncCurrentPlayItem();
        mc.thePlayer.swingItem();
        atlas.event.EventManager.call(new atlas.events.AttackEvent(target));
        PacketUtil.sendPacket(new C02PacketUseEntity(target, C02PacketUseEntity.Action.ATTACK));
        if (mc.playerController.getCurrentGameType() != WorldSettings.GameType.SPECTATOR) {
            double motionX = mc.thePlayer.motionX;
            double motionZ = mc.thePlayer.motionZ;
            boolean sprinting = mc.thePlayer.isSprinting();
            PlayerUtil.attackEntity(target);
            if (this.keepSprint.getValue()) {
                mc.thePlayer.motionX = motionX;
                mc.thePlayer.motionZ = motionZ;
                mc.thePlayer.setSprinting(sprinting);
            }
        }
    }
}
