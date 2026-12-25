package atlas.module.modules;

import atlas.Atlas;
import atlas.event.EventTarget;
import atlas.event.types.EventType;
import atlas.event.types.Priority;
import atlas.events.AttackEvent;
import atlas.events.LeftClickMouseEvent;
import atlas.events.LoadWorldEvent;
import atlas.events.TickEvent;
import atlas.hand.Body;
import atlas.hand.Finger;
import atlas.hand.Hand;
import atlas.hand.HandAim;
import atlas.hand.MyHand;
import atlas.management.Arbiter;
import atlas.management.HitTimer;
import atlas.management.RotationHelper;
import atlas.mixin.IAccessorMinecraft;
import atlas.mixin.IAccessorPlayerControllerMP;
import atlas.module.Module;
import atlas.property.properties.BooleanProperty;
import atlas.property.properties.FloatProperty;
import atlas.property.properties.IntProperty;
import atlas.property.properties.ModeProperty;
import atlas.util.AsyncLog;
import atlas.util.ItemUtil;
import atlas.util.KeyBindUtil;
import atlas.util.Ping;
import atlas.util.RotationUtil;
import atlas.util.TeamUtil;
import atlas.util.VanillaInput;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.EntityMob;
import net.minecraft.entity.monster.EntitySlime;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Random;

public class HumanAura extends Module {
    private static final Minecraft mc = Minecraft.getMinecraft();

    private static final int LOOK_PRIORITY = 1;

    static final int HAND_MINE = 0;
    static final int HAND_QUICK = 1;
    static final int CLICKS_STEADY = 0;
    static final int CLICKS_TIMED = 1;
    private static final int MOVE_SILENT = 0;
    private static final int MOVE_STRICT = 1;

    public final ModeProperty hand = new ModeProperty("hand", HAND_MINE, new String[]{"Mine", "Quick", "Average", "Fast"});
    public final BooleanProperty holdAttack = new BooleanProperty("hold-attack", true);
    public final BooleanProperty weaponsOnly = new BooleanProperty("weapons-only", true);
    public final FloatProperty aimRange = new FloatProperty("aim-range", 5.5F, 3.0F, 6.0F);
    public final IntProperty fov = new IntProperty("fov", 240, 30, 360);
    public final ModeProperty sort = new ModeProperty("sort-by", 0, new String[]{"Crosshair", "Distance", "Health"});
    public final BooleanProperty players = new BooleanProperty("players", true);
    public final BooleanProperty mobs = new BooleanProperty("mobs", false);
    public final BooleanProperty teams = new BooleanProperty("teams", true);
    public final BooleanProperty botCheck = new BooleanProperty("bot-check", true);

    public final ModeProperty clicks = new ModeProperty("click-style", CLICKS_STEADY, new String[]{"Steady", "Timed"});

    public final IntProperty spareTicks = new IntProperty("spare-ticks", 1, 0, 3, () -> this.clicks.getValue() == CLICKS_TIMED);
    public final BooleanProperty secondTry = new BooleanProperty("second-try", true, () -> this.clicks.getValue() == CLICKS_TIMED);

    public final BooleanProperty critTopUp = new BooleanProperty("crit-top-up", true, () -> this.clicks.getValue() == CLICKS_TIMED);
    public final IntProperty minCps = new IntProperty("min-cps", 11, 1, 20);
    public final IntProperty maxCps = new IntProperty("max-cps", 15, 1, 20);

    public final IntProperty misses = new IntProperty("miss-clicks", 60, 0, 100);
    public final ModeProperty moveFix = new ModeProperty("move-fix", MOVE_SILENT, new String[]{"Silent", "Strict", "Off"});

    private static final double REACH = 3.0;

    private static final double CLICKS_FROM = 3.8;

    private static final int CLICKED = 8;

    private static final int UNSEEN = 6;

    private static final int FIGHT = 60;

    private static final float FACED = 20.0F;
    private static final int RETURN_TICKS = 40;

    private final Random random = new Random();
    private final HandAim aim = new HandAim(Hand.quick(), this.random);
    private final Finger finger = new Finger(this.random);
    private final HitWindow window = new HitWindow();
    private final SecondTry again = new SecondTry();
    private final HurtDelay hurtDelay = new HurtDelay();

    private int firstSent = -1;
    private final HitLog log = new HitLog();

