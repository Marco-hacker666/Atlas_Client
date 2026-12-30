package atlas.module.modules;

import atlas.Atlas;
import atlas.event.types.EventType;
import atlas.events.LivingUpdateEvent;
import atlas.events.MoveInputEvent;
import atlas.events.PacketEvent;
import atlas.events.PlayerUpdateEvent;
import atlas.events.Render3DEvent;
import atlas.events.SafeWalkEvent;
import atlas.events.TickEvent;
import atlas.events.UpdateEvent;
import atlas.mixin.IAccessorKeyBinding;
import atlas.mixin.IAccessorRenderManager;
import atlas.mixin.IAccessorS12PacketEntityVelocity;
import atlas.mixin.IAccessorS27PacketExplosion;
import atlas.property.Property;
import atlas.property.PropertyGroup;
import atlas.property.properties.BooleanProperty;
import atlas.property.properties.FloatProperty;
import atlas.property.properties.IntProperty;
import atlas.property.properties.ModeProperty;
import atlas.property.properties.PercentProperty;
import atlas.util.MoveUtil;
import atlas.util.PacketUtil;
import atlas.util.RenderUtil;
import net.minecraft.block.Block;
import net.minecraft.block.BlockAir;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityOtherPlayerMP;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.EnumCreatureAttribute;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C07PacketPlayerDigging;
import net.minecraft.network.play.server.S02PacketChat;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.network.play.server.S0BPacketAnimation;
import net.minecraft.network.play.server.S12PacketEntityVelocity;
import net.minecraft.network.play.server.S19PacketEntityStatus;
import net.minecraft.network.play.server.S27PacketExplosion;
import net.minecraft.network.play.server.S32PacketConfirmTransaction;
import net.minecraft.network.play.server.S40PacketDisconnect;
import net.minecraft.potion.Potion;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

public final class VelocityPorts implements PropertyGroup {
    private static final Minecraft mc = Minecraft.getMinecraft();

    public static final int BASIC = 24;
    public static final int LEGIT_JUMP = 25;
    public static final int PUSH_GROUND = 26;
    public static final int PUSH = 27;
    public static final int INTAVE_POLAR_FLAG = 28;
    public static final int INTAVE_HIT = 29;
    public static final int INTAVE13 = 30;
    public static final int WATER = 31;
    public static final int LADDER = 32;
    public static final int REVERSE = 33;
    public static final int SPOOF = 34;
    public static final int SAFE_WALK = 35;
    public static final int OLD_MINEMEN = 36;
    public static final int KARHU_GROUND = 37;
    public static final int CUSTOM_MOTION = 38;
    public static final int BOUNDING_BOX = 39;
    public static final int GRIM117 = 40;
    public static final int HYPIXEL_TEST = 41;
    public static final int POLAR_BLOCK = 42;
    public static final int FENCE = 43;

    public static final String[] NAMES = {"Basic", "LegitJump", "PushGround", "Push", "IntavePolarFlag", "IntaveHit",
            "Intave13", "Water", "Ladder", "Reverse", "Spoof", "SafeWalk", "OldMinemen", "KarhuGround", "CustomMotion",
            "BoundingBox", "Grim117", "HypixelTest", "PolarBlock", "Fence"};

    static final int KEEP_HORIZONTAL = 1;
    static final int KEEP_VERTICAL = 2;

    private static volatile VelocityPorts instance;
    private static final Map<S12PacketEntityVelocity, Integer> velocityKeeps =
            Collections.synchronizedMap(new WeakHashMap<S12PacketEntityVelocity, Integer>());
    private static final Map<S27PacketExplosion, Integer> explosionResets =
            Collections.synchronizedMap(new WeakHashMap<S27PacketExplosion, Integer>());
    private static final ThreadLocal<S12PacketEntityVelocity> handling = new ThreadLocal<S12PacketEntityVelocity>();

    private final Velocity owner;
    private final ModeProperty mode;

    private BooleanSupplier is(final int index) {
        return () -> this.mode.getValue() == index;
    }

    private BooleanSupplier any() {
        return () -> this.mode.getValue() >= BASIC && this.mode.getValue() <= FENCE;
    }

    public final BooleanProperty ignoreFire;

    public final IntProperty basicXzAir;
    public final IntProperty basicYAir;
    public final BooleanProperty basicCancelAir;
    public final IntProperty basicXzGround;
    public final IntProperty basicYGround;
    public final BooleanProperty basicCancelGround;
    public final BooleanProperty basicExplosion;
    public final IntProperty basicXzAirExplosion;
    public final IntProperty basicYAirExplosion;
    public final BooleanProperty basicCancelAirExplosion;
    public final IntProperty basicXzGroundExplosion;
    public final IntProperty basicYGroundExplosion;
    public final BooleanProperty basicCancelGroundExplosion;
    public final BooleanProperty basicIntervals;
    public final IntProperty basicIntervalVelocity;
    public final IntProperty basicIntervalExplosion;

    public final BooleanProperty legitJumpInInv;
    public final ModeProperty legitDelayMode;
    public final IntProperty legitIntervalMin;
    public final IntProperty legitIntervalMax;
    public final IntProperty legitTickDelayMin;
    public final IntProperty legitTickDelayMax;
    public final PercentProperty legitChance;
    public final PercentProperty legitDynamicMin;
    public final PercentProperty legitDynamicMax;
    public final FloatProperty legitDynamicFrequency;
    public final BooleanProperty legitFailJump;
    public final IntProperty legitFailDelayMin;
    public final IntProperty legitFailDelayMax;
    public final FloatProperty legitReachMin;
    public final FloatProperty legitReachMax;
    public final IntProperty legitReachTicksMin;
    public final IntProperty legitReachTicksMax;
    public final BooleanProperty legitCheckFall;
    public final FloatProperty legitFallDistance;
    public final IntProperty legitFallBuffer;
    public final BooleanProperty legitNotWhileSpeed;
    public final BooleanProperty legitNotWhileJumpBoost;

    public final IntProperty pushGroundStart;
    public final IntProperty pushGroundEnd;

    public final ModeProperty pushMode;
    public final FloatProperty pushMotion;
    public final IntProperty pushStart;
    public final IntProperty pushEnd;
    public final BooleanProperty pushOnGround;
    private final FloatProperty[] pushExpertMotion = new FloatProperty[11];
    private final BooleanProperty[] pushExpertGround = new BooleanProperty[11];

    public final BooleanProperty polarFlagPolar;

    public final FloatProperty intaveXzOnHit;
    public final FloatProperty intaveXzKnockbackItem;
    public final FloatProperty intaveXzSprint;
    public final FloatProperty intaveXzDoubleHit;
    public final BooleanProperty intaveForceDoubleHit;
    public final BooleanProperty intaveSmart;
    public final BooleanProperty intaveBoost;
    public final IntProperty intaveBoostDelay;
    public final IntProperty intaveBoostGroundTicks;
    public final IntProperty intaveBoostXz;
    public final IntProperty intaveBoostY;
    public final BooleanProperty intaveSneakInAir;

    public final IntProperty waterInterval;
    public final BooleanProperty ladderXzOnly;

    public final PercentProperty reverseXz;
    public final PercentProperty reverseY;
    public final IntProperty reverseStart;
    public final BooleanProperty reverseStrafe;
    public final IntProperty reverseStrafeStart;
    public final IntProperty reverseStrafeEnd;

    public final FloatProperty customXzAir;
    public final FloatProperty customXzGround;

    public final IntProperty boxStart;
    public final IntProperty boxEnd;
    public final FloatProperty boxHeight;

    public final FloatProperty fenceExtraStrength;
    public final BooleanProperty fenceOnlyMoving;
    public final BooleanProperty fenceVertical;

    private final List<Property<?>> all = new ArrayList<Property<?>>();

    private boolean movingBackward;
    private static float rawForward;
    private static float rawStrafe;
    private int onGroundTicks;
    private double lastGroundY;

    private int basicVelocityCount;
    private int basicExplosionCount;

    private int legitHitsSinceJump;
    private int legitReachTicks;
    private int legitSuccessfulJumps;
    private int legitTicks;
    private int legitTickDelay;
    private int legitInterval;
    private int legitFailDelay = -1;
    private double legitReach;
    private int legitReachOffset = -1;
    private final long[] legitRolledFor = {Long.MIN_VALUE, Long.MIN_VALUE, Long.MIN_VALUE, Long.MIN_VALUE, Long.MIN_VALUE};
    private GuiScreen lastScreen;
    private final ArrayDeque<Double> legitFalls = new ArrayDeque<Double>();
    private int legitFallsSize = -1;
    private float sinusPhase;
    private final float sinusOffset = (float) ThreadLocalRandom.current().nextDouble();
    private long sinusLast;

    private final ArrayDeque<Packet<?>> polarFlagQueue = new ArrayDeque<Packet<?>>();
    private boolean polarFlagSinking;
    private double polarFlagStartY;
    private int polarFlagTransactions;

    private volatile long intaveBoostTime = System.currentTimeMillis();
    private volatile boolean intaveBoostPending;
    private final ArrayDeque<Packet<?>> intaveQueue = new ArrayDeque<Packet<?>>();
    private boolean intaveDoubleHit;
    private int slowdownCount;
    private EntityPlayer attacker;
    private boolean firstStageDone;
    private double firstStageFactor = Double.NaN;

