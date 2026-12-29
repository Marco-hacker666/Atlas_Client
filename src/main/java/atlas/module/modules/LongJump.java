package atlas.module.modules;

import com.google.common.base.CaseFormat;
import atlas.Atlas;
import atlas.event.EventTarget;
import atlas.event.types.EventType;
import atlas.event.types.Priority;
import atlas.events.*;
import atlas.management.RotationState;
import atlas.mixin.IAccessorPlayerControllerMP;
import atlas.module.Module;
import atlas.property.properties.BooleanProperty;
import atlas.util.*;
import atlas.property.properties.FloatProperty;
import atlas.property.properties.IntProperty;
import atlas.property.properties.PercentProperty;
import atlas.property.properties.ModeProperty;
import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemFireball;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;

public class LongJump extends Module {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private final TimerUtil fireballTimer = new TimerUtil();
    private final TimerUtil jumpTimer = new TimerUtil();
    private boolean isJumping = false;
    private int tickCounter = 0;
    private int jumpModeStage = 0;
    private boolean readyToUseFireball = false;
    private boolean fireballLaunched = false;
    private int savedHotbarSlot = -1;
    public final ModeProperty mode = new ModeProperty("mode", 0, new String[]{"FIREBALL", "FIREBALL_MANUAL", "FIREBALL_HIGH", "FIREBALL_FLAT", "FIREBALL_PLAIN", "INTAVE_JUMP", "INTAVE_FIREBALL", "GRIM_FIREBALL", "GRIM_COPY", "FIREBALL_DRAG", "NCP_FIREBALL", "NCP_JUMP", "NCP_BOW"});
    public final FloatProperty motion = new FloatProperty("motion", 1.0F, 1.0F, 20.0F);
    public final FloatProperty speedMotion = new FloatProperty("speed-motion", 1.0F, 1.0F, 20.0F);
    public final PercentProperty strafe = new PercentProperty("strafe", 0);
    public final BooleanProperty onyaw = new BooleanProperty("yaw", false);
    public final BooleanProperty autolag = new BooleanProperty("AutoLag", false);

    private final PlainJump plain = new PlainJump(new PlainJump.Host() {
        @Override
        public String name() {
            return LongJump.this.getName();
        }

        @Override
        public void over() {
            LongJump.this.setEnabled(false);
        }

        @Override
        public int kind() {
            return LongJump.this.mode.getValue();
        }

        @Override
        public int airJumps() {
            return LongJump.this.airJumps.getValue();
        }

        @Override
        public boolean runUp() {
            return LongJump.this.runUp.getValue();
        }
    });

    private static final int GRIM_FIREBALL = 7;
    private final PushCopy copy = new PushCopy(this);
    public final IntProperty copies = new IntProperty("copies", 6, 1, 8, () -> this.copies());
    public final BooleanProperty runUp = new BooleanProperty("run-up", true, () -> this.mode.getValue() == 5);
    public final IntProperty airJumps = new IntProperty("air-jumps", 0, 0, 6, () -> this.mode.getValue() == 5 || this.mode.getValue() == 6);

    private static final int LIMIT = 9;
    private final LimitJump limit = new LimitJump(this);
    public final IntProperty bowShots = new IntProperty("bow-shots", 8, 1, 10, () -> this.mode.getValue() == LIMIT + 3);
    public final IntProperty bowHealth = new IntProperty("bow-min-health", 8, 2, 20, () -> this.mode.getValue() == LIMIT + 3);

    private boolean limits() {
        return this.mode.getValue() >= LIMIT;
    }

    private boolean copies() {
        return this.mode.getValue() >= GRIM_FIREBALL && !this.limits();
    }

    private boolean isPlain() {
        return this.mode.getValue() >= 4 && this.mode.getValue() < GRIM_FIREBALL;
    }

