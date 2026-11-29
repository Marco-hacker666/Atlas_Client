package atlas.module.extra.aura;

import atlas.property.Property;
import atlas.property.PropertyGroup;
import atlas.property.properties.BooleanProperty;
import atlas.property.properties.FloatProperty;
import atlas.property.properties.ModeProperty;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

public final class UNoiseEngine implements PropertyGroup {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final String P = "u3-";

    private final BooleanSupplier visible;
    private final List<Property<?>> properties = new ArrayList<Property<?>>();

    private final ModeProperty pointSelection;
    private final NoiseSetting aimSpeed;
    private final NoiseSetting decelPre;
    private final NoiseSetting decelPost;
    private final NoiseSetting decelPostHighSpeed;
    private final FloatProperty highSpeed;
    private final NoiseSetting speedLargeRotation;
    private final NoiseSetting speedInitialRotation;
    private final FloatProperty largeRotation;
    private final FloatProperty resyncChanceAtGoal;
    private final Drawn resyncUpdateDelay;
    private final FloatProperty removeNoiseChance;
    private final Drawn removeNoiseRecalc;
    private final Drawn resyncDelay;
    private final MouseSim mouse;

    private final Drawn reactionTime;
    private final Drawn timeOffset;
    private final Drawn predictionFailTicks;
    private final Drawn lookahead;
    private final FloatProperty minInaccuracy;
    private final FloatProperty filterOffset;
    private final FloatProperty targetConstant;
    private final FloatProperty playerConstant;

    private final AimModes.Group horizontal;
    private final AimModes.Group horizontalPredicted;
    private final AimModes.Group vertical;
    private final AimModes.Group verticalPredicted;
    private final AimModes.Future future;
    private final AimModes.FutureInterval futureInterval;
    private final NoiseSetting horizontalOffset;
    private final NoiseSetting verticalOffset;
    private final BooleanProperty constantHorizontalBox;
    private final FloatProperty constantHorizontalSize;
    private final BooleanProperty constantBoxOutOfReach;
    private final FloatProperty constantBoxOutOfReachSize;
    private final BooleanProperty constantVerticalBox;
    private final FloatProperty constantVerticalSize;
    private final BooleanProperty constantVerticalOutOfReach;
    private final FloatProperty constantVerticalOutOfReachSize;
    public final BooleanProperty smartAim;

    private final Map<Integer, ArrayDeque<Vec3>> history = new HashMap<Integer, ArrayDeque<Vec3>>();
    private int historyTick = -1;

    private EntityLivingBase lastTarget;
    private int lastUpdateTick = -1;
    private double baseYaw;
    private double basePitch;
    private double actualYaw;
    private double actualPitch;
    private double largeRotationSpeed;
    private boolean resyncPending;
    private boolean resyncQueued;
    private int resyncCooldown;
    private boolean resyncAtGoal = true;
    private int resyncChanceTicks;
    private int noNoiseTicks;
    private double[] cachedGoal;
    private int remainingLookahead;
    private double lastOutputYaw;
    private double lastOutputPitch;

    private int baseSnapshotTick;
    private int reactionDelay;
    private int failTicks;
    private int lookaheadTicks;
    private int lookaheadEndTick;
    private boolean forceRecompute;

    private int futureDelayLeft;
    private double futurePitch;
    private int futureBoundsDelayLeft;
    private double[] futureBounds = {0.0, 0.0};

    private float lastSentYaw = Float.NaN;
    private float prevSentYaw = Float.NaN;
    private float lastSentPitch = Float.NaN;
    private float prevSentPitch = Float.NaN;

