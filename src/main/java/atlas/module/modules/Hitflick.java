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
import atlas.management.RotationHelper;
import atlas.mixin.IAccessorEntityPlayerSP;
import atlas.module.Module;
import atlas.property.properties.BooleanProperty;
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

    public final ModeProperty openGround = new ModeProperty("open-ground", 0, new String[]{"Side", "Nothing"},
            () -> this.pushTo.getValue() == DROP);

    public final IntProperty pushAngle = new IntProperty("push-angle", 45, 10, 80,
            () -> this.pushTo.getValue() == LEFT || this.pushTo.getValue() == RIGHT
                    || this.pushTo.getValue() == DROP && this.openGround.getValue() == 0);
    public final BooleanProperty sprintTap = new BooleanProperty("sprint-tap", true);

    public final BooleanProperty keepHitbox = new BooleanProperty("Keep-hitbox", false);

    public final BooleanProperty hideTurn = new BooleanProperty("hide-turn", false);
    public final BooleanProperty showDirection = new BooleanProperty("show-direction", true);

    private static final int EARLY = 2;

    private static final int FORGET_TICKS = 60;
    private static final long ARROW_MS = 600L;

    private enum State { IDLE, TURNING, TURNED, BACK }

    private State state = State.IDLE;
    private int tick;
    private EntityLivingBase held;
    private int sendAt;
    private boolean sendingHit;
    private FlickPlan.Choice choice;

    private boolean turnedNow;
    private boolean hiding;

    private EntityLivingBase fought;
    private int lastHurt;
    private int lastHitTick = -1000;
    private final HitWindow window = new HitWindow();

    private volatile boolean sprintSpent;
    private int tappedAt = -1000;
    private int side = 1;
    private int sideAt = -1000;

    private EntityLivingBase arrowTarget;
    private float arrowYaw;
    private long arrowAt;

    private final FlickLog log = new FlickLog();

    public Hitflick() {
        super("Hitflick", false, true, "Pushes the target sideways or off an edge: looks that way before the hit");
    }

    @Override
    public String[] getSuffix() {
        return new String[]{this.pushTo.getModeString()};
    }

    @Override
    public void onEnabled() {
        this.forget();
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

    public static boolean holdsHit(Entity target) {
        Hitflick flick = Atlas.moduleManager == null ? null : (Hitflick) Atlas.moduleManager.modules.get(Hitflick.class);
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
        if (this.state != State.IDLE || standsAside()) {
            return false;
        }
        EntityLivingBase living = (EntityLivingBase) target;
        this.follow(living);
        int until = this.window.until(this.tick);
        if (until > EARLY || !this.steers()) {
            return false;
        }
        FlickPlan.Choice wanted = this.plan(living);
        if (wanted == null || !this.safeStep(wanted.yaw)) {
            return false;
        }
        this.held = living;
        this.choice = wanted;

        this.sendAt = this.tick + (until < -1 ? 1 : Math.max(1, until + 1));
        this.state = State.TURNING;
        return true;
    }

    private boolean steers() {
        if (EnchantmentHelper.getKnockbackModifier(mc.thePlayer) > 0) {
            return true;
        }
        return mc.thePlayer.isSprinting() && ((IAccessorEntityPlayerSP) mc.thePlayer).getServerSprintState()
                && !this.sprintSpent;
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
        this.follow((EntityLivingBase) event.getTarget());
        if (this.window.until(this.tick) <= 0) {
            this.sprintSpent = true;
        }
        this.window.sent(this.tick);
        this.lastHitTick = this.tick;
    }

    private FlickPlan.Choice plan(EntityLivingBase target) {
        double px = mc.thePlayer.posX;
        double pz = mc.thePlayer.posZ;

        double[] at = where(target);
        float straight = FlickPlan.straight(px, pz, at[0], at[2]);
        switch (this.pushTo.getValue()) {
            case LEFT:
                return FlickPlan.toward(straight, -this.pushAngle.getValue());
            case RIGHT:
                return FlickPlan.toward(straight, this.pushAngle.getValue());
            case PULL:
                return FlickPlan.pull(straight);
            default:
                break;
        }
        FlickPlan.Choice drop = FlickPlan.drop(ground(mc.theWorld), px, pz, at[0], at[1], at[2], at[3], at[4],
                target.width / 2.0);
        if (drop != null) {
            return drop.push == 0.0 ? null : drop;
        }
        return this.openGround.getValue() == 0
                ? FlickPlan.toward(straight, this.side() * this.pushAngle.getValue()) : null;
    }

    private int side() {
        boolean left = mc.gameSettings.keyBindLeft.isKeyDown();
        if (left != mc.gameSettings.keyBindRight.isKeyDown()) {
            this.side = left ? -1 : 1;
        } else if (this.tick - this.sideAt > FORGET_TICKS) {
            this.side = Math.random() < 0.5 ? -1 : 1;
        }
        this.sideAt = this.tick;
        return this.side;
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

    private static FlickPlan.Ground ground(final World world) {
        return (x, y, z) -> {
            BlockPos pos = new BlockPos(x, y, z);
            return !world.isBlockLoaded(pos) || world.getBlockState(pos).getBlock().getMaterial().blocksMovement();
        };
    }

    private boolean safeStep(float yaw) {
        if (!mc.thePlayer.onGround) {
            return true;
        }
        double radians = Math.toRadians(yaw);
        double x = mc.thePlayer.posX + 2.0 * mc.thePlayer.motionX - Math.sin(radians) * 0.35;
        double z = mc.thePlayer.posZ + 2.0 * mc.thePlayer.motionZ + Math.cos(radians) * 0.35;
        return !FlickPlan.deep(ground(mc.theWorld), x, mc.thePlayer.posY, z, 0.25);
    }

    @EventTarget(Priority.HIGHEST)
    public void onGameTick(TickEvent event) {
        if (event.getType() != EventType.PRE) {
            return;
        }
        this.tick++;
        this.turnedNow = false;
        this.showTurn();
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
        this.sendingHit = true;
        try {
            if (turned) {
                this.log.sent(target, this.tick, this.choice, mc.thePlayer, this.hideTurn.getValue());
                this.arrowTarget = target;
                this.arrowYaw = FlickPlan.straight(mc.thePlayer.posX, mc.thePlayer.posZ, target.posX, target.posZ)
                        + (float) this.choice.push;
                this.arrowAt = System.currentTimeMillis();
            }

            mc.thePlayer.swingItem();
            mc.playerController.attackEntity(mc.thePlayer, target);
        } finally {
            this.sendingHit = false;
            sendUsesBehindHit();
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

    @EventTarget(Priority.LOWEST)
    public void onUpdate(UpdateEvent event) {
        if (!this.isEnabled() || event.getType() != EventType.PRE || mc.thePlayer == null) {
            return;
        }
        if (this.state == State.TURNING && this.tick >= this.sendAt - 1) {
            if (this.held == null || this.held.isDead || standsAside()) {
                return;
            }
            FlickPlan.Choice now = this.plan(this.held);
            if (now != null) {
                this.choice = now;
            }
            float[] wanted = humanTurn(this.choice.yaw, RotationHelper.serverPitch());
            float yaw = this.keepHitbox.getValue() ? clampToHitbox(this.held, wanted[0], wanted[1]) : wanted[0];

            if (RotationHelper.request(this, yaw, wanted[1], LOOK_PRIORITY, RotationHelper.MOVE_LOOK, false,
                    RotationHelper.NO_LIMIT, RotationHelper.NO_LIMIT) != null) {
                this.state = State.TURNED;
                this.turnedNow = true;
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
        int until = this.window.until(this.tick);
        if (this.sprintTap.getValue() && this.sprintSpent && this.state == State.IDLE && this.fought != null
                && this.tick - this.lastHitTick <= HitWindow.IMMUNE && until >= 2 && until <= 5
                && this.tick - this.tappedAt > 4 && mc.thePlayer.isSprinting()
                && mc.thePlayer.movementInput.moveForward > 0.0F && !standsAside() && sprintComesBack()
                && EnchantmentHelper.getKnockbackModifier(mc.thePlayer) <= 0) {
            this.tappedAt = this.tick;
            mc.thePlayer.movementInput.moveForward = 0.0F;
        }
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
        if (!event.isCancelled() && this.isEnabled()) {
            flushClickSwing();
            swingArmed = true;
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
            this.hiding = Atlas.blinkManager.setBlinkState(true, BlinkModules.HITFLICK);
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

        private static final int WATCH_TICKS = 7;
        private final SimpleDateFormat stamp = new SimpleDateFormat("HH:mm:ss.SSS");
        private File file;

        private EntityLivingBase target;
        private int sentAt;
        private int hurtAt;
        private double push;
        private int toDrop;
        private float straight;
        private double distance;
        private boolean hidden;
        private double fromX;
        private double fromZ;

        private int turned;
        private int landed;
        private int judged;
        private double wantedSum;
        private double movedSum;

        void drop() {
            this.target = null;
        }

        void sent(EntityLivingBase to, int tick, FlickPlan.Choice choice, Entity from, boolean hidden) {
            this.hidden = hidden;
            this.target = to;
            this.sentAt = tick;
            this.hurtAt = -1;
            this.push = choice.push;
            this.toDrop = choice.ticks;
            this.straight = FlickPlan.straight(from.posX, from.posZ, to.posX, to.posZ);
            this.distance = from.getDistanceToEntity(to);
            this.turned++;
        }

        void hurt(EntityLivingBase who, int tick, int sent) {
            if (who == this.target && this.hurtAt < 0 && sent == this.sentAt) {
                this.hurtAt = tick;
                this.fromX = who.serverPosX / 32.0;
                this.fromZ = who.serverPosZ / 32.0;
                this.landed++;
            }
        }

        void tick(int tick, int delay) {
            if (this.target == null) {
                return;
            }
            String head = String.format("%s %.1fm | %s", this.target.getName(), this.distance,
                    (this.toDrop >= 0 ? "to a drop " + this.toDrop + "t away" : "sideways") + (this.hidden ? " | hidden" : ""));
            if (this.hurtAt < 0) {
                if (tick - this.sentAt > delay + HitWindow.LATE + 2) {
                    this.write(head + " | look turned " + Math.round(turnOf(this.push)) + " | no hurt came back");
                    this.target = null;
                }
                return;
            }
            if (tick - this.hurtAt < WATCH_TICKS) {
                return;
            }
            double dx = this.target.serverPosX / 32.0 - this.fromX;
            double dz = this.target.serverPosZ / 32.0 - this.fromZ;
            double far = Math.hypot(dx, dz);
            String went = "stayed where it was";
            if (far > 0.3) {
                double off = MathHelper.wrapAngleTo180_float(FlickPlan.straight(0.0, 0.0, dx, dz) - this.straight);
                went = String.format("went %.0f, %.1f blocks", off, far);
                this.judged++;

                this.wantedSum += Math.abs(this.push);
                this.movedSum += off * Math.signum(this.push);
            }
            this.write(String.format("%s | look turned %.0f | hurt after %dt | pushed %.0f off straight (right +) | %s", head,
                    turnOf(this.push), this.hurtAt - this.sentAt, this.push, went));
            this.target = null;
        }

        private static double turnOf(double push) {
            return Math.abs(push) > 170.0 ? 180.0 : FlickPlan.lookFor(push);
        }

        void total() {
            if (this.turned > 0) {
                this.write(String.format("TOTAL %d turned hits, %d landed | %d targets that moved: meant %.0f off straight, went %.0f",
                        this.turned, this.landed, this.judged, this.judged == 0 ? 0.0 : this.wantedSum / this.judged,
                        this.judged == 0 ? 0.0 : this.movedSum / this.judged));
            }
            this.turned = 0;
            this.landed = 0;
            this.judged = 0;
            this.wantedSum = 0.0;
            this.movedSum = 0.0;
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
