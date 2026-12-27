package atlas.module.modules;

import atlas.Atlas;
import atlas.event.types.EventType;
import atlas.events.PacketEvent;
import atlas.events.StrafeEvent;
import atlas.management.Arbiter;
import atlas.management.RotationHelper;
import atlas.mixin.IAccessorEntityPlayerSP;
import atlas.util.ChatUtil;
import atlas.util.ForwardShot;
import atlas.util.HoverClock;
import atlas.util.KeyBindUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.init.Items;
import net.minecraft.item.ItemBow;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C0BPacketEntityAction;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;

final class BowFlight {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final double DROP = 3.0;

    private static final int DRAW = 4;
    private static final int TURN = 3;

    private static final float ASIDE = 50.0F;
    private static final double PUSH = 0.004;

    private static final int STEPS_MOST = 14;

    private static final int JUMP_RISES = 5;
    private int airborne;
    private static final int SAVED_MOST = 20;
    private float aimYaw;
    private float aimPitch;

    private static final int LOST = 45;
    private static final int PRIORITY = 3;

    private final HoverClock hover = new HoverClock();
    private double startY;
    private boolean drawing;
    private boolean shot;
    private int waited;
    private int missed;
    private int slotBefore = -1;
    private boolean useOwned;
    private volatile boolean pushed;
    private volatile boolean quiet;

    private boolean resuming;
    private volatile S08PacketPlayerPosLook unanswered;
    private float sentYaw;
    private float sentPitch;

    private volatile boolean untold;

    private boolean toldSprint;

    private boolean steppedSprint;

    BowFlight(Fly fly) {
        this.fly = fly;
    }

    void start() {
        this.reset();
        this.told = false;
        this.missed = 0;
        this.startY = mc.thePlayer.posY;
        this.toldSprint = this.steppedSprint = ((IAccessorEntityPlayerSP) mc.thePlayer).getServerSprintState();
        this.sentYaw = RotationHelper.serverYaw();
        this.sentPitch = RotationHelper.serverPitch();
    }

    private void reset() {
        this.hover.drop();
        this.quiet = false;
        this.pushed = false;
        this.drawing = false;
        this.shot = false;
        this.waited = 0;
        this.ahead = null;
        this.later = 0;
        this.releaseUse();
    }

    void stop() {
        if (mc.thePlayer != null) {
            this.tellAgain();
            if (this.hover.isOn()) {
                this.goOn();
            }
        }
        this.reset();
        this.slotBack();
        flying(false);
    }

    private void slotBack() {
        if (this.slotBefore >= 0 && mc.thePlayer != null) {
            mc.thePlayer.inventory.currentItem = this.slotBefore;
        }
        this.slotBefore = -1;
    }

    private void releaseUse() {
        if (this.useOwned) {
            this.useOwned = false;
            KeyBindUtil.updateKeyState(mc.gameSettings.keyBindUseItem.getKeyCode());
        }
    }

