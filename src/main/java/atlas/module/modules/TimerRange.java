package atlas.module.modules;

import atlas.event.EventTarget;
import atlas.event.types.EventType;
import atlas.events.AttackEvent;
import atlas.events.LoadWorldEvent;
import atlas.events.PacketEvent;
import atlas.events.Render3DEvent;
import atlas.events.TickEvent;
import atlas.module.Module;
import atlas.module.modules.BackTrack;
import atlas.property.properties.BooleanProperty;
import atlas.property.properties.FloatProperty;
import atlas.property.properties.IntProperty;
import atlas.property.properties.ModeProperty;
import atlas.util.client.ChatUtil;
import atlas.util.RandomUtil;
import atlas.util.RenderUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C07PacketPlayerDigging;
import net.minecraft.network.play.client.C12PacketUpdateSign;
import net.minecraft.network.play.client.C19PacketResourcePackStatus;
import net.minecraft.network.play.server.S06PacketUpdateHealth;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.network.play.server.S12PacketEntityVelocity;
import net.minecraft.network.play.server.S27PacketExplosion;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;

import java.awt.Color;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

public class TimerRange extends Module {
   private static final Minecraft mc = Minecraft.getMinecraft();

   public final ModeProperty timerBoostMode = new ModeProperty("mode", 2, new String[]{"NORMAL", "SMART", "MODERN", "SLINKY", "LEGIT", "BANK"});
   static final int MODE_SLINKY = 3;
   static final int MODE_LEGIT = 4;

   static final int MODE_BANK = 5;
   private final java.util.function.BooleanSupplier ours = () -> timerBoostMode.getValue() < MODE_SLINKY;
   private final java.util.function.BooleanSupplier slinkyModes = () -> timerBoostMode.getValue() >= MODE_SLINKY;
   public final FloatProperty slMinDist = new FloatProperty("min-dist", 2.77F, 2.0F, 2.9F, slinkyModes);
   public final IntProperty slDuration = new IntProperty("duration", 1, 1, 10, () -> timerBoostMode.getValue() == MODE_SLINKY || timerBoostMode.getValue() == MODE_BANK);
   public final IntProperty slDurationLegit = new IntProperty("duration-legit", 2, 1, 4, () -> timerBoostMode.getValue() == MODE_LEGIT);
   public final FloatProperty slCooldown = new FloatProperty("cooldown", 0.15F, 0.1F, 5.0F, slinkyModes);

   public final FloatProperty slCooldownRandom = new FloatProperty("cooldown-random", 0.4F, 0.0F, 2.0F, slinkyModes);
   public final BooleanProperty slBlockWhileFrozen = new BooleanProperty("block-while-frozen", true, () -> timerBoostMode.getValue() == MODE_SLINKY);
   public final BooleanProperty slRequireMouse = new BooleanProperty("require-mouse-pressed", true, slinkyModes);
   public final BooleanProperty slRequireWeapon = new BooleanProperty("require-weapon", true, slinkyModes);
   public final BooleanProperty slRequireNotUsing = new BooleanProperty("require-not-using-item", true, slinkyModes);

   public final FloatProperty bankSpeed = new FloatProperty("save-speed", 0.8F, 0.6F, 0.95F, () -> timerBoostMode.getValue() == MODE_BANK);
   public final BooleanProperty bankInFight = new BooleanProperty("save-in-fight", false, () -> timerBoostMode.getValue() == MODE_BANK);
   private final TimerRangeSlinky slinky = new TimerRangeSlinky(this);
   public final IntProperty ticksValue = new IntProperty("ticks", 10, 1, 20, ours);

   public final IntProperty maxTargetHurt = new IntProperty("max-target-hurt", 3, 0, 10, ours);

   public final FloatProperty timerBoostValue = new FloatProperty("timer-boost", 1.5F, 0.01F, 35.0F, ours);
   public final FloatProperty boostDelayMin = new FloatProperty("boost-delay-min", 0.5F, 0.1F, 1.0F, ours);
   public final FloatProperty boostDelayMax = new FloatProperty("boost-delay-max", 0.55F, 0.1F, 1.0F, ours);

   public final FloatProperty timerChargedValue = new FloatProperty("timer-charged", 0.45F, 0.05F, 5.0F, ours);
   public final FloatProperty chargedDelayMin = new FloatProperty("charged-delay-min", 0.75F, 0.1F, 1.0F, ours);
   public final FloatProperty chargedDelayMax = new FloatProperty("charged-delay-max", 0.9F, 0.1F, 1.0F, ours);

