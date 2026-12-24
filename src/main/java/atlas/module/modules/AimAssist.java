package atlas.module.modules;

import atlas.Atlas;
import atlas.event.EventTarget;
import atlas.event.types.EventType;
import atlas.events.KeyEvent;
import atlas.events.MoveInputEvent;
import atlas.events.TickEvent;
import atlas.events.UpdateEvent;
import atlas.management.RotationState;
import atlas.module.Module;
import atlas.util.*;
import atlas.property.properties.BooleanProperty;
import atlas.property.properties.FloatProperty;
import atlas.property.properties.PercentProperty;
import atlas.property.properties.IntProperty;
import atlas.property.properties.ModeProperty;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.util.MovingObjectPosition.MovingObjectType;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

public class AimAssist extends Module {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private final TimerUtil timer = new TimerUtil();

    public final ModeProperty style = new ModeProperty("style", 0, new String[]{"Smooth", "Regular", "Linear", "Lock On"});
    private final java.util.function.BooleanSupplier framed = () -> this.style.getValue() != 0;
    private final java.util.function.BooleanSupplier smooth = () -> this.style.getValue() == 0;
    public final FloatProperty speedH = new FloatProperty("speed-h", 5.5F, 0.0F, 30.0F,
            () -> this.style.getValue() == 1 || this.style.getValue() == 2);
    public final FloatProperty speedV = new FloatProperty("speed-v", 5.8F, 0.0F, 30.0F,
            () -> this.style.getValue() == 1 || this.style.getValue() == 2);
    public final BooleanProperty lockVertical = new BooleanProperty("lock-vertical", false, () -> this.style.getValue() == 3);
    public final FloatProperty predict = new FloatProperty("predict", 0.85F, 0.0F, 1.0F, framed);
    public final FloatProperty randomization = new FloatProperty("randomization", 0.36F, 0.0F, 1.0F, framed);
    public final FloatProperty hitboxH = new FloatProperty("hitbox-h", 1.0F, 0.0F, 1.0F, framed);
    public final FloatProperty hitboxV = new FloatProperty("hitbox-v", 1.0F, 0.0F, 1.0F, framed);
    public final FloatProperty deadZone = new FloatProperty("dead-zone", 2.0F, 0.0F, 30.0F, framed);
    public final ModeProperty targetMode = new ModeProperty("target-mode", 1, new String[]{"Single", "Switch"}, framed);
    public final ModeProperty sortBy = new ModeProperty("sort-by", 3, new String[]{"Distance", "Health", "Hurt time", "Aim angle"},
            () -> framed.getAsBoolean() && this.targetMode.getValue() == 1);
    public final BooleanProperty exceedFov = new BooleanProperty("exceed-fov", true, framed);
    public final BooleanProperty requireClick = new BooleanProperty("require-click", true, framed);
    public final BooleanProperty requireMouseMove = new BooleanProperty("require-mouse-move", false, framed);
    public final BooleanProperty stopOnBlockBreak = new BooleanProperty("stop-on-block-break", true, framed);
    public final BooleanProperty lineOfSight = new BooleanProperty("line-of-sight", true, framed);
    public final BooleanProperty ignoreInvisible = new BooleanProperty("ignore-invisible", true, framed);
    private final AimAssistSlinky framedAim = new AimAssistSlinky(this);
    public final FloatProperty hSpeed = new FloatProperty("horizontal-speed", 3.0F, 0.0F, 10.0F, smooth);
    public final FloatProperty vSpeed = new FloatProperty("vertical-speed", 0.0F, 0.0F, 10.0F, smooth);
    public final PercentProperty smoothing = new PercentProperty("smoothing", 50, smooth);
    public final FloatProperty range = new FloatProperty("range", 4.5F, 3.0F, 8.0F);
    public final IntProperty fov = new IntProperty("fov", 90, 30, 360);

    public final BooleanProperty multipoint = new BooleanProperty("multipoint", true, smooth);