    private int waterHits;
    private int oldMinemenHits;
    private int karhuHits;
    private boolean customPending = true;
    private int grimLastSetback;
    private int grimStage = 0;

    private int active = -1;

    private volatile Map<BlockPos, AxisAlignedBB> fenceBoxes = new HashMap<BlockPos, AxisAlignedBB>();

    public VelocityPorts(Velocity owner) {
        this.owner = owner;
        this.mode = owner.mode;
        this.ignoreFire = add(new BooleanProperty("ignore-fire", true, any()));

        BooleanSupplier basic = is(BASIC);
        this.basicXzAir = add(new IntProperty("basic-xz-air", 0, -100, 100, basic));
        this.basicYAir = add(new IntProperty("basic-y-air", 0, -100, 100, basic));
        this.basicCancelAir = add(new BooleanProperty("basic-cancel-air", true,
                () -> basic.getAsBoolean() && (this.basicXzAir.getValue() == 0 || this.basicYAir.getValue() == 0)));
        this.basicXzGround = add(new IntProperty("basic-xz-ground", 0, -100, 100, basic));
        this.basicYGround = add(new IntProperty("basic-y-ground", 0, -100, 100, basic));
        this.basicCancelGround = add(new BooleanProperty("basic-cancel-ground", true,
                () -> basic.getAsBoolean() && (this.basicXzGround.getValue() == 0 || this.basicYGround.getValue() == 0)));
        this.basicExplosion = add(new BooleanProperty("basic-explosion", true, basic));
        BooleanSupplier basicBoom = () -> basic.getAsBoolean() && this.basicExplosion.getValue();
        this.basicXzAirExplosion = add(new IntProperty("basic-xz-air-explosion", 0, -100, 100, basicBoom));
        this.basicYAirExplosion = add(new IntProperty("basic-y-air-explosion", 0, -100, 100, basicBoom));
        this.basicCancelAirExplosion = add(new BooleanProperty("basic-cancel-air-explosion", true,
                () -> basicBoom.getAsBoolean()
                        && (this.basicXzAirExplosion.getValue() == 0 || this.basicYAirExplosion.getValue() == 0)));
        this.basicXzGroundExplosion = add(new IntProperty("basic-xz-ground-explosion", 0, -100, 100, basicBoom));
        this.basicYGroundExplosion = add(new IntProperty("basic-y-ground-explosion", 0, -100, 100, basicBoom));
        this.basicCancelGroundExplosion = add(new BooleanProperty("basic-cancel-ground-explosion", true,
                () -> basicBoom.getAsBoolean()
                        && (this.basicXzGroundExplosion.getValue() == 0 || this.basicYGroundExplosion.getValue() == 0)));
        this.basicIntervals = add(new BooleanProperty("basic-intervals", false, basic));
        this.basicIntervalVelocity = add(new IntProperty("basic-interval-velocity", 1, 1, 10,
                () -> basic.getAsBoolean() && this.basicIntervals.getValue()));
        this.basicIntervalExplosion = add(new IntProperty("basic-interval-explosion", 1, 1, 10,
                () -> basicBoom.getAsBoolean() && this.basicIntervals.getValue()));

        BooleanSupplier legit = is(LEGIT_JUMP);
        this.legitJumpInInv = add(new BooleanProperty("legitjump-in-inv", false, legit));
        this.legitDelayMode = add(new ModeProperty("legitjump-delay-mode", 0,
                new String[]{"IntervalDelay", "Chance", "DynamicChance"}, legit));
        BooleanSupplier interval = () -> legit.getAsBoolean() && this.legitDelayMode.getValue() == 0;
        this.legitIntervalMin = add(new IntProperty("legitjump-interval-min", 0, 0, 5, interval));
        this.legitIntervalMax = add(new IntProperty("legitjump-interval-max", 0, 0, 5, interval));
        this.legitTickDelayMin = add(new IntProperty("legitjump-tick-delay-min", 10, 0, 100, interval));
        this.legitTickDelayMax = add(new IntProperty("legitjump-tick-delay-max", 10, 0, 100, interval));
        this.legitChance = add(new PercentProperty("legitjump-chance", 50,
                () -> legit.getAsBoolean() && this.legitDelayMode.getValue() == 1));
        BooleanSupplier dynamic = () -> legit.getAsBoolean() && this.legitDelayMode.getValue() == 2;
        this.legitDynamicMin = add(new PercentProperty("legitjump-dynamic-min", 67, dynamic));
        this.legitDynamicMax = add(new PercentProperty("legitjump-dynamic-max", 69, dynamic));
        this.legitDynamicFrequency = add(new FloatProperty("legitjump-dynamic-frequency", 1.0F, 0.1F, 10.0F, dynamic));
        this.legitFailJump = add(new BooleanProperty("legitjump-fail-jump", false, legit));
        BooleanSupplier fail = () -> legit.getAsBoolean() && this.legitFailJump.getValue();
        this.legitFailDelayMin = add(new IntProperty("legitjump-fail-delay-min", 10, 0, 100, fail));
        this.legitFailDelayMax = add(new IntProperty("legitjump-fail-delay-max", 20, 0, 100, fail));
        this.legitReachMin = add(new FloatProperty("legitjump-reach-min", 3.0F, 2.0F, 4.0F, fail));
        this.legitReachMax = add(new FloatProperty("legitjump-reach-max", 3.0F, 2.0F, 4.0F, fail));
        this.legitReachTicksMin = add(new IntProperty("legitjump-reach-ticks-min", 0, 0, 20, fail));
        this.legitReachTicksMax = add(new IntProperty("legitjump-reach-ticks-max", 0, 0, 20, fail));
        this.legitCheckFall = add(new BooleanProperty("legitjump-check-fall", true, legit));
        BooleanSupplier fall = () -> legit.getAsBoolean() && this.legitCheckFall.getValue();
        this.legitFallDistance = add(new FloatProperty("legitjump-fall-distance", 3.0F, 1.0F, 10.0F, fall));
        this.legitFallBuffer = add(new IntProperty("legitjump-fall-buffer", 2, 1, 5, fall));
        this.legitNotWhileSpeed = add(new BooleanProperty("legitjump-not-while-speed", true, legit));
        this.legitNotWhileJumpBoost = add(new BooleanProperty("legitjump-not-while-jump-boost", true, legit));

        BooleanSupplier pushGround = is(PUSH_GROUND);
        this.pushGroundStart = add(new IntProperty("pushground-start", 10, 1, 10, pushGround));
        this.pushGroundEnd = add(new IntProperty("pushground-end", 1, 1, 10, pushGround));

        BooleanSupplier push = is(PUSH);
        this.pushMode = add(new ModeProperty("push-mode", 0, new String[]{"Simple", "Expert"}, push));
        BooleanSupplier simple = () -> push.getAsBoolean() && this.pushMode.getValue() == 0;
        BooleanSupplier expert = () -> push.getAsBoolean() && this.pushMode.getValue() == 1;
        this.pushMotion = add(new FloatProperty("push-motion", 1.1F, 0.01F, 20.0F, simple));
        this.pushStart = add(new IntProperty("push-start", 9, 1, 10, simple));
        this.pushEnd = add(new IntProperty("push-end", 2, 1, 10, simple));
        this.pushOnGround = add(new BooleanProperty("push-on-ground", false, simple));
        for (int hurt = 10; hurt > 0; hurt--) {
            this.pushExpertMotion[hurt] = add(new FloatProperty("push-motion-" + hurt, 0.0F, 0.0F, 20.0F, expert));
            this.pushExpertGround[hurt] = add(new BooleanProperty("push-ground-" + hurt, false, expert));
        }

        this.polarFlagPolar = add(new BooleanProperty("intavepolarflag-polar", false, is(INTAVE_POLAR_FLAG)));

        BooleanSupplier intave = is(INTAVE_HIT);
        this.intaveXzOnHit = add(new FloatProperty("intavehit-xz", 0.6F, -1.0F, 1.0F, intave));
        this.intaveXzKnockbackItem = add(new FloatProperty("intavehit-xz-knockback-item", 0.6F, -1.0F, 1.0F, intave));
        this.intaveXzSprint = add(new FloatProperty("intavehit-xz-sprint", 0.6F, -1.0F, 1.0F, intave));
        this.intaveXzDoubleHit = add(new FloatProperty("intavehit-xz-double-hit", 1.0F, -1.0F, 1.0F, intave));
        this.intaveForceDoubleHit = add(new BooleanProperty("intavehit-force-double-hit", false,
                () -> intave.getAsBoolean() && this.intaveXzDoubleHit.getValue() != 1.0F));
        this.intaveSmart = add(new BooleanProperty("intavehit-smart", false, intave));
        this.intaveBoost = add(new BooleanProperty("intavehit-boost", false, intave));
        BooleanSupplier boost = () -> intave.getAsBoolean() && this.intaveBoost.getValue();
        this.intaveBoostDelay = add(new IntProperty("intavehit-boost-delay", 2000, 0, 10000, boost));
        this.intaveBoostGroundTicks = add(new IntProperty("intavehit-boost-ground-ticks", 2, 0, 10, boost));
        this.intaveBoostXz = add(new IntProperty("intavehit-boost-xz", 100, -300, 300, boost));
        this.intaveBoostY = add(new IntProperty("intavehit-boost-y", 100, -100, 200, boost));
        this.intaveSneakInAir = add(new BooleanProperty("intavehit-sneak-in-air", false, boost));

        this.waterInterval = add(new IntProperty("water-interval", 1, 1, 3, is(WATER)));
        this.ladderXzOnly = add(new BooleanProperty("ladder-xz-only", true, is(LADDER)));

        BooleanSupplier reverse = is(REVERSE);
        this.reverseXz = add(new PercentProperty("reverse-xz", 100, reverse));
        this.reverseY = add(new PercentProperty("reverse-y", 100, reverse));
        this.reverseStart = add(new IntProperty("reverse-start", 9, 1, 10, reverse));
        this.reverseStrafe = add(new BooleanProperty("reverse-strafe", false, reverse));
        BooleanSupplier strafe = () -> reverse.getAsBoolean() && this.reverseStrafe.getValue();
        this.reverseStrafeStart = add(new IntProperty("reverse-strafe-start", 9, 1, 10, strafe));
        this.reverseStrafeEnd = add(new IntProperty("reverse-strafe-end", 7, 1, 10, strafe));

        BooleanSupplier custom = is(CUSTOM_MOTION);
        this.customXzAir = add(new FloatProperty("custommotion-xz-air", 0.2F, 0.0F, 1.0F, custom));
        this.customXzGround = add(new FloatProperty("custommotion-xz-ground", 0.2F, 0.0F, 1.0F, custom));

        BooleanSupplier box = is(BOUNDING_BOX);
        this.boxStart = add(new IntProperty("boundingbox-start", 10, 0, 10, box));
        this.boxEnd = add(new IntProperty("boundingbox-end", 0, 0, 10, box));
        this.boxHeight = add(new FloatProperty("boundingbox-height", 1.0F, 0.0F, 1.0F, box));

        BooleanSupplier fence = is(FENCE);
        this.fenceExtraStrength = add(new FloatProperty("fence-extra-strength", 0.075F, 0.0F, 0.075F, fence));
        this.fenceOnlyMoving = add(new BooleanProperty("fence-only-moving", false, fence));
        this.fenceVertical = add(new BooleanProperty("fence-vertical", false, fence));

        instance = this;
    }