   public final FloatProperty rangeValue = new FloatProperty("range", 3.5F, 1.0F, 5.0F, () -> timerBoostMode.getValue() == 0);
   public final IntProperty cooldownTickValue = new IntProperty("cooldown-tick", 10, 1, 50, () -> timerBoostMode.getValue() == 0);

   public final FloatProperty minRange = new FloatProperty("min-range", 2.5F, 2.0F, 8.0F, () -> timerBoostMode.getValue() != 0 && timerBoostMode.getValue() < MODE_SLINKY);
   public final FloatProperty maxRange = new FloatProperty("max-range", 3.0F, 2.0F, 8.0F, () -> timerBoostMode.getValue() != 0 && timerBoostMode.getValue() < MODE_SLINKY);
   public final FloatProperty scanRange = new FloatProperty("scan-range", 8.0F, 2.0F, 12.0F, () -> timerBoostMode.getValue() != 0 && timerBoostMode.getValue() < MODE_SLINKY);

   public final IntProperty minTickDelay = new IntProperty("min-tick-delay", 30, 1, 200, () -> timerBoostMode.getValue() != 0 && timerBoostMode.getValue() < MODE_SLINKY);
   public final IntProperty maxTickDelay = new IntProperty("max-tick-delay", 60, 1, 200, () -> timerBoostMode.getValue() != 0 && timerBoostMode.getValue() < MODE_SLINKY);

   public final BooleanProperty blink = new BooleanProperty("blink", false, ours);
   public final IntProperty predictClientMovement = new IntProperty("predict-client-movement", 2, 0, 5, ours);
   public final FloatProperty predictEnemyPosition = new FloatProperty("predict-enemy-position", 1.5F, -1.0F, 2.0F, ours);
   public final FloatProperty maxAngleDifference = new FloatProperty("max-angle-difference", 5.0F, 5.0F, 90.0F, () -> timerBoostMode.getValue() == 2);

   public final ModeProperty markMode = new ModeProperty("mark", 0, new String[]{"OFF", "BOX", "PLATFORM"}, () -> timerBoostMode.getValue() == 2);
   public final BooleanProperty outline = new BooleanProperty("outline", false, () -> timerBoostMode.getValue() == 2 && markMode.getValue() == 1);

   public final BooleanProperty onLiquid = new BooleanProperty("on-liquid", false, ours);
   public final BooleanProperty onForwardOnly = new BooleanProperty("on-forward-only", true, ours);
   public final BooleanProperty resetOnLagBack = new BooleanProperty("reset-on-lagback", false, ours);
   public final BooleanProperty resetOnKnockback = new BooleanProperty("reset-on-knockback", false, ours);
   public final BooleanProperty chatDebug = new BooleanProperty("chat-debug", true, () -> resetOnLagBack.getValue() || resetOnKnockback.getValue());

   private int playerTicks = 0;
   private int smartTick = 0;
   private int cooldownTick = 0;
   private float randomRange = 0f;

   private final Queue<Packet<?>> packetsReceived = new ConcurrentLinkedQueue<>();
   private boolean blinked = false;
   private boolean shouldReset = false;

   private volatile boolean resetFromPacket;
   private volatile String resetWhy = "";
   private boolean confirmTick = false;

   private boolean boosting = false;

   private volatile boolean lagbackStop;

   private int holdOff = 0;

   private int boostTicks = 0;
   private boolean confirmStop = false;
   private boolean confirmAttack = false;

   public TimerRange() {
      super("TimerRange", false);

      atlas.management.PacketHub.registerIncoming("TimerRange", () -> this.packetsReceived.size(), this::unblink);
   }

   @Override
   public void onDisabled() {
      slinky.reset();

      shouldResetTimer();
      setTimerSpeed(1f);
      resetFromPacket = false;
      unblink();
      smartTick = 0;
      cooldownTick = 0;
      playerTicks = 0;
      shouldReset = false;
      blinked = false;
      confirmTick = false;
      confirmStop = false;
      confirmAttack = false;
      lagbackStop = false;
      holdOff = 0;
      boostTicks = 0;
   }