    public final FloatProperty lead = new FloatProperty("lead", 1.0F, 0.0F, 3.0F, smooth);
    public final BooleanProperty strafeIncrease = new BooleanProperty("strafe-increase", true, smooth);

    public final IntProperty maxTurn = new IntProperty("max-turn", 25, 5, 180, smooth);

    public final IntProperty switchDelay = new IntProperty("switch-delay", 5, 0, 10,
            () -> this.style.getValue() == 0 || this.targetMode.getValue() == 1);
    final TargetHold targetHold = new TargetHold();
    public final BooleanProperty weaponOnly = new BooleanProperty("weapons-only", true);
    public final BooleanProperty allowTools = new BooleanProperty("allow-tools", false, this.weaponOnly::getValue);
    public final BooleanProperty botChecks = new BooleanProperty("bot-check", true);
    public final BooleanProperty team = new BooleanProperty("teams", true);

    public final ModeProperty mode = new ModeProperty("mode", 0, new String[]{"NORMAL", "SILENT"}, smooth);

    public final FloatProperty maxOffset = new FloatProperty("max-offset", 180.0F, 1.0F, 180.0F,
            () -> smooth.getAsBoolean() && this.mode.getValue() == 1);

    public final IntProperty silentSpeed = new IntProperty("silent-speed", 10, 1, 30,
            () -> smooth.getAsBoolean() && this.mode.getValue() == 1);
    public final PercentProperty silentRandomization = new PercentProperty("silent-randomization", 50,
            () -> smooth.getAsBoolean() && this.mode.getValue() == 1);

    public final ModeProperty silentSort = new ModeProperty("silent-sort", 0,
            new String[]{"Distance", "Health", "Hurt time", "Aim angle"},
            () -> smooth.getAsBoolean() && this.mode.getValue() == 1);

    public final BooleanProperty silentPreAim = new BooleanProperty("silent-pre-aim", true,
            () -> smooth.getAsBoolean() && this.mode.getValue() == 1);
    public final FloatProperty silentPreAimRange = new FloatProperty("silent-pre-aim-range", 4.5F, 3.0F, 6.0F,
            () -> smooth.getAsBoolean() && this.mode.getValue() == 1 && this.silentPreAim.getValue());

    public final ModeProperty moveFix = new ModeProperty("move-fix", 1, new String[]{"NONE", "SILENT"},
            () -> smooth.getAsBoolean() && this.mode.getValue() == 1);

    private boolean isValidTarget(EntityPlayer entityPlayer) {
        return this.isValidTarget(entityPlayer, true);
    }

    private boolean isValidTarget(EntityPlayer entityPlayer, boolean cameraFov) {
        if (entityPlayer != mc.thePlayer && entityPlayer != mc.thePlayer.ridingEntity) {
            if (entityPlayer == mc.getRenderViewEntity() || entityPlayer == mc.getRenderViewEntity().ridingEntity) {
                return false;
            } else if (entityPlayer.deathTime > 0) {
                return false;
            } else if (RotationUtil.distanceToEntity(entityPlayer) > (double) this.range.getValue()) {
                return false;
            } else if (cameraFov && RotationUtil.angleToEntity(entityPlayer) > (float) this.fov.getValue()) {
                return false;
            } else if (RotationUtil.rayTrace(entityPlayer) != null
                    && this.visiblePoint(entityPlayer, mc.thePlayer.rotationYaw, mc.thePlayer.rotationPitch) == null) {
                return false;
            } else if (TeamUtil.isFriend(entityPlayer)) {
                return false;
            } else {
                return (!this.team.getValue() || !TeamUtil.isSameTeam(entityPlayer)) && (!this.botChecks.getValue() || !TeamUtil.isBot(entityPlayer));
            }
        } else {
            return false;
        }
    }

    private static boolean clear(Vec3 from, Vec3 to) {
        return mc.theWorld.rayTraceBlocks(from, to) == null;
    }

    private Vec3 visiblePoint(EntityPlayer player, float yaw, float pitch) {
        double border = player.getCollisionBorderSize();
        return CloseAim.visiblePoint(mc.thePlayer.getPositionEyes(1.0F), player.posX, player.posY, player.posZ,
                player.getEntityBoundingBox().expand(border, border, border), yaw, pitch, AimAssist::clear);
    }