    private int tick;
    private EntityLivingBase target;
    private int seenAt;
    private int lastHurt;
    private int clickedAt = -1000;
    private int foughtAt = -1000;

    private int returningSince = -1;

    private float[] look;
    private boolean pressed;

    private boolean first;

    private boolean plainHit;

    private boolean mining;

    public HumanAura() {
        super("HumanAura", false, false, "Attacks with a look that is turned as a hand turns a mouse");
    }

    public EntityLivingBase getTarget() {
        return this.isEnabled() ? this.target : null;
    }

    public float attackReach() {
        return (float) REACH;
    }

    @Override
    public String[] getSuffix() {
        if (this.hand.getValue() == HAND_MINE && MyHand.get() == null) {
            return new String[]{MyHand.working() ? "Learning" : "Quick"};
        }
        return new String[]{this.hand.getModeString()};
    }

    @Override
    public void onEnabled() {
        this.drop();
        this.hurtDelay.clear();
        this.aim.reset();
        this.returningSince = -1;
        this.look = null;
    }

    @Override
    public void onDisabled() {
        this.log.total();
        this.drop();
        this.aim.reset();
        if (this.look != null) {
            RotationHelper.handBack();
        }
        this.look = null;
        this.returningSince = -1;
    }

    private void drop() {
        this.target = null;
        this.window.clear();
        this.again.clear();
        this.firstSent = -1;
        this.plainHit = false;
        this.log.drop();
    }

    @EventTarget(whenDisabled = true)
    public void onWorld(LoadWorldEvent event) {
        if (this.isEnabled()) {
            this.log.total();
        }
        this.drop();
        this.aim.reset();
        this.look = null;
        this.returningSince = -1;
        this.clickedAt = -1000;
        this.foughtAt = -1000;
    }

    private Hand chosenHand() {
        Hand mine = null;
        if (this.hand.getValue() == HAND_MINE) {
            MyHand.load();
            mine = MyHand.get();
        }
        return mine != null ? mine : this.hand.getValue() == 2 ? Hand.average() : this.hand.getValue() == 3 ? Hand.fast() : Hand.quick();
    }

    @EventTarget(Priority.HIGH)
    public void onTick(TickEvent event) {
        if (!this.isEnabled() || event.getType() != EventType.PRE || mc.thePlayer == null || mc.theWorld == null) {
            return;
        }
        this.tick++;
        this.pressed = false;
        this.first = false;
        float[] before = this.look;
        this.look = null;
        if (this.standsAside()) {
            if (before != null) {
                RotationHelper.handBack();
            }
            this.drop();
            this.aim.reset();
            this.returningSince = -1;
            return;
        }
        this.aim.setHand(this.chosenHand());
        EntityLivingBase chosen = this.mayFight() ? this.choose() : null;
        if (chosen != this.target) {
            this.drop();
            if (chosen != null) {
                this.lastHurt = chosen.hurtTime;
                this.window.seed(this.tick, chosen.hurtTime, this.delay());
                this.finger.start(this.minCps.getValue(), this.maxCps.getValue());
            } else if (before != null) {
                this.returningSince = this.tick;
            }
            this.target = chosen;
        }
        float yaw = RotationHelper.serverYaw();
        float pitch = RotationHelper.serverPitch();
        double count = RotationUtil.gcd();
        float[] wanted;
        if (chosen != null) {
            this.returningSince = -1;
            this.followHits(chosen);
            Vec3 eyes = mc.thePlayer.getPositionEyes(1.0F);
            wanted = this.aim.tick(chosen.getEntityId(), body(chosen), eyes.xCoord, eyes.yCoord, eyes.zCoord, yaw, pitch, count);
            if (before == null && !this.aim.noticed()) {
                return;
            }
        } else if (this.returningSince >= 0) {
            float cameraYaw = mc.thePlayer.rotationYaw;
            float cameraPitch = mc.thePlayer.rotationPitch;
            if (this.tick - this.returningSince > RETURN_TICKS
                    || Math.abs(MathHelper.wrapAngleTo180_float(cameraYaw - yaw)) < 1.5F && Math.abs(cameraPitch - pitch) < 1.5F) {
                this.returningSince = -1;
                this.aim.reset();
                return;
            }
            wanted = this.aim.tickTo(cameraYaw, cameraPitch, yaw, pitch, count);
        } else {
            return;
        }
        int move = this.moveFix.getValue() == MOVE_SILENT ? RotationHelper.MOVE_FIX
                : this.moveFix.getValue() == MOVE_STRICT ? RotationHelper.MOVE_LOOK : RotationHelper.MOVE_CAMERA;

        float[] sent = RotationHelper.request(this, wanted[0], wanted[1], LOOK_PRIORITY, move, false, RotationHelper.NO_LIMIT, 360.0F);
        if (sent != null) {
            this.aim.sent(sent[0], sent[1]);
        }
        this.look = sent;
    }

