package atlas.module.modules;

import atlas.Atlas;
import atlas.event.EventTarget;
import atlas.event.types.EventType;
import atlas.event.types.Priority;
import atlas.events.LivingUpdateEvent;
import atlas.events.MoveInputEvent;
import atlas.events.PacketEvent;
import atlas.events.StrafeEvent;
import atlas.events.TickEvent;
import atlas.events.UpdateEvent;
import atlas.management.RotationState;
import atlas.mixin.IAccessorEntity;
import atlas.util.LimitPath;
import atlas.mixin.IAccessorMinecraft;
import atlas.module.Module;
import atlas.util.MoveUtil;
import atlas.util.RotationUtil;
import atlas.property.properties.BooleanProperty;
import atlas.property.properties.FloatProperty;
import atlas.property.properties.IntProperty;
import atlas.property.properties.ModeProperty;
import atlas.property.properties.PercentProperty;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityArmorStand;
import net.minecraft.entity.item.EntityBoat;
import net.minecraft.entity.item.EntityMinecart;
import net.minecraft.entity.projectile.EntityFishHook;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.potion.Potion;
import net.minecraft.util.AxisAlignedBB;

public class Speed extends Module {
    private static final Minecraft mc = Minecraft.getMinecraft();

    public final ModeProperty mode = new ModeProperty("mode", 0, new String[]{"default", "legit", "polar", "vulcan", "grimac", "intave", "blocksmc", "hypixel", "hypixel-low", "matrix", "strafe", "vanilla", "low-ceiling", "own-ceiling", "sneak-pulse", "ncp-limit", "push-hop", "chest-side"})

            .hide("vulcan", "blocksmc", "hypixel", "hypixel-low", "matrix");

    public final FloatProperty multiplier = new FloatProperty("multiplier", 1.0F, 0.0F, 10.0F);
    public final FloatProperty friction = new FloatProperty("friction", 1.0F, 0.0F, 10.0F);
    public final PercentProperty strafe = new PercentProperty("strafe", 0);
    public final BooleanProperty onlyJumping = new BooleanProperty("only-jumping", true);
    public final ModeProperty blockPlacements = new ModeProperty("block-placements", 1, new String[]{"LEGIT", "BLATANT"});
    public final FloatProperty vulcanLowHop = new FloatProperty("vulcan-lowhop", 2.0F, 0.0F, 4.0F, () -> mode.getValue() == 3);
    public final FloatProperty grimAmount = new FloatProperty("grim-amount", 3.0F, 0.0F, 10.0F, () -> mode.getValue() == 4);
    public final BooleanProperty grimAutoJump = new BooleanProperty("grim-autojump", true, () -> mode.getValue() == 4);
    public final BooleanProperty intaveAir = new BooleanProperty("intave-air", true, () -> mode.getValue() == 5);
    public final FloatProperty blocksmcBoost = new FloatProperty("blocksmc-boost", 2.15F, 1.0F, 3.0F, () -> mode.getValue() == 6);
    public final FloatProperty hypixelBoost = new FloatProperty("hypixel-boost", 1.2F, 1.0F, 2.0F, () -> mode.getValue() == 7 || mode.getValue() == 8);
    public final FloatProperty matrixGlide = new FloatProperty("matrix-glide", 1.002F, 1.0F, 1.01F, () -> mode.getValue() == 9);
    public final FloatProperty strafeBoost = new FloatProperty("strafe-boost", 1.0F, 0.0F, 3.0F, () -> mode.getValue() == 10);
    public final FloatProperty speedTimer = new FloatProperty("speed-timer", 1.0F, 0.1F, 2.0F, () -> mode.getValue() >= 2);

    public final IntProperty ceilingBlocks = new IntProperty("ceiling-blocks", 128, 16, 512, () -> mode.getValue() == OWN_CEILING);

    public final BooleanProperty ceilingGhost = new BooleanProperty("ceiling-ghost", false, () -> mode.getValue() == OWN_CEILING);

    private boolean wasOnGround = false;
    private boolean boosting = false;
    private float cachedSilentYaw = Float.NaN;
    private int speedOffTicks = 0;
    private int vulcanJumps = 0;
    private boolean vulcanJumped = false;
    private double blocksmcSpeed = 0.0;
    private boolean blocksmcReset = true;