    private int findFireballInHotbar() {
        if (mc.thePlayer == null) {
            return -1;
        } else {
            for (int i = 0; i < 9; i++) {
                ItemStack stack = mc.thePlayer.inventory.getStackInSlot(i);
                if (stack != null && stack.getItem() instanceof ItemFireball) {
                    return i;
                }
            }
            return -1;
        }
    }

    private double getMotionFactor() {
        return MoveUtil.getSpeedLevel() > 0
                ? (double) this.speedMotion.getValue()
                : (double) this.motion.getValue();
    }

    public LongJump() {
        super("LongJump", false);
    }

    public boolean isAutoMode() {
        return this.mode.getValue() == 0 || this.mode.getValue() == 2 || this.mode.getValue() == 3;
    }

    public boolean isManualMode() {
        return this.mode.getValue() == 1;
    }

    public boolean isLongJumpMode() {
        return this.isAutoMode() || this.isManualMode();
    }

    public boolean canStartJump() {
        return !this.fireballTimer.hasTimeElapsed(1000L) && !this.isJumping;
    }

    public boolean isJumping() {
        return this.isJumping;
    }

    @EventTarget(Priority.HIGHEST)
    public void onKnockback(KnockbackEvent event) {
        if (this.isEnabled() && this.limits()) {
            this.limit.push(event);
            return;
        }
        if (this.isEnabled() && this.isPlain()) {
            this.plain.push();
            return;
        }
        if (this.isEnabled() && !event.isCancelled()) {
            if ((this.isManualMode() || this.isAutoMode()) && this.canStartJump()) {
                event.setCancelled(true);
                this.isJumping = true;
                this.tickCounter = 0;
            }
        }
    }

    @EventTarget(Priority.HIGHEST)
    public void onIncoming(PacketEvent event) {
        this.copy.packet(event);
    }

    @EventTarget(Priority.LOWEST)
    public void onKeys(MoveInputEvent event) {
        if (this.isEnabled() && this.copies()) {
            this.copy.input();
        } else if (this.isEnabled() && this.limits()) {
            this.limit.input();
        } else if (this.isEnabled() && this.isPlain()) {
            this.plain.input();
        }
    }

    @EventTarget(Priority.LOW)
    public void onLiving(LivingUpdateEvent event) {
        if (this.isEnabled() && this.isPlain()) {
            this.plain.step();
        }
    }

    private static final String MOVES = "LongJump moves";
    private boolean moving;

    private void moving() {
        boolean on = this.isEnabled() && (this.isPlain() && this.plain.running() || this.copies() && this.copy.running() || this.limits() && this.limit.running());
        if (on != this.moving) {
            this.moving = on;
            atlas.management.Arbiter.setCarried(MOVES, on);
            atlas.management.Arbiter.setCatching(MOVES, on);
        }
    }

    @EventTarget(Priority.HIGHEST)
    public void onTick(TickEvent event) {
        if (this.isEnabled() && this.limits()) {
            if (event.getType() == EventType.PRE && mc.thePlayer != null && mc.theWorld != null) {
                this.limit.tick();
                this.moving();
            }
            return;
        }
        if (this.isEnabled() && this.copies()) {
            if (event.getType() == EventType.PRE && mc.thePlayer != null && mc.theWorld != null) {
                this.copy.tick();
                this.moving();
            }
            return;
        }
        if (this.isEnabled() && this.isPlain()) {
            if (event.getType() == EventType.PRE && mc.thePlayer != null) {
                this.plain.tick();
                this.moving();
            }
            return;
        }
        if (this.isEnabled()) {
            switch (event.getType()) {
                case PRE:
                    if (this.isAutoMode() && !this.fireballLaunched && this.readyToUseFireball) {
                        int slot = this.findFireballInHotbar();
                        if (slot != -1) {
                            this.savedHotbarSlot = mc.thePlayer.inventory.currentItem;
                            mc.thePlayer.inventory.currentItem = slot;
                            ((IAccessorPlayerControllerMP) mc.playerController).callSyncCurrentPlayItem();
                            PacketUtil.sendPacket(new C08PacketPlayerBlockPlacement(mc.thePlayer.getHeldItem()));
                            this.fireballTimer.reset();
                            this.fireballLaunched = true;
                        }
                    }
                    break;
                case POST:
                    if (this.savedHotbarSlot != -1) {
                        mc.thePlayer.inventory.currentItem = this.savedHotbarSlot;
                        this.savedHotbarSlot = -1;
                    }
            }
        }
    }