   @EventTarget(whenDisabled = true)
   public void onLoadWorld(LoadWorldEvent event) {
      slinky.reset();

      if (event.isUnload()) {
         packetsReceived.clear();
      }
      drainReceived();
      blinked = false;
      if (boosting || atlas.util.TimerControl.owner() == this) {
         setTimerSpeed(1f);
      }
      resetFromPacket = false;
      smartTick = 0;
      cooldownTick = 0;
      playerTicks = 0;
      shouldReset = false;
      confirmTick = false;
      confirmStop = false;
      confirmAttack = false;
      lagbackStop = false;
      holdOff = 0;
      boostTicks = 0;
   }

   @EventTarget
   public void onAttack(AttackEvent event) {
      if (!this.isEnabled() || mc.thePlayer == null) return;
      if (slinkyModes.getAsBoolean()) return;

      if (!(event.getTarget() instanceof EntityLivingBase) && playerTicks >= 1) {
         shouldResetTimer();
         return;
      } else {
         confirmAttack = true;
      }

      if (!(event.getTarget() instanceof EntityLivingBase)) return;
      EntityLivingBase targetEntity = (EntityLivingBase) event.getTarget();

      float entityDistance = mc.thePlayer.getDistanceToEntity(targetEntity);
      int randomTickDelay = RandomUtil.nextInt(minTickDelay.getValue(), maxTickDelay.getValue());

      boolean shouldReturn = BackTrack.runWithNearestTrackedDistance(targetEntity, () -> !updateDistance(targetEntity));

      if (shouldReturn || (mc.thePlayer.isInWater() && !onLiquid.getValue()) || (mc.thePlayer.isInLava() && !onLiquid.getValue())) {
         return;
      }

      smartTick++;
      cooldownTick++;

      boolean shouldSlowed = false;
      if (timerBoostMode.getValue() == 0) {
         shouldSlowed = cooldownTick >= cooldownTickValue.getValue() && entityDistance <= rangeValue.getValue();
      } else if (timerBoostMode.getValue() == 1) {
         shouldSlowed = smartTick >= randomTickDelay && entityDistance <= randomRange;
      }

      if (shouldSlowed && confirmAttack && holdOff <= 0 && hittable(targetEntity)) {
         if (updateDistance(targetEntity)) {
            confirmAttack = false;
            playerTicks = ticksValue.getValue();
            cooldownTick = 0;
            smartTick = 0;
         }
      } else {
         shouldResetTimer();
      }
   }