    private static final int LOW_CEILING = 12;

    private static final int OWN_CEILING = 13;
    private final OwnCeiling own = new OwnCeiling(this);

    private static final int PULSE = 14;

    private static final int NCP_LIMIT = 15;
    private static final int PUSH_HOP = 16;
    private static final int CHEST_SIDE = 17;
    private final LimitHop limit = new LimitHop(LimitPath.HEAVY, LimitPath.HEAVY);
    public final BooleanProperty ncpTimer = new BooleanProperty("ncp-timer", true, () -> mode.getValue() == NCP_LIMIT);
    public final FloatProperty pushSpeed = new FloatProperty("push-speed", 0.7F, 0.3F, 1.0F, () -> mode.getValue() == PUSH_HOP);

    public final IntProperty keepPotion = new IntProperty("keep-potion", 0, 0, 17);
    private final KeptPotion potion = new KeptPotion(this);

    private boolean limits() {
        return this.mode.getValue() >= NCP_LIMIT;
    }

    @EventTarget(Priority.HIGH)
    public void onKnockback(atlas.events.KnockbackEvent event) {
        if (mc.thePlayer == null) return;
        if (this.mode.getValue() == NCP_LIMIT && this.canBoost()) {
            this.limit.limitPush(event);
        } else if (this.mode.getValue() == PUSH_HOP) {
            this.limit.strongPush(event);
        }
    }

    @EventTarget
    public void onStepDone(atlas.events.PlayerUpdateEvent event) {
        if (this.mode.getValue() == CHEST_SIDE && mc.thePlayer != null) {
            this.limit.giveBack();
        }
    }

    @EventTarget(whenDisabled = true)
    public void onLoadWorld(atlas.events.LoadWorldEvent event) {
        this.own.newWorld();
        this.potion.stop();
    }

    private void strafeAtLimit(StrafeEvent event) {
        if (!this.canBoost()) return;
        if (this.mode.getValue() == NCP_LIMIT) {
            this.limit.limit(event);
        } else if (this.mode.getValue() == PUSH_HOP) {
            this.limit.afterPush(event, this.pushSpeed.getValue());
        } else {
            this.limit.besideChest();
        }
    }
    private final PulseHop pulse = new PulseHop();

    public static boolean hidesSneak() {
        Speed speed = Atlas.moduleManager == null ? null : (Speed) Atlas.moduleManager.modules.get(Speed.class);
        return speed != null && speed.isEnabled() && speed.mode.getValue() == PULSE && speed.pulse.sneaks();
    }