    private static int underCrosshair(List<EntityPlayer> players) {
        if (mc.objectMouseOver != null && mc.objectMouseOver.entityHit instanceof EntityPlayer
                && players.contains(mc.objectMouseOver.entityHit)) {
            return mc.objectMouseOver.entityHit.getEntityId();
        }
        return TargetHold.NONE;
    }

    private EntityPlayer heldTarget(List<EntityPlayer> sorted) {
        EntityPlayer best = sorted.get(0);
        EntityPlayer current = null;
        for (EntityPlayer player : sorted) {
            if (player.getEntityId() == this.targetHold.current()) {
                current = player;
            }
        }
        int chosen = this.targetHold.choose(best.getEntityId(), current != null, underCrosshair(sorted),
                this.switchDelay.getValue());
        return current != null && chosen == current.getEntityId() ? current : best;
    }

    private boolean isInReach(EntityPlayer entityPlayer) {
        Reach reach = (Reach) Atlas.moduleManager.modules.get(Reach.class);
        double distance = reach.isEnabled() ? (double) reach.range.getValue() : 3.0;
        return RotationUtil.distanceToEntity(entityPlayer) <= distance;
    }

    private boolean isLookingAtBlock() {
        return mc.objectMouseOver != null && mc.objectMouseOver.typeOfHit == MovingObjectType.BLOCK;
    }

    @Override
    public void onEnabled() {
        this.framedAim.reset();
        this.targetHold.clear();
    }

    @Override
    public void onDisabled() {
        this.humanizer.reset();
        this.framedAim.reset();
        this.targetHold.clear();
    }

    @EventTarget
    public void onTickPre(TickEvent event) {
        if (!this.isEnabled() || event.getType() != EventType.PRE || mc.thePlayer == null || mc.theWorld == null) {
            return;
        }
        this.silentAim();
    }