    private int bowSlot() {
        if (this.missed >= 3 || !mc.thePlayer.inventory.hasItem(Items.arrow) && !mc.thePlayer.capabilities.isCreativeMode) {
            return -1;
        }
        int best = -1;
        int most = -1;
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = mc.thePlayer.inventory.getStackInSlot(slot);
            if (stack != null && stack.getItem() instanceof ItemBow && punch(slot) > most) {
                best = slot;
                most = punch(slot);
            }
        }
        return best;
    }

    private static int punch(int slot) {
        ItemStack stack = mc.thePlayer.inventory.getStackInSlot(slot);
        return stack == null ? 0 : EnchantmentHelper.getEnchantmentLevel(Enchantment.punch.effectId, stack);
    }

    private static boolean overDrop() {
        return mc.theWorld.getCollidingBoundingBoxes(mc.thePlayer, mc.thePlayer.getEntityBoundingBox().addCoord(0.0, -DROP, 0.0)).isEmpty();
    }

    private static boolean held(net.minecraft.client.settings.KeyBinding key) {
        return mc.currentScreen == null && KeyBindUtil.isKeyDown(key.getKeyCode());
    }

    private static final int PLAIN = 12;
    private volatile int putBack;

    private ForwardShot ahead;

    private int step;
    private int later;

    private int saved;

    private long shotAt;
    private int shotTakes;
    private double connection = -1.0;

    private int lost;

    private final Fly fly;
    private float way;
    private boolean told;
    private boolean back;

    private boolean aloft;

    private static void flying(boolean on) {
        Arbiter.setCarried(StoredKnockback.NAME, on);
        Arbiter.setCatching(StoredKnockback.NAME, on);
    }

    private void tellAgain() {
        if (this.untold) {
            this.untold = false;
            ((IAccessorEntityPlayerSP) mc.thePlayer).setLastReportedYaw(this.sentYaw);
            ((IAccessorEntityPlayerSP) mc.thePlayer).setLastReportedPitch(this.sentPitch);
            ((IAccessorEntityPlayerSP) mc.thePlayer).setServerSprintState(this.toldSprint);
        }
    }

    boolean isResuming() {
        return this.resuming;
    }

    void tick() {
        this.tellAgain();
        if (mc.thePlayer.isDead || mc.thePlayer.onGround || mc.thePlayer.isInWater() || mc.thePlayer.isOnLadder() || mc.thePlayer.isRiding()) {
            this.startY = mc.thePlayer.posY;
            this.aloft = false;
            this.airborne = 0;
            if (this.hover.isOn() || this.drawing) {
                this.reset();
            }
            this.slotBack();
            flying(false);
            return;
        }
        if (this.putBack > 0) {
            if (this.putBack-- == PLAIN) {
                this.reset();
            }
            this.startY = mc.thePlayer.posY;
            flying(true);
            return;
        }

        boolean sink = held(mc.gameSettings.keyBindSneak) || !this.useOwned && held(mc.gameSettings.keyBindUseItem);
        boolean jump = held(mc.gameSettings.keyBindJump);

        this.aloft = !sink && (this.aloft || jump);

        boolean climb = jump && ++this.airborne > JUMP_RISES || jump && this.hover.isOn();
        if (!jump) {
            this.airborne = JUMP_RISES;
        }
        if (sink || !this.hover.isOn() && !this.aloft && !overDrop()) {
            if (this.hover.isOn()) {
                this.goOn();
            }
            this.reset();
            this.startY = Math.min(this.startY, mc.thePlayer.posY);
            flying(false);
            return;
        }
        flying(true);

        float way = this.way(climb);
        int bow = Float.isNaN(way) && !this.drawing ? -1 : this.bowSlot();
        if (bow >= 0 && !climb && !this.drawing && punch(bow) == 0 && this.fly.punchBowOnly.getValue()) {
            bow = -1;
            if (!this.told) {
                this.told = true;
                ChatUtil.sendFormatted(String.format("%s%s: &ethis bow has no Punch, its arrows push you any way but the one you want. Take a Punch bow, or switch punch-bow-only off&r", Atlas.clientName, StoredKnockback.NAME));
            }
        }
        if (!Float.isNaN(way)) {
            this.way = way;
        }
        if (this.hover.isOn()) {
            ((IAccessorEntityPlayerSP) mc.thePlayer).setPositionUpdateTicks(0);
        }
        if (this.hover.isOn() && this.quiet) {
            this.saved = Math.min(SAVED_MOST, this.saved + 1);
        }
        if (this.pushed && this.hover.isOn() && bow >= 0 && !climb && this.later == 0) {
            this.planAhead();
        }
        if (this.later > 0) {
            if (--this.later > 0) {
                this.quiet = true;
                return;
            }
            this.goOn();
        }
        if (this.ahead != null) {
            if (this.flyAhead(bow)) {
                return;
            }
        }
        if (!this.hover.isOn()) {
            int left = HoverClock.ticksToStop(mc.thePlayer.posY, mc.thePlayer.motionY, this.startY, climb);
            if (this.shot) {
                this.waited++;
            } else if (bow >= 0 && left <= DRAW) {
                this.draw(bow);
            } else if (bow >= 0 && left <= DRAW + TURN) {
                this.look();
            }
            if (left > 0) {
                return;
            }
            this.hover.start(mc.thePlayer.motionX, mc.thePlayer.motionY, mc.thePlayer.motionZ);
            this.pushed = false;
            if (!this.shot) {
                this.waited = 0;
            }
            if (climb) {
                this.startY = Math.max(this.startY, mc.thePlayer.posY);
            }
        }
        if (this.drawing) {
            int drawn = mc.thePlayer.isUsingItem() ? mc.thePlayer.getItemInUseDuration() : 0;
            double lands = HoverClock.landsAt(drawn, RotationHelper.serverPitch());
            if (drawn >= DRAW && lands > 0.12 && lands < 0.55) {
                KeyBindUtil.setKeyBindState(mc.gameSettings.keyBindUseItem.getKeyCode(), false);
                this.look();
                this.drawing = false;
                this.shot = true;
                this.shotAt = 0L;
                this.back = !this.back;
                this.waited = 0;
                this.quiet = false;
                return;
            } else {
                this.draw(bow);
            }
        } else if (this.shot) {
            if (++this.waited > LOST || this.shotAt > 0L && System.currentTimeMillis() - this.shotAt > this.lost * 50L) {
                atlas.util.DiagNotes.note("Fly", this.shotAt > 0L ? "the arrow ahead missed" : "the arrow from above missed");
                this.missed++;
                this.shot = false;
                this.shotAt = 0L;
            }
        } else if (bow >= 0) {
            this.draw(bow);
        }

        this.quiet = !this.drawing;
    }

    private void planAhead() {
        double vx = mc.thePlayer.motionX;
        double vy = mc.thePlayer.motionY;
        double vz = mc.thePlayer.motionZ;
        int steps = HoverClock.ticksToStop(mc.thePlayer.posY, vy, this.startY, false);
        if (steps < DRAW || steps > STEPS_MOST || this.saved < steps - 2 || Math.hypot(vx, vz) < 0.35) {
            atlas.util.DiagNotes.note("Fly", String.format(java.util.Locale.ROOT, "no shot ahead: %d steps, %d ticks saved, push %.2f %.2f", steps, this.saved, Math.hypot(vx, vz), vy));
            return;
        }
        ForwardShot shot = ForwardShot.plan(vx, vy, vz, this.way, PUSH, steps, DRAW, this.way, ASIDE);
        if (shot == null) {
            atlas.util.DiagNotes.note("Fly", String.format(java.util.Locale.ROOT, "no shot ahead: push %.2f %.2f to %.0f, keys %.0f, %d steps", Math.hypot(vx, vz), vy,
                    Math.toDegrees(Math.atan2(-vx, vz)), net.minecraft.util.MathHelper.wrapAngleTo180_float(this.way), steps));
            return;
        }
        this.missed = 0;
        this.ahead = shot;
        this.aimYaw = shot.yaw;
        this.aimPitch = shot.pitch;
        this.step = 0;
        this.shot = false;

        if (this.shotAt > 0L) {
            double now = Math.max(0.0, (System.currentTimeMillis() - this.shotAt) / 50.0 - this.shotTakes);

            this.connection = this.connection < 0.0 || now < this.connection ? now : this.connection + (now - this.connection) / 4.0;
            this.shotAt = 0L;
        }
        double since = this.connection >= 0.0 ? this.connection : Math.max(0, atlas.util.Ping.own()) / 50.0;
        this.later = Math.max(0, (int) Math.ceil(11.5 - since - shot.hit));
        this.pushed = false;
        this.hover.start(vx, vy, vz);
        if (this.later == 0) {
            this.goOn();
        }
    }

    private boolean flyAhead(int bow) {
        int left = HoverClock.ticksToStop(mc.thePlayer.posY, mc.thePlayer.motionY, this.startY, false);
        if (left == 0 || bow < 0 && !this.shot) {
            this.ahead = null;

            this.saved = 0;
            return false;
        }
        if (this.step == 0) {
            net.minecraft.util.Timer timer = ((atlas.mixin.IAccessorMinecraft) mc).getTimer();
            timer.elapsedTicks = Math.max(timer.elapsedTicks, Math.min(left, this.saved));
        }
        this.step++;
        if (this.shot) {
            return true;
        }
        if (this.drawing && mc.thePlayer.isUsingItem() && mc.thePlayer.getItemInUseDuration() >= DRAW) {
            double[] at = ForwardShot.ahead(mc.thePlayer.motionX, mc.thePlayer.motionY, mc.thePlayer.motionZ, this.way, PUSH, left);
            int hit = ForwardShot.meets(at, RotationHelper.serverYaw(), RotationHelper.serverPitch(),
                    ForwardShot.speed(mc.thePlayer.getItemInUseDuration()), 0.05);
            if (hit > 0) {
                KeyBindUtil.setKeyBindState(mc.gameSettings.keyBindUseItem.getKeyCode(), false);
                RotationHelper.request(this, this.aimYaw, this.aimPitch, PRIORITY, RotationHelper.MOVE_FIX, false, RotationHelper.NO_LIMIT);
                this.drawing = false;
                this.shot = true;
                this.shotAt = System.currentTimeMillis();
                this.shotTakes = hit;
                this.waited = 0;
                this.lost = hit + 6 + (int) Math.ceil(this.connection >= 0.0 ? this.connection : Math.max(250, atlas.util.Ping.own()) / 50.0);
                return true;
            }
            ForwardShot again = ForwardShot.find(at, this.way, ForwardShot.speed(mc.thePlayer.getItemInUseDuration() + 1), ASIDE);
            if (again != null) {
                this.aimYaw = again.yaw;
                this.aimPitch = again.pitch;
            }
        }
        if (this.step > this.ahead.release - DRAW) {
            this.draw(bow);
        }
        RotationHelper.request(this, this.aimYaw, this.aimPitch, PRIORITY, RotationHelper.MOVE_FIX, false, RotationHelper.NO_LIMIT);
        return true;
    }

    private void draw(int bow) {
        if (bow < 0) {
            this.drawing = false;
            this.releaseUse();
            return;
        }
        if (mc.thePlayer.inventory.currentItem != bow) {
            if (this.slotBefore < 0) {
                this.slotBefore = mc.thePlayer.inventory.currentItem;
            }
            mc.thePlayer.inventory.currentItem = bow;
        }
        this.drawing = true;
        this.useOwned = true;
        KeyBindUtil.setKeyBindState(mc.gameSettings.keyBindUseItem.getKeyCode(), true);
        this.look();
    }

    private float way(boolean climb) {
        int forward = (held(mc.gameSettings.keyBindForward) ? 1 : 0) - (held(mc.gameSettings.keyBindBack) ? 1 : 0);
        int right = (held(mc.gameSettings.keyBindRight) ? 1 : 0) - (held(mc.gameSettings.keyBindLeft) ? 1 : 0);
        if (forward == 0 && right == 0) {
            return climb ? mc.thePlayer.rotationYaw + (this.back ? 180.0F : 0.0F) : Float.NaN;
        }
        return mc.thePlayer.rotationYaw + (float) Math.toDegrees(Math.atan2(right, forward));
    }

    private void look() {
        RotationHelper.request(this, this.way, this.pitch(), PRIORITY, RotationHelper.MOVE_FIX, false, RotationHelper.NO_LIMIT);
    }

    private float pitch() {
        return HoverClock.pitchFor(Math.max(DRAW, mc.thePlayer.isUsingItem() ? mc.thePlayer.getItemInUseDuration() + 1 : 0));
    }

    private void goOn() {
        double[] motion = this.hover.stop();
        mc.thePlayer.motionX = motion[0];
        mc.thePlayer.motionY = motion[1];
        mc.thePlayer.motionZ = motion[2];
        this.quiet = false;
        this.resuming = true;
    }

    void push() {
        this.pushed = this.hover.isOn();
    }

    void strafe(StrafeEvent event) {
        if (this.pushed && this.hover.isOn()) {
            this.missed = 0;
            this.reset();
            this.resuming = true;
        }
        if (!this.hover.isOn()) {
            if (this.resuming) {
                this.resuming = false;
                event.setFriction((float) (0.02F + (this.steppedSprint ? 0.02F * 0.3 : 0.0)));
            }
            return;
        }
        mc.thePlayer.motionX = mc.thePlayer.motionY = mc.thePlayer.motionZ = 0.0;
        event.setFriction(0.0F);
    }

    void packet(PacketEvent event) {
        if (event.getType() == EventType.RECEIVE) {
            if (event.getPacket() instanceof S08PacketPlayerPosLook && !event.isCancelled()) {
                this.unanswered = (S08PacketPlayerPosLook) event.getPacket();
            }
            return;
        }
        if (event.getType() != EventType.SEND || event.isCancelled()) {
            return;
        }
        if (event.getPacket() instanceof C0BPacketEntityAction) {
            C0BPacketEntityAction.Action action = ((C0BPacketEntityAction) event.getPacket()).getAction();
            if (action == C0BPacketEntityAction.Action.START_SPRINTING || action == C0BPacketEntityAction.Action.STOP_SPRINTING) {
                if (this.quiet && this.hover.isOn()) {
                    event.setCancelled(true);
                    this.untold = true;
                } else {
                    this.toldSprint = action == C0BPacketEntityAction.Action.START_SPRINTING;
                }
            }
            return;
        }
        if (!(event.getPacket() instanceof C03PacketPlayer)) {
            return;
        }
        C03PacketPlayer step = (C03PacketPlayer) event.getPacket();
        if (Stasis.answers(step, this.unanswered)) {
            this.unanswered = null;
            this.putBack = PLAIN;
            return;
        }
        if (this.quiet && this.hover.isOn()) {
            event.setCancelled(true);
            this.untold = true;
            return;
        }
        if (step.getRotating()) {
            this.sentYaw = step.getYaw();
            this.sentPitch = step.getPitch();
        }
        if (step.isMoving()) {
            this.steppedSprint = this.toldSprint;
        }
    }

    String suffix() {
        return this.hover.isOn() ? "&cGrim" : "Grim";
    }
}
