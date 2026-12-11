package atlas.module.modules;

import atlas.Atlas;
import atlas.event.EventTarget;
import atlas.event.types.EventType;
import atlas.events.UpdateEvent;
import atlas.mixin.IAccessorItemSword;
import atlas.module.Module;
import atlas.util.ChatUtil;
import atlas.util.ItemUtil;
import atlas.property.properties.BooleanProperty;
import atlas.property.properties.IntProperty;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.inventory.GuiChest;
import net.minecraft.client.resources.I18n;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.ContainerChest;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.*;
import net.minecraft.world.WorldSettings.GameType;
import org.apache.commons.lang3.RandomUtils;

import java.util.ArrayList;
import java.util.List;

public class ChestStealer extends Module {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private double clickDelay = 0.0;

    private static final int MIN_OPEN_TICKS = 5;
    private final java.util.Random random = new java.util.Random();
    private int openTicks = 0;
    private int closeTicks = -1;
    private int cursor = -1;
    private int lastStepX = 0;
    private int lastStepY = 0;
    private int plannedSlot = -1;
    private double detourChance = 0.05;
    private double drift = 1.0;
    private double driftTarget = 1.0;
    private long driftRetargetAt = 0L;
    private int oDelay = 0;
    private boolean inChest = false;
    private boolean warnedFull = false;
    public final IntProperty minDelay = new IntProperty("min-delay", 1, 0, 20);
    public final IntProperty maxDelay = new IntProperty("max-delay", 2, 0, 20);
    public final IntProperty openDelay = new IntProperty("open-delay", 1, 0, 20);
    public final BooleanProperty autoClose = new BooleanProperty("auto-close", false);
    public final IntProperty closeDelayMin = new IntProperty("close-delay-min", 2, 0, 20, () -> this.autoClose.getValue());
    public final IntProperty closeDelayMax = new IntProperty("close-delay-max", 4, 0, 20, () -> this.autoClose.getValue());
    public final BooleanProperty nameCheck = new BooleanProperty("name-check", true);
    public final BooleanProperty HypixelMode = new BooleanProperty("hypixel-mode", false);
    public final BooleanProperty skipTrash = new BooleanProperty("skip-trash", true);
    public final BooleanProperty moreArmor = new BooleanProperty("more-armor", false);
    public final BooleanProperty moreSword = new BooleanProperty("more-sword", false);

    private boolean isValidGameMode() {
        GameType gameType = mc.playerController.getCurrentGameType();
        return gameType == GameType.SURVIVAL || gameType == GameType.ADVENTURE;
    }

    private boolean isMoreArmor(ItemStack itemStack) {
        if (itemStack == null) return false;
        if (!this.moreArmor.getValue()) return false;
        if (! (itemStack.getItem() instanceof ItemArmor)) return false;
        ItemArmor.ArmorMaterial armorMaterial = ((ItemArmor) itemStack.getItem()).getArmorMaterial();
        if (armorMaterial == ItemArmor.ArmorMaterial.DIAMOND) return true;
        return armorMaterial == ItemArmor.ArmorMaterial.IRON && itemStack.isItemEnchanted();
    }

    private boolean isMoreSword(ItemStack itemStack) {
        if (itemStack == null) return false;
        if (!this.moreSword.getValue()) return false;
        if (! (itemStack.getItem() instanceof ItemSword)) return false;
        Item.ToolMaterial swordMaterial = ((IAccessorItemSword) itemStack.getItem()).getMaterial();
        if (swordMaterial == Item.ToolMaterial.EMERALD) return true;
        if (EnchantmentHelper.getEnchantmentLevel(Enchantment.fireAspect.effectId, itemStack) != 0) return true;
        return swordMaterial == Item.ToolMaterial.IRON && itemStack.isItemEnchanted();
    }

    private boolean isInvManagerRequire(ItemStack itemStack) {
        if (itemStack == null) return false;
        InvManager invManager = (InvManager) Atlas.moduleManager.modules.get(InvManager.class);
        if (ItemUtil.ItemType.Block.contains(itemStack)) {
            return !invManager.isEnabled() || ItemUtil.findInventorySlot(ItemUtil.ItemType.Block) < invManager.blocks.getValue();
        }
        if (ItemUtil.ItemType.Projectile.contains(itemStack)) {
            return !invManager.isEnabled() || ItemUtil.findInventorySlot(ItemUtil.ItemType.Projectile) < invManager.projectiles.getValue();
        }
        if (ItemUtil.ItemType.FishRod.contains(itemStack)) {
            return ItemUtil.findInventorySlot(ItemUtil.ItemType.FishRod) == 0;
        }
        if (ItemUtil.ItemType.Arrow.contains(itemStack)) {
            return !invManager.isEnabled() || ItemUtil.findInventorySlot(ItemUtil.ItemType.Arrow) < invManager.arrow.getValue();
        }
        return false;
    }

