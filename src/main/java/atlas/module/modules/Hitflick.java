package atlas.module.modules;

import atlas.Atlas;
import atlas.enums.BlinkModules;
import atlas.event.EventTarget;
import atlas.event.types.EventType;
import atlas.event.types.Priority;
import atlas.events.AttackEvent;
import atlas.events.LeftClickMouseEvent;
import atlas.events.LoadWorldEvent;
import atlas.events.MoveInputEvent;
import atlas.events.PacketEvent;
import atlas.events.Render3DEvent;
import atlas.events.TickEvent;
import atlas.events.UpdateEvent;
import atlas.management.HitTimer;
import atlas.management.KnockbackModel;
import atlas.management.RawTrack;
import atlas.management.RotationHelper;
import atlas.mixin.IAccessorEntityPlayerSP;
import atlas.module.Module;
import atlas.property.properties.BooleanProperty;
import atlas.property.properties.FloatProperty;
import atlas.property.properties.IntProperty;
import atlas.property.properties.ModeProperty;
import atlas.sim.SimTargets;
import atlas.sim.TargetForecast;
import atlas.util.AsyncLog;
import atlas.util.Ping;
import atlas.util.RotationEngine;
import atlas.util.RotationUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C07PacketPlayerDigging;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.client.C09PacketHeldItemChange;
import net.minecraft.network.play.client.C0APacketAnimation;
import net.minecraft.network.play.client.C0BPacketEntityAction;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;

public class Hitflick extends Module {
    private static final Minecraft mc = Minecraft.getMinecraft();

    private static final int LOOK_PRIORITY = 100;

    static final atlas.humanize.Humanizer HUMAN = new atlas.humanize.Humanizer(atlas.humanize.Humanizer.CONSUMER_HITFLICK);

    static final int DROP = 0;
    static final int LEFT = 1;
    static final int RIGHT = 2;
    static final int PULL = 3;

    public final ModeProperty pushTo = new ModeProperty("push-to", DROP, new String[]{"Drop", "Left", "Right", "Pull"});

    public final IntProperty pushAngle = new IntProperty("push-angle", 45, 10, 80,
            () -> this.pushTo.getValue() == LEFT || this.pushTo.getValue() == RIGHT);

    public final ModeProperty turn = new ModeProperty("turn", 0, new String[]{"Learnt", "Always", "Never"});

    public final IntProperty dropRange = new IntProperty("drop-range", 5, 0, 8, () -> this.pushTo.getValue() == DROP);

    public final BooleanProperty onlyNearVoid = new BooleanProperty("only-near-void", true);

    public final FloatProperty voidDistance = new FloatProperty("void-distance", 2.5F, 0.5F, 8.0F, this.onlyNearVoid::getValue);

    public final IntProperty bridgeWidth = new IntProperty("bridge-width", 4, 0, 10, this.onlyNearVoid::getValue);
    public final BooleanProperty lineUp = new BooleanProperty("line-up", true, () -> this.pushTo.getValue() == DROP);
    public final BooleanProperty sprintTap = new BooleanProperty("sprint-tap", true);

    public final BooleanProperty keepHitbox = new BooleanProperty("Keep-hitbox", false);

    public final BooleanProperty hideTurn = new BooleanProperty("hide-turn", false);
    public final BooleanProperty showDirection = new BooleanProperty("show-direction", true);

    private static final int EARLY = 2;

    private static final int CLICKING = 4;

    private static final int FORGET_TICKS = 60;
    private static final long ARROW_MS = 600L;
    private static final double REACH = 2.95;

    private enum State { IDLE, TURNING, TURNED, BACK }

    private State state = State.IDLE;
    private int tick;
    private EntityLivingBase held;
    private int sendAt;
    private boolean sendingHit;
    private FlickPlan.Choice choice;

    private boolean turnedNow;
    private boolean hiding;

    private int hidFor;
    private String whyShown = "";

    private EntityLivingBase fought;
    private int lastHurt;
    private int lastHitTick = -1000;

    private int clickedAt = -1000;

    private int sentTick = -1000;
    private Entity sentTo;
    private boolean went;
    private final HitWindow window = new HitWindow();

    private volatile boolean sprintSpent;
    private int tappedAt = -1000;

    private int tapAt = -1000;

    private final java.util.Random random = new java.util.Random();
    private double lastLook;
    private float lastNudge;

    private String server = "";

    private double offLine = Double.NaN;
    private int offLineAt = -1000;

    private final VoidZone zone = new VoidZone();
    private int zoneAt = -1000;
    private Entity zoneOf;
    private boolean zoneOn;
    private String zoneSays = "";

    private EntityLivingBase arrowTarget;
    private float arrowYaw;
    private long arrowAt;

    private final FlickLog log = new FlickLog();

    public Hitflick() {
        super("Hitflick", false, true, "Pushes the target sideways or off an edge: looks that way before the hit");
    }

    @Override
    public String[] getSuffix() {
        return new String[]{this.onlyNearVoid.getValue() && !this.zoneOn ? "Idle" : this.pushTo.getModeString()};
    }

