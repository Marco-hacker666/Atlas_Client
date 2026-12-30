package atlas.module.modules;

// Ported from OpenSkid (GPL-3.0)

import atlas.Atlas;
import atlas.event.EventTarget;
import atlas.event.types.EventType;
import atlas.events.PacketEvent;
import atlas.events.TickEvent;
import atlas.mixin.IAccessorPlayerControllerMP;
import atlas.module.Module;
import atlas.property.properties.BooleanProperty;
import atlas.property.properties.IntProperty;
import atlas.property.properties.ModeProperty;
import atlas.util.ItemUtil;
import atlas.util.TimerUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.Item;
import net.minecraft.item.ItemAxe;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.item.ItemTool;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.client.C02PacketUseEntity.Action;

public class AutoWeapon extends Module {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private final TimerUtil switchTimer = new TimerUtil();
    private int prevSlot = -1;

    private static final int FIGHT_TICKS = 10;
    private final WeaponWait wait = new WeaponWait();
    private volatile Entity attacked;
    private volatile int attackedTick;
    public final ModeProperty mode = new ModeProperty("mode", 0, new String[]{"NORMAL", "SWITCH"});
    public final ModeProperty items = new ModeProperty("items", 0, new String[]{"SWORD", "SWORD_AXE", "SWORD_AXE_TOOLS", "ALL"});
    public final BooleanProperty customWeights = new BooleanProperty("custom-weights", false);
    public final IntProperty damageWeight = new IntProperty("damage-weight", 70, 1, 100, () -> this.customWeights.getValue());
    public final IntProperty knockbackWeight = new IntProperty("knockback-weight", 20, 0, 100, () -> this.customWeights.getValue());
    public final IntProperty fireWeight = new IntProperty("fire-weight", 20, 0, 100, () -> this.customWeights.getValue());
    public final BooleanProperty spoof = new BooleanProperty("spoof", false);
    public final IntProperty switchBackDelay = new IntProperty("switch-back-delay", 500, 1, 2000, () -> this.mode.getValue() == 1);
    public final BooleanProperty onlyAura = new BooleanProperty("only-aura", false);

    public final IntProperty waitTicks = new IntProperty("wait-ticks", 2, 0, 5);
    public final BooleanProperty beforeFirstHit = new BooleanProperty("before-first-hit", true, () -> this.waitTicks.getValue() > 0);

    public AutoWeapon() {
        super("AutoWeapon", false, false, "Automatically switches to your strongest weapon when attacking.");
    }

    @Override
    public void onEnabled() {
        this.prevSlot = -1;
        this.switchTimer.reset();
        this.endFight();
    }

    @Override
    public void onDisabled() {
        this.restoreSlot();
        this.endFight();
        this.switchTimer.reset();
    }

    @EventTarget
    public void onPacket(PacketEvent event) {
        if (!this.isEnabled() || event.getType() != EventType.SEND) {
            return;
        }
        if (!(event.getPacket() instanceof C02PacketUseEntity)) {
            return;
        }
        C02PacketUseEntity packet = (C02PacketUseEntity) event.getPacket();
        if (packet.getAction() != Action.ATTACK) {
            return;
        }
        if (mc.thePlayer == null || mc.playerController == null) {
            return;
        }
        if (this.onlyAura.getValue() && !this.isKillAuraActive()) {
            return;
        }
        if (this.waitTicks.getValue() > 0) {
            this.attacked = mc.theWorld == null ? null : packet.getEntityFromWorld(mc.theWorld);
            this.attackedTick = mc.thePlayer.ticksExisted;
            if (this.prevSlot != -1) {
                this.switchTimer.reset();
            }
            return;
        }
        int bestSlot = this.findBestSlot();
        if (bestSlot == -1 || bestSlot == mc.thePlayer.inventory.currentItem) {
            return;
        }
        if (this.prevSlot == -1) {
            this.prevSlot = mc.thePlayer.inventory.currentItem;
        }
        atlas.management.CombatLog.weaponChanged(0, 0.0F);
        mc.thePlayer.inventory.currentItem = bestSlot;
        mc.playerController.updateController();
        if (this.spoof.getValue()) {
            ((IAccessorPlayerControllerMP) mc.playerController).callSyncCurrentPlayItem();
        }
        if (this.mode.getValue() == 0) {
            this.prevSlot = -1;
        } else {
            this.switchTimer.reset();
        }
    }

    @EventTarget
    public void onTick(TickEvent event) {
        if (!this.isEnabled() || event.getType() != EventType.PRE) {
            return;
        }
        if (this.waitTicks.getValue() > 0) {
            this.waitedSwitch();
        }
        if (this.mode.getValue() != 1 || this.prevSlot == -1) {
            return;
        }
        if (!this.switchTimer.hasTimeElapsed(this.switchBackDelay.getValue())) {
            return;
        }
        this.restoreSlot();

        this.endFight();
    }