    private static Body body(EntityLivingBase e) {
        double border = e.getCollisionBorderSize();
        return new Body(e.posX, e.posY - border, e.posZ, e.width / 2.0 + border, e.height + 2.0 * border);
    }

    private boolean standsAside() {
        if (Arbiter.catching()) {
            Arbiter.yielded(this.getName());
            return true;
        }
        if (on(Scaffold.class) || on(KillAura.class) || on(NoiseAura.class)) {
            return true;
        }
        BedNuker nuker = (BedNuker) Atlas.moduleManager.modules.get(BedNuker.class);
        if (nuker != null && nuker.isEnabled() && nuker.isReady()) {
            return true;
        }
        AutoHeal heal = (AutoHeal) Atlas.moduleManager.modules.get(AutoHeal.class);
        return heal != null && heal.isEnabled() && heal.isSwitching();
    }

    private static boolean on(Class<? extends Module> type) {
        Module module = Atlas.moduleManager.modules.get(type);
        return module != null && module.isEnabled();
    }

    private boolean mayFight() {
        if (mc.currentScreen != null || mc.thePlayer.isDead || mc.thePlayer.isSpectator()) {
            return false;
        }
        if (this.weaponsOnly.getValue() && !ItemUtil.isHoldingSword() && !ItemUtil.isHoldingTool()) {
            return false;
        }
        if (mc.thePlayer.isUsingItem() && !ItemUtil.isHoldingSword()) {
            return false;
        }
        this.mining = this.tick - this.foughtAt > FIGHT && ((IAccessorPlayerControllerMP) mc.playerController).getIsHittingBlock();
        return !this.holdAttack.getValue() || KeyBindUtil.isKeyDown(mc.gameSettings.keyBindAttack.getKeyCode())
                || this.tick - this.clickedAt <= CLICKED;
    }

    private EntityLivingBase choose() {
        EntityLivingBase best = null;
        double bestScore = Double.MAX_VALUE;
        for (Entity entity : mc.theWorld.loadedEntityList) {
            if (!(entity instanceof EntityLivingBase) || !this.enemy((EntityLivingBase) entity)) {
                continue;
            }
            EntityLivingBase e = (EntityLivingBase) entity;
            boolean mine = e == this.target;
            double far = distance(e);
            if (far > this.aimRange.getValue() + (mine ? 0.7 : 0.0)) {
                continue;
            }
            boolean seen = mc.thePlayer.canEntityBeSeen(e);
            if (mine && seen) {
                this.seenAt = this.tick;
            }
            if (!seen && !(mine && this.tick - this.seenAt <= UNSEEN)) {
                continue;
            }
            float off = off(e);
            if (off > this.fov.getValue() / 2.0F && !mine || this.mining && (far > REACH || off > FACED)) {
                continue;
            }
            if (mine && far <= REACH + 0.5) {
                return e;
            }
            double score = this.sort.getValue() == 1 ? far : this.sort.getValue() == 2 ? e.getHealth() + far * 0.1 : off + far * 3.0;

            score *= mine ? 0.7 : 1.0;
            if (score < bestScore) {
                bestScore = score;
                best = e;
            }
        }
        if (best != null && best != this.target) {
            this.seenAt = this.tick;
        }
        return best;
    }

    private boolean enemy(EntityLivingBase e) {
        if (e == mc.thePlayer || e == mc.thePlayer.ridingEntity || e.isDead || e.deathTime > 0 || e.getHealth() <= 0.0F) {
            return false;
        }
        if (e instanceof EntityPlayer) {
            EntityPlayer player = (EntityPlayer) e;
            return this.players.getValue() && !TeamUtil.isFriend(player) && !(this.teams.getValue() && TeamUtil.isSameTeam(player))
                    && !(this.botCheck.getValue() && TeamUtil.isBot(player));
        }
        return this.mobs.getValue() && (e instanceof EntityMob || e instanceof EntitySlime);
    }