    private <T extends Property<?>> T add(T property) {
        this.all.add(property);
        return property;
    }

    @Override
    public List<Property<?>> properties() {
        return this.all;
    }

    private int mode() {
        return this.mode.getValue();
    }

    private boolean on() {
        return this.owner.isEnabled() && this.mode() >= BASIC && this.mode() <= FENCE;
    }

    boolean holdsPackets() {
        return this.mode() == INTAVE_POLAR_FLAG || this.mode() == INTAVE_HIT && this.intaveBoost.getValue();
    }

    private boolean canApply() {
        EntityPlayerSP player = mc.thePlayer;
        if (player == null) {
            return false;
        }
        if (this.owner.pauseOnS.getValue() && this.movingBackward) {
            return false;
        }
        if (player.isBurning() && this.ignoreFire.getValue()) {
            return false;
        }
        return this.aiming();
    }

    private boolean aiming() {
        MovingObjectPosition over = mc.objectMouseOver;
        return !this.owner.onlyWhileTargeting.getValue()
                || over != null && over.typeOfHit == MovingObjectPosition.MovingObjectType.ENTITY;
    }

    private static boolean moving() {
        EntityPlayerSP p = mc.thePlayer;
        return p.moveForward != 0.0F || p.moveStrafing != 0.0F && !p.isCollidedHorizontally;
    }

    private static float moveYaw() {
        TargetStrafe strafe = Atlas.moduleManager == null ? null
                : (TargetStrafe) Atlas.moduleManager.modules.get(TargetStrafe.class);
        if (strafe != null && strafe.isEnabled() && !Float.isNaN(strafe.getTargetYaw())) {
            return strafe.getTargetYaw();
        }
        return mc.thePlayer.rotationYaw;
    }

    private static double direction() {
        return MoveUtil.direction(moveYaw(), rawForward, rawStrafe);
    }

    private static void readRawKeys() {
        float forward = 0.0F;
        float strafe = 0.0F;
        if (mc.gameSettings.keyBindForward.isKeyDown()) {
            forward++;
        }
        if (mc.gameSettings.keyBindBack.isKeyDown()) {
            forward--;
        }
        if (mc.gameSettings.keyBindLeft.isKeyDown()) {
            strafe++;
        }
        if (mc.gameSettings.keyBindRight.isKeyDown()) {
            strafe--;
        }
        rawForward = forward;
        rawStrafe = strafe;
    }

    private static void setSpeed(float speed) {
        double dir = direction();
        mc.thePlayer.motionX = -(Math.sin(dir) * (double) speed);
        mc.thePlayer.motionZ = Math.cos(dir) * (double) speed;
    }

    private static void addMotion(double amount) {
        float rad = (float) Math.toDegrees(direction()) * 0.017453292F;
        mc.thePlayer.motionX -= (double) MathHelper.sin(rad) * amount;
        mc.thePlayer.motionZ += (double) MathHelper.cos(rad) * amount;
    }

    private static void strafe() {
        if (moving()) {
            double speed = Math.sqrt(mc.thePlayer.motionX * mc.thePlayer.motionX
                    + mc.thePlayer.motionZ * mc.thePlayer.motionZ);
            double dir = direction();
            mc.thePlayer.motionX = -Math.sin(dir) * speed;
            mc.thePlayer.motionZ = Math.cos(dir) * speed;
        }
    }

    private static int roll(int a, int b) {
        int lo = Math.min(a, b);
        int hi = Math.max(a, b);
        return lo == hi ? lo : ThreadLocalRandom.current().nextInt(lo, hi + 1);
    }

    private static double rollDouble(double a, double b) {
        double lo = Math.min(a, b);
        double hi = Math.max(a, b);
        return lo == hi ? lo : ThreadLocalRandom.current().nextDouble(lo, hi);
    }

    static boolean skippedByInterval(boolean intervals, int count, int every) {
        return intervals && count % every != 0;
    }

    static int scaled(int motion, double percent) {
        return (int) ((double) motion * percent / 100.0);
    }

    static int[] reversePacket(int x, int y, int z, int xzPercent, int yPercent) {
        int newX = (int) ((double) x * ((double) xzPercent / 100.0));
        int newY = (int) ((double) newX * ((double) yPercent / 100.0));
        int newZ = (int) ((double) z * ((double) xzPercent / 100.0));
        return new int[]{newX, newY, newZ};
    }

    static boolean inWindow(int hurtTime, int a, int b) {
        return hurtTime >= Math.min(a, b) && hurtTime <= Math.max(a, b);
    }

    static boolean inBoxWindow(int hurtTime, int a, int b) {
        return !(hurtTime > Math.max(a, b)) && !(hurtTime < Math.min(a, b) + 1);
    }

    static double sinusChance(float phase, float offset, double min, double max) {
        double wave = Math.sin((double) (phase * 2.0F) * Math.PI + (double) offset) * 0.5 + 0.5;
        return min + (max - min) * wave;
    }

    static BlockPos fenceStart(BlockPos pos, double posX, double posZ, double motionX, double motionZ, double extra) {
        double fx = posX % 1.0;
        double fz = posZ % 1.0;
        if (motionX > 0.0) {
            if (fx < 0.0 && Math.abs(fx) > 1.0 - extra || fx > 0.0 && Math.abs(fx) < extra) {
                pos = pos.west();
            }
        } else if (fx < 0.0 && Math.abs(fx) < extra || fx > 0.0 && Math.abs(fx) > 1.0 - extra) {
            pos = pos.east();
        }
        if (motionZ > 0.0) {
            if (fz < 0.0 && Math.abs(fz) > 1.0 - extra || fz > 0.0 && Math.abs(fz) < extra) {
                pos = pos.north();
            }
        } else if (fz < 0.0 && Math.abs(fz) < extra || fz > 0.0 && Math.abs(fz) > 1.0 - extra) {
            pos = pos.south();
        }
        return pos;
    }

    static List<BlockPos> fencePositions(BlockPos pos, double motionX, double motionY, double motionZ,
                                         Predicate<BlockPos> air, BlockPos vertical) {
        List<BlockPos> out = new ArrayList<BlockPos>();
        double length = Math.sqrt(motionX * motionX + motionY * motionY + motionZ * motionZ);
        double nx = length < 1.0E-4 ? 0.0 : motionX / length;
        double nz = length < 1.0E-4 ? 0.0 : motionZ / length;
        int sx = nx > 0.0 ? 1 : nx < 0.0 ? -1 : 0;
        int sz = nz > 0.0 ? 1 : nz < 0.0 ? -1 : 0;
        if (sx == 0 && sz == 0) {
            return out;
        }
        if (sx != 0 && sz != 0) {
            column(sx, sz, pos, air, out);
        }
        if (sx != 0) {
            column(sx, 0, pos, air, out);
        }
        if (sz != 0) {
            column(0, sz, pos, air, out);
        }
        if (vertical != null && air.test(vertical)) {
            out.add(vertical);
        }
        return out;
    }

    private static void column(int dx, int dz, BlockPos pos, Predicate<BlockPos> air, List<BlockPos> out) {
        for (int i = 0; i < 3; i++) {
            BlockPos cell = pos.add(dx, i, dz);
            if (air.test(cell)) {
                out.add(cell);
            }
        }
    }