    @Override
    public void onEnabled() {
        this.forget();
        this.log.trust.clear();
    }

    @Override
    public void onDisabled() {
        this.showTurn();
        flushClickSwing();
        sendUsesBehindHit();
        this.forget();
    }

    private void forget() {
        this.state = State.IDLE;
        this.held = null;
        this.choice = null;
        this.turnedNow = false;
        this.fought = null;
        this.window.clear();
        this.zone.forget();
        this.zoneOf = null;
        this.zoneOn = false;
        this.sprintSpent = false;
        this.arrowTarget = null;
        this.log.drop();
    }

    static boolean standsAside() {
        if (atlas.management.Arbiter.catching()) {
            return true;
        }

        if (TimerRange.busy()) {
            return true;
        }
        Module scaffold = Atlas.moduleManager == null ? null : Atlas.moduleManager.modules.get(Scaffold.class);
        return scaffold != null && scaffold.isEnabled();
    }

    private boolean inZone(EntityLivingBase target) {
        if (!this.onlyNearVoid.getValue()) {
            return true;
        }
        if (target == null) {
            return false;
        }
        if (this.zoneAt != this.tick || this.zoneOf != target) {
            this.zoneAt = this.tick;
            this.zoneOf = target;
            double distance = this.voidDistance.getValue();
            double bridge = this.bridgeWidth.getValue();
            VoidZone.Reading reading = VoidZone.read(this.scene(target), distance, bridge);
            this.zoneOn = this.zone.on(target, reading, this.tick, distance, bridge);
            this.zoneSays = " | " + reading;
        }
        return this.zoneOn;
    }

    public static boolean holdsHit(Entity target) {
        Hitflick flick = Atlas.moduleManager == null ? null : (Hitflick) Atlas.moduleManager.modules.get(Hitflick.class);
        if (flick != null && flick.isEnabled() && !flick.sendingHit && flick.sentTick == flick.tick && flick.sentTo == target) {
            dropClickSwing();
            return true;
        }
        boolean held = flick != null && flick.isEnabled() && flick.hold(target);
        if (held) {
            hitWaiting = true;
            dropClickSwing();
        } else {
            flushClickSwing();
        }
        return held;
    }

    private boolean hold(Entity target) {
        if (this.sendingHit || mc.thePlayer == null || mc.theWorld == null || target == mc.thePlayer
                || !(target instanceof EntityLivingBase)) {
            return false;
        }
        if (this.state == State.TURNING || this.state == State.TURNED) {
            return target == this.held;
        }
        if (this.state != State.IDLE || standsAside() || !this.mayTurn()) {
            return false;
        }
        EntityLivingBase living = (EntityLivingBase) target;
        this.follow(living);
        if (!this.inZone(living)) {
            return false;
        }
        int until = this.window.until(this.tick);
        if (until > EARLY) {
            return false;
        }
        boolean ready = this.lookCounts();
        if (!ready && !this.sprintCanBeHad()) {
            return false;
        }
        FlickPlan.Choice wanted = this.plan(living);
        if (wanted == null || !wanted.turns() && ready || wanted.turns() && !this.safeStep(wanted.yaw)
                || wanted.nearer() && !(ready && wanted.turns())) {
            return false;
        }

        int wait = Math.max(ready ? 1 : 2, until < -1 ? 1 : until + 1);
        if (!this.stillInReach(living, wait)) {
            return false;
        }
        this.held = living;
        this.choice = wanted;
        this.sendAt = this.tick + wait;
        this.tapAt = ready ? -1000 : this.sendAt - 2;
        this.state = State.TURNING;
        return true;
    }

    private boolean turnsEarly() {
        EntityLivingBase target = this.fought;
        if (target == null || target.isDead || this.window.until(this.tick) != 0 || this.tick - this.lastHitTick > FORGET_TICKS
                || mc.currentScreen != null || mc.thePlayer.isUsingItem() || standsAside() || !this.mayTurn() || !this.lookCounts()
                || mc.objectMouseOver == null || mc.objectMouseOver.entityHit != target || !this.inZone(target)) {
            return false;
        }
        if (this.tick - this.clickedAt > CLICKING && !atlas.util.KeyBindUtil.isKeyDown(mc.gameSettings.keyBindAttack.getKeyCode())) {
            return false;
        }
        FlickPlan.Choice wanted = this.plan(target);
        if (wanted == null || !wanted.turns() || !this.safeStep(wanted.yaw) || !this.stillInReach(target, 1)) {
            return false;
        }
        this.held = target;
        this.choice = wanted;
        this.sendAt = this.tick + 1;
        this.tapAt = -1000;
        this.state = State.TURNING;
        hitWaiting = true;
        return true;
    }

    private boolean mayTurn() {
        if (this.turn.getValue() != 0) {
            return this.turn.getValue() == 1;
        }
        KnockbackModel.Source source = this.source();
        return (source == KnockbackModel.Source.MIXED || source == KnockbackModel.Source.LOOK) && !this.log.trust.dropped();
    }