    @EventTarget
    public void onLoadWorld(LoadWorldEvent event) {
        this.plain.world();
        this.copy.newWorld();
    }

    @EventTarget
    public void onUpdate(UpdateEvent event) {
        if (this.isEnabled() && this.isPlain()) {
            if (event.getType() == EventType.PRE) {
                this.plain.before();
            }
            return;
        }
        if (this.isEnabled() && event.getType() == EventType.PRE) {
            if (this.isLongJumpMode() && this.isJumping) {
                this.tickCounter++;
                if (this.tickCounter == 1) {
                    switch (this.mode.getValue()) {
                        case 0:
                        case 1:
                            this.jumpModeStage = 0;
                            break;
                        case 2:
                            this.jumpModeStage = 1;
                            break;
                        case 3:
                            this.jumpModeStage = MoveUtil.isForwardPressed() ? 2 : 1;
                    }
                }
                if (this.tickCounter == 2 && MoveUtil.isForwardPressed()) {
                    MoveUtil.setSpeed(MoveUtil.getSpeed() * this.getMotionFactor());
                }
                if (this.tickCounter >= 1 && this.tickCounter <= 30) {
                    switch (this.jumpModeStage) {
                        case 1:
                            if (this.tickCounter == 1) {
                                mc.thePlayer.motionY *= 0.75;
                            } else {
                                double motion = mc.thePlayer.motionY / 0.98F + 0.055;
                                if (motion > 0.0) {
                                    mc.thePlayer.motionY = motion;
                                }
                            }
                            break;
                        case 2:
                            if (this.tickCounter == 1) {
                                mc.thePlayer.motionY *= 0.75;
                            } else {
                                mc.thePlayer.motionY = 0.01 + (double) this.tickCounter * 0.003;
                            }
                    }
                }
                if (this.tickCounter >= 30) {
                    this.isJumping = false;
                    this.tickCounter = 0;
                    this.jumpModeStage = 0;
                    if (this.isAutoMode()) {
                        this.setEnabled(false);
                    }
                    return;
                }
            }
            if (this.isAutoMode() && !this.isJumping) {
                if (this.jumpTimer.hasTimeElapsed(1500L)) {
                    this.setEnabled(false);
                    return;
                }
                this.readyToUseFireball = true;
                float yaw = !onyaw.getValue()
                        ? mc.thePlayer.rotationYaw
                        : RotationUtil.quantizeAngle(mc.thePlayer.rotationYaw - 180.0F - RandomUtil.nextFloat(0.0F, 1.0F));

                float pitch = RotationUtil.quantizeAngle(89.0F + RandomUtil.nextFloat(-0.25F, 0.25F));

                event.setRotation(yaw, pitch, 4);
                event.setPervRotation(yaw, 4);
            }
        }
    }

    @EventTarget
    public void onMoveInput(MoveInputEvent event) {
        if (this.isEnabled() && this.isPlain()) {
            if (this.plain.jumps()) {
                mc.thePlayer.movementInput.jump = true;
            }
            return;
        }
        if (this.isEnabled()) {
            if (RotationState.isActived()
                    && RotationState.getPriority() == 4.0F
                    && MoveUtil.isForwardPressed()) {
                MoveUtil.fixStrafe(RotationState.getSmoothedYaw());
            }
        }
    }