    static AxisAlignedBB fenceBox(BlockPos pos, List<BlockPos> fences) {
        boolean north = fences.contains(new BlockPos(pos.getX(), pos.getY(), pos.getZ() - 1));
        boolean south = fences.contains(new BlockPos(pos.getX(), pos.getY(), pos.getZ() + 1));
        boolean west = fences.contains(new BlockPos(pos.getX() - 1, pos.getY(), pos.getZ()));
        boolean east = fences.contains(new BlockPos(pos.getX() + 1, pos.getY(), pos.getZ()));
        AxisAlignedBB box = null;
        if (north || south) {
            box = cellBox(pos, 0.375, north ? 0.0 : 0.375, 0.625, south ? 1.0 : 0.625);
        }
        if (west || east || !north && !south) {
            box = cellBox(pos, west ? 0.0 : 0.375, 0.375, east ? 1.0 : 0.625, 0.625);
        }
        return box;
    }

    private static AxisAlignedBB cellBox(BlockPos pos, double minX, double minZ, double maxX, double maxZ) {
        return new AxisAlignedBB(pos.getX() + minX, pos.getY(), pos.getZ() + minZ,
                pos.getX() + maxX, pos.getY() + 1.5, pos.getZ() + maxZ);
    }

    private static VelocityPorts live() {
        VelocityPorts ports = instance;
        return ports != null && ports.on() ? ports : null;
    }

    public static AxisAlignedBB blockBox(Block block, BlockPos pos, AxisAlignedBB box) {
        VelocityPorts ports = instance;
        if (ports == null || !ports.owner.isEnabled()) {
            return box;
        }
        int mode = ports.mode();
        if (mode == BOUNDING_BOX) {
            return ports.boundingBox(block, pos, box);
        }
        if (mode == FENCE) {
            return ports.fenceBlockBox(pos, box);
        }
        return box;
    }

    public static void handlingVelocity(S12PacketEntityVelocity packet) {
        handling.set(packet);
    }

    public static int velocityKeeps() {
        S12PacketEntityVelocity packet = handling.get();
        handling.remove();
        if (packet == null) {
            return 0;
        }
        Integer keeps = velocityKeeps.remove(packet);
        return keeps == null ? 0 : keeps;
    }

    public static int explosionResets(S27PacketExplosion packet) {
        Integer resets = explosionResets.remove(packet);
        return resets == null ? 0 : resets;
    }

    private static void keep(S12PacketEntityVelocity packet, int axes) {
        Integer old = velocityKeeps.get(packet);
        velocityKeeps.put(packet, (old == null ? 0 : old) | axes);
    }

    public static void attackStarted(EntityPlayer self) {
        VelocityPorts ports = instance;
        if (ports != null && self instanceof EntityPlayerSP) {
            ports.attacker = self;
            ports.firstStageDone = false;
            ports.firstStageFactor = Double.NaN;
        }
    }

    public static double firstStage(EntityPlayer self) {
        VelocityPorts ports = instance;
        if (ports == null || ports.attacker != self) {
            return Double.NaN;
        }
        if (!ports.firstStageDone) {
            ports.firstStageDone = true;
            ports.firstStageFactor = ports.on() ? ports.intaveFirst() : Double.NaN;
            ports.slowdownCount++;
        }
        return ports.firstStageFactor;
    }

    public static boolean firstStageSet(EntityPlayer self) {
        VelocityPorts ports = instance;
        return ports != null && ports.attacker == self && ports.firstStageDone && !Double.isNaN(ports.firstStageFactor);
    }

    public static void secondStage(EntityPlayer self, Entity target) {
        VelocityPorts ports = instance;
        if (ports == null || ports.attacker != self || ports.firstStageDone || !ports.on()
                || ports.mode() != INTAVE_HIT) {
            return;
        }
        double factor = ports.intaveSecond(target);
        if (!Double.isNaN(factor)) {
            self.motionX *= factor;
            self.motionZ *= factor;
            self.setSprinting(false);
            ports.slowdownCount++;
        }
    }

    public static double[] moveArgs(double x, double y, double z) {
        VelocityPorts ports = live();
        if (ports == null || ports.mode() != CUSTOM_MOTION || !ports.customPending) {
            return new double[]{x, y, z};
        }
        ports.customPending = false;
        double dir = direction();
        double speed = mc.thePlayer.onGround ? ports.customXzGround.getValue() : ports.customXzAir.getValue();
        return new double[]{-(Math.sin(dir) * speed), y, Math.cos(dir) * speed};
    }

    public static void beforeClicks() {
        VelocityPorts ports = instance;
        if (ports == null || mc.thePlayer == null) {
            return;
        }
        ports.sync();
        if (ports.on() && ports.mode() == INTAVE_HIT) {
            ports.forceDoubleHit();
        }
    }

    public static void afterClicks() {
        VelocityPorts ports = instance;
        if (ports != null && ports.owner.isEnabled() && mc.thePlayer != null) {
            ports.slowdownCount = 0;
        }
    }

    public static boolean read(Packet<?> packet) {
        Disabler.reads(packet);
        VelocityPorts ports = instance;
        if (ports == null) {
            return false;
        }
        ports.sync();
        return ports.on() && ports.onRead(packet);
    }

    void onTick(TickEvent event) {
        this.sync();
        if (event.getType() == EventType.POST) {
            this.lastScreen = mc.currentScreen;
        }
    }

    private void forceDoubleHit() {
        if (this.intaveForceDoubleHit.getValue() && !this.intaveDoubleHit && mc.thePlayer.hurtTime != 0
                && mc.objectMouseOver != null
                && mc.objectMouseOver.entityHit instanceof EntityLivingBase) {
            IAccessorKeyBinding attack = (IAccessorKeyBinding) mc.gameSettings.keyBindAttack;
            if (attack.getPressTime() == 1) {
                attack.setPressTime(2);
                this.intaveDoubleHit = true;
            }
        }
        if (mc.thePlayer.hurtTime == 0) {
            this.intaveDoubleHit = false;
        }
    }

    void onUpdate(UpdateEvent event) {
        this.sync();
        EntityPlayerSP player = mc.thePlayer;
        if (player == null) {
            return;
        }
        if (event.getType() == EventType.POST) {
            this.postMotion();
            if (player.onGround) {
                this.lastGroundY = player.posY;
                this.onGroundTicks++;
            } else {
                this.onGroundTicks = 0;
            }
            return;
        }
        if (!this.canApply()) {
            return;
        }
        int hurt = player.hurtTime;
        switch (this.mode()) {
            case PUSH_GROUND:
                if (inWindow(hurt, this.pushGroundStart.getValue(), this.pushGroundEnd.getValue())) {
                    player.onGround = true;
                }
                break;
            case PUSH:
                this.push(hurt);
                break;
            case INTAVE_POLAR_FLAG:
                if (!this.polarFlagSinking) {
                    double minY = player.getEntityBoundingBox().minY;
                    int floor = MathHelper.floor_double(minY);
                    int ceil = MathHelper.ceiling_double_int(minY);
                    if (Math.abs((double) floor - minY) < 1.0E-4) {
                        player.setPosition(player.posX, floor, player.posZ);
                    } else if (Math.abs((double) ceil - minY) < 1.0E-4) {
                        player.setPosition(player.posX, ceil, player.posZ);
                    }
                }
                break;
            case INTAVE13:
                if (hurt != 0 && player.fallDistance < 3.0F && player.isCollidedHorizontally) {
                    setSpeed(0.195F);
                }
                break;
            case REVERSE:
                if (hurt == this.reverseStart.getValue()) {
                    player.motionX *= -1.0;
                    player.motionZ *= -1.0;
                    if (this.reverseStrafes()) {
                        setSpeed((float) Math.sqrt(player.motionX * player.motionX + player.motionZ * player.motionZ));
                    }
                }
                break;
            case KARHU_GROUND:
                if (hurt > 0 && player.motionY <= 0.0
                        && (collides(player.posX, player.posY - 1.0, player.posZ)
                        || collides(player.posX, player.posY - 2.0, player.posZ))) {
                    player.motionY = -10.0;
                }
                if (hurt == 5 && this.karhuHits++ % 2 == 0) {
                    setSpeed(0.15F);
                }
                break;
            default:
                break;
        }
    }

    private void push(int hurt) {
        EntityPlayerSP player = mc.thePlayer;
        if (this.pushMode.getValue() == 0) {
            if (inWindow(hurt, this.pushStart.getValue(), this.pushEnd.getValue())) {
                addMotion(this.pushMotion.getValue() / 100.0);
                if (this.pushOnGround.getValue()) {
                    player.onGround = true;
                }
            }
        } else if (hurt >= 1 && hurt <= 10) {
            addMotion(this.pushExpertMotion[hurt].getValue() / 100.0);
            if (this.pushExpertGround[hurt].getValue()) {
                player.onGround = true;
            }
        }
    }

    private boolean reverseStrafes() {
        int hurt = mc.thePlayer.hurtTime;
        return this.reverseStrafe.getValue() && hurt > 0
                && inWindow(hurt, this.reverseStrafeStart.getValue(), this.reverseStrafeEnd.getValue());
    }

    private static boolean collides(double x, double y, double z) {
        BlockPos pos = new BlockPos(x, y, z);
        IBlockState state = mc.theWorld.getBlockState(pos);
        return state.getBlock().getCollisionBoundingBox(mc.theWorld, pos, state) != null;
    }

