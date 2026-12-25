package atlas.module.modules;

import atlas.Atlas;
import atlas.enums.BlinkModules;
import atlas.event.types.EventType;
import atlas.events.AttackEvent;
import atlas.events.PacketEvent;
import atlas.mixin.IAccessorEntityPlayer;
import atlas.mixin.IAccessorKeyBinding;
import atlas.util.CombatTargeting;
import atlas.util.ItemUtil;
import atlas.util.KeyBindUtil;
import atlas.util.Ping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.network.play.client.C02PacketUseEntity;

import java.util.Random;

final class AutoBlockSlinky {
    private static final Minecraft mc = Minecraft.getMinecraft();

    static final int COOLDOWN_TICKS = 10;

    static final int ATTACK_GAP_TICKS = 10;

    static final double TARGET_SEARCH = 6.0;

    static final int USE_DURATION = 72000;

    static final long LEFT_PRESS_LATCH_MS = 100L;

    private static volatile long attackPressedAt;

    private final BlockHit module;
    private final Random random = new Random();
    private final AutoBlockFirstHit firstHit;
    private final AutoBlockBehindHit behindHit = new AutoBlockBehindHit();

    private boolean foreseen;

    private boolean behind;

    private boolean ready;
    private boolean active;
    private boolean blocking;

    private boolean keyOwned;
    private boolean rightRequired;
    private boolean lagging;
    private int cooldown;
    private int heldTicks;
    private int lagTicks;
    private int sinceAttack;
    private int lastTargetId;
    private int lastAttackerTime = Integer.MIN_VALUE;

    private Object attackerOf;
    private boolean animationShown;
    private int animationCount = USE_DURATION;

    AutoBlockSlinky(BlockHit module) {
        this.module = module;
        this.firstHit = new AutoBlockFirstHit(module);
    }

    void worldEnds() {
        this.behindHit.report();
    }

    String lastForeseen() {
        return this.firstHit.last();
    }

    boolean active() {
        return this.active;
    }

    boolean lagging() {
        return this.lagging;
    }

    static void noteAttackPress() {
        attackPressedAt = System.currentTimeMillis();
    }

    private static boolean attackHeld() {
        long now = System.currentTimeMillis();
        if (KeyBindUtil.isKeyDown(mc.gameSettings.keyBindAttack.getKeyCode())) {
            attackPressedAt = now;
            return true;
        }
        return now - attackPressedAt < LEFT_PRESS_LATCH_MS;
    }

    boolean cancelsRightClick() {
        return this.active && this.rightRequired && !this.blocking && ItemUtil.isHoldingSword();
    }

    static int ticks(float value, float roll) {
        if (Float.isNaN(value) || value <= 0.0F) {
            return 0;
        }
        int whole = (int) Math.min(value, Integer.MAX_VALUE - 1);
        return whole + (roll < value - whole ? 1 : 0);
    }

    private int extraHold;
    private long blockEndedAt = -1L;