    @EventTarget
    public void onStrafe(StrafeEvent event) {
        if (this.isEnabled() && this.limits()) {
            this.limit.strafe(event);
            return;
        }
        if (this.isEnabled() && this.isPlain()) {
            this.plain.strafe();
            return;
        }
        if (this.isEnabled()) {
            if (this.isLongJumpMode()
                    && this.isJumping
                    && this.tickCounter >= 5
                    && this.tickCounter <= 30
                    && this.strafe.getValue() > 0) {
                double speed = MoveUtil.getSpeed();
                MoveUtil.setSpeed(speed * (double) ((float) (100 - this.strafe.getValue()) / 100.0F), MoveUtil.getDirectionYaw());
                MoveUtil.addSpeed(
                        speed * (double) ((float) this.strafe.getValue() / 100.0F), MoveUtil.getMoveYaw()
                );
                MoveUtil.setSpeed(speed);
            }
        }
    }

    @EventTarget
    public void onKey(KeyEvent event) {
        if (!this.isEnabled() || mc.thePlayer == null) {
            return;
        }
        if (event.getKey() == mc.gameSettings.keyBindUseItem.getKeyCode()) {
            ItemStack stack = mc.thePlayer.inventory.getCurrentItem();
            if (stack != null && stack.getItem() instanceof ItemFireball) {
                this.fireballTimer.reset();
            }
        }
    }

    @EventTarget(value = Priority.HIGH, whenDisabled = true)
    public void onPacket(PacketEvent event) {
        if (event.getType() == EventType.RECEIVE && !event.isCancelled()) {
            if (event.getPacket() instanceof net.minecraft.network.play.server.S01PacketJoinGame) {
                this.plain.joined();
            } else if (event.getPacket() instanceof S08PacketPlayerPosLook) {
                this.isJumping = false;
                this.tickCounter = 0;
                this.jumpModeStage = 0;
                if (this.isAutoMode() || (this.isPlain() || this.limits()) && this.isEnabled()) {
                    this.setEnabled(false);
                }
            }
        }
    }

    private boolean startedServerLag;

    @Override
    public void onEnabled() {
        this.jumpTimer.reset();
        if (this.isPlain()) {
            if (mc.thePlayer != null) {
                this.plain.start(this.mode.getValue() != 5);
            }
            return;
        }
        if (this.limits()) {
            if (mc.thePlayer != null) {
                this.limit.start(LimitJump.Kind.values()[this.mode.getValue() - LIMIT]);
            }
            return;
        }
        if (this.copies()) {
            if (mc.thePlayer != null) {
                this.copy.start(this.mode.getValue() == GRIM_FIREBALL);
            }
            return;
        }
        if (this.isAutoMode() && this.findFireballInHotbar() == -1) {
            this.setEnabled(false);
            ChatUtil.sendFormatted(String.format("%s%s: &cNo fireball found in your hotbar!&r", Atlas.clientName, this.getName()));
        } else {
            if (autolag.getValue()) {
                Module serverLag = Atlas.moduleManager.modules.get(ServerLag.class);
                this.startedServerLag = !serverLag.isEnabled();
                serverLag.setEnabled(true);
            }
        }
    }

    @Override
    public void onDisabled() {
        if (this.savedHotbarSlot >= 0 && this.savedHotbarSlot < 9 && mc.thePlayer != null && mc.thePlayer.inventory.currentItem != this.savedHotbarSlot) {
            mc.thePlayer.inventory.currentItem = this.savedHotbarSlot;
        }
        this.savedHotbarSlot = -1;
        this.plain.end();
        this.copy.end();
        this.limit.end();
        this.moving();
        if (this.startedServerLag) {
            this.startedServerLag = false;
            Atlas.moduleManager.modules.get(ServerLag.class).setEnabled(false);
        }
        this.isJumping = false;
        this.tickCounter = 0;
        this.jumpModeStage = 0;
        this.readyToUseFireball = false;
        this.fireballLaunched = false;
    }

    @Override
    public String[] getSuffix() {
        String mode = this.mode.getModeString();
        return mode.startsWith("FIREBALL") ? new String[]{"Fireball"} : new String[]{CaseFormat.UPPER_UNDERSCORE.to(CaseFormat.UPPER_CAMEL, mode)};
    }
}