    private void waitedSwitch() {
        if (mc.thePlayer == null || mc.theWorld == null) {
            this.endFight();
            return;
        }
        Entity enemy = this.fighting();
        int bestSlot = enemy == null ? -1 : this.findBestSlot();
        if (bestSlot == -1 || bestSlot == mc.thePlayer.inventory.currentItem) {
            this.wait.reset();
            return;
        }
        if (!this.wait.tick(enemy.getEntityId(), this.waitTicks.getValue(), (float) Math.random())) {
            return;
        }
        atlas.management.CombatLog.weaponChanged(this.wait.waited(), this.wait.drawn());
        this.wait.reset();
        if (this.mode.getValue() == 1) {
            if (this.prevSlot == -1) {
                this.prevSlot = mc.thePlayer.inventory.currentItem;
            }
            this.switchTimer.reset();
        } else {
            this.prevSlot = -1;
        }

        mc.thePlayer.inventory.currentItem = bestSlot;
        if (this.spoof.getValue() && mc.playerController != null) {
            ((IAccessorPlayerControllerMP) mc.playerController).callSyncCurrentPlayItem();
        }
    }

    private static final double SOON = 1.5;

    private static Entity nextOfAura() {
        KillAura aura = (KillAura) atlas.Atlas.moduleManager.modules.get(KillAura.class);
        KillAuraLB engine = aura == null || !aura.isEnabled() ? null : aura.liquidBounce();
        return engine != null && engine.isAttackAllowed() ? engine.targetWithin(SOON) : null;
    }

    private Entity fighting() {
        if (mc.currentScreen != null || mc.thePlayer.isUsingItem() || atlas.management.Arbiter.catching()
                || this.onlyAura.getValue() && !this.isKillAuraActive()) {
            return null;
        }
        Entity hit = this.attacked;
        int since = mc.thePlayer.ticksExisted - this.attackedTick;
        if (hit != null && since >= 0 && since <= FIGHT_TICKS && hit.isEntityAlive() && hit.worldObj == mc.theWorld) {
            return hit;
        }
        this.attacked = null;
        Entity next = this.beforeFirstHit.getValue() ? nextOfAura() : null;
        if (next != null) {
            return next;
        }
        if (mc.objectMouseOver != null && mc.objectMouseOver.entityHit instanceof EntityLivingBase
                && mc.objectMouseOver.entityHit.isEntityAlive() && atlas.util.PlayerUtil.isAttacking()) {
            return mc.objectMouseOver.entityHit;
        }
        return null;
    }

    private void endFight() {
        this.attacked = null;
        this.wait.reset();
    }

    @EventTarget(whenDisabled = true)
    public void onWorld(atlas.events.LoadWorldEvent event) {
        this.endFight();
    }

    private void restoreSlot() {
        if (this.prevSlot != -1 && mc.thePlayer != null && mc.playerController != null) {
            mc.thePlayer.inventory.currentItem = this.prevSlot;
            mc.playerController.updateController();
            if (this.spoof.getValue()) {
                ((IAccessorPlayerControllerMP) mc.playerController).callSyncCurrentPlayItem();
            }
        }
        this.prevSlot = -1;
    }

    public int bestSlot() {
        return this.findBestSlot();
    }

    private int findBestSlot() {
        int bestSlot = -1;
        double bestScore = -1.0;
        for (int i = 0; i < 9; i++) {
            ItemStack stack = mc.thePlayer.inventory.getStackInSlot(i);
            if (!this.isWeapon(stack)) {
                continue;
            }
            double score = this.getScore(stack);
            if (score > bestScore) {
                bestScore = score;
                bestSlot = i;
            }
        }
        return bestSlot;
    }

    private boolean isWeapon(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return false;
        }
        Item item = stack.getItem();
        switch (this.items.getValue()) {
            case 0:
                return item instanceof ItemSword;
            case 1:
                return item instanceof ItemSword || item instanceof ItemAxe;
            case 2:
                return item instanceof ItemSword || item instanceof ItemTool;
            default:
                return true;
        }
    }

    private double getScore(ItemStack stack) {
        double base = ItemUtil.getAttackBonus(stack);
        if (!this.customWeights.getValue()) {
            return base;
        }
        int knockback = EnchantmentHelper.getEnchantmentLevel(Enchantment.knockback.effectId, stack);
        int fire = EnchantmentHelper.getEnchantmentLevel(Enchantment.fireAspect.effectId, stack);
        return base * (double) this.damageWeight.getValue()
                + (double) knockback * (double) this.knockbackWeight.getValue()
                + (double) fire * (double) this.fireWeight.getValue();
    }

    private boolean isKillAuraActive() {
        return atlas.util.Auras.anyEnabled();
    }

    @Override
    public String[] getSuffix() {
        return new String[]{this.mode.getModeString()};
    }
}