    private KnockbackModel.Source source() {
        String now = RawTrack.here();
        if (!now.equals(this.server)) {
            this.server = now;
            this.log.trust.clear();
        }
        return RawTrack.KNOCKBACK.source();
    }

    private boolean lookCounts() {
        return this.source() == KnockbackModel.Source.LOOK || this.sprintReady();
    }

    private boolean sprintReady() {
        return EnchantmentHelper.getKnockbackModifier(mc.thePlayer) > 0 || mc.thePlayer.isSprinting()
                && ((IAccessorEntityPlayerSP) mc.thePlayer).getServerSprintState() && !this.sprintSpent;
    }

    private boolean sprintCanBeHad() {
        return sprintComesBack() && mc.gameSettings.keyBindForward.isKeyDown() && !mc.thePlayer.isUsingItem()
                && mc.thePlayer.getFoodStats().getFoodLevel() > 6 && !mc.thePlayer.isCollidedHorizontally;
    }

    private boolean stillInReach(EntityLivingBase target, int ticks) {
        double x = target.serverPosX / 32.0 + (target.posX - target.lastTickPosX) * ticks;
        double y = target.serverPosY / 32.0;
        double z = target.serverPosZ / 32.0 + (target.posZ - target.lastTickPosZ) * ticks;
        TargetForecast path = SimTargets.forecast(target, 12);
        if (path != null) {
            int i = Math.min(path.x.length - 1, Math.max(0, SimTargets.age(target)) + ticks);
            x = path.x[i];
            y = path.y[i];
            z = path.z[i];
        }
        return reach(target, x - mc.thePlayer.motionX * ticks, y, z - mc.thePlayer.motionZ * ticks) <= REACH;
    }