    private static double distance(EntityLivingBase e) {
        return RotationUtil.distanceToBox(e, mc.thePlayer.getPositionEyes(1.0F));
    }

    private static float off(EntityLivingBase e) {
        Vec3 eyes = mc.thePlayer.getPositionEyes(1.0F);
        double dx = e.posX - eyes.xCoord;
        double dy = e.posY + e.height * 0.6 - eyes.yCoord;
        double dz = e.posZ - eyes.zCoord;
        float yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90.0F;
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
        return (float) Math.hypot(MathHelper.wrapAngleTo180_float(yaw - mc.thePlayer.rotationYaw), pitch - mc.thePlayer.rotationPitch);
    }

    private int delay() {
        return this.hurtDelay.ticks(roundTrip());
    }

    private static int roundTrip() {
        HitTimer timer = HitTimer.get();
        if (timer != null && timer.measured() > 0L) {
            return (int) Math.ceil(timer.measured() / 50.0);
        }
        int ping = Ping.own();
        return ping < 0 ? 4 : (int) Math.ceil((ping + 50) / 50.0);
    }

    private void followHits(EntityLivingBase e) {
        int delay = this.delay();
        this.window.tick(this.tick, delay);
        if (e.hurtTime > this.lastHurt) {
            int took = this.tick - this.firstSent;
            if (this.firstSent >= 0 && took >= 1 && took <= roundTrip() + HitWindow.LATE + SecondTry.WITHIN) {
                this.hurtDelay.add(took);
                delay = this.delay();
            }
            this.firstSent = -1;
            int sent = this.window.hurt(this.tick, delay);
            this.log.hurt(this.tick, sent);
            this.again.clear();
        }
        this.lastHurt = e.hurtTime;
        this.log.tick(this.tick, delay);
    }

    @EventTarget(Priority.LOWEST)
    public void onClicks(TickEvent event) {
        if (!this.isEnabled() || event.getType() != EventType.PRE || this.look == null || mc.thePlayer == null
                || RotationHelper.askedByOther(this, LOOK_PRIORITY)) {
            return;
        }
        MovingObjectPosition over = VanillaInput.pick(this.look[0], this.look[1]);

        VanillaInput.fighting(over);
        if (this.target == null) {
            return;
        }
        double far = distance(this.target);
        if (far > CLICKS_FROM) {
            return;
        }
        this.foughtAt = this.tick;
        boolean on = lands(over);
        boolean due = this.window.until(this.tick) + this.spare() <= 0;
        if (far <= REACH) {
            this.log.aimed(on, due);
        }
        if (mc.thePlayer.isUsingItem() || !this.finger.ready(this.tick)) {
            return;
        }

        ((IAccessorMinecraft) mc).setLeftClickCounter(0);
        if (on) {
            HitSelect select = (HitSelect) Atlas.moduleManager.modules.get(HitSelect.class);
            boolean asks = select != null && select.isEnabled();
            if (due || this.clicks.getValue() != CLICKS_TIMED) {
                if (!asks || !select.dropsAuraHit(this.target)) {
                    this.first = due;
                    this.press(over);
                }
            } else if (this.secondTry.getValue() && this.again.open(this.tick)) {
                if (asks) {
                    select.passForcedHit();
                }
                this.again.clear();
                this.press(over);
            } else if (this.critTopUp.getValue() && this.plainHit && critical()) {
                if (asks) {
                    select.passForcedHit();
                }
                this.plainHit = false;
                this.press(over);
            }
        } else if (over == null || over.entityHit == null) {
            if (this.random.nextInt(100) < this.misses.getValue()) {
                this.press(new MovingObjectPosition(MovingObjectPosition.MovingObjectType.MISS,
                        over == null ? mc.thePlayer.getPositionEyes(1.0F) : over.hitVec, null, null));
            } else {
                this.finger.pressed(this.tick);
            }
        }
    }

    private static boolean critical() {
        return mc.thePlayer.fallDistance > 0.0F && !mc.thePlayer.onGround && !mc.thePlayer.isOnLadder() && !mc.thePlayer.isInWater()
                && !mc.thePlayer.isPotionActive(net.minecraft.potion.Potion.blindness) && mc.thePlayer.ridingEntity == null;
    }