    void tick() {
        this.active = true;
        this.ready = false;
        endAnimation();
        if (this.cooldown != 0) {
            this.cooldown--;
        }
        if (mc.thePlayer == null || mc.thePlayer.isDead || mc.currentScreen != null) {
            if (this.keyOwned) {
                setUseKey(physicalUse());
                this.keyOwned = false;
            }
            this.rightRequired = false;

            this.blocking = false;
            this.heldTicks = 0;
            this.extraHold = 0;
            this.cooldown = 0;
            this.sinceAttack = 0;
            this.lastTargetId = 0;
            this.animationCount = USE_DURATION;
            this.firstHit.clear();
            this.behindHit.clear();
            stopLag();
            return;
        }
        if (this.module.auraBlocksAlone()) {
            reset(false);
            return;
        }

        int hurt = mc.thePlayer.hurtTime;
        int due = this.firstHit.due();
        this.behindHit.tick();
        boolean canTakeFull = false;
        boolean sword = ItemUtil.isHoldingSword();
        this.rightRequired = false;
        boolean conditionsOk = false;
        boolean keyOurs = false;
        boolean skipKey = false;
        boolean giveBack;
        if (!sword) {
            giveBack = this.keyOwned;
            skipKey = !giveBack;
        } else if (TimerRange.busy()) {
            giveBack = this.keyOwned;
            skipKey = !giveBack;
        } else if (this.module.sRequireLeft.getValue() && !attackHeld()) {
            giveBack = true;
        } else {
            boolean needRight = this.module.sRequireRight.getValue();
            this.rightRequired = needRight;
            if (needRight != physicalUse()) {
                giveBack = true;
            } else {
                conditionsOk = true;
                boolean pingTiming = this.module.sPingTiming.getValue();
                int hurtLimit = pingTiming ? AutoBlockRules.pingHurtLimit(Ping.own(), this.module.sHold.getValue(),
                        this.module.sHurt.getValue()) : this.module.sHurt.getValue();

                giveBack = hurt == 0 && this.module.sRequireDamage.getValue() && !((pingTiming || this.foreseen) && this.blocking)
                        || hurt > hurtLimit;
                if (this.behind && this.blocking) {
                    giveBack = false;
                }
                canTakeFull = hurt <= hurtLimit;
            }
        }
        this.ready = conditionsOk;
        boolean first = this.firstHit.now(due, canTakeFull && !this.blocking);
        if (first) {
            giveBack = false;
        }
        if (!skipKey) {
            if (giveBack) {
                setUseKey(!this.rightRequired && physicalUse());
            } else {
                setUseKey(this.blocking);
                keyOurs = true;
                if (this.blocking) {
                    click();
                }
            }
            this.keyOwned = keyOurs;
        }

        EntityPlayer target = CombatTargeting.findTarget(TARGET_SEARCH * TARGET_SEARCH, true);
        float range = this.module.sRange.getValue();
        boolean inRange = target != null && mc.thePlayer.getDistanceSqToEntity(target) < range * range;
        boolean animation = conditionsOk && this.module.sFake.getValue()
                && (!this.module.sFakeInRange.getValue() || inRange);
        if (hurt == 10) {
            this.cooldown = 0;
        }

        if (this.attackerOf != mc.thePlayer) {
            this.attackerOf = mc.thePlayer;
            this.lastAttackerTime = Integer.MIN_VALUE;
        }
        int lastAttacker = mc.thePlayer.getLastAttackerTime();
        boolean hit = false;
        if (++this.sinceAttack >= ATTACK_GAP_TICKS) {
            hit = this.lastAttackerTime != Integer.MIN_VALUE && lastAttacker != this.lastAttackerTime
                    && lastAttacker >= mc.thePlayer.ticksExisted - 1;
            if (hit) {
                this.sinceAttack = 0;
            }
        }
        this.lastAttackerTime = lastAttacker;
        int targetId = target == null ? 0 : target.getEntityId();
        if (targetId != this.lastTargetId) {
            this.lastTargetId = targetId;
            this.sinceAttack = 0;
            hit = true;
        }

        if (this.lagTicks != 0) {
            if (hit && this.module.sLagFlush.getValue()) {
                this.lagTicks = 0;
            } else {
                this.lagTicks--;
            }
            if (this.lagTicks == 0) {
                stopLag();
                if (this.module.sLagReblock.getValue()) {
                    this.cooldown = 0;
                }
            }
        }

        if (this.blocking) {
            this.heldTicks++;
            int hold = this.foreseen ? this.module.sFirstHold.getValue() : this.module.sHold.getValue() + this.extraHold;
            boolean stays = this.behind ? !this.behindHit.down(this.heldTicks, this.module.sBehindMost.getValue(), this.firstHit)
                    : this.heldTicks < hold;
            if (keyOurs && stays) {
                showAnimation(animation);
                return;
            }
            setUseKey(false);

            this.keyOwned = !TimerRange.busy();
            this.blockEndedAt = System.currentTimeMillis();
            int chance = this.module.sLagChance.getValue();

            if (chance > 0 && !this.behind && !TimerRange.busy() && this.random.nextFloat() * 100.0F < chance) {
                this.lagTicks = this.module.sLagTicks.getValue();
                if (this.lagTicks > 0) {
                    startLag();
                }
            }
            this.blocking = false;
            showAnimation(animation);
            return;
        }

        long since = this.blockEndedAt < 0L ? -1L : System.currentTimeMillis() - this.blockEndedAt;
        if (keyOurs && (first || this.cooldown == 0 && inRange)
                && !AutoBlockRules.coolingDown(this.module.sCooldown.getValue(), since)) {
            this.foreseen = first;
            this.behind = false;
            this.extraHold = AutoBlockRules.extraHoldTicks(this.module.sRandomHold.getValue(), Math.random(), Math.random());
            start();
        }
        showAnimation(animation);
    }