   @EventTarget
   public void onTick(TickEvent event) {
      if (!this.isEnabled()) return;
      if (slinkyModes.getAsBoolean()) {
         if (event.getType() == EventType.PRE) {
            slinky.tick();
         }
         return;
      }
      if (event.getType() == EventType.PRE) {
         if (lagbackStop) {
            lagbackStop = false;
            playerTicks = 0;
            confirmTick = false;
            confirmAttack = false;
            smartTick = 0;
            cooldownTick = 0;
            holdOff = HOLD_OFF_TICKS;
            shouldResetTimer();
            if (blink.getValue() && blinked) {
               unblink();
            }
         } else if (holdOff > 0) {
            holdOff--;
         }

         if (boosting) {
            boostTicks++;
            if (playerTicks <= 0 && boostTicks > 1 || boostTicks > ticksValue.getValue() + 2) {
               playerTicks = 0;
               shouldResetTimer();
            }
         } else {
            boostTicks = 0;
         }
      }
      if (event.getType() == EventType.PRE && resetFromPacket) {
         resetFromPacket = false;
         shouldResetTimer();
         if (shouldReset) {
            if (chatDebug.getValue()) ChatUtil.sendFormatted("§c[TimerRange] §f" + resetWhy + " Received | AnimationTimer Reset");
            shouldReset = false;
         }
      }
      if (event.getType() == EventType.PRE) {
         float timerBoost = RandomUtil.nextFloat(boostDelayMin.getValue(), boostDelayMax.getValue());
         float charged = RandomUtil.nextFloat(chargedDelayMin.getValue(), chargedDelayMax.getValue());

         if (mc.thePlayer != null && mc.theWorld != null) {
            randomRange = RandomUtil.nextFloat(minRange.getValue(), maxRange.getValue());
         }

         if (playerTicks <= 0 || confirmStop) {
            shouldResetTimer();
            if (blink.getValue() && blinked) {
               unblink();
               blinked = false;
            }
         } else {
            double tickProgress = (double) playerTicks / (double) ticksValue.getValue();
            float playerSpeed = 1f;
            if (tickProgress < timerBoost) {
               playerSpeed = timerBoostValue.getValue();
            } else if (tickProgress < charged) {
               playerSpeed = timerChargedValue.getValue();
            }

            float speedAdjustment = playerSpeed >= 0 ? playerSpeed : 1f + ticksValue.getValue() - playerTicks;

            setTimerSpeed(Math.max(speedAdjustment, 0f));
            playerTicks--;
         }

         if (timerBoostMode.getValue() != 2) return;
         EntityLivingBase nearbyEntity = getNearestEntityInRange();
         if (nearbyEntity == null) return;

         int randomTickDelay = RandomUtil.nextInt(minTickDelay.getValue(), maxTickDelay.getValue());

         boolean shouldReturn2 = BackTrack.runWithNearestTrackedDistance(nearbyEntity, () -> !updateDistance(nearbyEntity));

         if (shouldReturn2 || (mc.thePlayer.isInWater() && !onLiquid.getValue()) || (mc.thePlayer.isInLava() && !onLiquid.getValue())) {
            return;
         }

         if (isPlayerMoving()) {
            smartTick++;
            if (smartTick >= randomTickDelay) {
               confirmTick = true;
               smartTick = 0;
            }
         } else {
            smartTick = 0;
         }

         if (isPlayerMoving() && !confirmStop) {
            if (isLookingOnEntities(nearbyEntity, maxAngleDifference.getValue())) {
               float entityDistance = mc.thePlayer.getDistanceToEntity(nearbyEntity);
               if (confirmTick && holdOff <= 0 && entityDistance >= randomRange && entityDistance <= maxRange.getValue()
                       && hittable(nearbyEntity)) {
                  if (updateDistance(nearbyEntity)) {
                     playerTicks = ticksValue.getValue();
                     confirmTick = false;
                  }
               }
            } else {
               shouldResetTimer();
            }
         } else {
            shouldResetTimer();
         }
      } else if (event.getType() == EventType.POST && blink.getValue()) {
         drainReceived();
      }
   }

   @EventTarget
   public void onPacket(PacketEvent event) {
      if (!this.isEnabled() || mc.thePlayer == null || mc.thePlayer.isDead) return;
      Packet<?> packet = event.getPacket();
      if (slinkyModes.getAsBoolean()) {
         if (event.getType() == EventType.SEND) {
            slinky.onPacket(event);
         } else if (packet instanceof S08PacketPlayerPosLook) {
            mc.addScheduledTask(slinky::interrupt);
            mc.addScheduledTask(slinky::pulledBack);
         }
         return;
      }

      if (blink.getValue()) {
         if (playerTicks > 0 && !blinked) {
            blinked = true;
         }

         if (blinked && event.getType() == EventType.RECEIVE) {
            if (atlas.module.extra.PacketQueue.endsWorld(packet)) {
               unblink();
               return;
            }
            if (packet instanceof S08PacketPlayerPosLook || packet instanceof S27PacketExplosion || packet instanceof S06PacketUpdateHealth) {
               if (packet instanceof S27PacketExplosion) {
                  S27PacketExplosion expl = (S27PacketExplosion) packet;
                  if (expl.func_149149_c() != 0f || expl.func_149144_d() != 0f || expl.func_149147_e() != 0f) {
                     unblink();
                     return;
                  }
               } else if (packet instanceof S06PacketUpdateHealth) {
                  if (((S06PacketUpdateHealth) packet).getHealth() < mc.thePlayer.getHealth()) {
                     unblink();
                     return;
                  }
               } else {
                  unblink();
                  return;
               }
            }

            if (atlas.management.PacketHub.take(event, "TimerRange")) {
               packetsReceived.add(packet);
            }
         }

         if (blinked && event.getType() == EventType.SEND) {
            if (packet instanceof C07PacketPlayerDigging || packet instanceof C12PacketUpdateSign || packet instanceof C19PacketResourcePackStatus) {
               unblink();
            }
         }
      }

      if (event.getType() == EventType.RECEIVE && packet instanceof S08PacketPlayerPosLook) {
         lagbackStop = true;
      }
      if (event.getType() == EventType.RECEIVE) {
         if (resetOnLagBack.getValue() && packet instanceof S08PacketPlayerPosLook) {
            resetFromPacket = true;
            resetWhy = "Lagback";
         }

         if (resetOnKnockback.getValue() && packet instanceof S12PacketEntityVelocity && mc.thePlayer != null) {
            if (((S12PacketEntityVelocity) packet).getEntityID() == mc.thePlayer.getEntityId()) {
               resetFromPacket = true;
               resetWhy = "Knockback";
            }
         }
      }
   }