    void onPlayerUpdate(PlayerUpdateEvent event) {
        this.sync();
        EntityPlayerSP player = mc.thePlayer;
        if (player == null || mc.theWorld == null || !this.canApply()) {
            return;
        }
        if (this.mode() == INTAVE_POLAR_FLAG) {
            if (this.polarFlagSinking) {
                player.posY -= 1.0E-7;
            }
            if (this.polarFlagStartY - player.posY > 0.03
                    || !(mc.theWorld.getBlockState(player.getPosition()).getBlock() instanceof BlockAir)) {
                this.polarFlagSinking = false;
            }
        } else if (this.mode() == GRIM117 && this.grimStage > 0) {
            this.grimStage++;
            if (this.grimStage == 2) {
                PacketUtil.sendPacketNoEvent(new C03PacketPlayer.C06PacketPlayerPosLook(player.prevPosX, player.prevPosY,
                        player.prevPosZ, player.prevRotationYaw, player.prevRotationPitch,
                        player.prevPosY % 0.015625 == 0.0));
                PacketUtil.sendPacketNoEvent(new C07PacketPlayerDigging(C07PacketPlayerDigging.Action.START_DESTROY_BLOCK,
                        new BlockPos(player), EnumFacing.UP));
            } else {
                this.grimStage = 0;
            }
        }
    }

    private void postMotion() {
        if (this.mode() == REVERSE && this.canApply() && this.reverseStrafes()) {
            strafe();
        }
    }

    void onMoveInput(MoveInputEvent event) {
        EntityPlayerSP player = mc.thePlayer;
        this.sync();
        if (player == null) {
            return;
        }
        readRawKeys();
        this.movingBackward = rawForward < 0.0F;
        if (!this.canApply()) {
            if (!this.aiming()) {
                this.intaveBoostPending = false;
            }
            return;
        }
        if (this.mode() == OLD_MINEMEN) {
            if (player.hurtTime == 9 && this.oldMinemenHits++ % 4 == 0) {
                setSpeed(0.2F);
            }
            if (player.hurtTime == 5) {
                setSpeed(0.1F);
            }
        } else if (this.mode() == INTAVE_HIT) {
            if (!this.intaveBoost.getValue()) {
                this.intaveBoostPending = false;
                return;
            }
            if (this.intaveBoostPending) {
                if (player.onGround) {
                    this.sneak(player);
                    player.movementInput.moveForward = 0.0F;
                }
                this.intaveBoostPending = false;
            }
            if (this.intaveSneakInAir.getValue() && player.hurtTime > 2) {
                this.sneak(player);
            }
        }
    }

    private void sneak(EntityPlayerSP player) {
        if (!player.movementInput.sneak) {
            player.movementInput.sneak = true;
            player.movementInput.moveStrafe = (float) ((double) player.movementInput.moveStrafe * 0.3);
            player.movementInput.moveForward = (float) ((double) player.movementInput.moveForward * 0.3);
        }
    }

    void onLivingUpdate(LivingUpdateEvent event) {
        this.sync();
        if (this.mode() == LEGIT_JUMP && mc.thePlayer != null) {
            this.legitJump();
        }
    }

    void onSafeWalk(SafeWalkEvent event) {
        this.sync();
        EntityPlayerSP player = mc.thePlayer;
        if (this.mode() == SAFE_WALK && player != null && mc.theWorld != null && this.canApply()
                && mc.theWorld.getBlockState(new BlockPos(player.posX, player.posY - 0.2, player.posZ)).getBlock()
                instanceof BlockAir && player.hurtTime > 0) {
            event.setSafeWalk(true);
        }
    }

    void onRender(Render3DEvent event) {
        this.sync();
        if (this.mode() != FENCE || this.fenceBoxes.isEmpty()) {
            return;
        }
        IAccessorRenderManager view = (IAccessorRenderManager) mc.getRenderManager();
        RenderUtil.enableRenderState();
        for (AxisAlignedBB box : this.fenceBoxes.values()) {
            RenderUtil.drawFilledBox(box.offset(-view.getRenderPosX(), -view.getRenderPosY(), -view.getRenderPosZ()),
                    255, 0, 0, 200);
        }
        RenderUtil.disableRenderState();
    }

    void onSend(PacketEvent event) {
        if (this.mode() == INTAVE_POLAR_FLAG && event.getPacket() instanceof C03PacketPlayer
                && ((C03PacketPlayer) event.getPacket()).isMoving() && mc.thePlayer != null) {
            mc.thePlayer.setPosition(mc.thePlayer.posX, mc.thePlayer.posY, mc.thePlayer.posZ);
        }
    }

    void onReceive(PacketEvent event) {
        if (mc.thePlayer == null || event.isCancelled()) {
            return;
        }
        if (this.mode() == INTAVE_HIT) {
            this.intaveHold(event);
        } else if (!this.intaveQueue.isEmpty()) {
            this.flush(this.intaveQueue);
        }
    }

    private boolean onRead(Packet<?> packet) {
        if (Disabler.ours()) {
            return false;
        }
        EntityPlayerSP player = mc.thePlayer;
        S12PacketEntityVelocity own = player != null && packet instanceof S12PacketEntityVelocity
                && ((S12PacketEntityVelocity) packet).getEntityID() == player.getEntityId()
                ? (S12PacketEntityVelocity) packet : null;
        switch (this.mode()) {
            case BASIC:
                this.basic(packet, own);
                return false;
            case INTAVE_POLAR_FLAG:
                return this.polarFlagRead(packet);
            case INTAVE_HIT:
                return this.intaveRead(own);
            case WATER:
                if (own != null && this.canApply()) {
                    if (!player.isInWater()) {
                        this.waterHits = 0;
                    } else {
                        if (this.waterHits % Math.max(1, this.waterInterval.getValue()) == 0) {
                            ((IAccessorS12PacketEntityVelocity) own).setMotionX(0);
                            ((IAccessorS12PacketEntityVelocity) own).setMotionZ(0);
                        }
                        this.waterHits++;
                    }
                }
                return false;
            case LADDER:
                if (own != null && this.canApply() && player.isOnLadder()) {
                    ((IAccessorS12PacketEntityVelocity) own).setMotionX(0);
                    ((IAccessorS12PacketEntityVelocity) own).setMotionZ(0);
                    if (!this.ladderXzOnly.getValue()) {
                        ((IAccessorS12PacketEntityVelocity) own).setMotionY(0);
                    }
                }
                return false;
            case REVERSE:
                if (own != null && this.canApply()) {
                    int[] m = reversePacket(own.getMotionX(), own.getMotionY(), own.getMotionZ(),
                            this.reverseXz.getValue(), this.reverseY.getValue());
                    IAccessorS12PacketEntityVelocity access = (IAccessorS12PacketEntityVelocity) own;
                    access.setMotionX(m[0]);
                    access.setMotionY(m[1]);
                    access.setMotionZ(m[2]);
                }
                return false;
            case SPOOF:
                if (own != null && this.canApply()) {
                    mc.getNetHandler().addToSendQueue(new C03PacketPlayer.C04PacketPlayerPosition(
                            player.posX + (double) own.getMotionX() / 8000.0,
                            player.posY + (double) own.getMotionY() / 8000.0,
                            player.posZ + (double) own.getMotionZ() / 8000.0, false));
                    return true;
                }
                return false;
            case CUSTOM_MOTION:
                if (own != null && this.canApply()) {
                    this.customPending = true;
                }
                return false;
            case GRIM117:
                if (this.canApply()) {
                    if (own != null) {
                        if (this.grimLastSetback != player.ticksExisted) {
                            this.grimStage = 1;
                            return true;
                        }
                    } else if (packet instanceof S08PacketPlayerPosLook) {
                        this.grimLastSetback = player.ticksExisted;
                    }
                }
                return false;
            case HYPIXEL_TEST:
                return own != null && this.canApply();
            case POLAR_BLOCK:
                if (own != null && this.canApply() && mc.theWorld != null
                        && player.onGround && this.blockAboveHead(player)) {
                    keep(own, KEEP_HORIZONTAL);
                }
                return false;
            case FENCE:
                if (own != null && this.canApply() && mc.theWorld != null
                        && (!this.fenceOnlyMoving.getValue() || moving())) {
                    this.buildFence(own);
                }
                return false;
            default:
                return false;
        }
    }