    private static double reach(EntityLivingBase target, double x, double y, double z) {
        double half = target.width / 2.0;
        AxisAlignedBB box = new AxisAlignedBB(x - half, y, z - half, x + half, y + target.height, z + half).expand(0.1, 0.1, 0.1);
        Vec3 eyes = mc.thePlayer.getPositionEyes(1.0F);
        double dx = eyes.xCoord - MathHelper.clamp_double(eyes.xCoord, box.minX, box.maxX);
        double dy = eyes.yCoord - MathHelper.clamp_double(eyes.yCoord, box.minY, box.maxY);
        double dz = eyes.zCoord - MathHelper.clamp_double(eyes.zCoord, box.minZ, box.maxZ);
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private void follow(EntityLivingBase living) {
        if (living == this.fought && this.tick - this.lastHitTick <= FORGET_TICKS) {
            return;
        }
        this.fought = living;
        this.lastHurt = living.hurtTime;
        this.window.seed(this.tick, living.hurtTime, delay());
    }

    private static int delay() {
        HitTimer timer = HitTimer.get();
        if (timer != null && timer.measured() > 0L) {
            return (int) Math.ceil(timer.measured() / 50.0);
        }
        int ping = Ping.known();
        return ping < 0 ? 4 : (int) Math.ceil((ping + 50) / 50.0);
    }

    @EventTarget(Priority.LOWEST)
    public void onAttack(AttackEvent event) {
        if (!this.isEnabled() || event.isCancelled() || !(event.getTarget() instanceof EntityLivingBase)
                || mc.thePlayer == null) {
            return;
        }
        this.went = true;
        this.follow((EntityLivingBase) event.getTarget());
        if (this.window.until(this.tick) <= 0) {
            if (!this.sendingHit && this.pushTo.getValue() == DROP && this.inZone((EntityLivingBase) event.getTarget())) {
                EntityLivingBase living = (EntityLivingBase) event.getTarget();
                double off = this.offLine(living);
                String sprint = this.sprintReady() ? "" : ", no sprint";
                if (!Double.isNaN(off)) {
                    this.log.sent(living, this.tick, this.meant(living), Double.NaN, true, false,
                            String.format("straight, %.0f off a line over a drop%s%s", off, sprint, this.zoneSays));
                } else {
                    FlickPlan.Choice near = this.plan(living);
                    if (near != null) {
                        this.log.sent(living, this.tick, this.meant(living), near.nearer() ? near.edge : 0.0, false, false,
                                String.format("straight, the way is %.0f off%s%s", near.push, sprint, this.zoneSays));
                    }
                }
            }
            this.sprintSpent = true;
        }
        this.window.sent(this.tick);
        this.lastHitTick = this.tick;
    }

    private float meant(EntityLivingBase target) {
        float straight = FlickPlan.straight(mc.thePlayer.posX, mc.thePlayer.posZ, target.posX, target.posZ);
        double look = MathHelper.wrapAngleTo180_float(RotationHelper.serverYaw() - straight);
        return MathHelper.wrapAngleTo180_float(straight + (float) this.kick().push(look));
    }

    private FlickPlan.Choice plan(EntityLivingBase target) {
        return this.plan(this.scene(target));
    }

    private FlickPlan.Scene scene(EntityLivingBase target) {
        double[] at = where(target);
        return new FlickPlan.Scene(ground(mc.theWorld, at[0], at[1], at[2]), mc.thePlayer.posX, mc.thePlayer.posZ, at[0], at[1],
                at[2], at[3], at[4], target.width / 2.0, this.kick());
    }

    private FlickPlan.Kick kick() {
        int levels = EnchantmentHelper.getKnockbackModifier(mc.thePlayer);
        boolean sprint = mc.thePlayer.isSprinting() && !this.sprintSpent;
        KnockbackModel.Source source = this.source();
        if (source == KnockbackModel.Source.MIXED || source == KnockbackModel.Source.UNKNOWN && this.turn.getValue() == 1) {
            double scale = Math.max(0.6, Math.min(1.1, RawTrack.KNOCKBACK.strength(true)[0] / 0.9));
            return FlickPlan.Kick.mixed(FlickPlan.ALONG * (levels + (levels == 0 || sprint ? 1 : 0)), scale);
        }
        double[] strength = RawTrack.KNOCKBACK.strength(sprint);
        return FlickPlan.Kick.fixed(source, strength[0], strength[1]);
    }

    private double offLine(EntityLivingBase target) {
        if (this.tick - this.offLineAt >= 2 || target != this.fought) {
            this.offLineAt = this.tick;
            this.offLine = FlickPlan.offLine(this.scene(target));
        }
        return this.offLine;
    }

    private FlickPlan.Choice plan(FlickPlan.Scene scene) {
        switch (this.pushTo.getValue()) {
            case LEFT:
                return FlickPlan.toward(scene.straight, -this.pushAngle.getValue(), scene.kick);
            case RIGHT:
                return FlickPlan.toward(scene.straight, this.pushAngle.getValue(), scene.kick);
            case PULL:
                return FlickPlan.pull(scene.straight, scene.kick);
            default:
                FlickPlan.Choice over = FlickPlan.drop(scene);
                return over != null || this.dropRange.getValue() == 0 ? over : FlickPlan.nearest(scene, this.dropRange.getValue());
        }
    }

    private static double[] where(EntityLivingBase target) {
        int ahead = delay();
        TargetForecast path = SimTargets.forecast(target, 12);
        if (path != null) {
            int i = Math.max(0, Math.min(path.x.length - 1, Math.max(0, SimTargets.age(target)) + ahead));
            int before = Math.max(0, i - 1);
            return new double[]{path.x[i], path.y[i], path.z[i], path.x[i] - path.x[before], path.z[i] - path.z[before]};
        }
        double mx = target.posX - target.lastTickPosX;
        double mz = target.posZ - target.lastTickPosZ;
        int lead = Math.min(4, ahead);
        return new double[]{target.posX + mx * lead, target.posY, target.posZ + mz * lead, mx, mz};
    }

    private static FlickPlan.Ground ground(final World world, double x, double y, double z) {
        final int side = 24;
        final int tall = 12;
        final int fromX = MathHelper.floor_double(x) - side / 2;
        final int fromY = MathHelper.floor_double(y) - 6;
        final int fromZ = MathHelper.floor_double(z) - side / 2;
        final byte[] known = new byte[side * side * tall];
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        return (bx, by, bz) -> {
            int i = bx - fromX;
            int j = by - fromY;
            int k = bz - fromZ;
            boolean near = i >= 0 && i < side && j >= 0 && j < tall && k >= 0 && k < side;
            int at = near ? (i * side + k) * tall + j : 0;
            if (near && known[at] != 0) {
                return known[at] == 1;
            }
            pos.set(bx, by, bz);
            boolean solid = !world.isBlockLoaded(pos) || world.getBlockState(pos).getBlock().getMaterial().blocksMovement();
            if (near) {
                known[at] = (byte) (solid ? 1 : 2);
            }
            return solid;
        };
    }

    private boolean safeStep(float yaw) {
        if (!mc.thePlayer.onGround) {
            return true;
        }
        double radians = Math.toRadians(yaw);
        double x = mc.thePlayer.posX + 2.0 * mc.thePlayer.motionX - Math.sin(radians) * 0.35;
        double z = mc.thePlayer.posZ + 2.0 * mc.thePlayer.motionZ + Math.cos(radians) * 0.35;
        return !FlickPlan.deep(ground(mc.theWorld, x, mc.thePlayer.posY, z), x, mc.thePlayer.posY, z, 0.25);
    }

    @EventTarget(Priority.HIGHEST)
    public void onGameTick(TickEvent event) {
        if (event.getType() != EventType.PRE) {
            return;
        }
        this.tick++;
        this.turnedNow = false;
        if (this.hiding && ++this.hidFor > 1) {
            this.showTurn();
        }
        flushClickSwing();
        if (!this.isEnabled() || mc.thePlayer == null) {
            return;
        }
        this.watch();
        if (this.state == State.IDLE || this.state == State.BACK || this.tick < this.sendAt) {
            return;
        }
        EntityLivingBase target = this.held;
        boolean turned = this.state == State.TURNED;
        this.held = null;
        this.state = turned ? State.BACK : State.IDLE;
        if (target == null || target.isDead || mc.thePlayer.getDistanceToEntity(target) > 6.0F) {
            sendUsesBehindHit();
            return;
        }
        float meant = this.meant(target);
        String how = (turned ? String.format("look %.0f for a push %.0f", this.choice.look, this.choice.push) : "straight, held")
                + (this.sprintReady() ? "" : ", no sprint") + (turned && this.hideTurn.getValue() ? this.hiding ? ", hidden" : ", not hidden: " + this.whyShown : "")
                + this.zoneSays;
        this.sendingHit = true;
        this.sentTick = this.tick;
        this.sentTo = target;
        this.went = false;
        try {
            mc.thePlayer.swingItem();
            mc.playerController.attackEntity(mc.thePlayer, target);
        } finally {
            this.sendingHit = false;
            sendUsesBehindHit();
        }
        if (!this.went) {
            this.log.stopped(target, how);
            return;
        }
        this.log.sent(target, this.tick, meant, this.choice.edge, this.choice.ticks >= 0, turned, how);
        atlas.util.ActionLedger.count("Hitflick", turned ? "turned-hit" : "straight-hit");
        if (turned) {
            this.arrowTarget = target;
            this.arrowYaw = meant;
            this.arrowAt = System.currentTimeMillis();
        }
    }

    private void showTurn() {
        if (this.hiding) {
            this.hiding = false;
            Atlas.blinkManager.setBlinkState(false, BlinkModules.HITFLICK);
        }
    }

    private void watch() {
        int delay = delay();
        this.window.tick(this.tick, delay);
        EntityLivingBase target = this.fought;
        if (target != null) {
            if (target.isDead || target.worldObj != mc.theWorld) {
                this.fought = null;
            } else {
                if (target.hurtTime > this.lastHurt) {
                    this.log.hurt(target, this.tick, this.window.hurt(this.tick, delay));
                }
                this.lastHurt = target.hurtTime;
            }
        }
        this.log.tick(this.tick, delay);
    }

    @EventTarget(value = Priority.LOWEST, whenDisabled = true)
    public void onSentBack(UpdateEvent event) {
        if (event.getType() == EventType.POST && !this.turnedNow) {
            this.showTurn();
        }
    }

    @EventTarget(Priority.LOWEST)
    public void onUpdate(UpdateEvent event) {
        if (!this.isEnabled() || event.getType() != EventType.PRE || mc.thePlayer == null) {
            return;
        }
        if (this.state == State.IDLE) {
            this.turnsEarly();
        }
        if (this.state == State.TURNING && this.tick >= this.sendAt - 1) {
            if (this.held == null || this.held.isDead || standsAside()) {
                return;
            }
            FlickPlan.Scene scene = this.scene(this.held);
            FlickPlan.Choice now = this.plan(scene);
            if (now == null || !now.turns()) {
                this.choice = now == null ? new FlickPlan.Choice(scene.straight, 0.0, 0.0, -1) : now;
                return;
            }
            this.choice = FlickPlan.varied(scene, now, this.random, this.lastLook);
            this.lastLook = this.choice.look;
            this.lastNudge = FlickPlan.nudge(this.random, 9.0F, this.lastNudge);
            float[] wanted = humanTurn(this.choice.yaw,
                    MathHelper.clamp_float(RotationHelper.serverPitch() + this.lastNudge, -85.0F, 85.0F));
            float yaw = this.keepHitbox.getValue() ? clampToHitbox(this.held, wanted[0], wanted[1]) : wanted[0];

            if (RotationHelper.request(this, yaw, wanted[1], LOOK_PRIORITY, RotationHelper.MOVE_LOOK, false,
                    RotationHelper.NO_LIMIT, RotationHelper.NO_LIMIT) != null) {
                this.state = State.TURNED;
                this.turnedNow = true;
                if (this.hideTurn.getValue()) {
                    atlas.management.RotationState.hideThisLook();
                }
            }
        } else if (this.state == State.BACK) {
            this.state = State.IDLE;
            if (!standsAside()) {
                float[] back = this.lookBack();
                RotationHelper.request(this, back[0], back[1], LOOK_PRIORITY, RotationHelper.MOVE_FIX, false,
                        RotationHelper.NO_LIMIT, RotationHelper.NO_LIMIT);
            }
        }
    }

    private float[] lookBack() {
        float yaw = mc.thePlayer.rotationYaw;
        float pitch = mc.thePlayer.rotationPitch;
        EntityLivingBase target = this.fought;
        if (target == null) {
            return new float[]{yaw, pitch};
        }
        AxisAlignedBB box = target.getEntityBoundingBox().expand(0.1, 0.1, 0.1);
        if (RotationUtil.rayTrace(box, yaw, pitch, 6.0) != null) {
            return new float[]{yaw, pitch};
        }
        Vec3 eyes = mc.thePlayer.getPositionEyes(1.0F);
        return RotationEngine.rotationsTo(eyes, RotationEngine.nearestOnBox(CloseAim.aimBox(box, eyes), eyes, yaw, pitch), yaw);
    }

    static float[] humanTurn(float toYaw, float toPitch) {
        HUMAN.reset();
        return atlas.humanize.HumanTurn.apply(HUMAN, RotationHelper.serverYaw(), RotationHelper.serverPitch(), toYaw, toPitch);
    }

    static float clampToHitbox(Entity target, float want, float pitch) {
        float base = FlickPlan.straight(mc.thePlayer.posX, mc.thePlayer.posZ, target.posX, target.posZ);
        float diff = MathHelper.wrapAngleTo180_float(want - base);
        float sign = Math.signum(diff);
        AxisAlignedBB box = target.getEntityBoundingBox().expand(0.1, 0.1, 0.1);
        if (RotationUtil.rayTrace(box, base, pitch, 6.0) == null) {
            return base;
        }
        if (RotationUtil.rayTrace(box, want, pitch, 6.0) != null) {
            return want;
        }
        float low = 0.0F;
        float high = Math.abs(diff);
        for (int i = 0; i < 10; i++) {
            float mid = (low + high) / 2.0F;
            if (RotationUtil.rayTrace(box, base + sign * mid, pitch, 6.0) != null) {
                low = mid;
            } else {
                high = mid;
            }
        }

        return base + sign * low * 0.75F;
    }

    @EventTarget(Priority.LOWEST)
    public void onMoveInput(MoveInputEvent event) {
        if (!this.isEnabled() || mc.thePlayer == null || mc.thePlayer.movementInput == null) {
            return;
        }
        if (this.turnedNow) {
            if (mc.thePlayer.onGround) {
                mc.thePlayer.movementInput.jump = false;
            }
            return;
        }
        if (this.state == State.TURNING && this.tick == this.tapAt) {
            this.tappedAt = this.tick;
            mc.thePlayer.movementInput.moveForward = 0.0F;
            return;
        }
        this.lineUp();
        int until = this.window.until(this.tick);
        if (this.sprintTap.getValue() && this.sprintSpent && this.state == State.IDLE && this.fought != null
                && this.tick - this.lastHitTick <= HitWindow.IMMUNE && until >= 2 && until <= 5
                && this.tick - this.tappedAt > 4 && mc.thePlayer.isSprinting()
                && mc.thePlayer.movementInput.moveForward > 0.0F && !standsAside() && sprintComesBack()
                && EnchantmentHelper.getKnockbackModifier(mc.thePlayer) <= 0 && this.mayTurn()
                && this.inZone(this.fought) && this.plan(this.fought) != null) {
            this.tappedAt = this.tick;
            mc.thePlayer.movementInput.moveForward = 0.0F;
        }
    }

    private void lineUp() {
        EntityLivingBase target = this.fought;
        if (!this.lineUp.getValue() || this.pushTo.getValue() != DROP || this.state != State.IDLE || target == null || target.isDead
                || this.tick - this.lastHitTick > 25 || mc.thePlayer.getDistanceToEntity(target) > 5.0F || standsAside()
                || mc.currentScreen != null || !this.inZone(target)) {
            return;
        }
        double off = this.offLine(target);
        if (Double.isNaN(off) && this.dropRange.getValue() > 0 && this.source() == KnockbackModel.Source.LINE) {
            off = FlickPlan.offEdge(this.scene(target), this.dropRange.getValue());
        }
        int side = FlickPlan.strafeFor(off);
        float now = mc.thePlayer.movementInput.moveStrafe;
        if (side == 0 || now != 0.0F) {
            return;
        }
        double left = Math.toRadians(mc.thePlayer.rotationYaw - 90.0F * side);
        double x = mc.thePlayer.posX + 4.0 * mc.thePlayer.motionX;
        double z = mc.thePlayer.posZ + 4.0 * mc.thePlayer.motionZ;
        FlickPlan.Ground ground = ground(mc.theWorld, mc.thePlayer.posX, mc.thePlayer.posY, mc.thePlayer.posZ);
        for (double step = 0.0; step <= 1.21; step += 0.4) {
            if (FlickPlan.deep(ground, x - Math.sin(left) * step, mc.thePlayer.posY, z + Math.cos(left) * step, 0.2)) {
                return;
            }
        }
        mc.thePlayer.movementInput.moveStrafe = side * (mc.thePlayer.movementInput.sneak ? 0.3F : 1.0F);
        this.log.lined();
    }

    private static boolean sprintComesBack() {
        Module sprint = Atlas.moduleManager.modules.get(Sprint.class);
        return sprint != null && sprint.isEnabled() || mc.gameSettings.keyBindSprint.isKeyDown();
    }

    private static Packet<?> clickSwing;
    private static boolean swingArmed;
    private static boolean resendingSwing;

    @EventTarget(Priority.LOWEST)
    public void onClickStart(LeftClickMouseEvent event) {
        this.clickedAt = this.tick;
        if (!event.isCancelled() && this.isEnabled()) {
            flushClickSwing();
            Entity aimed = mc.objectMouseOver == null ? null : mc.objectMouseOver.entityHit;
            swingArmed = this.state != State.IDLE || aimed instanceof EntityLivingBase && this.inZone((EntityLivingBase) aimed);
        }
    }

    @EventTarget(value = Priority.HIGHEST, whenDisabled = true)
    public void onSend(PacketEvent event) {
        if (event.getType() != EventType.SEND || event.isCancelled()) {
            return;
        }
        Packet<?> packet = event.getPacket();
        if (packet instanceof C0BPacketEntityAction
                && ((C0BPacketEntityAction) packet).getAction() == C0BPacketEntityAction.Action.START_SPRINTING) {
            this.sprintSpent = false;
        }
        if (packet instanceof C03PacketPlayer && this.turnedNow && !this.hiding && this.isEnabled() && this.hideTurn.getValue()) {
            BlinkModules holder = Atlas.blinkManager.getBlinkingModule();
            this.hiding = Atlas.blinkManager.setBlinkState(true, BlinkModules.HITFLICK);
            this.hidFor = 0;
            this.whyShown = holder != BlinkModules.NONE ? holder.moduleName() + " holds packets" : "no holds just now";
        }
        if (resendingSwing) {
            return;
        }
        if (swingArmed && clickSwing == null && packet instanceof C0APacketAnimation) {
            clickSwing = packet;
            event.setCancelled(true);
            return;
        }
        if (swingArmed || clickSwing != null) {
            flushClickSwing();
        }
        if (!hitWaiting || sendingUses) {
            return;
        }
        if (waitsForHit(packet, !usesBehindHit.isEmpty())) {
            usesBehindHit.add(packet);
            event.setCancelled(true);
        } else if (packet instanceof C08PacketPlayerBlockPlacement || packet instanceof C07PacketPlayerDigging) {
            sendUsesBehindHit();
        }
    }

    static void flushClickSwing() {
        swingArmed = false;
        Packet<?> swing = clickSwing;
        clickSwing = null;
        if (swing != null && mc.getNetHandler() != null) {
            resendingSwing = true;
            try {
                atlas.util.PacketUtil.sendPacket(swing);
            } finally {
                resendingSwing = false;
            }
        }
    }

    static void dropClickSwing() {
        swingArmed = false;
        clickSwing = null;
    }

    private static final java.util.ArrayDeque<Packet<?>> usesBehindHit = new java.util.ArrayDeque<Packet<?>>();
    private static boolean hitWaiting;
    private static boolean sendingUses;

    static boolean waitsForHit(Packet<?> packet, boolean behind) {
        if (packet instanceof C08PacketPlayerBlockPlacement) {
            return ((C08PacketPlayerBlockPlacement) packet).getPlacedBlockDirection() == 255;
        }
        if (!behind) {
            return false;
        }
        return packet instanceof C09PacketHeldItemChange || packet instanceof C07PacketPlayerDigging
                && ((C07PacketPlayerDigging) packet).getStatus() == C07PacketPlayerDigging.Action.RELEASE_USE_ITEM;
    }

    static void sendUsesBehindHit() {
        hitWaiting = false;
        if (usesBehindHit.isEmpty()) {
            return;
        }
        sendingUses = true;
        try {
            Packet<?> packet;
            while ((packet = usesBehindHit.poll()) != null) {
                if (mc.getNetHandler() != null) {
                    atlas.util.PacketUtil.sendPacket(packet);
                }
            }
        } finally {
            sendingUses = false;
        }
    }

    @EventTarget(whenDisabled = true)
    public void onWorld(LoadWorldEvent event) {
        dropClickSwing();
        usesBehindHit.clear();
        hitWaiting = false;
        this.log.total();
        this.forget();
        RawTrack.clear();
    }

    @EventTarget
    public void onRender(Render3DEvent event) {
        long age = System.currentTimeMillis() - this.arrowAt;
        if (!this.isEnabled() || !this.showDirection.getValue() || this.arrowTarget == null || this.arrowTarget.isDead
                || age > ARROW_MS) {
            this.arrowTarget = null;
            return;
        }
        PushArrow.draw(this.arrowTarget, this.arrowYaw, 1.0F - (float) age / ARROW_MS, event.getPartialTicks());
    }

    private static final class FlickLog {
        private static final File DIR = new File("./config/Atlas/");

        private static final long WATCH_MS = 2400L;
        private final SimpleDateFormat stamp = new SimpleDateFormat("HH:mm:ss.SSS");
        private File file;

        private EntityLivingBase target;
        private int sentAt;
        private int hurtAt;
        private long hurtMs;
        private String head = "";
        private float meant;
        private boolean toDrop;
        private boolean turned;

        private int landedAt = -1000;
        private int strafed;

        private int hits;
        private int landed;
        private int turns;
        private int turnsLanded;
        private int drops;
        private int fell;

        private boolean nearer;
        private int nears;
        private int nearsFell;
        private int judged;
        private double missedBy;

        final TurnTrust trust = new TurnTrust();

        void drop() {
            this.target = null;
        }

        void lined() {
            this.strafed++;
        }

        void stopped(EntityLivingBase to, String how) {
            this.write(this.place(to) + " | " + how + " | stopped by another module, not sent");
        }

        private String place(EntityLivingBase to) {
            return String.format("%s %.1fm (server %.1f)", to.getName(), reach(to, to.posX, to.posY, to.posZ),
                    reach(to, to.serverPosX / 32.0, to.serverPosY / 32.0, to.serverPosZ / 32.0));
        }

        void sent(EntityLivingBase to, int tick, float meant, double edge, boolean toDrop, boolean turned, String how) {
            if (this.target != null && this.hurtAt >= 0) {
                this.judge();
            }
            this.target = to;
            this.sentAt = tick;
            this.hurtAt = -1;
            this.meant = meant;
            this.toDrop = toDrop;
            this.nearer = !Double.isNaN(edge);
            this.turned = turned;
            this.head = this.place(to) + " | " + (toDrop ? "drop" : this.nearer ? String.format("drop %.1fm away", edge) : "no drop") + " | " + how
                    + String.format(" | sent along %.0f", meant)
                    + (tick - this.landedAt <= 40 ? " | " + (tick - this.landedAt) + "t after one that landed" : "")
                    + (this.strafed > 0 ? " | lined up for " + this.strafed + "t" : "");
            this.strafed = 0;
            this.hits++;
            this.turns += turned ? 1 : 0;
            RawTrack.watch(to.getEntityId());
        }

        void hurt(EntityLivingBase who, int tick, int sent) {
            if (who == this.target && this.hurtAt < 0 && sent == this.sentAt) {
                this.hurtAt = tick;
                this.hurtMs = System.currentTimeMillis();
                this.landed++;
                this.landedAt = sent;
                this.drops += this.toDrop ? 1 : 0;
                this.nears += this.nearer ? 1 : 0;
                this.turnsLanded += this.turned ? 1 : 0;
                this.answered(true);
            }
        }

        void tick(int tick, int delay) {
            if (this.target == null) {
                return;
            }
            if (this.hurtAt < 0) {
                if (tick - this.sentAt > delay + HitWindow.LATE + 2) {
                    this.write(this.head + " | no hurt came back");
                    this.answered(false);
                    this.target = null;
                    RawTrack.stop();
                }
            } else if (System.currentTimeMillis() - this.hurtMs >= WATCH_MS) {
                this.judge();
            }
        }

        private void answered(boolean counted) {
            boolean before = this.trust.dropped();
            this.trust.hit(this.turned, counted);
            if (this.trust.dropped() != before) {
                this.write((before ? "turning again: " : "no more turns here: ") + this.trust);
            }
        }

        private void judge() {
            PushResult result = PushResult.of(RawTrack.path(), this.hurtMs);
            String went = "no push seen";
            if (result.pushed) {
                float off = MathHelper.wrapAngleTo180_float(result.yaw - this.meant);
                went = String.format("went %.0f, %.0f off (%.1f blocks)", result.yaw, off, result.far);
                this.judged++;
                this.missedBy += Math.abs(off);
            }
            this.fell += this.toDrop && result.fell ? 1 : 0;
            this.nearsFell += this.nearer && result.fell ? 1 : 0;
            this.write(this.head + " | hurt after " + (this.hurtAt - this.sentAt) + "t | " + went + (result.fell ? " | FELL" : ""));
            this.target = null;
            RawTrack.stop();
        }

        void total() {
            if (this.target != null && this.hurtAt >= 0) {
                this.judge();
            }
            if (this.hits > 0) {
                this.write(String.format("TOTAL near a drop or turned: %d hits, %d landed (turned %d, landed %d) | for a drop %d, fell %d | nearer to one %d, fell %d | %d seen to go, %.0f degrees from where they should | knockback follows %s",
                        this.hits, this.landed, this.turns, this.turnsLanded, this.drops, this.fell, this.nears, this.nearsFell, this.judged,
                        this.judged == 0 ? 0.0 : this.missedBy / this.judged, RawTrack.KNOCKBACK.source()));
            }
            this.hits = 0;
            this.landed = 0;
            this.turns = 0;
            this.turnsLanded = 0;
            this.drops = 0;
            this.fell = 0;
            this.nears = 0;
            this.nearsFell = 0;
            this.judged = 0;
            this.missedBy = 0.0;
        }

        private void write(String line) {
            if (!Logs.writing()) {
                return;
            }
            if (this.file == null) {
                this.file = new File(DIR, "flick-" + new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date()) + ".txt");
            }
            AsyncLog.append(this.file, this.stamp.format(new Date()) + "  " + line);
        }
    }
}