   @EventTarget
   public void onRender3D(Render3DEvent event) {
      if (this.isEnabled() && slinkyModes.getAsBoolean()) {
         slinky.frame(((atlas.mixin.IAccessorMinecraft) mc).getTimer().renderPartialTicks);
         return;
      }
      if (!this.isEnabled() || mc.thePlayer == null || mc.getRenderManager() == null || timerBoostMode.getValue() != 2 || markMode.getValue() == 0) return;

      EntityLivingBase nearbyEntity = getNearestEntityInRange();
      if (nearbyEntity != null && mc.thePlayer.getDistanceToEntity(nearbyEntity) <= scanRange.getValue()) {
         Color color = isLookingOnEntities(nearbyEntity, maxAngleDifference.getValue())
                 ? new Color(37, 126, 255, 70)
                 : new Color(210, 60, 60, 70);

         float partialTicks = event.getPartialTicks();
         double x = nearbyEntity.lastTickPosX + (nearbyEntity.posX - nearbyEntity.lastTickPosX) * partialTicks - mc.getRenderManager().viewerPosX;
         double y = nearbyEntity.lastTickPosY + (nearbyEntity.posY - nearbyEntity.lastTickPosY) * partialTicks - mc.getRenderManager().viewerPosY;
         double z = nearbyEntity.lastTickPosZ + (nearbyEntity.posZ - nearbyEntity.lastTickPosZ) * partialTicks - mc.getRenderManager().viewerPosZ;

         float width = nearbyEntity.width / 2.0F;
         float height = nearbyEntity.height;

         net.minecraft.client.renderer.GlStateManager.enableBlend();
         net.minecraft.client.renderer.GlStateManager.blendFunc(770, 771);
         net.minecraft.client.renderer.GlStateManager.disableTexture2D();
         try {
            if (markMode.getValue() == 1) {
               AxisAlignedBB aabb = new AxisAlignedBB(x - width, y, z - width, x + width, y + height, z + width);
               RenderUtil.drawFilledBox(aabb, color.getRed(), color.getGreen(), color.getBlue(), color.getAlpha());
               if (outline.getValue()) {
                  RenderUtil.drawBoundingBox(aabb, color.getRed(), color.getGreen(), color.getBlue(), 255, 1.8F);
               }
            } else if (markMode.getValue() == 2) {
               AxisAlignedBB aabb = new AxisAlignedBB(x - width, y, z - width, x + width, y + 0.1D, z + width);
               RenderUtil.drawBoundingBox(aabb, color.getRed(), color.getGreen(), color.getBlue(), color.getAlpha(), 1.8F);
            }
         } finally {
            net.minecraft.client.renderer.GlStateManager.enableTexture2D();
            net.minecraft.client.renderer.GlStateManager.disableBlend();
         }
      }
   }

   private void unblink() {
      drainReceived();
      blinked = false;
   }

   @SuppressWarnings("unchecked")
   private void drainReceived() {
      if (packetsReceived.isEmpty()) return;
      Object connection = mc.getNetHandler();
      atlas.module.extra.PacketQueue.queueInOrder(packetsReceived::poll, held -> held, held -> connection);
   }

   private int modeBefore = 2;

   @Override
   public void verifyValue(String name) {
      if (!"mode".equals(name) || timerBoostMode.getValue() == modeBefore) return;
      modeBefore = timerBoostMode.getValue();
      if (!this.isEnabled()) return;
      slinky.reset();
      setTimerSpeed(1f);
      unblink();
      playerTicks = 0;
      smartTick = 0;
      cooldownTick = 0;
      confirmTick = false;
      confirmStop = false;
      confirmAttack = false;
      shouldReset = false;
   }

   public static boolean busy() {
      Module module = atlas.Atlas.moduleManager == null ? null : atlas.Atlas.moduleManager.getModule(TimerRange.class);
      if (!(module instanceof TimerRange) || !module.isEnabled()) {
         return false;
      }
      TimerRange range = (TimerRange) module;
      return range.slinkyModes.getAsBoolean() ? range.slinky.busy() : range.boosting || range.playerTicks > 0;
   }