    private void silentAim() {
        if (this.style.getValue() != 0 || this.mode.getValue() != 1) {
            return;
        }
        if (mc.currentScreen != null || atlas.util.Auras.target() != null) {
            return;
        }
        if (this.weaponOnly.getValue() && !ItemUtil.hasRawUnbreakingEnchant()
                && !(this.allowTools.getValue() && ItemUtil.isHoldingTool())) {
            return;
        }
        boolean clicking = PlayerUtil.isAttacking() || !this.timer.hasTimeElapsed(350L);
        if (!clicking && !this.silentPreAim.getValue()) {
            this.targetHold.clear();
            return;
        }
        float cameraYaw = mc.thePlayer.rotationYaw;
        float cameraPitch = mc.thePlayer.rotationPitch;

        float baseYaw = cameraYaw + MathHelper.wrapAngleTo180_float(atlas.management.RotationHelper.serverYaw() - cameraYaw);
        float basePitch = MathHelper.clamp_float(atlas.management.RotationHelper.serverPitch(), -90.0F, 90.0F);
        EntityPlayer target = null;
        double best = Double.MAX_VALUE;
        boolean bestInReach = false;
        EntityPlayer current = null;
        boolean currentInReach = false;
        double preAimRange = this.silentPreAimRange.getValue();
        for (EntityPlayer player : mc.theWorld.playerEntities) {
            if (!this.isValidTarget(player, false)) {
                continue;
            }
            double yawTo = Math.toDegrees(Math.atan2(player.posZ - mc.thePlayer.posZ, player.posX - mc.thePlayer.posX)) - 90.0;

            float fovFrom = clicking ? baseYaw : cameraYaw;
            if (Math.abs(MathHelper.wrapAngleTo180_double(yawTo - fovFrom)) > this.fov.getValue()) {
                continue;
            }
            if (!clicking && RotationUtil.distanceToEntity(player) > preAimRange) {
                continue;
            }
            boolean inReach = this.isInReach(player);
            if (player.getEntityId() == this.targetHold.current()) {
                current = player;
                currentInReach = inReach;
            }
            double score = this.silentScore(player, baseYaw, basePitch);
            if (inReach && !bestInReach || inReach == bestInReach && score < best) {
                target = player;
                best = score;
                bestInReach = inReach;
            }
        }
        if (target == null) {
            this.targetHold.clear();
            return;
        }

        int chosen = this.targetHold.choose(target.getEntityId(), current != null && currentInReach == bestInReach,
                TargetHold.NONE, this.switchDelay.getValue());
        if (current != null && chosen == current.getEntityId()) {
            target = current;
        }
        if (!this.humanizer.reacted(target.getEntityId(), System.currentTimeMillis())) {
            return;
        }

        float border = target.getCollisionBorderSize();
        AxisAlignedBB box = target.getEntityBoundingBox().expand(border, border, border);
        Vec3 eyes = mc.thePlayer.getPositionEyes(1.0F);
        double px = (box.minX + box.maxX) / 2.0;
        double pz = (box.minZ + box.maxZ) / 2.0;
        double py = box.isVecInside(eyes) ? eyes.yCoord : target.posY + target.getEyeHeight();
        if (!clear(eyes, new Vec3(px, py, pz))) {
            Vec3 seen = this.visiblePoint(target, baseYaw, basePitch);
            if (seen != null) {
                px = seen.xCoord;
                py = seen.yCoord;
                pz = seen.zCoord;
            }
        }
        double dx = px - eyes.xCoord;
        double dy = py - eyes.yCoord;
        double dz = pz - eyes.zCoord;
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        if (horizontal < 1.0E-4) {
            return;
        }
        float wantYaw = baseYaw + MathHelper.wrapAngleTo180_float((float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0) - baseYaw);
        float wantPitch = (float) -Math.toDegrees(Math.atan2(dy, horizontal));
        float[] next = ravenSmooth(baseYaw, basePitch, wantYaw, wantPitch, this.silentSpeed.getValue(),
                this.silentRandomization.getValue());
        if (Float.isNaN(next[0]) || Float.isNaN(next[1])) {
            return;
        }
        float yaw = cameraYaw + limit(MathHelper.wrapAngleTo180_float(next[0] - cameraYaw));
        float pitch = cameraPitch + limit(MathHelper.clamp_float(next[1], -90.0F, 90.0F) - cameraPitch);

        atlas.management.RotationHelper.request(this, yaw, pitch, 1, this.moveFix.getValue() != 0, true);
    }

    private double silentScore(EntityPlayer player, float baseYaw, float basePitch) {
        switch (this.silentSort.getValue()) {
            case 1:
                return player.getHealth() + player.getAbsorptionAmount();
            case 2:

                return player.hurtTime * 100.0 + RotationUtil.distanceToEntity(player);
            case 3: {
                double dx = player.posX - mc.thePlayer.posX;
                double dz = player.posZ - mc.thePlayer.posZ;
                double dy = player.posY + player.getEyeHeight() - (mc.thePlayer.posY + mc.thePlayer.getEyeHeight());
                float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
                float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
                return atlas.util.RotationEngine.angle(yaw, pitch, baseYaw, basePitch);
            }
            default:
                return RotationUtil.distanceToEntity(player);
        }
    }

    static float[] ravenSmooth(float baseYaw, float basePitch, float targetYaw, float targetPitch, int speed,
                               int randomization) {
        if (speed >= 30) {
            return new float[]{targetYaw, MathHelper.clamp_float(targetPitch, -90.0F, 90.0F)};
        }
        float deltaYaw = MathHelper.wrapAngleTo180_float(targetYaw - baseYaw);
        float deltaPitch = targetPitch - basePitch;
        float magnitude = (float) Math.sqrt(deltaYaw * deltaYaw + deltaPitch * deltaPitch);
        if (speed <= 0 || magnitude < 0.001F) {
            return speed <= 0 ? new float[]{baseYaw, basePitch} : new float[]{targetYaw, targetPitch};
        }
        float t = speed / 30.0F;
        float step = t * t * 180.0F;
        float range = 0.6F * (randomization / 100.0F);
        step *= range <= 0.001F ? 1.0F : 1.0F - range / 2.0F + (float) Math.random() * range;
        float proximity = (float) Math.pow(Math.min(1.0F, magnitude / 180.0F), 0.7);
        step *= Math.max(0.8F, 1.0F - randomization / 100.0F * (1.0F - proximity));
        float scale = Math.min(step, magnitude) / magnitude;
        return new float[]{baseYaw + deltaYaw * scale, MathHelper.clamp_float(basePitch + deltaPitch * scale, -90.0F, 90.0F)};
    }