    private void basic(Packet<?> packet, S12PacketEntityVelocity own) {
        if (!this.canApply()) {
            return;
        }
        EntityPlayerSP player = mc.thePlayer;
        if (own != null) {
            this.basicVelocityCount++;
            if (skippedByInterval(this.basicIntervals.getValue(), this.basicVelocityCount,
                    this.basicIntervalVelocity.getValue())) {
                return;
            }
            boolean ground = player.onGround;
            int xz = ground ? this.basicXzGround.getValue() : this.basicXzAir.getValue();
            int y = ground ? this.basicYGround.getValue() : this.basicYAir.getValue();
            boolean cancel = ground ? this.basicCancelGround.getValue() : this.basicCancelAir.getValue();
            if (cancel) {
                keep(own, (xz == 0 ? KEEP_HORIZONTAL : 0) | (y == 0 ? KEEP_VERTICAL : 0));
            }
            IAccessorS12PacketEntityVelocity access = (IAccessorS12PacketEntityVelocity) own;
            access.setMotionX(scaled(own.getMotionX(), xz));
            access.setMotionY(scaled(own.getMotionY(), y));
            access.setMotionZ(scaled(own.getMotionZ(), xz));
        } else if (packet instanceof S27PacketExplosion && this.basicExplosion.getValue()) {
            this.basicExplosionCount++;
            if (skippedByInterval(this.basicIntervals.getValue(), this.basicExplosionCount,
                    this.basicIntervalExplosion.getValue())) {
                return;
            }
            S27PacketExplosion boom = (S27PacketExplosion) packet;
            IAccessorS27PacketExplosion access = (IAccessorS27PacketExplosion) boom;
            boolean ground = player.onGround;
            int xz = ground ? this.basicXzGroundExplosion.getValue() : this.basicXzAirExplosion.getValue();
            int y = ground ? this.basicYGroundExplosion.getValue() : this.basicYAirExplosion.getValue();
            boolean cancel = ground ? this.basicCancelGroundExplosion.getValue() : this.basicCancelAirExplosion.getValue();
            access.setField_149152_f((float) ((double) access.getField_149152_f() * xz / 100.0));
            access.setField_149153_g((float) ((double) access.getField_149153_g() * y / 100.0));
            access.setField_149159_h((float) ((double) access.getField_149159_h() * xz / 100.0));
            if (!cancel) {
                int resets = (xz == 0 ? KEEP_HORIZONTAL : 0) | (y == 0 ? KEEP_VERTICAL : 0);
                if (resets != 0) {
                    explosionResets.put(boom, resets);
                }
            }
        }
    }

    private boolean blockAboveHead(EntityPlayerSP player) {
        BlockPos pos = new BlockPos(MathHelper.floor_double(player.posX), MathHelper.floor_double(player.posY + 2.0),
                MathHelper.floor_double(player.posZ));
        IBlockState state = mc.theWorld.getBlockState(pos);
        AxisAlignedBB box = state.getBlock().getCollisionBoundingBox(mc.theWorld, pos, state);
        AxisAlignedBB self = player.getEntityBoundingBox();
        return box != null && self != null
                && self.offset(0.0, (double) (2.0F - player.height) + 0.05, 0.0).intersectsWith(box);
    }

    private double hitMultiplier() {
        return mc.thePlayer != null && EnchantmentHelper.getKnockbackModifier(mc.thePlayer) > 0
                ? this.intaveXzKnockbackItem.getValue() : this.intaveXzOnHit.getValue();
    }

    private double intaveFirst() {
        if (this.mode() != INTAVE_HIT || !this.canApply()) {
            return Double.NaN;
        }
        if (mc.thePlayer.hurtTime != 0 && this.slowdownCount == 0) {
            return EnchantmentHelper.getKnockbackModifier(mc.thePlayer) > 0
                    ? this.intaveXzKnockbackItem.getValue() : this.intaveXzSprint.getValue();
        }
        return Double.NaN;
    }

    private double intaveSecond(Entity target) {
        if (!this.canApply()) {
            return Double.NaN;
        }
        boolean apply = true;
        if (this.intaveSmart.getValue() && mc.objectMouseOver != null
                && mc.objectMouseOver.entityHit instanceof EntityLivingBase) {
            apply = this.slowdownBringsCloser(mc.objectMouseOver.entityHit, this.hitMultiplier());
        }
        float doubleHit = this.intaveXzDoubleHit.getValue();
        if (mc.thePlayer.hurtTime != 0 && apply && (this.slowdownCount == 0 || doubleHit != 1.0F)) {
            return this.slowdownCount == 0 ? this.hitMultiplier() : doubleHit;
        }
        return Double.NaN;
    }

    private boolean slowdownBringsCloser(Entity target, double factor) {
        Vec3 with = eyesNextTick(true, target, factor);
        Vec3 without = eyesNextTick(false, target, factor);
        AxisAlignedBB box = predictedBox(target);
        return with.distanceTo(clamp(with, box)) < without.distanceTo(clamp(without, box));
    }

    private static double motionZeroThreshold() {
        try {
            return de.florianmichael.vialoadingbase.ViaLoadingBase.getInstance().getTargetVersion()
                    .newerThan(com.viaversion.viaversion.api.protocol.version.ProtocolVersion.v1_9) ? 0.003 : 0.005;
        } catch (Throwable ignored) {
            return 0.005;
        }
    }

    private static double cut(double motion, double zero) {
        return Math.abs(motion) < zero ? 0.0 : motion;
    }

    static double edgeStep(double motion) {
        if (motion < 0.05 && motion >= -0.05) {
            return 0.0;
        }
        return motion > 0.0 ? motion - 0.05 : motion + 0.05;
    }

    private static boolean noFloor(EntityPlayerSP p, AxisAlignedBB box, double x, double z) {
        return mc.theWorld.getCollidingBoundingBoxes(p, box.offset(x, -1.0, z)).isEmpty();
    }

    private static Vec3 eyesNextTick(boolean hit, Entity target, double factor) {
        EntityPlayerSP p = mc.thePlayer;
        double motionX = p.motionX;
        double motionY = p.motionY;
        double motionZ = p.motionZ;
        boolean sprint = p.isSprinting();
        int jumpTicks = ((atlas.mixin.IAccessorEntityLivingBase) p).getJumpTicks();
        float yaw = p.rotationYaw;
        AxisAlignedBB box = p.getEntityBoundingBox();
        if (hit) {
            float damage = (float) p.getEntityAttribute(SharedMonsterAttributes.attackDamage).getAttributeValue();
            float bonus = EnchantmentHelper.getModifierForCreature(p.getHeldItem(), target instanceof EntityLivingBase
                    ? ((EntityLivingBase) target).getCreatureAttribute() : EnumCreatureAttribute.UNDEFINED);
            if ((damage > 0.0F || bonus > 0.0F) && landsOnClient(target, p, damage)
                    && EnchantmentHelper.getKnockbackModifier(p) + (sprint ? 1 : 0) <= 0) {
                motionX *= factor;
                motionZ *= factor;
                sprint = false;
            }
        }
        float strafe = p.movementInput.moveStrafe;
        float forward = p.movementInput.moveForward;
        if (p.isUsingItem() && !p.isRiding()) {
            strafe *= 0.2F;
            forward *= 0.2F;
        }
        if (jumpTicks > 0) {
            jumpTicks--;
        }
        double zero = motionZeroThreshold();
        motionX = cut(motionX, zero);
        motionY = cut(motionY, zero);
        motionZ = cut(motionZ, zero);
        if (p.movementInput.jump && p.onGround && jumpTicks == 0) {
            motionY = (double) 0.42F;
            if (p.isPotionActive(Potion.jump)) {
                motionY += (double) ((float) (p.getActivePotionEffect(Potion.jump).getAmplifier() + 1) * 0.1F);
            }
            if (sprint) {
                float rad = yaw * 0.017453292F;
                motionX -= (double) (MathHelper.sin(rad) * 0.2F);
                motionZ += (double) (MathHelper.cos(rad) * 0.2F);
            }
        }
        strafe *= 0.98F;
        forward *= 0.98F;
        float friction = 0.91F;
        if (p.onGround) {
            friction = mc.theWorld.getBlockState(new BlockPos(MathHelper.floor_double(p.posX),
                    MathHelper.floor_double(p.posY) - 1, MathHelper.floor_double(p.posZ))).getBlock().slipperiness * 0.91F;
        }
        float accel = p.onGround ? p.getAIMoveSpeed() * (0.16277136F / (friction * friction * friction))
                : p.jumpMovementFactor;
        float length = strafe * strafe + forward * forward;
        if (length >= 1.0E-4F) {
            length = MathHelper.sqrt_float(length);
            if (length < 1.0F) {
                length = 1.0F;
            }
            length = accel / length;
            strafe *= length;
            forward *= length;
            float sin = MathHelper.sin(yaw * 3.1415927F / 180.0F);
            float cos = MathHelper.cos(yaw * 3.1415927F / 180.0F);
            motionX += (double) (strafe * cos - forward * sin);
            motionZ += (double) (forward * cos + strafe * sin);
        }
        double dx = motionX;
        double dy = motionY;
        double dz = motionZ;
        double wantX = motionX;
        double wantZ = motionZ;
        if (p.onGround && p.isSneaking()) {
            while (dx != 0.0 && noFloor(p, box, dx, 0.0)) {
                dx = edgeStep(dx);
                wantX = dx;
            }
            while (dz != 0.0 && noFloor(p, box, 0.0, dz)) {
                dz = edgeStep(dz);
                wantZ = dz;
            }
            while (dx != 0.0 && dz != 0.0 && noFloor(p, box, dx, dz)) {
                dx = edgeStep(dx);
                wantX = dx;
                dz = edgeStep(dz);
                wantZ = dz;
            }
        }
        List<AxisAlignedBB> list = mc.theWorld.getCollidingBoundingBoxes(p, box.addCoord(dx, motionY, dz));
        for (AxisAlignedBB other : list) {
            dy = other.calculateYOffset(box, dy);
        }
        box = box.offset(0.0, dy, 0.0);
        boolean grounded = p.onGround || motionY != dy && motionY < 0.0;
        for (AxisAlignedBB other : list) {
            dx = other.calculateXOffset(box, dx);
        }
        box = box.offset(dx, 0.0, 0.0);
        for (AxisAlignedBB other : list) {
            dz = other.calculateZOffset(box, dz);
        }
        box = box.offset(0.0, 0.0, dz);
        if (p.stepHeight > 0.0F && grounded && (wantX != dx || wantZ != dz)) {
            double keptX = dx;
            double keptZ = dz;
            AxisAlignedBB kept = box;
            double step = (double) p.stepHeight;
            List<AxisAlignedBB> steps = mc.theWorld.getCollidingBoundingBoxes(p, box.addCoord(wantX, step, wantZ));
            AxisAlignedBB reach = box.addCoord(wantX, 0.0, wantZ);
            double up1 = step;
            for (AxisAlignedBB other : steps) {
                up1 = other.calculateYOffset(reach, up1);
            }
            AxisAlignedBB a = box.offset(0.0, up1, 0.0);
            double ax = wantX;
            for (AxisAlignedBB other : steps) {
                ax = other.calculateXOffset(a, ax);
            }
            a = a.offset(ax, 0.0, 0.0);
            double az = wantZ;
            for (AxisAlignedBB other : steps) {
                az = other.calculateZOffset(a, az);
            }
            a = a.offset(0.0, 0.0, az);
            AxisAlignedBB b = box;
            double up2 = step;
            for (AxisAlignedBB other : steps) {
                up2 = other.calculateYOffset(b, up2);
            }
            b = b.offset(0.0, up2, 0.0);
            double bx = wantX;
            for (AxisAlignedBB other : steps) {
                bx = other.calculateXOffset(b, bx);
            }
            b = b.offset(bx, 0.0, 0.0);
            double bz = wantZ;
            for (AxisAlignedBB other : steps) {
                bz = other.calculateZOffset(b, bz);
            }
            b = b.offset(0.0, 0.0, bz);
            double down;
            if (ax * ax + az * az > bx * bx + bz * bz) {
                dx = ax;
                dz = az;
                down = -up1;
                box = a;
            } else {
                dx = bx;
                dz = bz;
                down = -up2;
                box = b;
            }
            for (AxisAlignedBB other : steps) {
                down = other.calculateYOffset(box, down);
            }
            box = box.offset(0.0, down, 0.0);
            if (keptX * keptX + keptZ * keptZ >= dx * dx + dz * dz) {
                box = kept;
            }
        }
        return new Vec3((box.minX + box.maxX) / 2.0, box.minY + (double) p.getEyeHeight(), (box.minZ + box.maxZ) / 2.0);
    }