   @Override
   public String[] getSuffix() {
      if (timerBoostMode.getValue() != MODE_BANK || mc.thePlayer == null) {
         return super.getSuffix();
      }
      String status = slinky.status();
      return status == null ? super.getSuffix() : new String[]{status};
   }

   private boolean isPlayerMoving() {
      if (!onForwardOnly.getValue()) {
         return mc.thePlayer.moveForward != 0f || mc.thePlayer.moveStrafing != 0f;
      } else {
         return mc.thePlayer.moveForward != 0f && mc.thePlayer.moveStrafing == 0f;
      }
   }

   private EntityLivingBase getNearestEntityInRange() {
      if (mc.theWorld == null || mc.thePlayer == null) return null;
      EntityLivingBase nearest = null;
      double minDst = Double.MAX_VALUE;

      for (Entity e : mc.theWorld.loadedEntityList) {
         if (e instanceof EntityPlayer && e != mc.thePlayer && !e.isDead) {
            double dst = mc.thePlayer.getDistanceToEntity(e);
            double maxCheck = timerBoostMode.getValue() == 0 ? rangeValue.getValue() : (scanRange.getValue() + randomRange);
            if (dst <= maxCheck && dst < minDst) {
               nearest = (EntityLivingBase) e;
               minDst = dst;
            }
         }
      }
      return nearest;
   }

   private boolean hittable(EntityLivingBase target) {
      return maxTargetHurt.getValue() >= 10 || target.hurtTime <= maxTargetHurt.getValue();
   }

   private void shouldResetTimer() {
      if (boosting || atlas.util.TimerControl.owner() == this) {
         setTimerSpeed(1f);
         shouldReset = true;
      }
   }

   private boolean updateDistance(Entity entity) {
      if (mc.thePlayer == null) return false;

      double predX = (entity.posX - entity.prevPosX) * (2 + predictEnemyPosition.getValue());
      double predY = (entity.posY - entity.prevPosY) * (2 + predictEnemyPosition.getValue());
      double predZ = (entity.posZ - entity.prevPosZ) * (2 + predictEnemyPosition.getValue());

      AxisAlignedBB boundingBox = entity.getEntityBoundingBox().offset(predX, predY, predZ);

      double clientX = mc.thePlayer.posX + (mc.thePlayer.motionX * predictClientMovement.getValue());
      double clientY = mc.thePlayer.posY + (mc.thePlayer.motionY * predictClientMovement.getValue());
      double clientZ = mc.thePlayer.posZ + (mc.thePlayer.motionZ * predictClientMovement.getValue());

      double dstX = Math.max(boundingBox.minX - clientX, Math.max(0, clientX - boundingBox.maxX));
      double dstY = Math.max(boundingBox.minY - clientY, Math.max(0, clientY - boundingBox.maxY));
      double dstZ = Math.max(boundingBox.minZ - clientZ, Math.max(0, clientZ - boundingBox.maxZ));

      double distance = Math.sqrt(dstX * dstX + dstY * dstY + dstZ * dstZ);
      double maxCheck = timerBoostMode.getValue() == 0 ? rangeValue.getValue() : randomRange;

      return distance <= maxCheck;
   }

   private boolean isLookingOnEntities(Entity entity, float maxAngleDiff) {
      if (entity == null || mc.thePlayer == null) return false;
      double diffX = entity.posX - mc.thePlayer.posX;
      double diffZ = entity.posZ - mc.thePlayer.posZ;
      float yaw = (float) (Math.atan2(diffZ, diffX) * 180.0 / Math.PI) - 90.0F;
      float yawDiff = Math.abs(MathHelper.wrapAngleTo180_float(mc.thePlayer.rotationYaw - yaw));
      return yawDiff <= maxAngleDiff;
   }

   private void setTimerSpeed(float speed) {
      if (speed == 1f) {
         atlas.util.TimerControl.release(this);
         boosting = false;
         boostTicks = 0;
      } else {
         atlas.util.TimerControl.set(this, speed);
         boosting = true;
      }
   }

   static final int HOLD_OFF_TICKS = 20;

   private float getTimerSpeed() {
      net.minecraft.util.Timer timer = ((atlas.mixin.IAccessorMinecraft) mc).getTimer();
      return timer == null ? 1.0f : timer.timerSpeed;
   }
}