    private int spare() {
        return this.clicks.getValue() != CLICKS_TIMED || on(Hitflick.class) ? 0 : this.spareTicks.getValue();
    }

    private void press(MovingObjectPosition over) {
        this.pressed = true;
        this.finger.pressed(this.tick);
        VanillaInput.pressAttack(over);
    }

    private boolean lands(MovingObjectPosition over) {
        return over != null && over.typeOfHit == MovingObjectPosition.MovingObjectType.ENTITY && over.entityHit == this.target;
    }

    @EventTarget(Priority.HIGHEST)
    public void onLeftClick(LeftClickMouseEvent event) {
        if (!this.isEnabled() || VanillaInput.ownClick()) {
            return;
        }
        this.clickedAt = this.tick;
        if (this.target != null && this.look != null && VanillaInput.isFighting()) {
            event.setCancelled(true);
        }
    }

    @EventTarget(Priority.LOWEST)
    public void onAttack(AttackEvent event) {
        if (!this.isEnabled() || event.isCancelled() || this.target == null || event.getTarget() != this.target) {
            return;
        }
        this.log.sent(this.target, this.tick, this.pressed);
        if (this.first) {
            this.again.first(this.tick);
            this.firstSent = this.tick;
            this.plainHit = !critical();
        }
        this.window.sent(this.tick);
    }

    private final class HitLog {
        private final SimpleDateFormat stamp = new SimpleDateFormat("HH:mm:ss.SSS", Locale.ROOT);
        private File file;
        private String open;
        private int sentAt;
        private int landedAt = -1000;

        private int waited;
        private int hits;
        private int landed;

        private int bySecond;
        private int reachTicks;
        private int onTicks;
        private int waits;

        void drop() {
            this.open = null;
            this.waited = 0;
        }

        void aimed(boolean on, boolean due) {
            this.reachTicks++;
            this.onTicks += on ? 1 : 0;
            this.waited += due && !on ? 1 : 0;
        }

        void sent(EntityLivingBase to, int tick, boolean ours) {
            if (this.open != null) {
                return;
            }
            this.open = String.format(Locale.ROOT, "%s %.2fm | %s | look off for %dt when due | %s", to.getName(), distance(to),
                    ours ? "ours" : "another's click", this.waited,
                    tick - this.landedAt <= 60 ? tick - this.landedAt + "t after one that landed" : "first");
            this.sentAt = tick;
            this.hits++;
            this.waits += this.waited;
            this.waited = 0;
        }

        void hurt(int tick, int sent) {
            if (sent >= 0) {
                this.landedAt = sent;
            }
            if (this.open != null) {
                boolean answered = sent >= 0;
                boolean second = answered && sent > this.sentAt;
                this.landed += answered ? 1 : 0;
                this.bySecond += second ? 1 : 0;
                this.write(this.open + (answered ? " | hurt after " + (tick - sent) + "t" + (second ? ", by the second try" : "")
                        : " | hurt by another's hit"));
                this.open = null;
            }
        }

        void tick(int tick, int delay) {
            if (this.open != null && tick - this.sentAt > delay + HitWindow.LATE + 2) {
                this.write(this.open + " | no hurt came back");
                this.open = null;
            }
        }

        void total() {
            if (this.hits > 0) {
                this.write(String.format(Locale.ROOT,
                        "TOTAL hand %s: %d hits, %d landed (%d by the second try) | in reach %d ticks, look on the target %.0f%% | %.1f ticks a hit waited for the look",
                        HumanAura.this.getSuffix()[0], this.hits, this.landed, this.bySecond, this.reachTicks,
                        this.reachTicks == 0 ? 0.0 : 100.0 * this.onTicks / this.reachTicks, this.waits / (double) this.hits));
            }
            this.hits = 0;
            this.landed = 0;
            this.bySecond = 0;
            this.reachTicks = 0;
            this.onTicks = 0;
            this.waits = 0;
            this.drop();
        }

        private void write(String line) {
            if (!Logs.writing()) {
                return;
            }
            if (this.file == null) {
                this.file = new File("./config/Atlas/", "aura-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(new Date())
                        + ".txt");
            }
            AsyncLog.append(this.file, this.stamp.format(new Date()) + "  " + line);
        }
    }
}