    private static boolean landsOnClient(Entity target, EntityPlayerSP p, float damage) {
        if (target instanceof EntityOtherPlayerMP) {
            return true;
        }
        if (target instanceof EntityLivingBase) {
            return false;
        }
        return target.attackEntityFrom(DamageSource.causePlayerDamage(p), damage);
    }

    private static AxisAlignedBB predictedBox(Entity target) {
        double x = target.posX;
        double y = target.posY;
        double z = target.posZ;
        if (target instanceof EntityLivingBase) {
            atlas.mixin.IAccessorEntityLivingBase living = (atlas.mixin.IAccessorEntityLivingBase) target;
            int steps = living.getNewPosRotationIncrements();
            if (steps > 0) {
                x += (living.getNewPosX() - x) / (double) steps;
                y += (living.getNewPosY() - y) / (double) steps;
                z += (living.getNewPosZ() - z) / (double) steps;
            }
        }
        double border = target.getCollisionBorderSize();
        double half = (double) 0.3F;
        return new AxisAlignedBB(x - half, y, z - half, x + half, y + (double) 1.8F, z + half)
                .expand(border, border, border);
    }

    private static Vec3 clamp(Vec3 point, AxisAlignedBB box) {
        return new Vec3(MathHelper.clamp_double(point.xCoord, box.minX, box.maxX),
                MathHelper.clamp_double(point.yCoord, box.minY, box.maxY),
                MathHelper.clamp_double(point.zCoord, box.minZ, box.maxZ));
    }

    private boolean boostable(EntityPlayerSP player) {
        return player.onGround && moving() && !player.isCollidedHorizontally && this.intaveBoost.getValue()
                && this.onGroundTicks > this.intaveBoostGroundTicks.getValue();
    }

    private void intaveHold(PacketEvent event) {
        EntityPlayerSP player = mc.thePlayer;
        Packet<?> packet = event.getPacket();
        if (atlas.module.extra.PacketQueue.endsWorld(packet)) {
            this.intaveBoostPending = false;
            this.flush(this.intaveQueue);
            return;
        }
        boolean delayed = false;
        if (this.canApply()) {
            if (packet instanceof S12PacketEntityVelocity && this.boostable(player)
                    && ((S12PacketEntityVelocity) packet).getEntityID() == player.getEntityId()
                    && System.currentTimeMillis() - this.intaveBoostTime >= this.intaveBoostDelay.getValue()) {
                this.intaveBoostTime = System.currentTimeMillis();
                this.intaveBoostPending = true;
            }
            delayed = player.ticksExisted > 20 && this.intaveBoostPending && this.intaveBoost.getValue();
        }
        if (delayed) {
            synchronized (this.intaveQueue) {
                this.intaveQueue.add(packet);
            }
            event.setCancelled(true);
        } else if (!this.intaveQueue.isEmpty()) {
            this.flush(this.intaveQueue);
        }
    }

    private boolean intaveRead(S12PacketEntityVelocity own) {
        EntityPlayerSP player = mc.thePlayer;
        if (own == null || !this.canApply() || !this.boostable(player)
                || System.currentTimeMillis() - this.intaveBoostTime < this.intaveBoostDelay.getValue()) {
            return false;
        }
        if (this.intaveBoostXz.getValue() == 0 && this.intaveBoostY.getValue() == 0) {
            return true;
        }
        IAccessorS12PacketEntityVelocity access = (IAccessorS12PacketEntityVelocity) own;
        access.setMotionX(scaled(own.getMotionX(), this.intaveBoostXz.getValue()));
        access.setMotionY(scaled(own.getMotionY(), this.intaveBoostY.getValue()));
        access.setMotionZ(scaled(own.getMotionZ(), this.intaveBoostXz.getValue()));
        return false;
    }