    public UNoiseEngine(BooleanSupplier visible) {
        this.visible = visible;
        BooleanSupplier v = visible;
        BooleanSupplier prediction = () -> v.getAsBoolean() && this.isPrediction();
        this.pointSelection = this.add(new ModeProperty(P + "point-selection", 1, new String[]{"PROVIDED", "PREDICTION"}, v));
        this.aimSpeed = this.add(NoiseSetting.interval(P + "aim-speed", 15.0F, 20.0F, 1.0F, 100.0F, true, v));
        this.decelPre = this.add(NoiseSetting.interval(P + "decel-pre", 1.0F, 1.0F, 0.5F, 2.0F, false, v));
        this.decelPost = this.add(NoiseSetting.interval(P + "decel-post", 1.0F, 1.0F, 0.5F, 8.0F, false, v));
        this.decelPostHighSpeed = this.add(NoiseSetting.interval(P + "decel-post-fast", 2.0F, 2.0F, 0.5F, 8.0F, false, v));
        this.highSpeed = this.add(new FloatProperty(P + "fast-degrees", 10.0F, 5.0F, 20.0F, v));
        this.speedLargeRotation = this.add(NoiseSetting.interval(P + "large-turn-speed", 30.0F, 40.0F, 1.0F, 100.0F, true, v));
        this.speedInitialRotation = this.add(NoiseSetting.interval(P + "first-turn-speed", 30.0F, 40.0F, 1.0F, 100.0F, true, v));
        this.largeRotation = this.add(new FloatProperty(P + "large-turn", 30.0F, 1.0F, 180.0F, v));
        this.resyncChanceAtGoal = this.add(new FloatProperty(P + "resync-at-goal", 0.0F, 0.0F, 100.0F, v));
        this.resyncUpdateDelay = this.add(new Drawn(P + "resync-recalc", 1.0F, 1.0F, 1.0F, 5.0F, v));
        this.removeNoiseChance = this.add(new FloatProperty(P + "no-noise-near-target", 0.0F, 0.0F, 100.0F, v));
        this.removeNoiseRecalc = this.add(new Drawn(P + "no-noise-recalc", 1.0F, 5.0F, 1.0F, 8.0F, v));
        this.resyncDelay = this.add(new Drawn(P + "resync-delay", 0.0F, 0.0F, 0.0F, 1000.0F, v));
        this.mouse = this.add(new MouseSim(P, v));

        this.reactionTime = this.add(new Drawn(P + "reaction", 3.0F, 5.0F, 0.0F, 8.0F, prediction));
        this.timeOffset = this.add(new Drawn(P + "time-offset", 0.0F, 0.0F, 0.0F, 3.0F, prediction));
        this.predictionFailTicks = this.add(new Drawn(P + "fail-ticks", 0.0F, 0.0F, -3.0F, 3.0F, prediction));
        this.lookahead = this.add(new Drawn(P + "lookahead", 0.0F, 0.0F, 0.0F, 3.0F, prediction));
        this.minInaccuracy = this.add(new FloatProperty(P + "filter-inaccuracy", 20.0F, 10.0F, 30.0F, prediction));
        this.filterOffset = this.add(new FloatProperty(P + "filter-offset", 1.0F, -2.0F, 2.0F, prediction));
        this.targetConstant = this.add(new FloatProperty(P + "target-constant", 0.0F, -3.0F, 3.0F, prediction));
        this.playerConstant = this.add(new FloatProperty(P + "player-constant", 0.0F, -3.0F, 3.0F, prediction));

        String h = P + "h-";
        String hp = P + "hp-";
        String vv = P + "v-";
        String vp = P + "vp-";
        this.horizontal = this.add(new AimModes.Group(new AimModes.BestVec(h, false, 100.0F, prediction),
                new AimModes.Mid(h, false, 0.0F, prediction), new AimModes.Esound(h, false, prediction),
                new AimModes.Circle(h, false, prediction)));
        this.horizontalPredicted = this.add(new AimModes.Group(new AimModes.BestVec(hp, false, 0.0F, prediction),
                new AimModes.Mid(hp, false, 0.0F, prediction), new AimModes.Circle(hp, false, prediction)));
        this.future = new AimModes.Future(vv, prediction);
        this.futureInterval = new AimModes.FutureInterval(vv, prediction);
        this.vertical = this.add(new AimModes.Group(new AimModes.BestVec(vv, true, 100.0F, prediction),
                new AimModes.Mid(vv, true, 0.0F, prediction), this.future, this.futureInterval,
                new AimModes.Esound(vv, true, prediction), new AimModes.Circle(vv, true, prediction)));
        this.verticalPredicted = this.add(new AimModes.Group(new AimModes.BestVec(vp, true, 0.0F, prediction),
                new AimModes.Mid(vp, true, 0.0F, prediction), new AimModes.Circle(vp, true, prediction)));
        this.horizontalOffset = this.add(NoiseSetting.variance(P + "h-offset", 0.0F, 0.0F, 20.0F, 50.0F, prediction));
        this.verticalOffset = this.add(NoiseSetting.variance(P + "v-offset", 0.0F, 0.0F, 20.0F, 50.0F, prediction));
        this.constantHorizontalBox = this.add(new BooleanProperty(P + "h-fixed-box", false, prediction));
        this.constantHorizontalSize = this.add(new FloatProperty(P + "h-fixed-box-size", 20.0F, 1.0F, 50.0F,
                () -> prediction.getAsBoolean() && this.constantHorizontalBox.getValue()));
        this.constantBoxOutOfReach = this.add(new BooleanProperty(P + "h-fixed-box-far", true, prediction));
        this.constantBoxOutOfReachSize = this.add(new FloatProperty(P + "h-fixed-box-far-size", 20.0F, 1.0F, 50.0F,
                () -> prediction.getAsBoolean() && this.constantBoxOutOfReach.getValue()));
        this.constantVerticalBox = this.add(new BooleanProperty(P + "v-fixed-box", false, prediction));
        this.constantVerticalSize = this.add(new FloatProperty(P + "v-fixed-box-size", 20.0F, 1.0F, 50.0F,
                () -> prediction.getAsBoolean() && this.constantVerticalBox.getValue()));
        this.constantVerticalOutOfReach = this.add(new BooleanProperty(P + "v-fixed-box-far", true, prediction));
        this.constantVerticalOutOfReachSize = this.add(new FloatProperty(P + "v-fixed-box-far-size", 20.0F, 1.0F, 50.0F,
                () -> prediction.getAsBoolean() && this.constantVerticalOutOfReach.getValue()));
        this.smartAim = this.add(new BooleanProperty(P + "avoid-blocks", true, v));

        this.mouse.onGoalReached = () -> {
            if (this.resyncAtGoal) {
                this.requestResync();
            }
            this.mouse.setAcceleration(this.aimSpeed.sample() * 20.0, false);
            this.mouse.clearCap();
            this.mouse.preDecel = this.decelPre.sample();
            this.mouse.postDecel = this.decelPost.sample();
            this.mouse.postHighSpeedDecel = this.decelPostHighSpeed.sample();
            this.mouse.highSpeedDeg = this.highSpeed.getValue();
            this.largeRotationSpeed = this.speedLargeRotation.sample() * 20.0;
            if (this.remainingLookahead > 0) {
                this.forceRecompute = true;
            }
            this.remainingLookahead = 0;
            this.cachedGoal = null;
        };
        this.mouse.onResync = this::requestResync;
    }