    @EventTarget
    public void onRender3D(atlas.events.Render3DEvent event) {
        if (this.isEnabled() && this.style.getValue() != 0) {
            this.framedAim.frame(event.getPartialTicks());
        }
    }

    private float limit(float offset) {
        float max = this.maxOffset.getValue();
        return MathHelper.clamp_float(offset, -max, max);
    }

    private final atlas.humanize.Humanizer humanizer = new atlas.humanize.Humanizer(atlas.humanize.Humanizer.CONSUMER_AIMASSIST);

    public AimAssist() {
        super("AimAssist", false , false, "Assists your aim by subtly adjusting your view towards nearby targets when attacking.");
    }

    @EventTarget
    public void onTick(TickEvent event) {
        if (this.isEnabled() && event.getType() == EventType.POST && this.style.getValue() != 0) {
            this.framedAim.tick();
            return;
        }
        if (this.isEnabled() && event.getType() == EventType.POST && mc.currentScreen == null
                && this.mode.getValue() != 1) {
            if (!(Boolean) this.weaponOnly.getValue()
                    || ItemUtil.hasRawUnbreakingEnchant()
                    || this.allowTools.getValue() && ItemUtil.isHoldingTool()) {
                boolean attacking = PlayerUtil.isAttacking();
                if (!attacking || !this.isLookingAtBlock()) {
                    if (!attacking && this.timer.hasTimeElapsed(350L)) {
                        this.targetHold.clear();
                    } else {
                        List<EntityPlayer> inRange = mc.theWorld
                                .loadedEntityList
                                .stream()
                                .filter(entity -> entity instanceof EntityPlayer)
                                .map(entity -> (EntityPlayer) entity)
                                .filter(this::isValidTarget)
                                .sorted(Comparator.comparingDouble(RotationUtil::distanceToEntity))
                                .collect(Collectors.toList());
                        if (inRange.isEmpty()) {
                            this.targetHold.clear();
                        } else {
                            if (inRange.stream().anyMatch(this::isInReach)) {
                                inRange.removeIf(entityPlayer -> !this.isInReach(entityPlayer));
                            }
                            EntityPlayer player = this.heldTarget(inRange);

                            if (!this.humanizer.reacted(player.getEntityId(), System.currentTimeMillis())) {
                                return;
                            }
                            if (!(RotationUtil.distanceToEntity(player) <= 0.0)) {
                                AxisAlignedBB axisAlignedBB = player.getEntityBoundingBox();
                                double collisionBorderSize = player.getCollisionBorderSize();
                                AxisAlignedBB hitbox = axisAlignedBB.expand(collisionBorderSize, collisionBorderSize, collisionBorderSize);
                                float ahead = this.lead.getValue();
                                if (ahead > 0.0F) {
                                    hitbox = hitbox.offset((player.posX - player.lastTickPosX) * ahead, 0.0,
                                            (player.posZ - player.lastTickPosZ) * ahead);
                                }

                                float curYaw = mc.thePlayer.rotationYaw;
                                float curPitch = mc.thePlayer.rotationPitch;
                                Vec3 eyes = mc.thePlayer.getPositionEyes(1.0F);
                                Vec3 point = this.multipoint.getValue()
                                        ? RotationEngine.nearestOnBox(CloseAim.aimBox(hitbox, eyes), eyes, curYaw, curPitch)
                                        : CloseAim.middle(hitbox, eyes);
                                if (!clear(eyes, point)) {
                                    Vec3 seen = this.visiblePoint(player, curYaw, curPitch);
                                    if (seen != null) {
                                        point = seen;
                                    }
                                }
                                float[] rotation = RotationUtil.getRotations(point.xCoord - eyes.xCoord,
                                        point.yCoord - eyes.yCoord, point.zCoord - eyes.zCoord,
                                        curYaw, curPitch, 180.0F,
                                        (float) this.smoothing.getValue() / 100.0F);

                                if (CloseAim.leavesYaw(hitbox, eyes)) {
                                    rotation[0] = curYaw;
                                }
                                if (CloseAim.leavesPitch(hitbox, eyes, CloseAim.pitchTo(eyes, point), curPitch)) {
                                    rotation[1] = curPitch;
                                }
                                float yaw = Math.min(Math.abs(this.hSpeed.getValue()), 10.0F);
                                float pitch = Math.min(Math.abs(this.vSpeed.getValue()), 10.0F);
                                float yawStep = 0.1F * yaw;
                                if (this.strafeIncrease.getValue()) {
                                    float side = MathHelper.wrapAngleTo180_float(rotation[0] - curYaw);
                                    float strafe = mc.thePlayer.movementInput.moveStrafe;

                                    if (side > 0.0F && strafe > 0.0F || side < 0.0F && strafe < 0.0F) {
                                        yawStep = Math.min(1.0F, yawStep * 1.6F);
                                    }
                                }
                                float pitchStep = 0.1F * pitch;
                                float humanYaw = 0.0F;
                                float humanPitch = 0.0F;
                                atlas.humanize.AimError.Adjust adjust = this.humanizer.aim(
                                        MathHelper.wrapAngleTo180_float(rotation[0] - curYaw),
                                        rotation[1] - curPitch,
                                        (float) Math.toDegrees(Math.atan2(Math.hypot(player.posX - player.lastTickPosX,
                                                player.posZ - player.lastTickPosZ), Math.max(0.5, RotationUtil.distanceToEntity(player)))));
                                if (adjust != null) {
                                    if (adjust.lapsing) {
                                        return;
                                    }
                                    yawStep = Math.min(1.0F, yawStep * adjust.speed);
                                    pitchStep = Math.min(1.0F, pitchStep * adjust.speed);
                                    humanYaw = adjust.yaw;
                                    humanPitch = adjust.pitch;
                                }

                                float most = this.maxTurn.getValue();
                                float nextYaw = curYaw + MathHelper.clamp_float(
                                        MathHelper.wrapAngleTo180_float(rotation[0] + humanYaw - curYaw) * yawStep, -most, most);
                                float nextPitch = curPitch + MathHelper.clamp_float(
                                        (rotation[1] + humanPitch - curPitch) * pitchStep, -most, most);

                                atlas.management.CombatLog.turned(player, nextYaw - curYaw, nextPitch - curPitch,
                                        CloseAim.pitchTo(eyes, point), CloseAim.leavesYaw(hitbox, eyes),
                                        CloseAim.leavesPitch(hitbox, eyes, CloseAim.pitchTo(eyes, point), curPitch));
                                Atlas.rotationManager.setRotation(nextYaw, nextPitch, 0, false);
                            }
                        }
                    }
                }
            }
        }
    }

    @Override
    public String[] getSuffix() {
        return new String[]{this.style.getValue() == 0 ? this.mode.getModeString() : this.style.getModeString()};
    }

    @EventTarget(whenDisabled = true)
    public void onPress(KeyEvent event) {
        if (event.getKey() == mc.gameSettings.keyBindAttack.getKeyCode() && !Atlas.moduleManager.modules.get(AutoClicker.class).isEnabled()) {
            this.timer.reset();
        }
    }

    @atlas.event.EventTarget(whenDisabled = true)
    public void onWorldDropEntities(atlas.events.LoadWorldEvent event) {
        this.framedAim.reset();
        this.targetHold.clear();
    }
}