    private void start() {
        setUseKey(true);
        click();
        this.keyOwned = true;
        this.blocking = true;
        this.cooldown = COOLDOWN_TICKS;
        this.heldTicks = 0;
        stopLag();
    }

    private static boolean physicalUse() {
        return KeyBindUtil.isKeyDown(mc.gameSettings.keyBindUseItem.getKeyCode());
    }

    private static void setUseKey(boolean down) {
        ((IAccessorKeyBinding) mc.gameSettings.keyBindUseItem).setPressed(down);
    }

    private static void click() {
        KeyBinding use = mc.gameSettings.keyBindUseItem;
        ((IAccessorKeyBinding) use).setPressTime(((IAccessorKeyBinding) use).getPressTime() + 1);
    }

    void onAttack(AttackEvent event) {
        if (!ItemUtil.isHoldingSword()) {
            stopLag();
        }
    }

    void onSend(PacketEvent event) {
        if (event.getType() == EventType.SEND && !event.isCancelled() && event.getPacket() instanceof C02PacketUseEntity
                && ((C02PacketUseEntity) event.getPacket()).getAction() == C02PacketUseEntity.Action.ATTACK
                && this.active && mc.theWorld != null) {
            boolean counts = this.behindHit.counts(((C02PacketUseEntity) event.getPacket()).getEntityFromWorld(mc.theWorld));
            boolean waited = this.firstHit.attacked();
            boolean behindIt = counts && this.module.sBehind.getValue();
            if ((waited || behindIt) && this.ready && !this.blocking && ItemUtil.isHoldingSword()) {
                this.behind = behindIt;
                this.foreseen = waited && !behindIt;
                if (behindIt) {
                    this.behindHit.raised();
                }
                start();
                atlas.util.ActionLedger.count("AutoBlock", behindIt ? "block-hit" : "first-hit");
            }
        }
        if (!this.lagging || event.getType() != EventType.SEND || !this.module.sLagFlush.getValue()) {
            return;
        }
        if (event.getPacket() instanceof C02PacketUseEntity
                && ((C02PacketUseEntity) event.getPacket()).getAction() == C02PacketUseEntity.Action.ATTACK) {
            stopLag();
            if (this.module.sLagReblock.getValue()) {
                this.cooldown = 0;
            }
        }
    }

    private void startLag() {
        if (!this.lagging && Atlas.blinkManager.setBlinkState(true, BlinkModules.AUTO_BLOCK_LAG)) {
            this.lagging = true;
        }
    }

    private void stopLag() {
        this.lagTicks = 0;
        if (this.lagging) {
            Atlas.blinkManager.setBlinkState(false, BlinkModules.AUTO_BLOCK_LAG);
        }
        this.lagging = false;
    }

    private void showAnimation(boolean show) {
        if (!show) {
            this.animationCount = USE_DURATION;
            return;
        }
        this.animationShown = true;
        ((IAccessorEntityPlayer) mc.thePlayer).setItemInUseCount(--this.animationCount);
    }

    private void endAnimation() {
        if (this.animationShown) {
            if (mc.thePlayer != null && !mc.thePlayer.isUsingItem()) {
                ((IAccessorEntityPlayer) mc.thePlayer).setItemInUseCount(0);
            }
            this.animationShown = false;
        }
    }

    void reset(boolean releaseKey) {
        stopLag();
        this.firstHit.clear();
        this.behindHit.clear();
        this.blocking = false;
        this.cooldown = 0;
        this.heldTicks = 0;
        this.sinceAttack = 0;
        this.rightRequired = false;
        this.lastAttackerTime = Integer.MIN_VALUE;
        this.attackerOf = null;

        if (this.keyOwned && mc.gameSettings != null) {
            setUseKey(releaseKey && mc.currentScreen == null && physicalUse());
            this.keyOwned = false;
        }
        endAnimation();
        this.animationCount = USE_DURATION;
        this.active = false;
    }
}