    private boolean underLowCeiling() {
        double yaw = Math.toRadians(MoveUtil.getMoveYaw());
        double x = -Math.sin(yaw);
        double z = Math.cos(yaw);
        AxisAlignedBB box = mc.thePlayer.getEntityBoundingBox();
        for (int ahead = 0; ahead <= 1; ahead++) {
            AxisAlignedBB there = box.offset(x * ahead, 0.0, z * ahead);
            if (!mc.theWorld.getCollidingBoundingBoxes(mc.thePlayer, there.offset(0.0, 0.001, 0.0)).isEmpty()
                    || mc.theWorld.getCollidingBoundingBoxes(mc.thePlayer, there.offset(0.0, 0.201, 0.0)).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private boolean canBoost() {
        Scaffold scaffold = (Scaffold) Atlas.moduleManager.modules.get(Scaffold.class);
        return !scaffold.isEnabled() && MoveUtil.isForwardPressed()
                && mc.thePlayer.getFoodStats().getFoodLevel() > 6
                && !mc.thePlayer.isSneaking()
                && !mc.thePlayer.isInWater()
                && !mc.thePlayer.isInLava()
                && !((IAccessorEntity) mc.thePlayer).getIsInWeb();
    }

    private boolean canPulse() {
        return !Atlas.moduleManager.modules.get(Scaffold.class).isEnabled() && mc.thePlayer.getFoodStats().getFoodLevel() > 6
                && !atlas.util.KeyBindUtil.isKeyDown(mc.gameSettings.keyBindSneak.getKeyCode()) && !mc.thePlayer.isInWater()
                && !mc.thePlayer.isInLava() && !((IAccessorEntity) mc.thePlayer).getIsInWeb();
    }

    private boolean canBoostLegit() {
        if (!canBoost()) return false;
        if (atlas.util.Auras.target() != null) return false;
        if (this.onlyJumping.getValue()) {
            return mc.gameSettings.keyBindJump.isKeyDown();
        }
        return true;
    }

    private boolean isOnlyForward() {
        return mc.gameSettings.keyBindForward.isKeyDown()
                && !mc.gameSettings.keyBindLeft.isKeyDown()
                && !mc.gameSettings.keyBindRight.isKeyDown()
                && !mc.gameSettings.keyBindBack.isKeyDown();
    }

    public boolean isBoosting() {
        return boosting && mode.getModeString().equals("legit")
                && blockPlacements.getValue() == 0;
    }

    public float getSilentYaw() {
        return cachedSilentYaw;
    }

    public Speed() {
        super("Speed", false, false, "Increases movement speed with multiple bypass modes.");
    }

    @Override
    public void onEnabled() {
        speedOffTicks = 0;
        vulcanJumps = 0;
        vulcanJumped = false;
        blocksmcSpeed = 0.0;
        blocksmcReset = true;
    }

    @Override
    public String[] getSuffix() {
        return new String[]{this.mode.getModeString()};
    }

    private double predictedMotion(double motion, int ticks) {
        double predicted = motion;
        for (int i = 0; i < ticks; i++) {
            predicted = (predicted - 0.08) * 0.98;
        }
        return predicted;
    }

    private void applySpeedTimer() {
        if (mc.thePlayer == null) return;
        net.minecraft.util.Timer timer = ((IAccessorMinecraft) mc).getTimer();
        if (timer == null) return;
        if (this.mode.getValue() >= 2 && this.mode.getValue() < LOW_CEILING && this.speedTimer.getValue() != 1.0F && canBoost()) {
            atlas.util.TimerControl.set(this, this.speedTimer.getValue());
        } else if (timer.timerSpeed != 1.0F) {
            atlas.util.TimerControl.release(this);
        }
    }

    @EventTarget(Priority.LOW)
    public void onUpdate(UpdateEvent event) {
        if (!this.isEnabled()) return;
        if (event.getType() != EventType.PRE) return;
        if (mc.thePlayer == null) return;

        if (mc.thePlayer.onGround) {
            speedOffTicks = 0;
        } else {
            speedOffTicks++;
        }
        if (this.mode.getValue() >= 2 && this.mode.getValue() != NCP_LIMIT) {
            applySpeedTimer();
        }

        if (this.mode.getModeString().equals("legit")) {
            if (!canBoostLegit()) {
                boosting = false;
                cachedSilentYaw = Float.NaN;
                wasOnGround = mc.thePlayer.onGround;
                return;
            }

            boolean onGround = mc.thePlayer.onGround;

            if (!onGround && wasOnGround && isOnlyForward()) {
                boosting = true;
            }

            if (onGround) {
                boosting = false;
                cachedSilentYaw = Float.NaN;
            }

            if (boosting && isOnlyForward()) {
                float realYaw = event.getNewYaw();
                float realPitch = event.getNewPitch();
                float quantized = RotationUtil.quantizeAngle(realYaw + 45.0F);
                cachedSilentYaw = quantized;
                event.setRotation(quantized, realPitch, 1);
                event.setPervRotation(quantized, 1);
            } else if (boosting) {
                boosting = false;
                cachedSilentYaw = Float.NaN;
            }

            wasOnGround = onGround;
        }
    }

    @EventTarget
    public void onTick(TickEvent event) {
        if (event.getType() != EventType.PRE || mc.thePlayer == null || mc.theWorld == null || !this.isEnabled()) return;
        this.potion.tick();
        if (this.mode.getValue() == OWN_CEILING) {
            this.own.tick(this.canBoost());
        } else if (this.mode.getValue() == NCP_LIMIT) {
            this.limit.timer(this, this.ncpTimer.getValue() && this.canBoost());
        } else if (this.mode.getValue() == PULSE) {
            this.pulse.tick(this.canPulse() && mc.currentScreen == null && !mc.thePlayer.isUsingItem());
        }
    }

    @EventTarget
    public void onPacket(PacketEvent event) {
        if (event.getType() == EventType.RECEIVE && event.getPacket() instanceof S08PacketPlayerPosLook) {
            this.own.pulledBack();
        }
        this.potion.packet(event);
        this.own.packet(event);
    }

    @EventTarget(Priority.LOW)
    public void onMoveInput(MoveInputEvent event) {
        if (!this.isEnabled()) return;
        if (this.mode.getValue() == OWN_CEILING) {
            this.own.input();
            return;
        }
        if (this.mode.getValue() == PULSE) {
            this.pulse.input();
            return;
        }
        if (this.limits()) {
            if (this.mode.getValue() == NCP_LIMIT && this.canBoost()) {
                mc.thePlayer.movementInput.jump = false;
            } else if (this.canBoost() && mc.thePlayer.onGround && (this.mode.getValue() == CHEST_SIDE || this.limit.isOpen())) {
                ((atlas.mixin.IAccessorEntityLivingBase) mc.thePlayer).setJumpTicks(0);
                mc.thePlayer.movementInput.jump = true;
            }
            return;
        }
        if (!this.mode.getModeString().equals("legit")) return;
        if (!canBoostLegit()) return;
        if (mc.thePlayer.onGround) return;

        if (boosting && RotationState.isActived() && MoveUtil.isForwardPressed()) {
            MoveUtil.fixStrafe(RotationState.getSmoothedYaw());
        }
    }

    @EventTarget(Priority.LOW)
    public void onStrafe(StrafeEvent event) {
        if (!this.isEnabled()) return;

        if (this.limits()) {
            this.strafeAtLimit(event);
        } else if (this.mode.getValue() == PULSE) {
            this.pulse.strafe();
        } else if (this.mode.getModeString().equals("default") && canBoost()) {
            runDefault(event);
        } else if (this.mode.getValue() == 2 && canBoost()) {
            runPolar(event);
        } else if (this.mode.getValue() == 3 && canBoost()) {
            runVulcan(event);
        } else if (this.mode.getValue() == 4 && canBoost()) {
            runGrimAC(event);
        } else if (this.mode.getValue() == 5 && canBoost()) {
            runIntave(event);
        } else if (this.mode.getValue() == 6 && canBoost()) {
            runBlocksMC(event);
        } else if (this.mode.getValue() == 7 && canBoost()) {
            runHypixel(event, false);
        } else if (this.mode.getValue() == 8 && canBoost()) {
            runHypixel(event, true);
        } else if (this.mode.getValue() == 9 && canBoost()) {
            runMatrix(event);
        } else if (this.mode.getValue() == 10 && canBoost()) {
            runStrafe(event);
        } else if (this.mode.getValue() == 11 && canBoost()) {
            runVanilla(event);
        } else if (this.mode.getModeString().equals("legit") && canBoostLegit()) {
            if (!this.onlyJumping.getValue() && mc.thePlayer.onGround && MoveUtil.isForwardPressed()) {
                mc.thePlayer.jump();
            }
        }
    }

    @EventTarget(Priority.LOW)
    public void onLivingUpdate(LivingUpdateEvent event) {
        if (!this.isEnabled()) return;
        if (mc.thePlayer == null) return;
        if (this.mode.getValue() == OWN_CEILING) {
            this.own.step();
            return;
        }
        if (this.mode.getValue() == PULSE) {
            this.pulse.step();
            return;
        }
        if (this.limits()) return;
        if (this.mode.getValue() == LOW_CEILING) {
            if (this.canBoost() && mc.thePlayer.onGround && mc.thePlayer.isSprinting() && this.underLowCeiling()) {
                ((atlas.mixin.IAccessorEntityLivingBase) mc.thePlayer).setJumpTicks(0);
                mc.thePlayer.movementInput.jump = true;
            }
            return;
        }

        if (this.mode.getModeString().equals("default") && canBoost()) {
            mc.thePlayer.movementInput.jump = false;
        } else if (this.mode.getValue() >= 2 && canBoost()) {
            if (this.mode.getValue() == 4 && this.grimAutoJump.getValue()) {
                mc.thePlayer.movementInput.jump = MoveUtil.isForwardPressed();
            } else {
                mc.thePlayer.movementInput.jump = false;
            }
        }
    }

    private void runDefault(StrafeEvent event) {
        if (mc.thePlayer.onGround) {
            mc.thePlayer.motionY = 0.42F;
            MoveUtil.setSpeed(
                    MoveUtil.getJumpMotion() * (double) this.multiplier.getValue().floatValue(),
                    MoveUtil.getMoveYaw()
            );
        } else {
            if (this.friction.getValue() != 1.0F) {
                event.setFriction(event.getFriction() * this.friction.getValue());
            }
            if (this.strafe.getValue() > 0) {
                double speed = MoveUtil.getSpeed();
                MoveUtil.setSpeed(speed * (double) ((float) (100 - this.strafe.getValue()) / 100.0F), MoveUtil.getDirectionYaw());
                MoveUtil.addSpeed(
                        speed * (double) ((float) this.strafe.getValue().intValue() / 100.0F), MoveUtil.getMoveYaw()
                );
                MoveUtil.setSpeed(speed);
            }
        }
    }

    // Ported from Miau PolarSpeed.java
    private void runPolar(StrafeEvent event) {
        if (mc.thePlayer.onGround) {
            if (MoveUtil.isForwardPressed()) {
                mc.thePlayer.jump();
            }
        } else {
            mc.thePlayer.movementInput.jump = false;
            float mult = speedOffTicks == 1 ? 1.0020001F : 1.0030001F;
            mc.thePlayer.motionX *= mult;
            mc.thePlayer.motionZ *= mult;
            if (speedOffTicks == 5) {
                mc.thePlayer.motionY -= 0.008;
            }
        }
    }

    // Ported from Miau VulcanSpeed.java and Raven VulcanSpeed.java
    private void runVulcan(StrafeEvent event) {
        if (mc.thePlayer.onGround) {
            speedOffTicks = 0;
            if (MoveUtil.isForwardPressed()) {
                mc.thePlayer.jump();
                vulcanJumps++;
                vulcanJumped = true;
                if (mc.thePlayer.isPotionActive(Potion.moveSpeed)) {
                    MoveUtil.setSpeed(0.6, MoveUtil.getMoveYaw());
                } else {
                    MoveUtil.setSpeed(0.485, MoveUtil.getMoveYaw());
                }
            }
            mc.thePlayer.movementInput.jump = false;
        } else if (vulcanJumped) {
            if (speedOffTicks == 1 || speedOffTicks == 2) {
                MoveUtil.setSpeed(MoveUtil.getSpeed(), MoveUtil.getMoveYaw());
            } else if (speedOffTicks == 5) {
                mc.thePlayer.motionY = predictedMotion(mc.thePlayer.motionY, vulcanLowHop.getValue().intValue());
            } else if (speedOffTicks == 8 || speedOffTicks == 9) {
                MoveUtil.setSpeed(MoveUtil.getSpeed(), MoveUtil.getMoveYaw());
            }
        }
    }

    // Ported from Raven GrimACSpeed.java
    private void runGrimAC(StrafeEvent event) {
        if (!MoveUtil.isForwardPressed()) return;
        AxisAlignedBB playerBox = mc.thePlayer.getEntityBoundingBox().expand(1.0, 1.0, 1.0);
        int c = 0;
        for (Object o : mc.theWorld.loadedEntityList) {
            if (!(o instanceof Entity)) continue;
            Entity entity = (Entity) o;
            if (entity == mc.thePlayer || entity instanceof EntityArmorStand) continue;
            if (!(entity instanceof EntityLivingBase) && !(entity instanceof EntityBoat)
                    && !(entity instanceof EntityMinecart) && !(entity instanceof EntityFishHook)) continue;
            if (entity.getEntityId() == -8 || entity.getEntityId() == -1337) continue;
            if (playerBox.intersectsWith(entity.getEntityBoundingBox())) {
                c++;
            }
        }
        if (c > 0) {
            double offset = Math.min((double) c, (double) grimAmount.getValue()) * 0.04;
            MoveUtil.addSpeed(offset, MoveUtil.getMoveYaw());
        }
    }

    // Ported from Raven IntaveSpeed.java
    private void runIntave(StrafeEvent event) {
        if (mc.thePlayer.onGround) {
            if (MoveUtil.isForwardPressed()) {
                mc.thePlayer.jump();
                if (mc.thePlayer.isSprinting()) {
                    MoveUtil.setSpeed(0.29, MoveUtil.getMoveYaw());
                }
            }
            mc.thePlayer.movementInput.jump = false;
        } else if (this.intaveAir.getValue() && mc.thePlayer.motionY > 0.003 && mc.thePlayer.isSprinting()) {
            mc.thePlayer.motionX *= 1.0015;
            mc.thePlayer.motionZ *= 1.0015;
        }
    }

    // Ported from Raven BlocksMCSpeed.java
    private void runBlocksMC(StrafeEvent event) {
        double base = MoveUtil.getAllowedHorizontalDistance();
        boolean potionActive = mc.thePlayer.isPotionActive(Potion.moveSpeed);
        if (MoveUtil.isForwardPressed()) {
            if (speedOffTicks == 0) {
                mc.thePlayer.motionY = 0.42;
                blocksmcSpeed = base * (potionActive ? 1.4 : (double) blocksmcBoost.getValue());
            } else if (speedOffTicks == 1) {
                blocksmcSpeed -= 0.8 * (blocksmcSpeed - base);
            } else {
                blocksmcSpeed -= blocksmcSpeed / 159.9;
            }
            blocksmcReset = false;
        } else if (!blocksmcReset) {
            blocksmcSpeed = 0.0;
            blocksmcReset = true;
            blocksmcSpeed = base;
        }
        if (mc.thePlayer.isCollidedHorizontally) {
            blocksmcSpeed = base;
        }
        MoveUtil.setSpeed(Math.max(blocksmcSpeed, base), MoveUtil.getMoveYaw());
    }

    private void runHypixel(StrafeEvent event, boolean low) {
        double base = MoveUtil.getAllowedHorizontalDistance();
        if (mc.thePlayer.onGround && MoveUtil.isForwardPressed()) {
            mc.thePlayer.jump();
            MoveUtil.setSpeed(base * (double) hypixelBoost.getValue(), MoveUtil.getMoveYaw());
        } else if (!mc.thePlayer.onGround) {
            mc.thePlayer.movementInput.jump = false;
            if (low && speedOffTicks == 5) {
                mc.thePlayer.motionY -= 0.008;
            }
        }
    }

    private void runMatrix(StrafeEvent event) {
        if (mc.thePlayer.onGround) {
            if (MoveUtil.isForwardPressed()) {
                mc.thePlayer.jump();
            }
        } else {
            mc.thePlayer.movementInput.jump = false;
            float glide = matrixGlide.getValue();
            mc.thePlayer.motionX *= glide;
            mc.thePlayer.motionZ *= glide;
        }
    }

    private void runStrafe(StrafeEvent event) {
        if (mc.thePlayer.onGround) {
            if (MoveUtil.isForwardPressed()) {
                mc.thePlayer.jump();
            }
        } else {
            mc.thePlayer.movementInput.jump = false;
            MoveUtil.setSpeed(boosted(MoveUtil.getSpeed(), strafeBoost.getValue()), MoveUtil.getMoveYaw());
        }
    }

    static double boosted(double speed, double boost) {
        return Math.min(speed * boost, Math.max(speed, MAX_STRAFE_SPEED));
    }

    private static final double MAX_STRAFE_SPEED = 3.0;

    private void runVanilla(StrafeEvent event) {
        if (mc.thePlayer.onGround && MoveUtil.isForwardPressed()) {
            mc.thePlayer.jump();
        } else {
            mc.thePlayer.movementInput.jump = false;
        }
    }

    @Override
    public void onDisabled() {
        this.own.stop();
        this.pulse.reset();
        this.limit.reset(this);
        this.potion.stop();
        boosting = false;
        wasOnGround = false;
        cachedSilentYaw = Float.NaN;
        speedOffTicks = 0;
        vulcanJumps = 0;
        vulcanJumped = false;
        blocksmcSpeed = 0.0;
        blocksmcReset = true;

        net.minecraft.util.Timer timer = ((IAccessorMinecraft) mc).getTimer();
        if (timer != null && timer.timerSpeed != 1.0F) {
            atlas.util.TimerControl.release(this);
        }
    }

    @Override
    public void verifyValue(String mode) {
        this.own.stop();
        this.limit.reset(this);
        this.pulse.reset();
        if (mc.thePlayer != null) {
            net.minecraft.util.Timer timer = ((IAccessorMinecraft) mc).getTimer();
            if (timer != null && timer.timerSpeed != 1.0F) {
                atlas.util.TimerControl.release(this);
            }
        }
    }
}