    private <T extends Property<?>> T add(T property) {
        this.properties.add(property);
        return property;
    }

    private <T extends PropertyGroup> T add(T group) {
        this.properties.addAll(group.properties());
        return group;
    }

    @Override
    public List<Property<?>> properties() {
        return this.properties;
    }

    private boolean isPrediction() {
        return this.pointSelection.getValue() == 1;
    }

    public void record() {
        EntityPlayerSP player = mc.thePlayer;
        if (player == null || mc.theWorld == null || player.ticksExisted == this.historyTick) {
            return;
        }
        this.historyTick = player.ticksExisted;
        this.push(player.getEntityId(), new Vec3(player.posX, player.posY, player.posZ));
        for (Entity e : mc.theWorld.loadedEntityList) {
            if (e instanceof EntityLivingBase && e != player && e.getDistanceSqToEntity(player) < 400.0) {
                this.push(e.getEntityId(), new Vec3(e.posX, e.posY, e.posZ));
            }
        }
        Iterator<Map.Entry<Integer, ArrayDeque<Vec3>>> it = this.history.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, ArrayDeque<Vec3>> e = it.next();
            Entity entity = mc.theWorld.getEntityByID(e.getKey());
            if (entity == null) {
                it.remove();
            }
        }
    }

    private void push(int id, Vec3 pos) {
        ArrayDeque<Vec3> list = this.history.get(id);
        if (list == null) {
            list = new ArrayDeque<Vec3>();
            this.history.put(id, list);
        }
        list.addFirst(pos);
        while (list.size() > 40) {
            list.removeLast();
        }
    }

    private Vec3 past(Entity e, int ticksAgo) {
        ArrayDeque<Vec3> list = this.history.get(e.getEntityId());
        if (list == null || list.isEmpty()) {
            return new Vec3(e.posX, e.posY, e.posZ);
        }
        int i = 0;
        Vec3 last = null;
        for (Vec3 v : list) {
            last = v;
            if (i++ >= ticksAgo) {
                return v;
            }
        }
        return last;
    }

    private List<Vec3> predict(Entity e, int from, int to) {
        int now = mc.thePlayer.ticksExisted;
        List<Vec3> out = new ArrayList<Vec3>();
        if (to <= from) {
            out.add(this.past(e, Math.max(0, now - to)));
            return out;
        }
        int known = Math.max(0, now - from);
        Vec3 base = this.past(e, known);
        Vec3 before = this.past(e, known + 1);
        double dx = base.xCoord - before.xCoord;
        double dy = base.yCoord - before.yCoord;
        double dz = base.zCoord - before.zCoord;
        for (int t = from + 1; t <= to; t++) {
            if (t <= now) {
                out.add(this.past(e, now - t));
            } else {
                int ahead = t - Math.max(from, now);
                Vec3 start = from >= now ? base : this.past(e, 0);
                out.add(start.addVector(dx * ahead, dy * ahead, dz * ahead));
            }
        }
        if (out.isEmpty()) {
            out.add(base);
        }
        return out;
    }

    private static Vec3 at(List<Vec3> list, int i) {
        return list.get(MathHelper.clamp_int(i, 0, list.size() - 1));
    }

    private Object[] predictions(EntityPlayerSP player, EntityLivingBase target) {
        int now = player.ticksExisted;
        if (now - this.baseSnapshotTick >= this.reactionDelay || this.lookaheadTicks > 0 && this.lookaheadEndTick <= now
                || this.forceRecompute) {
            this.baseSnapshotTick = now - this.timeOffset.nextInt();
            this.reactionDelay = this.reactionTime.nextInt();
            this.failTicks = this.predictionFailTicks.nextInt();
            this.lookaheadTicks = this.lookahead.nextInt();
            this.lookaheadEndTick = this.lookaheadTicks > 0 ? this.lookaheadTicks + now : 0;
            this.forceRecompute = false;
        }
        int end = this.lookaheadTicks > 0 ? this.lookaheadEndTick : now + this.failTicks;
        int targetEnd = end + Math.round(this.targetConstant.getValue());
        int playerEnd = end + Math.round(this.playerConstant.getValue());
        List<Vec3> targetPath = this.predict(target, this.baseSnapshotTick, targetEnd);
        List<Vec3> playerPath = this.predict(player, this.baseSnapshotTick, playerEnd);
        double eye = player.getEyeHeight();

        double predictedMid = Angles.lerp(Angles.yawRange(at(playerPath, playerPath.size() - 1).addVector(0.0, eye, 0.0),
                Angles.boxAt(target, at(targetPath, targetPath.size() - 1), false)), 0.5);
        double currentMid = Angles.lerp(Angles.yawRange(player.getPositionEyes(1.0F),
                Angles.boxAt(target, new Vec3(target.posX, target.posY, target.posZ), false)), 0.5);
        boolean filtered = false;
        if (Angles.distance(MathHelper.wrapAngleTo180_double(predictedMid), MathHelper.wrapAngleTo180_double(currentMid))
                > this.minInaccuracy.getValue()) {
            filtered = true;
            int cut = Math.min(now + Math.round(this.filterOffset.getValue()), end);
            targetPath = this.predict(target, this.baseSnapshotTick, cut + Math.round(this.targetConstant.getValue()));
            playerPath = this.predict(player, this.baseSnapshotTick, cut + Math.round(this.playerConstant.getValue()));
        }
        Vec3 targetPos = at(targetPath, 0);
        Vec3 playerPos = at(playerPath, 0);
        int last = 0;
        double closest = Double.POSITIVE_INFINITY;
        boolean collided = false;
        for (int i = 0; i < Math.max(targetPath.size(), playerPath.size()); last = i++) {
            Vec3 t = at(targetPath, i);
            Vec3 p = at(playerPath, i);
            double d = Math.hypot(t.xCoord - p.xCoord, t.zCoord - p.zCoord);
            if (d < 1.0) {
                collided = true;
                break;
            }
            closest = Math.min(closest, d);
            targetPos = t;
            playerPos = p;
        }
        if (closest < 1.0 || filtered) {
            return null;
        }
        Vec3 targetBefore = at(targetPath, last - 1);
        Vec3 playerBefore = at(playerPath, last - 1);
        double[] yawNow = Angles.yawRange(playerPos.addVector(0.0, eye, 0.0), Angles.boxAt(target, targetPos, false));
        double[] yawThen = Angles.yawRange(playerBefore.addVector(0.0, eye, 0.0), Angles.boxAt(target, targetBefore, false));
        double yawVelocity = collided ? 0.0 : (Angles.signedDelta(MathHelper.wrapAngleTo180_double(yawThen[0]),
                MathHelper.wrapAngleTo180_double(yawNow[0])) + Angles.signedDelta(MathHelper.wrapAngleTo180_double(yawThen[1]),
                MathHelper.wrapAngleTo180_double(yawNow[1]))) / 2.0;
        if (this.failTicks != 0) {
            this.failTicks = (int) (Math.signum((float) this.failTicks) * (Math.abs(this.failTicks) - 1));
        }
        return new Object[]{playerPos, targetPos, yawVelocity};
    }

    private double[] selectGoal(EntityPlayerSP player, EntityLivingBase target, Vec3 predictedPlayer, Vec3 predictedTarget,
                                double currentYaw, double currentPitch, double providedYaw, double providedPitch) {
        this.updateFuture(player, target, this.lastOutputPitch);
        Vec3 eyes = player.getPositionEyes(1.0F);
        Vec3 feet = new Vec3(target.posX, target.posY, target.posZ);
        AxisAlignedBB box = Angles.boxAt(target, feet, true);
        double reach = eyes.distanceTo(Angles.nearest(eyes, box));

        AimModes.Context c = new AimModes.Context();
        c.eyes = eyes;
        c.targetFeet = feet;
        c.box = box;
        c.closest = Angles.nearest(eyes, box);
        c.expanded = Angles.yawRange(eyes, box);
        c.exact = Angles.yawRange(eyes, Angles.boxAt(target, feet, false));
        c.futurePitch = this.futurePitch;
        c.futurePitchBounds = this.futureBounds;
        c.current = currentYaw;
        c.lastGoal = this.lastOutputYaw;
        c.vertical = false;
        double fixedYaw = reach > 3.1 && this.constantBoxOutOfReach.getValue() ? this.constantBoxOutOfReachSize.getValue() / 2.0
                : this.constantHorizontalBox.getValue() ? this.constantHorizontalSize.getValue() / 2.0 : Double.NaN;
        fixYaw(c, fixedYaw);
        List<double[]> yaws = new ArrayList<double[]>();
        this.horizontal.evaluate(c, yaws);

        Vec3 predictedEyes = predictedPlayer.addVector(0.0, player.getEyeHeight(), 0.0);
        AxisAlignedBB predictedBox = Angles.boxAt(target, predictedTarget, true);
        c.eyes = predictedEyes;
        c.targetFeet = predictedTarget;
        c.box = predictedBox;
        c.closest = Angles.nearest(predictedEyes, predictedBox);
        c.expanded = Angles.yawRange(predictedEyes, predictedBox);
        c.exact = Angles.yawRange(predictedEyes, Angles.boxAt(target, predictedTarget, false));
        fixYaw(c, fixedYaw);
        this.horizontalPredicted.evaluate(c, yaws);

        c.eyes = eyes;
        c.targetFeet = feet;
        c.box = box;
        c.closest = Angles.nearest(eyes, box);
        c.expanded = Angles.pitchRange(eyes, box);
        c.exact = Angles.pitchRange(eyes, Angles.boxAt(target, feet, false));
        c.current = currentPitch;
        c.lastGoal = this.lastOutputPitch;
        c.vertical = true;
        double fixedPitch = reach > 3.1 && this.constantVerticalOutOfReach.getValue() ? this.constantVerticalOutOfReachSize.getValue() / 2.0
                : this.constantVerticalBox.getValue() ? this.constantVerticalSize.getValue() / 2.0 : Double.NaN;
        fixPitch(c, fixedPitch);
        List<double[]> pitches = new ArrayList<double[]>();
        this.vertical.evaluate(c, pitches);

        c.eyes = predictedEyes;
        c.targetFeet = predictedTarget;
        c.box = predictedBox;
        c.closest = Angles.nearest(predictedEyes, predictedBox);
        c.expanded = Angles.pitchRange(predictedEyes, predictedBox);
        c.exact = Angles.pitchRange(eyes, Angles.boxAt(target, predictedTarget, false));
        fixPitch(c, fixedPitch);
        this.verticalPredicted.evaluate(c, pitches);

        double yaw = yaws.isEmpty() ? MathHelper.wrapAngleTo180_double(providedYaw)
                : MathHelper.wrapAngleTo180_double(Angles.weightedMean(yaws, true));
        double pitch = pitches.isEmpty() ? providedPitch : Angles.weightedMean(pitches, false);
        if (this.smartAim.getValue()) {
            double[] clear = this.avoidBlocks(player, target, (float) yaw, (float) pitch);
            yaw = clear[0];
            pitch = clear[1];
        }
        if (!isFinite(yaw)) {
            yaw = currentYaw;
        }
        if (!isFinite(pitch)) {
            pitch = currentPitch;
        }
        this.horizontalOffset.step();
        this.verticalOffset.step();
        this.lastOutputYaw = MathHelper.wrapAngleTo180_double(yaw + this.horizontalOffset.sample());
        this.lastOutputPitch = MathHelper.clamp_double(pitch + this.verticalOffset.sample(), -90.0, 90.0);
        return new double[]{this.lastOutputYaw, this.lastOutputPitch};
    }

    private static void fixYaw(AimModes.Context c, double half) {
        if (isFinite(half)) {
            double mid = Angles.lerp(c.expanded, 0.5);
            c.expanded = c.exact = Angles.interval(MathHelper.wrapAngleTo180_double(mid - half),
                    MathHelper.wrapAngleTo180_double(mid + half));
        }
    }

    private static void fixPitch(AimModes.Context c, double half) {
        if (isFinite(half)) {
            double mid = Angles.lerp(c.expanded, 0.5);
            c.expanded = c.exact = new double[]{mid - half, mid + half};
        }
    }

    private static boolean isFinite(double d) {
        return !Double.isNaN(d) && !Double.isInfinite(d);
    }

    private void updateFuture(EntityPlayerSP player, EntityLivingBase target, double lastPitch) {
        List<Vec3> players = new ArrayList<Vec3>();
        List<Vec3> targets = new ArrayList<Vec3>();
        double px = player.posX;
        double py = player.posY;
        double pz = player.posZ;
        double mx = player.motionX;
        double my = player.motionY;
        double mz = player.motionZ;
        double tdx = target.posX - target.lastTickPosX;
        double tdy = target.posY - target.lastTickPosY;
        double tdz = target.posZ - target.lastTickPosZ;
        for (int i = 1; i <= 5; i++) {
            px += mx;
            py += my;
            pz += mz;
            mx *= 0.91;
            mz *= 0.91;
            my = player.onGround ? 0.0 : (my - 0.08) * 0.98;
            players.add(new Vec3(px, py, pz));
            targets.add(new Vec3(target.posX + tdx * i, target.posY + tdy * i, target.posZ + tdz * i));
        }
        players.add(new Vec3(player.posX, player.posY, player.posZ));
        targets.add(new Vec3(target.posX, target.posY, target.posZ));
        double[] best = bestPitchRange(players, targets, target, player.getEyeHeight(), lastPitch);
        double[] bounds = {Math.min(best[0], best[1]), Math.max(best[0], best[1])};
        double clamped = MathHelper.clamp_double(lastPitch, bounds[0], bounds[1]);
        if (this.futureBoundsDelayLeft == 0) {
            this.futureBounds = bounds;
            this.futureBoundsDelayLeft = this.futureInterval.delay.nextInt();
        } else if (this.futureBoundsDelayLeft > 0) {
            this.futureBoundsDelayLeft--;
        }
        if (this.futureDelayLeft == 0) {
            this.futurePitch = clamped;
            this.futureDelayLeft = this.future.delay.nextInt();
        } else if (this.futureDelayLeft > 0) {
            this.futureDelayLeft--;
        }
    }

    private static double[] bestPitchRange(List<Vec3> players, List<Vec3> targets, Entity target, double eye, double last) {
        int n = Math.min(players.size(), targets.size());
        double[][] ranges = new double[n][];
        List<Double> edges = new ArrayList<Double>();
        for (int i = 0; i < n; i++) {
            ranges[i] = Angles.pitchRange(players.get(i).addVector(0.0, eye, 0.0), Angles.boxAt(target, targets.get(i), true));
            edges.add(ranges[i][0]);
            edges.add(ranges[i][1]);
        }
        double first = last;
        double second = last;
        double gap = 0.0;
        int bestCount = -1;
        int firstIndex = 0;
        for (int j = 0; j < edges.size(); j++) {
            double e = edges.get(j);
            int count = 0;
            for (double[] r : ranges) {
                if (e >= r[0] && e <= r[1]) {
                    count++;
                }
            }
            if (count > bestCount || count == bestCount && Math.abs(last - e) < gap) {
                first = e;
                gap = Math.abs(last - e);
                bestCount = count;
                firstIndex = j;
            }
        }
        gap = 0.0;
        bestCount = -1;
        for (int k = 0; k < edges.size(); k++) {
            if (k == firstIndex) {
                continue;
            }
            double e = edges.get(k);
            if (e == first) {
                continue;
            }
            int count = 0;
            for (double[] r : ranges) {
                if (e >= r[0] && e <= r[1]) {
                    count++;
                }
            }
            if (count > bestCount || count == bestCount && Math.abs(first - e) < gap) {
                second = e;
                gap = Math.abs(first - e);
                bestCount = count;
            }
        }
        return new double[]{first, second};
    }

    private double[] avoidBlocks(EntityPlayerSP player, EntityLivingBase target, float yaw, float pitch) {
        Vec3 eyes = player.getPositionEyes(1.0F);
        double grow = target.getCollisionBorderSize();
        AxisAlignedBB box = target.getEntityBoundingBox().expand(grow, grow, grow);
        if (!hitsThrough(eyes, box, yaw, pitch, 3.0) || clear(eyes, box, yaw, pitch, 3.0)) {
            return new double[]{yaw, pitch};
        }
        double[] yawRange = Angles.yawRange(eyes, box);
        double[] pitchRange = Angles.pitchRange(eyes, box);
        double ty = Angles.yawPosition(yawRange[0], yawRange[1], yaw);
        double tp = Angles.inverseLerp(pitchRange, pitch);
        double best = Double.MAX_VALUE;
        double by = ty;
        double bp = tp;
        for (int i = 0; i <= 50; i++) {
            double a = i * 0.02;
            float y = (float) Angles.lerp(yawRange, a);
            for (int j = 0; j <= 50; j++) {
                double b = j * 0.02;
                double d = (a - ty) * (a - ty) + (b - tp) * (b - tp);
                if (d < best && clear(eyes, box, y, (float) Angles.lerp(pitchRange, b), 6.0)) {
                    best = d;
                    by = a;
                    bp = b;
                }
            }
        }
        return new double[]{Angles.lerp(yawRange, by), Angles.lerp(pitchRange, bp)};
    }

    private static Vec3 look(Vec3 eyes, float yaw, float pitch, double distance) {
        Vec3 dir = atlas.util.RotationEngine.direction(yaw, pitch);
        return eyes.addVector(dir.xCoord * distance, dir.yCoord * distance, dir.zCoord * distance);
    }

    private static boolean hitsThrough(Vec3 eyes, AxisAlignedBB box, float yaw, float pitch, double distance) {
        return box.isVecInside(eyes) || box.calculateIntercept(eyes, look(eyes, yaw, pitch, distance)) != null;
    }

    private static boolean clear(Vec3 eyes, AxisAlignedBB box, float yaw, float pitch, double distance) {
        Vec3 end = look(eyes, yaw, pitch, distance);
        MovingObjectPosition hit = box.calculateIntercept(eyes, end);
        if (hit == null) {
            return box.isVecInside(eyes);
        }
        MovingObjectPosition block = mc.theWorld.rayTraceBlocks(eyes, hit.hitVec, false, true, false);
        return block == null || block.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK;
    }

    public void noteSent(float yaw, float pitch) {
        this.prevSentYaw = this.lastSentYaw;
        this.prevSentPitch = this.lastSentPitch;
        this.lastSentYaw = yaw;
        this.lastSentPitch = pitch;
    }

    private void requestResync() {
        if (this.resyncCooldown > 0) {
            this.resyncQueued = true;
        } else {
            this.triggerResync();
        }
    }

    private void triggerResync() {
        this.resyncCooldown = (int) (this.resyncDelay.nextInt() / 16.6);
        this.resyncQueued = false;
        this.resyncPending = true;
    }

    private void initialize(double yaw, double pitch) {
        this.baseYaw = yaw;
        this.basePitch = pitch;
        this.actualYaw = yaw;
        this.actualPitch = pitch;
        this.mouse.setAcceleration(this.speedInitialRotation.sample() * 20.0, false);
        this.mouse.preDecel = this.decelPre.sample();
        this.mouse.postDecel = this.decelPost.sample();
        this.mouse.postHighSpeedDecel = this.decelPostHighSpeed.sample();
        this.mouse.highSpeedDeg = this.highSpeed.getValue();
        this.largeRotationSpeed = this.speedLargeRotation.sample() * 20.0;
        this.cachedGoal = null;
        this.lastOutputYaw = yaw;
        this.lastOutputPitch = pitch;
        this.futureDelayLeft = 0;
        this.futureBoundsDelayLeft = 0;
        AimModes.Circle.randomizeAll();
    }

    public void reset() {
        this.lastTarget = null;
    }

    public float[] rotate(EntityLivingBase target, float yaw, float pitch, double providedYaw, double providedPitch) {
        EntityPlayerSP player = mc.thePlayer;
        yaw = MathHelper.wrapAngleTo180_float(yaw);
        boolean drifted = Angles.distance(yaw, this.actualYaw) > 1.0 || Math.abs(this.actualPitch - pitch) > 1.0;
        if (this.lastTarget != target || this.lastUpdateTick + 1 != player.ticksExisted || drifted) {
            this.initialize(yaw, pitch);
            this.baseSnapshotTick = player.ticksExisted - this.timeOffset.nextInt();
            if (!Float.isNaN(this.prevSentYaw)) {
                this.mouse.velocityX = Angles.signedDelta(MathHelper.wrapAngleTo180_double(this.prevSentYaw),
                        MathHelper.wrapAngleTo180_double(this.lastSentYaw)) / MouseSim.DEG_PER_COUNT / 3.0;
                this.mouse.velocityY = (this.lastSentPitch - this.prevSentPitch) / MouseSim.DEG_PER_COUNT / 3.0;
            } else {
                this.mouse.velocityX = 0.0;
                this.mouse.velocityY = 0.0;
            }
            this.mouse.resyncAt = -1;
        }
        this.lastTarget = target;
        this.lastUpdateTick = player.ticksExisted;
        if (!isFinite(this.actualYaw) || !isFinite(this.actualPitch) || !isFinite(this.baseYaw) || !isFinite(this.basePitch)) {
            this.initialize(yaw, pitch);
        }
        if (this.resyncChanceTicks == 0) {
            this.resyncAtGoal = Math.random() <= this.resyncChanceAtGoal.getValue() / 100.0;
            this.resyncChanceTicks = this.resyncUpdateDelay.nextInt();
        } else if (this.resyncChanceTicks > 0) {
            this.resyncChanceTicks--;
        }
        if (this.noNoiseTicks == 0) {
            this.mouse.noNoiseNearTarget = Math.random() <= this.removeNoiseChance.getValue() / 100.0;
            this.noNoiseTicks = this.removeNoiseRecalc.nextInt();
        } else if (this.noNoiseTicks > 0) {
            this.noNoiseTicks--;
        }

        Object[] predicted = this.predictions(player, target);
        Vec3 predictedPlayer = predicted != null ? (Vec3) predicted[0] : new Vec3(player.posX, player.posY, player.posZ);
        Vec3 predictedTarget = predicted != null ? (Vec3) predicted[1] : new Vec3(target.posX, target.posY, target.posZ);
        double targetYawVelocity = predicted != null ? (Double) predicted[2] : 0.0;

        double[] goal;
        if (this.cachedGoal != null && this.lookaheadEndTick >= player.ticksExisted && this.remainingLookahead > 0) {
            this.remainingLookahead--;
            goal = this.cachedGoal;
        } else {
            if (this.isPrediction()) {
                goal = this.selectGoal(player, target, predictedPlayer, predictedTarget, yaw, pitch, providedYaw, providedPitch);
            } else {
                goal = new double[]{providedYaw, providedPitch};
                this.lastOutputYaw = providedYaw;
                this.lastOutputPitch = providedPitch;
            }
            this.cachedGoal = goal;
            this.remainingLookahead = this.lookaheadTicks;
            this.mouse.clearCap();
        }

        final double[] toGo = {Angles.signedDelta(this.baseYaw, MathHelper.wrapAngleTo180_double(goal[0])), goal[1] - this.basePitch};
        if (Math.sqrt(toGo[0] * toGo[0] + toGo[1] * toGo[1]) > this.largeRotation.getValue()) {
            this.mouse.setAcceleration(this.largeRotationSpeed, false);
        }
        if (!this.mouse.isCapped() && this.lookaheadTicks > 0 && this.remainingLookahead >= 0 && this.isPrediction()) {
            double a = this.mouse.effectiveAcceleration();
            double along = Math.signum(targetYawVelocity) != Math.signum(toGo[0]) && toGo[0] != 0.0 ? 0.0
                    : Math.abs(targetYawVelocity);
            int steps = this.remainingLookahead * 3 + 3;
            double yawAccel = this.mouse.solveForSteps(steps, new MouseSim.Plan(toGo[0] / MouseSim.DEG_PER_COUNT,
                    this.mouse.velocityX, along / MouseSim.DEG_PER_COUNT, a, a, a)).accel;
            double pitchAccel = this.mouse.solveForSteps(steps, new MouseSim.Plan(toGo[1] / MouseSim.DEG_PER_COUNT,
                    this.mouse.velocityY, 0.0, a, a, a)).accel;
            this.mouse.setAcceleration(Math.max(yawAccel, pitchAccel), true);
        }
        final double[] goalNow = goal;
        MouseSim.Delta delta = this.mouse.tick(toGo, targetYawVelocity / MouseSim.DEG_PER_COUNT, 3, index -> {
            if (this.resyncCooldown > 0) {
                this.resyncCooldown--;
            }
            if (this.resyncCooldown == 0 && this.resyncQueued) {
                this.triggerResync();
            }
            if (this.resyncPending) {
                this.baseYaw = this.actualYaw;
                this.basePitch = this.actualPitch;
                toGo[0] = Angles.signedDelta(this.baseYaw, MathHelper.wrapAngleTo180_double(goalNow[0]));
                toGo[1] = goalNow[1] - this.basePitch;
                this.resyncPending = false;
            }
        });
        this.aimSpeed.step();
        this.speedLargeRotation.step();
        this.speedInitialRotation.step();
        this.decelPre.step();
        this.decelPost.step();
        this.decelPostHighSpeed.step();
        this.baseYaw = MathHelper.wrapAngleTo180_double(this.baseYaw + delta.baseX * MouseSim.DEG_PER_COUNT);
        this.basePitch = MathHelper.clamp_double(this.basePitch + delta.baseY * MouseSim.DEG_PER_COUNT, -90.0, 90.0);
        this.actualYaw = MathHelper.wrapAngleTo180_double(this.actualYaw + delta.noisyX * MouseSim.DEG_PER_COUNT);
        this.actualPitch = MathHelper.clamp_double(this.actualPitch + delta.noisyY * MouseSim.DEG_PER_COUNT, -90.0, 90.0);
        return new float[]{(float) this.actualYaw, (float) this.actualPitch};
    }
}