    private boolean polarFlagRead(Packet<?> packet) {
        EntityPlayerSP player = mc.thePlayer;
        if (!this.canApply()) {
            if (!this.polarFlagQueue.isEmpty()) {
                this.flush(this.polarFlagQueue);
            }
            this.polarFlagSinking = false;
            return false;
        }
        if (player.ticksExisted < 100) {
            if (!this.polarFlagQueue.isEmpty()) {
                this.flush(this.polarFlagQueue);
            }
            return false;
        }
        if (packet instanceof S32PacketConfirmTransaction && !this.polarFlagSinking) {
            this.polarFlagTransactions++;
            if (this.polarFlagPolar.getValue() ? this.polarFlagTransactions > 2 : this.polarFlagTransactions > 0) {
                this.polarFlagTransactions = 0;
                this.flush(this.polarFlagQueue);
            }
        }
        if (packet instanceof S19PacketEntityStatus) {
            S19PacketEntityStatus status = (S19PacketEntityStatus) packet;
            if (status.getEntity(mc.theWorld) == player && status.getOpCode() == 2 && player.onGround) {
                if (!this.polarFlagSinking) {
                    this.polarFlagStartY = player.posY;
                }
                this.polarFlagSinking = true;
            }
        }
        boolean held = false;
        if (!(packet instanceof S02PacketChat) && !(packet instanceof S19PacketEntityStatus)
                && !(packet instanceof S40PacketDisconnect) && !(packet instanceof S0BPacketAnimation)) {
            synchronized (this.polarFlagQueue) {
                this.polarFlagQueue.add(packet);
            }
            held = true;
        }
        if (packet instanceof S08PacketPlayerPosLook) {
            this.polarFlagSinking = false;
        }
        return held;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void flush(ArrayDeque<Packet<?>> queue) {
        List<Packet<?>> out;
        synchronized (queue) {
            out = new ArrayList<Packet<?>>(queue);
            queue.clear();
        }
        for (Packet<?> packet : out) {
            try {
                if (mc.getNetHandler() != null) {
                    ((Packet) packet).processPacket(mc.getNetHandler());
                }
            } catch (net.minecraft.network.ThreadQuickExitException ignored) {
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    private void legitRollDelays() {
        this.legitTickDelay = roll(this.legitTickDelayMin.getValue(), this.legitTickDelayMax.getValue());
        this.legitInterval = roll(this.legitIntervalMin.getValue(), this.legitIntervalMax.getValue());
        this.legitTicks = 0;
        this.legitHitsSinceJump = 0;
    }

    private boolean legitChanged(int slot, double a, double b) {
        long key = Double.doubleToLongBits(a) * 31L + Double.doubleToLongBits(b);
        if (this.legitRolledFor[slot] == key) {
            return false;
        }
        this.legitRolledFor[slot] = key;
        return true;
    }

    private void legitRollOnChange() {
        if (this.legitChanged(0, this.legitTickDelayMin.getValue(), this.legitTickDelayMax.getValue())) {
            this.legitTickDelay = roll(this.legitTickDelayMin.getValue(), this.legitTickDelayMax.getValue());
        }
        if (this.legitChanged(1, this.legitIntervalMin.getValue(), this.legitIntervalMax.getValue())) {
            this.legitInterval = roll(this.legitIntervalMin.getValue(), this.legitIntervalMax.getValue());
        }
        if (this.legitChanged(2, this.legitReachMin.getValue(), this.legitReachMax.getValue())) {
            this.legitReach = rollDouble(this.legitReachMin.getValue(), this.legitReachMax.getValue());
        }
        if (this.legitChanged(3, this.legitReachTicksMin.getValue(), this.legitReachTicksMax.getValue())) {
            this.legitReachOffset = roll(this.legitReachTicksMin.getValue(), this.legitReachTicksMax.getValue());
        }
        if (this.legitChanged(4, this.legitFailDelayMin.getValue(), this.legitFailDelayMax.getValue())) {
            this.legitFailDelay = roll(this.legitFailDelayMin.getValue(), this.legitFailDelayMax.getValue());
        }
    }

    private double legitFallMax() {
        if (this.legitFalls.isEmpty()) {
            return Double.NaN;
        }
        double max = this.legitFalls.peekFirst();
        for (double value : this.legitFalls) {
            if (max < value) {
                max = value;
            }
        }
        return max;
    }

    private void legitRecordFall() {
        this.legitFalls.addLast((double) mc.thePlayer.fallDistance);
        while (this.legitFalls.size() > this.legitFallsSize) {
            this.legitFalls.removeFirst();
        }
    }

    private void legitJump() {
        EntityPlayerSP player = mc.thePlayer;
        if (this.legitFallsSize != this.legitFallBuffer.getValue()) {
            this.legitFallsSize = this.legitFallBuffer.getValue();
            this.legitFalls.clear();
        }
        this.legitRollOnChange();
        this.legitTicks++;
        if (!this.canApply()) {
            this.legitRecordFall();
            return;
        }
        boolean fallOk = !this.legitCheckFall.getValue() || this.legitFallMax() < this.legitFallDistance.getValue();
        if (!player.onGround && player.hurtTime >= 9 && fallOk) {
            this.owner.portsSay("LegitJump: in the air, no jump on this hit (tick " + player.ticksExisted + ")");
        }
        if (this.legitCanJump(player, fallOk)) {
            if (player.hurtTime >= 9) {
                if (this.legitShouldJump()) {
                    this.legitSuccessfulJumps++;
                    this.owner.portsSay("LegitJump: jumped (tick " + player.ticksExisted + ")");
                    player.movementInput.jump = true;
                    this.legitRollDelays();
                    this.legitHitsSinceJump++;
                    return;
                }
                this.owner.portsSay("LegitJump: no jump this hit (tick " + player.ticksExisted + ")");
                this.legitHitsSinceJump++;
            } else if (player.hurtTime == 0) {
                this.legitEarlyJump(player);
            }
        } else {
            this.legitReachTicks = 0;
        }
        this.legitRecordFall();
    }

    private void legitEarlyJump(EntityPlayerSP player) {
        EntityLivingBase target = atlas.util.Auras.target();
        if (target == null) {
            this.legitReachTicks = 0;
            return;
        }
        Vec3 eyes = target.getPositionEyes(1.0F);
        float border = player.getCollisionBorderSize();
        AxisAlignedBB box = player.getEntityBoundingBox().expand(border, border, border);
        if (clamp(eyes, box).distanceTo(eyes) <= this.legitReach) {
            this.legitReachTicks++;
            if (this.legitReachTicks >= this.legitReachOffset && this.legitFailDelay <= this.legitSuccessfulJumps) {
                this.owner.portsSay("LegitJump: jumping early (tick " + player.ticksExisted + ")");
                this.legitSuccessfulJumps = 0;
                this.legitFailDelay = roll(this.legitFailDelayMin.getValue(), this.legitFailDelayMax.getValue());
                player.movementInput.jump = true;
            }
        } else {
            this.legitReachTicks = 0;
        }
    }

    private boolean legitCanJump(EntityPlayerSP player, boolean fallOk) {
        boolean notInGui = mc.currentScreen == null && this.lastScreen == null;
        return player.isSprinting() && (notInGui || this.legitJumpInInv.getValue()) && fallOk
                && !player.isBurning() && player.onGround
                && (!this.legitNotWhileSpeed.getValue() || !player.isPotionActive(Potion.moveSpeed))
                && (!this.legitNotWhileJumpBoost.getValue() || !player.isPotionActive(Potion.jump));
    }

    private boolean legitShouldJump() {
        switch (this.legitDelayMode.getValue()) {
            case 0:
                return this.legitTicks >= this.legitTickDelay && this.legitHitsSinceJump > this.legitInterval;
            case 1:
                return ThreadLocalRandom.current().nextInt(0, 100) < this.legitChance.getValue();
            case 2:
                this.sinusAdvance();
                double chance = sinusChance(this.sinusPhase, this.sinusOffset, this.legitDynamicMin.getValue(),
                        this.legitDynamicMax.getValue());
                boolean jump = (float) ThreadLocalRandom.current().nextDouble(0.0, 99.0) < chance;
                this.owner.portsSay(String.format("LegitJump: chance %.2f, jump=%s", chance, jump));
                return jump;
            default:
                return false;
        }
    }

    private void sinusAdvance() {
        long now = System.currentTimeMillis();
        float frequency = this.legitDynamicFrequency.getValue();
        if (this.sinusLast == 0L) {
            this.sinusPhase += frequency * (50.0F / 1000.0F);
        } else {
            this.sinusPhase += frequency * ((float) (now - this.sinusLast) / 1000.0F);
        }
        this.sinusPhase %= 1.0F;
        this.sinusLast = now;
    }

    private AxisAlignedBB boundingBox(Block block, BlockPos pos, AxisAlignedBB box) {
        EntityPlayerSP player = mc.thePlayer;
        if (player == null || !this.canApply() || !(block instanceof BlockAir)
                || !inBoxWindow(player.hurtTime, this.boxStart.getValue(), this.boxEnd.getValue())
                || pos.getY() != (int) player.posY + 1) {
            return box;
        }
        return new AxisAlignedBB(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1,
                pos.getY() + (double) this.boxHeight.getValue(), pos.getZ() + 1);
    }

    private AxisAlignedBB fenceBlockBox(BlockPos pos, AxisAlignedBB box) {
        EntityPlayerSP player = mc.thePlayer;
        if (player == null) {
            return box;
        }
        if (player.hurtTime == 0) {
            if (!this.fenceBoxes.isEmpty()) {
                this.fenceBoxes = new HashMap<BlockPos, AxisAlignedBB>();
            }
            return box;
        }
        AxisAlignedBB fence = this.fenceBoxes.get(pos);
        return fence != null ? fence : box;
    }

    private void buildFence(S12PacketEntityVelocity own) {
        EntityPlayerSP player = mc.thePlayer;
        double extra = this.fenceExtraStrength.getValue();
        BlockPos start = fenceStart(new BlockPos(player.posX, this.lastGroundY, player.posZ), player.posX, player.posZ,
                own.getMotionX(), own.getMotionZ(), extra);
        BlockPos vertical = this.fenceVertical.getValue()
                ? new BlockPos((double) start.getX(), player.posY + 2.0, (double) start.getZ()) : null;
        List<BlockPos> positions = fencePositions(start, own.getMotionX(), own.getMotionY(), own.getMotionZ(),
                cell -> mc.theWorld.getBlockState(cell).getBlock().getMaterial() == Material.air, vertical);
        Map<BlockPos, AxisAlignedBB> boxes = new HashMap<BlockPos, AxisAlignedBB>();
        for (BlockPos pos : positions) {
            AxisAlignedBB box = fenceBox(pos, positions);
            if (box != null) {
                boxes.put(pos, box);
            }
        }
        this.fenceBoxes = boxes;
    }

    void enable() {
        this.sync();
    }

    void disable() {
        this.sync();
    }

    void onLoadWorld(boolean unload) {
        this.intaveBoostPending = false;
        if (unload) {
            synchronized (this.intaveQueue) {
                this.intaveQueue.clear();
            }
            synchronized (this.polarFlagQueue) {
                this.polarFlagQueue.clear();
            }
        }
    }

    private void sync() {
        int now = this.owner.isEnabled() && this.mode() >= BASIC && this.mode() <= FENCE ? this.mode() : -1;
        if (now == this.active) {
            return;
        }
        int old = this.active;
        this.active = now;
        if (old != -1) {
            this.modeOff(old);
        }
        if (now != -1) {
            this.modeOn(now);
        }
    }

    private void modeOn(int mode) {
        switch (mode) {
            case LEGIT_JUMP:
                this.legitRollDelays();
                break;
            case INTAVE_POLAR_FLAG:
                if (mc.thePlayer != null) {
                    this.flush(this.polarFlagQueue);
                }
                synchronized (this.polarFlagQueue) {
                    this.polarFlagQueue.clear();
                }
                break;
            case GRIM117:

                this.grimStage = 0;
                break;
            case INTAVE_HIT:
                this.intaveBoostPending = false;
                this.intaveBoostTime = System.currentTimeMillis();
                break;
            case WATER:
                this.waterHits = 0;
                break;
            case OLD_MINEMEN:
                this.oldMinemenHits = 0;
                break;
            default:
                break;
        }
    }

    private void modeOff(int mode) {
        if (mode == INTAVE_POLAR_FLAG) {
            this.polarFlagSinking = false;
            this.flush(this.polarFlagQueue);
        } else if (mode == INTAVE_HIT) {
            this.flush(this.intaveQueue);
        }
    }
}