    private void shiftClick(int windowId, int slotId) {
        mc.playerController.windowClick(windowId, slotId, 0, 1, mc.thePlayer);
    }

    public ChestStealer() {
        super("ChestStealer", false);
    }

    @EventTarget(whenDisabled = true)
    public void onUpdate(UpdateEvent event) {
        if (event.getType() == EventType.PRE) {
            this.updateDrift();
            if (this.clickDelay > 0.0) {
                this.clickDelay -= 1.0;
            }
            if (this.oDelay > 0) {
                this.oDelay--;
            }
            if (!(mc.currentScreen instanceof GuiChest)) {
                this.inChest = false;
            } else {
                Container container = ((GuiChest) mc.currentScreen).inventorySlots;
                if (!(container instanceof ContainerChest)) {
                    this.inChest = false;
                } else {
                    if (!this.inChest) {
                        this.inChest = true;
                        this.warnedFull = false;
                        this.oDelay = this.openDelay.getValue() + 1;
                        this.startSession();
                    }
                    this.openTicks++;
                    if (this.oDelay <= 0 && this.clickDelay <= 0.0) {
                        if (this.isEnabled() && this.isValidGameMode()) {
                            IInventory inventory = ((ContainerChest) container).getLowerChestInventory();
                            if (this.HypixelMode.getValue()) {
                                String inventoryName = inventory.getName();
                                String stripped = inventoryName == null
                                        ? ""
                                        : net.minecraft.util.EnumChatFormatting.getTextWithoutFormattingCodes(inventoryName).trim();
                                if (!stripped.isEmpty()) {
                                    return;
                                }
                            } else if (this.nameCheck.getValue()) {
                                String inventoryName = inventory.getName();
                                if (!inventoryName.equals(I18n.format("container.chest")) && !inventoryName.equals(I18n.format("container.chestDouble"))) {
                                    return;
                                }
                            }
                            if (mc.thePlayer.inventory.getFirstEmptyStack() == -1) {
                                if (!this.warnedFull) {
                                    ChatUtil.sendFormatted(String.format("%s%s: &cYour inventory is full!&r", Atlas.clientName, this.getName()));
                                    this.warnedFull = true;
                                }
                                if (this.autoClose.getValue()) {
                                    this.closeAfterDelay();
                                }
                            } else {
                                List<Integer> gear = new ArrayList<Integer>();
                                if (this.skipTrash.getValue()) {
                                    int bestSword = -1;
                                    double bestDamage = 0.0;
                                    int[] bestArmorSlots = new int[]{-1, -1, -1, -1};
                                    double[] bestArmorProtection = new double[]{0.0, 0.0, 0.0, 0.0};
                                    int bestPickaxeSlot = -1;
                                    float bestPickaxeEfficiency = 1.0F;
                                    int bestShovelSlot = -1;
                                    float bestShovelEfficiency = 1.0F;
                                    int bestAxeSlot = -1;
                                    float bestAxeEfficiency = 1.0F;
                                    int bestBow = -1;
                                    double bestBowDamage = 0.0;
                                    for (int i = 0; i < inventory.getSizeInventory(); i++) {
                                        if (container.getSlot(i).getHasStack()) {
                                            ItemStack stack = container.getSlot(i).getStack();
                                            Item item = stack.getItem();
                                            if (item instanceof ItemSword) {
                                                double damage = ItemUtil.getAttackBonus(stack);
                                                if (bestSword == -1 || damage > bestDamage) {
                                                    bestSword = i;
                                                    bestDamage = damage;
                                                }
                                            } else if (item instanceof ItemArmor) {
                                                int armorType = ((ItemArmor) item).armorType;
                                                double protectionLevel = ItemUtil.getArmorProtection(stack);
                                                if (bestArmorSlots[armorType] == -1 || protectionLevel > bestArmorProtection[armorType]) {
                                                    bestArmorSlots[armorType] = i;
                                                    bestArmorProtection[armorType] = protectionLevel;
                                                }
                                            } else if (item instanceof ItemPickaxe) {
                                                float efficiency = ItemUtil.getToolEfficiency(stack);
                                                if (bestPickaxeSlot == -1 || efficiency > bestPickaxeEfficiency) {
                                                    bestPickaxeSlot = i;
                                                    bestPickaxeEfficiency = efficiency;
                                                }
                                            } else if (item instanceof ItemSpade) {
                                                float efficiency = ItemUtil.getToolEfficiency(stack);
                                                if (bestShovelSlot == -1 || efficiency > bestShovelEfficiency) {
                                                    bestShovelSlot = i;
                                                    bestShovelEfficiency = efficiency;
                                                }
                                            } else if (item instanceof ItemAxe) {
                                                float efficiency = ItemUtil.getToolEfficiency(stack);
                                                if (bestAxeSlot == -1 || efficiency > bestAxeEfficiency) {
                                                    bestAxeSlot = i;
                                                    bestAxeEfficiency = efficiency;
                                                }
                                            } else if (item instanceof ItemBow) {
                                                double damage = ItemUtil.getBowAttackBonus(stack);
                                                if (bestBow == -1 || damage > bestBowDamage) {
                                                    bestBow = i;
                                                    bestBowDamage = damage;
                                                }
                                            }
                                        }
                                    }
                                    int swordInInventorySlot = ItemUtil.findSwordInInventorySlot(0, true);
                                    double damage = swordInInventorySlot != -1 ? ItemUtil.getAttackBonus(mc.thePlayer.inventory.getStackInSlot(swordInInventorySlot)) : 0.0;
                                    if (bestDamage > damage && bestSword >= 0) {
                                        gear.add(bestSword);
                                    }
                                    for (int i = 0; i < 4; i++) {
                                        int slot = ItemUtil.findArmorInventorySlot(i, true);
                                        double protectionLevel = slot != -1
                                                ? ItemUtil.getArmorProtection(mc.thePlayer.inventory.getStackInSlot(slot))
                                                : 0.0;
                                        if (bestArmorProtection[i] > protectionLevel && bestArmorSlots[i] >= 0) {
                                            gear.add(bestArmorSlots[i]);
                                        }
                                    }
                                    int pickaxeSlot = ItemUtil.findInventorySlot("pickaxe", 0, true);
                                    float pickaxeEfficiency = pickaxeSlot != -1 ? ItemUtil.getToolEfficiency(mc.thePlayer.inventory.getStackInSlot(pickaxeSlot)) : 1.0F;
                                    if (bestPickaxeEfficiency > pickaxeEfficiency && bestPickaxeSlot >= 0) {
                                        gear.add(bestPickaxeSlot);
                                    }
                                    int shovelSlot = ItemUtil.findInventorySlot("shovel", 0, true);
                                    float shovelEfficiency = shovelSlot != -1 ? ItemUtil.getToolEfficiency(mc.thePlayer.inventory.getStackInSlot(shovelSlot)) : 1.0F;
                                    if (bestShovelEfficiency > shovelEfficiency && bestShovelSlot >= 0) {
                                        gear.add(bestShovelSlot);
                                    }
                                    int axeSlot = ItemUtil.findInventorySlot("axe", 0, true);
                                    float efficiency = axeSlot != -1 ? ItemUtil.getToolEfficiency(mc.thePlayer.inventory.getStackInSlot(axeSlot)) : 1.0F;
                                    if (bestAxeEfficiency > efficiency && bestAxeSlot >= 0) {
                                        gear.add(bestAxeSlot);
                                    }
                                    int bowSlot = ItemUtil.findBowInventorySlot(0, true);
                                    double bowDamage = bowSlot != -1 ? ItemUtil.getBowAttackBonus(mc.thePlayer.inventory.getStackInSlot(bowSlot)) : 0.0;
                                    if (bestBowDamage > bowDamage && bestBow >= 0) {
                                        gear.add(bestBow);
                                    }
                                }

                                if (this.take(container.windowId, gear)) {
                                    return;
                                }
                                List<Integer> rest = new ArrayList<Integer>();
                                for (int i = 0; i < inventory.getSizeInventory(); i++) {
                                    if (container.getSlot(i).getHasStack()) {
                                        ItemStack stack = container.getSlot(i).getStack();
                                        if (!this.skipTrash.getValue() || !ItemUtil.isNotSpecialItem(stack) || isMoreArmor(stack) || isMoreSword(stack) || isInvManagerRequire(stack)) {
                                            rest.add(i);
                                        }
                                    }
                                }
                                if (this.take(container.windowId, rest)) {
                                    return;
                                }
                                if (this.autoClose.getValue() && this.openTicks >= MIN_OPEN_TICKS) {
                                    this.closeAfterDelay();
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private void startSession() {
        this.openTicks = 0;
        this.closeTicks = -1;
        this.cursor = -1;
        this.lastStepX = 0;
        this.lastStepY = 0;
        this.plannedSlot = -1;
        this.detourChance = 0.05 + this.random.nextDouble() * 0.05;
        this.clickDelay = 0.0;
    }

    private boolean take(int windowId, List<Integer> slots) {
        if (slots.isEmpty()) {
            return false;
        }
        this.closeTicks = -1;
        int slot = this.nextSlot(slots);
        if (slot != this.plannedSlot) {
            this.plannedSlot = slot;
            this.clickDelay += this.travelTicks(slot);
            if (this.clickDelay > 0.0) {
                return true;
            }
        }
        this.shiftClick(windowId, slot);
        if (this.cursor >= 0) {
            this.lastStepX = Integer.signum(slot % 9 - this.cursor % 9);
            this.lastStepY = Integer.signum(slot / 9 - this.cursor / 9);
        }
        this.cursor = slot;
        this.plannedSlot = -1;
        this.clickDelay += this.nextGap();
        return true;
    }

    private int nextSlot(List<Integer> slots) {
        if (slots.contains(this.plannedSlot)) {
            return this.plannedSlot;
        }
        if (this.cursor < 0) {
            return slots.get(this.random.nextInt(slots.size()));
        }
        int best = -1;
        int second = -1;
        double bestCost = Double.MAX_VALUE;
        double secondCost = Double.MAX_VALUE;
        for (int slot : slots) {
            double cost = this.pathCost(slot);
            if (cost < bestCost) {
                second = best;
                secondCost = bestCost;
                best = slot;
                bestCost = cost;
            } else if (cost < secondCost) {
                second = slot;
                secondCost = cost;
            }
        }
        if (second >= 0 && secondCost <= bestCost * 1.5 && this.random.nextDouble() < this.detourChance) {
            return second;
        }
        return best;
    }

    private double pathCost(int slot) {
        int dx = slot % 9 - this.cursor % 9;
        int dy = slot / 9 - this.cursor / 9;
        double cost = Math.hypot(dx, dy) * 1.2;
        if ((this.lastStepX != 0 || this.lastStepY != 0)
                && (Integer.signum(dx) != this.lastStepX || Integer.signum(dy) != this.lastStepY)) {
            cost += 0.5;
        }
        return cost;
    }

    private double travelTicks(int slot) {
        if (this.cursor < 0) {
            return 0.0;
        }
        return Math.min(1.0, Math.hypot(slot % 9 - this.cursor % 9, slot / 9 - this.cursor / 9) * 0.1);
    }

    private double nextGap() {
        int base = RandomUtils.nextInt(this.minDelay.getValue() + 1, this.maxDelay.getValue() + 2);
        double step = Math.max(0.7, Math.min(1.3, 1.0 + this.random.nextGaussian() * 0.15));
        double pause = this.random.nextDouble() < 0.03 ? 1.4 + this.random.nextDouble() * 0.4 : 1.0;
        return base * this.drift * step * pause;
    }

    private void updateDrift() {
        long now = System.currentTimeMillis();
        if (now >= this.driftRetargetAt) {
            this.driftTarget = 0.8 + this.random.nextDouble() * 0.4;
            this.driftRetargetAt = now + 20000L + (long) (this.random.nextDouble() * 20000.0);
        }
        this.drift += (this.driftTarget - this.drift) * 0.005;
    }

    private void closeAfterDelay() {
        if (this.closeTicks < 0) {
            int low = Math.min(this.closeDelayMin.getValue(), this.closeDelayMax.getValue());
            int high = Math.max(this.closeDelayMin.getValue(), this.closeDelayMax.getValue());
            this.closeTicks = low + this.random.nextInt(high - low + 1);
        }
        if (this.closeTicks-- <= 0) {
            this.closeTicks = -1;
            mc.thePlayer.closeScreen();
        }
    }

    @Override
    public void verifyValue(String mode) {
        switch (mode) {
            case "min-delay":
                if (this.minDelay.getValue() > this.maxDelay.getValue()) {
                    this.maxDelay.setValue(this.minDelay.getValue());
                }
                break;
            case "max-delay":
                if (this.minDelay.getValue() > this.maxDelay.getValue()) {
                    this.minDelay.setValue(this.maxDelay.getValue());
                }
                break;
            case "close-delay-min":
                if (this.closeDelayMin.getValue() > this.closeDelayMax.getValue()) {
                    this.closeDelayMax.setValue(this.closeDelayMin.getValue());
                }
                break;
            case "close-delay-max":
                if (this.closeDelayMin.getValue() > this.closeDelayMax.getValue()) {
                    this.closeDelayMin.setValue(this.closeDelayMax.getValue());
                }
        }
    }
}
