package atlas.module.modules;

import com.google.common.base.CaseFormat;
import atlas.Atlas;
import atlas.enums.FloatModules;
import atlas.event.EventTarget;
import atlas.event.types.EventType;
import atlas.event.types.Priority;
import atlas.events.*;
import atlas.module.Module;
import atlas.property.properties.BooleanProperty;
import atlas.property.properties.IntProperty;
import atlas.property.properties.ModeProperty;
import atlas.property.properties.PercentProperty;
import atlas.mixin.IAccessorKeyBinding;
import atlas.mixin.IAccessorPlayerControllerMP;
import atlas.util.*;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemBow;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemPotion;
import net.minecraft.item.ItemSword;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C00PacketKeepAlive;
import net.minecraft.network.play.client.C01PacketChatMessage;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C07PacketPlayerDigging;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.client.C09PacketHeldItemChange;
import net.minecraft.network.play.client.C0APacketAnimation;
import net.minecraft.network.play.client.C0BPacketEntityAction;
import net.minecraft.network.play.client.C0DPacketCloseWindow;
import net.minecraft.network.play.client.C0EPacketClickWindow;
import net.minecraft.network.play.client.C0FPacketConfirmTransaction;
import net.minecraft.network.play.client.C16PacketClientStatus;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.network.play.server.S12PacketEntityVelocity;
import net.minecraft.network.play.server.S27PacketExplosion;
import net.minecraft.network.play.server.S19PacketEntityStatus;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MovingObjectPosition;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class NoSlow extends Module {
    private static final Minecraft mc = Minecraft.getMinecraft();

    public final ModeProperty swordMode = new ModeProperty("Sword Mode", 1, new String[]{"None", "Vanilla", "Hypixel", "NCP", "NewNCP", "Watchdog", "Intave", "Grim", "NewGrim", "Verus", "AAC", "Spartan", "OpalWatchdog", "GrimAC", "HypixelNew", "IntaveNew", "OldGrim", "VanillaNew", "Exhi", "GrimTest", "GrimSemi", "Luckyvn", "OldIntave", "Intave14", "IntaveBlink", "OldIntaveV2", "Vulcan", "Grim19", "Reuse", "Switch", "Interact", "Blink", "Grim2364", "Grim2371", "Grim-Alternate", "Hit-Window", "Intave-Resync", "Grim-Lock", "NCP-Hop"})

            .hide("Hypixel", "NCP", "NewNCP", "Watchdog", "Grim", "NewGrim", "Verus", "AAC", "Spartan", "OpalWatchdog", "HypixelNew", "OldGrim", "VanillaNew", "Exhi", "GrimTest", "GrimSemi", "Luckyvn", "OldIntave", "IntaveBlink", "OldIntaveV2", "Vulcan", "Grim19")

            .alias("NG-Reuse", "Reuse")
            .alias("NG-Switch", "Switch")
            .alias("NG-Interact", "Interact")
            .alias("NG-Blink", "Blink")
            .alias("NG-Grim2364", "Grim2364")
            .alias("NG-Grim2371", "Grim2371");

    private final java.util.function.BooleanSupplier hwShown = () -> NoSlowHitWindow.MODE.equals(this.swordMode.getModeString());
    public final IntProperty hwOpenHurt = new IntProperty("HW Open Hurt", 2, 0, 8, hwShown);
    public final BooleanProperty hwPingAware = new BooleanProperty("HW Ping Aware", true, hwShown);
    public final IntProperty hwHold = new IntProperty("HW Hold", 4, 2, 10, hwShown);
    public final BooleanProperty hwGuard = new BooleanProperty("HW Guard", true, hwShown);
    public final atlas.property.properties.FloatProperty hwGuardRange = new atlas.property.properties.FloatProperty("HW Guard Range", 3.4F, 2.0F, 6.0F,
            () -> hwShown.getAsBoolean() && this.hwGuard.getValue());
    public final BooleanProperty hwLog = new BooleanProperty("HW Log", true, hwShown);

    public final BooleanProperty hwAura = new BooleanProperty("HW Aura Blocks", true, hwShown);

    public final ModeProperty hwPriority = new ModeProperty("HW Priority", 0, new String[]{"Hit", "Block"},
            () -> hwShown.getAsBoolean() && this.hwAura.getValue());
    private final NoSlowHitWindow hitWindow = new NoSlowHitWindow(this);

    private final NoSlowResync resync = new NoSlowResync(this);

    private final NoSlowGuard guard = new NoSlowGuard(this);

    private final NoSlowHop hop = new NoSlowHop(this);

    private final NoSlowLock lock = new NoSlowLock(this);

    String modeFor(net.minecraft.item.EnumAction action) {
        ModeProperty mode = action == net.minecraft.item.EnumAction.BLOCK ? this.swordMode
                : action == net.minecraft.item.EnumAction.BOW ? this.bowMode
                : action == net.minecraft.item.EnumAction.EAT || action == net.minecraft.item.EnumAction.DRINK ? this.foodMode : null;
        return mode == null ? "None" : mode.getModeString();
    }

    public final IntProperty guardHold = new IntProperty("Guard Hold", 1000, 300, 5000, () -> NoSlowResync.MODE.equals(this.swordMode.getModeString()));
    public final IntProperty swapDelay = new IntProperty("Swap Delay", 0, 0, 3, () -> swordMode.getValue() == 2);
    public final BooleanProperty noAttack = new BooleanProperty("No Attack", false, () -> swordMode.getValue() == 2);
    public final PercentProperty swordMotion = new PercentProperty("Sword Motion", 100, () -> this.swordMode.getValue() != 0);
    public final BooleanProperty swordSprint = new BooleanProperty("Sword Sprint", true, () -> this.swordMode.getValue() != 0);
    public final BooleanProperty onlyKillAuraAutoBlock = new BooleanProperty("Only Kill Aura Auto Block", false, () -> this.swordMode.getValue() != 0);
    public final ModeProperty foodMode = new ModeProperty("Food Mode", 0, new String[]{"None", "Vanilla", "Float", "NCP", "NewNCP", "Watchdog", "Intave", "Grim", "NewGrim", "Verus", "AAC", "Spartan", "OpalWatchdog", "GrimAC", "HypixelNew", "IntaveNew", "OldGrim", "VanillaNew", "Exhi", "GrimTest", "GrimSemi", "Luckyvn", "OldIntave", "Intave14", "IntaveBlink", "OldIntaveV2", "Vulcan", "Grim19", "Grim-Alternate", "Intave-Resync", "Grim-Lock"})

            .hide("Float", "NCP", "NewNCP", "Watchdog", "Grim", "NewGrim", "Verus", "AAC", "Spartan", "OpalWatchdog", "HypixelNew", "OldGrim", "VanillaNew", "Exhi", "GrimTest", "GrimSemi", "Luckyvn", "OldIntave", "IntaveBlink", "OldIntaveV2", "Vulcan", "Grim19");
    public final PercentProperty foodMotion = new PercentProperty("Food Motion", 100, () -> this.foodMode.getValue() != 0);
    public final BooleanProperty foodSprint = new BooleanProperty("Food Sprint", true, () -> this.foodMode.getValue() != 0);
    public final ModeProperty bowMode = new ModeProperty("Bow Mode", 0, new String[]{"None", "Vanilla", "Float", "NCP", "NewNCP", "Watchdog", "Intave", "Grim", "NewGrim", "Verus", "AAC", "Spartan", "OpalWatchdog", "GrimAC", "HypixelNew", "IntaveNew", "OldGrim", "VanillaNew", "Exhi", "GrimTest", "GrimSemi", "Luckyvn", "OldIntave", "Intave14", "IntaveBlink", "OldIntaveV2", "Vulcan", "Grim19", "Grim-Alternate", "Intave-Resync", "Grim-Lock"})

            .hide("Float", "NCP", "NewNCP", "Watchdog", "Grim", "NewGrim", "Verus", "AAC", "Spartan", "OpalWatchdog", "HypixelNew", "OldGrim", "VanillaNew", "Exhi", "GrimTest", "GrimSemi", "Luckyvn", "OldIntave", "IntaveBlink", "OldIntaveV2", "Vulcan", "Grim19");
    public final PercentProperty bowMotion = new PercentProperty("Bow Motion", 100, () -> this.bowMode.getValue() != 0);
    public final BooleanProperty bowSprint = new BooleanProperty("Bow Sprint", true, () -> this.bowMode.getValue() != 0);

    // Miau Client NoSlow modes (ported from miau.module.modules.movement.noslow.*).

    private static final int MIAU_BASE = 3;
    private static final int MIAU_MAX = 12;
    private static final int RAVEN_BASE = 13;
    private static final int RAVEN_GRIMAC = 0;
    private static final int RAVEN_HYPIXEL = 1;
    private static final int RAVEN_INTAVE = 2;
    private static final int RAVEN_OLD_GRIM = 3;
    private static final int RAVEN_VANILLA = 4;
    private static final int MIAU_NCP = 0;
    private static final int MIAU_NEW_NCP = 1;
    private static final int MIAU_WATCHDOG = 2;
    private static final int MIAU_INTAVE = 3;
    private static final int MIAU_GRIM = 4;
    private static final int MIAU_NEW_GRIM = 5;
    private static final int MIAU_VERUS = 6;
    private static final int MIAU_AAC = 7;
    private static final int MIAU_SPARTAN = 8;
    private static final int MIAU_OPAL_WATCHDOG = 9;
    private static final int DONOR_BASE = 18;
    private static final int DONOR_EXHI = 0;
    private static final int DONOR_GRIMTEST = 1;
    private static final int DONOR_GRIMSEMI = 2;
    private static final int DONOR_LUCKYVN = 3;
    private static final int DONOR_OLDINTAVE = 4;
    private static final int DONOR_INTAVE14 = 5;
    private static final int DONOR_INTAVEBLINK = 6;
    private static final int DONOR_OLDINTAVEV2 = 7;
    private static final int DONOR_VULCAN = 8;
    private static final int DONOR_GRIM19 = 9;

    // LiquidBounce NextGen's blocking modes , ported from features/module/modules/movement/noslow/modes (GPL-3.0, as this client).

    private static final int NG_BASE = 28;
    private static final int NG_REUSE = 0;
    private static final int NG_SWITCH = 1;
    private static final int NG_INTERACT = 2;
    private static final int NG_BLINK = 3;
    private static final int NG_GRIM2364 = 4;
    private static final int NG_GRIM2371 = 5;
    private static final int NG_COUNT = 6;

    public final ModeProperty ngTiming = new ModeProperty("NG Timing", 0, new String[]{"PreAndPost", "Pre", "Post"},
            () -> this.ngIdx(this.swordMode) == NG_REUSE || this.ngIdx(this.swordMode) == NG_SWITCH);
    public final IntProperty ngBlinkMaxTicks = new IntProperty("NG Blink MaxTicks", 10, 1, 20,
            () -> this.ngIdx(this.swordMode) == NG_BLINK);
    {
        this.ngTiming.setLabel("Timing");
        this.ngBlinkMaxTicks.setLabel("Blink MaxTicks");
    }

    private final List<Packet<?>> ngBlinkPackets = new ArrayList<Packet<?>>();
    private int ngBlinkTicks;

    private int ngBlinkPause;

    private volatile boolean ngKnocked;
    private volatile boolean ngCorrected;

    private static final int NG_KB_PAUSE = 10;
    private static final int NG_CORRECTION_PAUSE = 20;
    private boolean ngFlushing;
    private int ng2371Tick;
    private boolean ng2371Prevent;

    public final BooleanProperty antiSwitch = new BooleanProperty("Anti-Switch", false, () -> this.hasMiauMode());

    public final IntProperty exhiInterval = new IntProperty("Exhi Interval", 3, 1, 10, () -> swordMode.getValue() == 18 || foodMode.getValue() == 18 || bowMode.getValue() == 18);
    public final BooleanProperty exhiPacket = new BooleanProperty("Exhi Packet", true, () -> swordMode.getValue() == 18 || foodMode.getValue() == 18 || bowMode.getValue() == 18);
    public final IntProperty grimTestMaxTicks = new IntProperty("GrimTest MaxTicks", 5, 1, 20, () -> swordMode.getValue() == 19 || foodMode.getValue() == 19 || bowMode.getValue() == 19);
    public final BooleanProperty grimTestBuffer = new BooleanProperty("GrimTest Buffer", true, () -> swordMode.getValue() == 19 || foodMode.getValue() == 19 || bowMode.getValue() == 19);
    public final IntProperty grimSemiInterval = new IntProperty("GrimSemi Interval", 5, 3, 20, () -> swordMode.getValue() == 20 || foodMode.getValue() == 20 || bowMode.getValue() == 20);
    public final BooleanProperty grimSemiSwap = new BooleanProperty("GrimSemi Swap", true, () -> swordMode.getValue() == 20 || foodMode.getValue() == 20 || bowMode.getValue() == 20);
    public final IntProperty luckyvnInterval = new IntProperty("Luckyvn Interval", 1, 1, 10, () -> swordMode.getValue() == 21 || foodMode.getValue() == 21 || bowMode.getValue() == 21);
    public final BooleanProperty luckyvnSwap = new BooleanProperty("Luckyvn Swap", true, () -> swordMode.getValue() == 21 || foodMode.getValue() == 21 || bowMode.getValue() == 21);
    public final IntProperty oldIntaveDelay = new IntProperty("OldIntave Delay", 10, 1, 20, () -> swordMode.getValue() == 22 || foodMode.getValue() == 22 || bowMode.getValue() == 22);
    public final BooleanProperty oldIntavePacket = new BooleanProperty("OldIntave Packet", true, () -> swordMode.getValue() == 22 || foodMode.getValue() == 22 || bowMode.getValue() == 22);
    public final IntProperty intave14Interval = new IntProperty("Intave14 Interval", 800, 100, 2000, () -> swordMode.getValue() == 23 || foodMode.getValue() == 23 || bowMode.getValue() == 23);
    public final BooleanProperty intave14Sprint = new BooleanProperty("Intave14 Sprint", true, () -> swordMode.getValue() == 23 || foodMode.getValue() == 23 || bowMode.getValue() == 23);
    public final IntProperty intaveBlinkInterval = new IntProperty("IntaveBlink Interval", 5, 1, 20, () -> swordMode.getValue() == 24 || foodMode.getValue() == 24 || bowMode.getValue() == 24);
    public final BooleanProperty intaveBlinkPacket = new BooleanProperty("IntaveBlink Packet", true, () -> swordMode.getValue() == 24 || foodMode.getValue() == 24 || bowMode.getValue() == 24);
    public final IntProperty oldIntaveV2Delay = new IntProperty("OldIntaveV2 Delay", 5, 1, 20, () -> swordMode.getValue() == 25 || foodMode.getValue() == 25 || bowMode.getValue() == 25);
    public final BooleanProperty oldIntaveV2Packet = new BooleanProperty("OldIntaveV2 Packet", true, () -> swordMode.getValue() == 25 || foodMode.getValue() == 25 || bowMode.getValue() == 25);
    public final IntProperty vulcanInterval = new IntProperty("Vulcan Interval", 4, 1, 10, () -> swordMode.getValue() == 26 || foodMode.getValue() == 26 || bowMode.getValue() == 26);
    public final BooleanProperty vulcanPacket = new BooleanProperty("Vulcan Packet", true, () -> swordMode.getValue() == 26 || foodMode.getValue() == 26 || bowMode.getValue() == 26);
    public final IntProperty grim19Interval = new IntProperty("Grim19 Interval", 5, 1, 20, () -> swordMode.getValue() == 27 || foodMode.getValue() == 27 || bowMode.getValue() == 27);
    public final BooleanProperty grim19Swap = new BooleanProperty("Grim19 Swap", true, () -> swordMode.getValue() == 27 || foodMode.getValue() == 27 || bowMode.getValue() == 27);

    private boolean bpSlot, bpAttack, bpSwing, bpBlock, bpInventory;
    private boolean savedSlot, savedAttack, savedSwing, savedBlock, savedInventory;

    private int newNcpDisable;
    private int intaveDisable;
    private int spartanDisable;

    private int wdOffGroundTicks;
    private boolean wdStop;
    private boolean wdDisable;

    private int newGrimTicks;

    private int opalNextCycleTick = -1;
    private boolean opalRunThisTick;
    private boolean opalStopUse;
    private boolean opalBlocking;
    private int opalSlotChangeTick = -1;

    private int ravenHypOffTicks;
    private boolean ravenHypSend;
    private boolean ravenLastUsing;

    private int exhiTicks;
    private final List<Packet<?>> grimTestPackets = new ArrayList<Packet<?>>();
    private boolean grimTestHolding;
    private boolean grimTestFake;
    private boolean grimTestPending;
    private int grimTestTicks;
    private final List<Packet<?>> grimSemiPackets = new ArrayList<Packet<?>>();
    private boolean grimSemiHolding;
    private boolean grimSemiPendingClear;
    private boolean grimSemiWaitSwap;
    private int grimSemiSlot;
    private int grimSemiTicks;
    private int luckyvnTicks;
    private int oldIntaveTicks;
    private long intave14LastRelease;
    private int oldIntaveV2Ticks;
    private int vulcanTicks;
    private int grim19Ticks;

    private int delay = 0;
    private boolean post = false;

    public NoSlow() {
        super("NoSlow", false, false, "Keeps full speed while blocking or eating.");

        atlas.management.PacketHub.register("NoSlow", atlas.management.PacketHub.MOVEMENT,
                () -> this.ngBlinkPackets.size() + this.grimTestPackets.size() + this.grimSemiPackets.size(), () -> {
                    this.ngBlinkFlush();
                    this.flushGrimTest();
                    this.flushGrimSemi();
                });
    }

    public boolean isSwordActive() {
        return this.swordMode.getValue() != 0 && ItemUtil.isHoldingSword() && !swordYields()
                && (!this.onlyKillAuraAutoBlock.getValue() || this.isKillAuraAutoBlocking());
    }

    static boolean swordYields() {
        return KillAuraLB.rhythmRuns();
    }

    public boolean isFoodActive() {
        return this.foodMode.getValue() != 0 && ItemUtil.isEating();
    }

    public boolean isBowActive() {
        return this.bowMode.getValue() != 0 && ItemUtil.isUsingBow();
    }

    public boolean isFloatMode() {
        return this.foodMode.getValue() == 2 && ItemUtil.isEating()
                || this.bowMode.getValue() == 2 && ItemUtil.isUsingBow();
    }

    private boolean isKillAuraAutoBlocking() {
        KillAura aura = (KillAura) Atlas.moduleManager.modules.get(KillAura.class);
        if (!aura.isPlayerBlocking() || !aura.isEnabled()) {
            return false;
        }

        return aura.isBlocking() || aura.isAuraBlocking();
    }

    public boolean hitWindowTakesAura() {
        return this.isEnabled() && this.hitWindow.selected() && this.hwAura.getValue();
    }

    public boolean hitWindowServerBlocking() {
        return this.hitWindow.slowed();
    }

    public void hitWindowPostponed() {
        this.hitWindow.postponed();
    }

    public static boolean slowsMove(net.minecraft.client.entity.EntityPlayerSP player) {
        return slowsMove(player, true);
    }

    public static boolean wouldSlowMove(net.minecraft.client.entity.EntityPlayerSP player) {
        return slowsMove(player, false);
    }

    private static boolean slowsMove(net.minecraft.client.entity.EntityPlayerSP player, boolean counted) {
        if (KillAuraLB.rhythmRuns()) {
            return !KillAuraLB.rhythmUnslowed() && player.isUsingItem();
        }
        NoSlow noSlow = (NoSlow) atlas.Atlas.moduleManager.modules.get(NoSlow.class);
        if (noSlow.isEnabled()) {
            if (noSlow.guard.managing()) {
                return noSlow.guard.slows();
            }
            if (noSlow.isMiauAnyActive()) {
                return !(counted ? noSlow.shouldCancelMiauSlowdown() : noSlow.wouldCancelMiauSlowdown());
            }
            if (noSlow.isAnyActive()) {
                return false;
            }
        }
        return player.isUsingItem();
    }

    public boolean isAnyActive() {
        if (this.resync.selected()) {
            return mc.thePlayer.isUsingItem() && this.resync.fast();
        }
        if (this.lock.selected()) {
            return mc.thePlayer.isUsingItem() && this.lock.fast();
        }
        if (ItemUtil.isHoldingSword() && swordYields()) {
            return false;
        }
        if (this.hitWindow.selected() && ItemUtil.isHoldingSword()) {
            return this.hitWindow.managing() && (mc.thePlayer.isUsingItem() || this.hitWindow.delegated());
        }
        if (this.ng2371Prevent && this.ngIdx(this.swordMode) == NG_GRIM2371 && ItemUtil.isHoldingSword()) {
            return false;
        }
        if (this.swordMode.getValue() != 2) {
            return mc.thePlayer.isUsingItem() && (this.isSwordActive() || this.isFoodActive() || this.isBowActive());
        } else if (this.swordMode.getValue() == 2 && isSwordActive()) {
            KillAura killAura = (KillAura) Atlas.moduleManager.getModule(KillAura.class);
            if (!noAttack.getValue() || !((killAura.blockTick == 0 && killAura.autoBlock.getValue() == 2) || (killAura.autoBlock.getValue() == 6 && killAura.blockTick == killAura.attackTick.getValue()) || (killAura.autoBlock.getValue() != 6 && killAura.autoBlock.getValue() != 2) || (killAura.autoBlock.getValue() == 5 && killAura.blockTick == 0) && killAura.isEnabled() && killAura.isPlayerBlocking())) {
                return delay == 0;
            }
        }
        return false;
    }

    public boolean canSprint() {
        if (this.resync.selected()) {
            return this.resync.fast();
        }
        if (this.lock.selected()) {
            return this.lock.fast();
        }
        return this.isSwordActive() && this.swordSprint.getValue()
                || this.isFoodActive() && this.foodSprint.getValue()
                || this.isBowActive() && this.bowSprint.getValue();
    }

    public int getMotionMultiplier() {
        if (this.resync.selected() || this.lock.selected()) {
            return 100;
        }
        if (ItemUtil.isHoldingSword()) {
            return this.swordMotion.getValue();
        } else if (ItemUtil.isEating()) {
            return this.foodMotion.getValue();
        } else {
            return ItemUtil.isUsingBow() ? this.bowMotion.getValue() : 100;
        }
    }

    @EventTarget
    public void onUpdate(UpdateEvent event) {
        if (mc.thePlayer != null && mc.theWorld != null) {
            if (event.getType() == EventType.PRE) {
                this.savedSlot = this.bpSlot;
                this.savedAttack = this.bpAttack;
                this.savedSwing = this.bpSwing;
                this.savedBlock = this.bpBlock;
                this.savedInventory = this.bpInventory;
            } else if (event.getType() == EventType.POST) {
                this.resetBadPackets();
            }
        }
        if (!this.isEnabled()) return;
        if (mc.thePlayer != null && mc.theWorld != null) {
            this.resync.update(event.getType() == EventType.PRE);
            if (event.getType() == EventType.POST) {
                this.guard.afterStep();
            }
            this.updateMiau(event);
            if (this.ngIdx(this.swordMode) >= 0) {
                this.updateNextGen(event);
            }
        }
        if (ItemUtil.isHoldingSword() && mc.thePlayer.isUsingItem()) {
            if (isSwordActive()) {
                if (this.swordMode.getValue() == 2) {
                    if (event.getType() == EventType.PRE) {
                        delay--;
                        if (delay < 0) {
                            KillAura killAura = (KillAura) Atlas.moduleManager.getModule(KillAura.class);
                            if (!noAttack.getValue() || !((killAura.blockTick == 0 && killAura.autoBlock.getValue() == 2) || (killAura.autoBlock.getValue() == 6 && killAura.blockTick == killAura.attackTick.getValue()) || (killAura.autoBlock.getValue() != 6 && killAura.autoBlock.getValue() != 2) || (killAura.autoBlock.getValue() == 5 && killAura.blockTick == 0) && killAura.isEnabled() && killAura.isPlayerBlocking())) {
                                int randomSlot = new Random().nextInt(9);
                                while (randomSlot == mc.thePlayer.inventory.currentItem) {
                                    randomSlot = new Random().nextInt(9);
                                }
                                PacketUtil.sendPacket(new C09PacketHeldItemChange(randomSlot));
                                PacketUtil.sendPacket(new C09PacketHeldItemChange(mc.thePlayer.inventory.currentItem));
                            }
                            post = true;
                            delay = swapDelay.getValue();
                        }
                    }
                }
            }
        } else {
            if (post) {
                post = false;
            }
        }
    }

    @EventTarget
    public void onMotion(PostMotionEvent event) {
        if (!this.isEnabled()) return;
        if (!ItemUtil.isHoldingSword() || !mc.thePlayer.isUsingItem()) return;
        if (isSwordActive()) {
            if (this.swordMode.getValue() == 2) {
                if (post) {
                    post = false;
                }
            }
        }
    }

    public static final String GRIM_ALTERNATE = "Grim-Alternate";
    private int alternateTick;

    private boolean isAlternateActive() {
        return mc.thePlayer.isUsingItem()
                && (this.isSwordActive() && GRIM_ALTERNATE.equals(this.swordMode.getModeString())
                || this.isFoodActive() && GRIM_ALTERNATE.equals(this.foodMode.getModeString())
                || this.isBowActive() && GRIM_ALTERNATE.equals(this.bowMode.getModeString()));
    }

    static boolean alternateSlowed(int tickOfUse) {
        return tickOfUse % 2 == 0;
    }

    @EventTarget
    public void onLivingUpdate(LivingUpdateEvent event) {
        if (this.isEnabled() && mc.thePlayer != null && this.lock.walks() && mc.thePlayer.isSprinting()) {
            mc.thePlayer.setSprinting(false);
        }
        boolean alternate = this.isEnabled() && mc.thePlayer != null && this.isAlternateActive();
        if (!alternate) {
            this.alternateTick = 0;
        }
        if (this.isEnabled() && this.hitWindow.managing() && ItemUtil.isHoldingSword()
                && (mc.thePlayer.isUsingItem() || this.hitWindow.delegated())) {
            if (this.hitWindow.slowed()) {
                mc.thePlayer.movementInput.moveForward *= 0.2F;
                mc.thePlayer.movementInput.moveStrafe *= 0.2F;
                mc.thePlayer.setSprinting(false);
            }
            return;
        }
        if (this.isEnabled() && this.isAnyActive()) {
            float multiplier = (float) this.getMotionMultiplier() / 100.0F;
            if (alternate) {
                multiplier = alternateSlowed(++this.alternateTick) ? 0.2F : 1.0F;
            }
            mc.thePlayer.movementInput.moveForward *= multiplier;
            mc.thePlayer.movementInput.moveStrafe *= multiplier;
            if (!this.canSprint()) {
                mc.thePlayer.setSprinting(false);
            }
        }
    }

    @EventTarget
    public void onTickStart(TickEvent event) {
        if (event.getType() == EventType.PRE && mc.thePlayer != null && mc.theWorld != null) {
            this.resync.tick();
            if (this.isEnabled()) {
                this.guard.tick();
            }
            this.lock.tick();
        }
    }

    @EventTarget(Priority.LOWEST)
    public void onResyncInput(MoveInputEvent event) {
        if (mc.thePlayer != null) {
            this.resync.input();
            this.guard.input();
        }
    }

    @EventTarget(Priority.LOWEST)
    public void onStrafe(atlas.events.StrafeEvent event) {
        if (mc.thePlayer != null) {
            this.hop.strafe(event);
        }
    }

    @EventTarget
    public void onAttack(atlas.events.AttackEvent event) {
        if (this.isEnabled() && mc.thePlayer != null) {
            this.guard.attack(event);
        }
    }

    public static boolean holdsGuard() {
        NoSlow noSlow = Atlas.moduleManager == null ? null : (NoSlow) Atlas.moduleManager.modules.get(NoSlow.class);
        return noSlow != null && noSlow.isEnabled() && noSlow.guard.managing();
    }

    @EventTarget(Priority.LOW)
    public void onPlayerUpdate(PlayerUpdateEvent event) {
        if (this.isEnabled() && this.isFloatMode()) {
            int item = mc.thePlayer.inventory.currentItem;
            Atlas.floatManager.setFloatState(true, FloatModules.NO_SLOW);
        } else {
            Atlas.floatManager.setFloatState(false, FloatModules.NO_SLOW);
        }
    }

    @EventTarget
    public void onRightClick(RightClickMouseEvent event) {
        if (this.isEnabled()) {
            if (this.resync.managing()) {
                event.setCancelled(true);
                return;
            }
            if (mc.objectMouseOver != null) {
                switch (mc.objectMouseOver.typeOfHit) {
                    case BLOCK:
                        BlockPos blockPos = mc.objectMouseOver.getBlockPos();
                        if (BlockUtil.isInteractable(blockPos) && !PlayerUtil.isSneaking()) {
                            return;
                        }
                        break;
                    case ENTITY:
                        Entity entityHit = mc.objectMouseOver.entityHit;
                        if (entityHit instanceof EntityVillager) {
                            return;
                        }
                        if (entityHit instanceof EntityLivingBase && TeamUtil.isShop((EntityLivingBase) entityHit)) {
                            return;
                        }
                }
            }
            if (this.isFloatMode() && !Atlas.floatManager.isPredicted() && mc.thePlayer.onGround) {
                event.setCancelled(true);
                mc.thePlayer.motionY = 0.42F;
            }
            this.guard.rightClick(event);
            this.resync.rightClick(event);
            this.lock.rightClick(event);
            int heldMiauMode = this.heldItemMiauMode();
            if (heldMiauMode == MIAU_WATCHDOG) {
                this.watchdogOnRightClick(event);
            } else if (heldMiauMode == MIAU_OPAL_WATCHDOG && this.miauSwordActive(MIAU_OPAL_WATCHDOG)) {
                event.setCancelled(true);
            }
        }
    }

    @EventTarget
    public void onPacket(PacketEvent event) {
        if (event.getType() == EventType.SEND) {
            Packet<?> packet = event.getPacket();
            if (packet instanceof C09PacketHeldItemChange) {
                this.bpSlot = true;
            } else if (packet instanceof C0APacketAnimation) {
                this.bpSwing = true;
            } else if (packet instanceof C02PacketUseEntity) {
                this.bpAttack = true;
            } else if (packet instanceof C08PacketPlayerBlockPlacement || packet instanceof C07PacketPlayerDigging) {
                this.bpBlock = true;
            } else if (packet instanceof C0EPacketClickWindow
                    || (packet instanceof C16PacketClientStatus
                    && ((C16PacketClientStatus) packet).getStatus() == C16PacketClientStatus.EnumState.OPEN_INVENTORY_ACHIEVEMENT)
                    || packet instanceof C0DPacketCloseWindow) {
                this.bpInventory = true;
            }
        }
        if (!this.isEnabled() || mc.thePlayer == null || mc.theWorld == null) {
            return;
        }
        this.hitWindow.onPacket(event);
        this.resync.packet(event);
        this.guard.packet(event);
        this.lock.packet(event);
        if (this.ngIdx(this.swordMode) == NG_BLINK || !this.ngBlinkPackets.isEmpty()) {
            this.ngBlinkOnPacket(event);
        }
        if (event.getType() == EventType.RECEIVE && event.getPacket() instanceof S08PacketPlayerPosLook) {
            if (this.isMiauModeUsed(MIAU_NEW_NCP)) {
                this.newNcpDisable = 0;
            }
            if (this.isMiauModeUsed(MIAU_SPARTAN)) {
                this.spartanDisable = 0;
            }
        }
        if (this.isMiauModeUsed(MIAU_INTAVE)
                && event.getType() == EventType.SEND
                && event.getPacket() instanceof C08PacketPlayerBlockPlacement) {
            if (this.miauSwordActive(MIAU_INTAVE) && !this.bad(false, true, true, false, false)) {
                int currentSlot = mc.thePlayer.inventory.currentItem;
                PacketUtil.sendPacket(new C09PacketHeldItemChange(currentSlot % 8 + 1));
                PacketUtil.sendPacket(new C09PacketHeldItemChange(currentSlot));
            }
        }
        if (this.isMiauModeUsed(MIAU_OPAL_WATCHDOG)) {
            this.opalOnPacket(event);
        }
        if (this.isRavenModeUsed(RAVEN_GRIMAC)
                || this.isRavenModeUsed(RAVEN_HYPIXEL)
                || this.isRavenModeUsed(RAVEN_INTAVE)
                || this.isRavenModeUsed(RAVEN_OLD_GRIM)
                || this.isRavenModeUsed(RAVEN_VANILLA)) {
            this.ravenOnPacket(event);
        }
        if (this.isDonorModeUsed(DONOR_EXHI)
                || this.isDonorModeUsed(DONOR_GRIMTEST)
                || this.isDonorModeUsed(DONOR_GRIMSEMI)
                || this.isDonorModeUsed(DONOR_LUCKYVN)
                || this.isDonorModeUsed(DONOR_OLDINTAVE)
                || this.isDonorModeUsed(DONOR_INTAVE14)
                || this.isDonorModeUsed(DONOR_INTAVEBLINK)
                || this.isDonorModeUsed(DONOR_OLDINTAVEV2)
                || this.isDonorModeUsed(DONOR_VULCAN)
                || this.isDonorModeUsed(DONOR_GRIM19)) {
            this.donorOnPacket(event);
        }
    }

    @EventTarget
    public void onLoadWorld(LoadWorldEvent event) {
        this.ngBlinkPackets.clear();
        this.hitWindow.worldChanged();
        this.lock.forget();
        this.guard.newWorld();
        this.onDisabled();
    }

    @EventTarget
    public void onTickHitWindow(atlas.events.TickEvent event) {
        if (event.getType() == EventType.PRE && this.isEnabled()) {
            this.hitWindow.tick();
        }
    }

    @Override
    public void onEnabled() {
        this.ngReset();
        this.newGrimTicks = 0;
        this.ravenHypOffTicks = 0;
        this.ravenHypSend = false;
        this.ravenLastUsing = false;
        this.exhiTicks = 0;
        this.grimTestPackets.clear();
        this.grimTestHolding = false;
        this.grimTestFake = false;
        this.grimTestPending = false;
        this.grimTestTicks = 0;
        this.grimSemiPackets.clear();
        this.grimSemiHolding = false;
        this.grimSemiPendingClear = false;
        this.grimSemiWaitSwap = false;
        this.grimSemiTicks = 0;
        this.luckyvnTicks = 0;
        this.oldIntaveTicks = 0;
        this.intave14LastRelease = 0L;
        this.oldIntaveV2Ticks = 0;
        this.vulcanTicks = 0;
        this.grim19Ticks = 0;
    }

    @Override
    public void onDisabled() {
        this.hitWindow.reset();
        this.resync.stop();
        this.guard.stop();
        this.lock.stop();
        this.ngReset();
        this.newGrimTicks = 0;
        this.ravenHypOffTicks = 0;
        this.ravenHypSend = false;
        this.ravenLastUsing = false;
        this.exhiTicks = 0;
        this.flushGrimTest();
        this.grimTestHolding = false;
        this.grimTestFake = false;
        this.grimTestPending = false;
        this.grimTestTicks = 0;
        this.flushGrimSemi();
        this.grimSemiHolding = false;
        this.grimSemiPendingClear = false;
        this.grimSemiWaitSwap = false;
        this.grimSemiTicks = 0;
        this.luckyvnTicks = 0;
        this.oldIntaveTicks = 0;
        this.intave14LastRelease = 0L;
        this.oldIntaveV2Ticks = 0;
        this.vulcanTicks = 0;
        this.grim19Ticks = 0;
        if (this.isMiauModeUsed(MIAU_OPAL_WATCHDOG) && mc.thePlayer != null) {
            this.opalRelease();
            this.opalResetCycle();
        }
    }

    private int miauIdx(ModeProperty property) {
        int v = property.getValue();
        return v >= MIAU_BASE && v <= MIAU_MAX ? v - MIAU_BASE : -1;
    }

    private int ravenIdx(ModeProperty property) {
        int v = property.getValue();
        return v >= RAVEN_BASE ? v - RAVEN_BASE : -1;
    }

    private boolean hasMiauMode() {
        return this.miauIdx(this.swordMode) >= 0
                || this.miauIdx(this.foodMode) >= 0
                || this.miauIdx(this.bowMode) >= 0;
    }

    private boolean isRavenModeUsed(int mode) {
        return this.ravenIdx(this.swordMode) == mode
                || this.ravenIdx(this.foodMode) == mode
                || this.ravenIdx(this.bowMode) == mode;
    }

    private boolean ravenSwordActive(int mode) {
        return this.ravenIdx(this.swordMode) == mode && ItemUtil.isHoldingSword() && !swordYields()
                && (!this.onlyKillAuraAutoBlock.getValue() || this.isKillAuraAutoBlocking());
    }

    private boolean ravenFoodActive(int mode) {
        return this.ravenIdx(this.foodMode) == mode && ItemUtil.isEating();
    }

    private boolean ravenBowActive(int mode) {
        return this.ravenIdx(this.bowMode) == mode && ItemUtil.isUsingBow();
    }

    private boolean ravenAnyActive(int mode) {
        return mc.thePlayer != null && mc.thePlayer.isUsingItem()
                && (this.ravenSwordActive(mode) || this.ravenFoodActive(mode) || this.ravenBowActive(mode));
    }

    private boolean isMiauModeUsed(int mode) {
        return this.miauIdx(this.swordMode) == mode
                || this.miauIdx(this.foodMode) == mode
                || this.miauIdx(this.bowMode) == mode;
    }

    private int heldItemMiauMode() {
        net.minecraft.item.ItemStack held = mc.thePlayer.getHeldItem();
        if (held == null) {
            return -1;
        }
        if (ItemUtil.isHoldingSword()) {
            return swordYields() ? -1 : this.miauIdx(this.swordMode);
        }
        if (ItemUtil.isEating() || held.getItem() instanceof ItemFood || held.getItem() instanceof ItemPotion) {
            return this.miauIdx(this.foodMode);
        }
        if (held.getItem() instanceof ItemBow) {
            return this.miauIdx(this.bowMode);
        }
        return -1;
    }

    private boolean miauSwordActive(int mode) {
        return this.miauIdx(this.swordMode) == mode && ItemUtil.isHoldingSword() && !swordYields()
                && (!this.onlyKillAuraAutoBlock.getValue() || this.isKillAuraAutoBlocking());
    }

    private boolean miauFoodActive(int mode) {
        return this.miauIdx(this.foodMode) == mode && ItemUtil.isEating();
    }

    private boolean miauBowActive(int mode) {
        return this.miauIdx(this.bowMode) == mode && ItemUtil.isUsingBow();
    }

    private boolean miauPotionActive(int mode) {
        return this.miauIdx(this.foodMode) == mode
                && mc.thePlayer.isUsingItem()
                && mc.thePlayer.getHeldItem() != null
                && mc.thePlayer.getHeldItem().getItem() instanceof ItemPotion;
    }

    private boolean miauAnyActive(int mode) {
        return mc.thePlayer.isUsingItem()
                && (this.miauSwordActive(mode) || this.miauFoodActive(mode) || this.miauBowActive(mode) || this.miauPotionActive(mode));
    }

    public boolean isMiauAntiSwitchActive() {
        if (!this.isEnabled() || !this.antiSwitch.getValue() || mc.thePlayer == null || mc.theWorld == null) {
            return false;
        }
        net.minecraft.item.ItemStack heldItem = mc.thePlayer.getHeldItem();
        if (heldItem == null || !(heldItem.getItem() instanceof ItemSword)) {
            return false;
        }
        return mc.thePlayer.isUsingItem();
    }

    public boolean isMiauAnyActive() {
        if (mc.thePlayer == null || !mc.thePlayer.isUsingItem()) {
            return false;
        }
        int mode = this.heldItemMiauMode();
        return mode >= 0 && this.miauAnyActive(mode);
    }

    public float getMiauMotionMultiplier() {
        if (this.heldItemMiauMode() == MIAU_GRIM) {
            return 0.35f;
        }
        return 1.0f;
    }

    public boolean shouldCancelMiauSlowdown() {
        if (!this.isEnabled()) {
            return false;
        }
        if (this.heldItemMiauMode() == MIAU_NEW_GRIM) {
            if (!this.miauAnyActive(MIAU_NEW_GRIM)) {
                this.newGrimTicks = 0;
                return false;
            }
            this.newGrimTicks++;
            if (this.newGrimTicks >= 2) {
                this.newGrimTicks = 0;
                return true;
            }
            return false;
        }
        return true;
    }

    public boolean wouldCancelMiauSlowdown() {
        if (!this.isEnabled()) {
            return false;
        }
        if (this.heldItemMiauMode() == MIAU_NEW_GRIM) {
            return this.miauAnyActive(MIAU_NEW_GRIM) && this.newGrimTicks + 1 >= 2;
        }
        return true;
    }

    private boolean bad(boolean slotCheck, boolean attackCheck, boolean swingCheck, boolean blockCheck, boolean inventoryCheck) {
        return (this.savedSlot && slotCheck)
                || (this.savedAttack && attackCheck)
                || (this.savedSwing && swingCheck)
                || (this.savedBlock && blockCheck)
                || (this.savedInventory && inventoryCheck);
    }

    private void resetBadPackets() {
        this.bpSlot = false;
        this.bpAttack = false;
        this.bpSwing = false;
        this.bpBlock = false;
        this.bpInventory = false;
        this.savedSlot = false;
        this.savedAttack = false;
        this.savedSwing = false;
        this.savedBlock = false;
        this.savedInventory = false;
    }

    private int ngIdx(ModeProperty property) {
        int v = property.getValue();
        return v >= NG_BASE && v < NG_BASE + NG_COUNT ? v - NG_BASE : -1;
    }

    private boolean ngBlocking() {
        return this.isEnabled() && ItemUtil.isHoldingSword() && mc.thePlayer.isUsingItem() && !swordYields()
                && (!this.onlyKillAuraAutoBlock.getValue() || this.isKillAuraAutoBlocking());
    }

    private void ngSendRelease() {
        PacketUtil.sendPacket(new C07PacketPlayerDigging(
                C07PacketPlayerDigging.Action.RELEASE_USE_ITEM, BlockPos.ORIGIN, EnumFacing.DOWN));
    }

    private void ngSendUse() {
        if (mc.thePlayer.getHeldItem() != null) {
            PacketUtil.sendPacket(new C08PacketPlayerBlockPlacement(mc.thePlayer.getHeldItem()));
        }
    }

    private void ngSendSlot(int slot) {
        PacketUtil.sendPacket(new C09PacketHeldItemChange(slot));
    }

    private void updateNextGen(UpdateEvent event) {
        int mode = this.ngIdx(this.swordMode);
        boolean pre = event.getType() == EventType.PRE;
        boolean blocking = this.ngBlocking();
        if (mode == NG_GRIM2371) {
            if (pre) {
                if (blocking) {
                    this.ng2371Tick = (this.ng2371Tick + 1) % 3;
                    this.ng2371Prevent = this.ng2371Tick == 2;
                    if (!this.ng2371Prevent) {
                        this.ngSendUse();
                    }
                } else {
                    this.ng2371Tick = 0;
                    this.ng2371Prevent = false;
                }
            }
            return;
        }
        this.ng2371Prevent = false;
        if (mode == NG_BLINK) {
            if (pre) {
                this.ngBlinkServerEvents();
                if (this.ngBlinkPause > 0) {
                    this.ngBlinkPause--;
                }
                if (blocking && this.ngBlinkPause == 0 && this.ngBlinkTicks < this.ngBlinkMaxTicks.getValue()) {
                    this.ngBlinkTicks++;
                } else {
                    this.ngBlinkFlush();
                }
            }
            return;
        }
        if (!blocking) {
            return;
        }
        int slot = mc.thePlayer.inventory.currentItem;
        int timing = this.ngTiming.getValue();
        switch (mode) {
            case NG_REUSE:

                if (timing == 0) {
                    if (pre) {
                        this.ngSendRelease();
                    } else {
                        this.ngSendUse();
                    }
                } else if ((timing == 1) == pre) {
                    this.ngSendRelease();
                    this.ngSendUse();
                }
                break;
            case NG_SWITCH:

                if (timing == 0) {
                    if (pre) {
                        this.ngSendSlot((slot + 1) % 8);
                    } else {
                        this.ngSendSlot(slot);
                        this.ngSendUse();
                    }
                } else if ((timing == 1) == pre) {
                    this.ngSendSlot((slot + 1) % 8);
                    this.ngSendSlot(slot);
                }
                break;
            case NG_INTERACT:
                if (!pre) {
                    this.ngSendSlot(slot);
                    this.ngSendUse();
                }
                break;
            case NG_GRIM2364:

                if (pre) {
                    this.ngSendSlot(slot % 8 + 1);
                    this.ngSendSlot(slot % 7 + 2);
                    this.ngSendSlot(slot);
                }
                break;
            default:
                break;
        }
    }

    private void ngBlinkOnPacket(PacketEvent event) {
        if (this.ngFlushing) {
            return;
        }
        Packet<?> packet = event.getPacket();
        if (event.getType() == EventType.RECEIVE) {
            if (packet instanceof S08PacketPlayerPosLook) {
                this.ngCorrected = true;
            } else if (packet instanceof S27PacketExplosion
                    || packet instanceof S12PacketEntityVelocity && mc.thePlayer != null
                    && ((S12PacketEntityVelocity) packet).getEntityID() == mc.thePlayer.getEntityId()) {
                this.ngKnocked = true;
            }
            return;
        }
        if (!"Client thread".equals(Thread.currentThread().getName())) {
            return;
        }
        if (this.ngBlinkServerEvents()) {
            return;
        }
        if (packet instanceof C00PacketKeepAlive || packet instanceof C01PacketChatMessage) {
            return;
        }
        if (packet instanceof C0FPacketConfirmTransaction) {
            this.ngBlinkFlush();
            return;
        }
        if (packet instanceof C03PacketPlayer && this.ngIdx(this.swordMode) == NG_BLINK && this.ngBlocking()
                && this.ngBlinkPause == 0 && this.ngBlinkTicks < this.ngBlinkMaxTicks.getValue()) {
            if (atlas.management.PacketHub.take(event, "NoSlow")) {
                this.ngBlinkPackets.add(packet);
                return;
            }
            if (event.isCancelled()) {
                return;
            }
        }
        this.ngBlinkFlush();
    }

    private boolean ngBlinkServerEvents() {
        if (this.ngCorrected) {
            this.ngCorrected = false;
            this.ngKnocked = false;
            this.ngBlinkPackets.clear();
            this.ngBlinkTicks = 0;
            this.ngBlinkPause = NG_CORRECTION_PAUSE;
            return true;
        }
        if (this.ngKnocked) {
            this.ngKnocked = false;
            this.ngBlinkFlush();
            this.ngBlinkPause = Math.max(this.ngBlinkPause, NG_KB_PAUSE);
            return true;
        }
        return false;
    }

    private void ngBlinkFlush() {
        this.ngBlinkTicks = 0;
        if (this.ngBlinkPackets.isEmpty()) {
            return;
        }
        this.ngFlushing = true;
        try {
            for (Packet<?> p : new ArrayList<Packet<?>>(this.ngBlinkPackets)) {
                PacketUtil.sendPacketNoEvent(p);
            }
        } finally {
            this.ngBlinkPackets.clear();
            this.ngFlushing = false;
        }
    }

    private void ngReset() {
        if (mc.thePlayer != null && mc.getNetHandler() != null) {
            this.ngBlinkFlush();
        } else {
            this.ngBlinkPackets.clear();
        }
        this.ngBlinkTicks = 0;
        this.ngBlinkPause = 0;
        this.ngKnocked = false;
        this.ngCorrected = false;
        this.ng2371Tick = 0;
        this.ng2371Prevent = false;
    }

    private void miauApplyMotion() {
        float multiplier = this.getMiauMotionMultiplier();
        mc.thePlayer.movementInput.moveForward *= multiplier;
        mc.thePlayer.movementInput.moveStrafe *= multiplier;
    }

    private KillAura getKillAura() {
        return (KillAura) Atlas.moduleManager.modules.get(KillAura.class);
    }

    private void updateMiau(UpdateEvent event) {
        if (this.isMiauModeUsed(MIAU_NCP)) {
            this.updateMiauNCP(event);
        }
        if (this.isMiauModeUsed(MIAU_NEW_NCP)) {
            this.newNcpDisable = this.updateMiauC09Bypass(event, MIAU_NEW_NCP, this.newNcpDisable, false);
        }
        if (this.isMiauModeUsed(MIAU_WATCHDOG)) {
            this.updateMiauWatchdog(event);
        }
        if (this.isMiauModeUsed(MIAU_INTAVE)) {
            this.intaveDisable = this.updateMiauC09Bypass(event, MIAU_INTAVE, this.intaveDisable, false);
        }
        if (this.isMiauModeUsed(MIAU_GRIM)) {
            this.updateMiauGrim(event);
        }
        if (this.isMiauModeUsed(MIAU_VERUS)) {
            this.updateMiauVerus(event);
        }
        if (this.isMiauModeUsed(MIAU_AAC)) {
            this.updateMiauAAC(event);
        }
        if (this.isMiauModeUsed(MIAU_SPARTAN)) {
            this.spartanDisable = this.updateMiauC09Bypass(event, MIAU_SPARTAN, this.spartanDisable, true);
        }
        if (this.isMiauModeUsed(MIAU_OPAL_WATCHDOG)) {
            this.updateMiauOpalWatchdog(event);
        }
        if (this.isRavenModeUsed(RAVEN_GRIMAC)
                || this.isRavenModeUsed(RAVEN_HYPIXEL)
                || this.isRavenModeUsed(RAVEN_INTAVE)
                || this.isRavenModeUsed(RAVEN_OLD_GRIM)
                || this.isRavenModeUsed(RAVEN_VANILLA)) {
            this.updateRaven(event);
        }
        if (this.isDonorModeUsed(DONOR_EXHI)
                || this.isDonorModeUsed(DONOR_GRIMTEST)
                || this.isDonorModeUsed(DONOR_GRIMSEMI)
                || this.isDonorModeUsed(DONOR_LUCKYVN)
                || this.isDonorModeUsed(DONOR_OLDINTAVE)
                || this.isDonorModeUsed(DONOR_INTAVE14)
                || this.isDonorModeUsed(DONOR_INTAVEBLINK)
                || this.isDonorModeUsed(DONOR_OLDINTAVEV2)
                || this.isDonorModeUsed(DONOR_VULCAN)
                || this.isDonorModeUsed(DONOR_GRIM19)) {
            this.updateDonor(event);
        }
    }

    private void updateMiauNCP(UpdateEvent event) {
        if (event.getType() == EventType.PRE) {
            if (this.miauSwordActive(MIAU_NCP)) {
                PacketUtil.sendPacket(new C07PacketPlayerDigging(
                        C07PacketPlayerDigging.Action.RELEASE_USE_ITEM, BlockPos.ORIGIN, EnumFacing.DOWN));
            }
        } else if (event.getType() == EventType.POST) {
            if (this.miauSwordActive(MIAU_NCP)) {
                PacketUtil.sendPacket(new C08PacketPlayerBlockPlacement(mc.thePlayer.getHeldItem()));
            }
        }
        if (this.miauAnyActive(MIAU_NCP)) {
            this.miauApplyMotion();
        }
    }

    private int updateMiauC09Bypass(UpdateEvent event, int mode, int disable, boolean spartanSlotCheck) {
        if (event.getType() == EventType.PRE) {
            disable++;
            if (this.miauAnyActive(mode)) {
                KillAura aura = this.getKillAura();
                if (disable > 10
                        && !this.bad(false, true, true, false, false)
                        && (!spartanSlotCheck || !this.bad(true, false, false, false, false))
                        && (aura == null || aura.getTarget() == null)) {
                    int currentSlot = mc.thePlayer.inventory.currentItem;
                    PacketUtil.sendPacket(new C09PacketHeldItemChange(currentSlot % 8 + 1));
                    PacketUtil.sendPacket(new C09PacketHeldItemChange(currentSlot));
                    PacketUtil.sendPacket(new C08PacketPlayerBlockPlacement(mc.thePlayer.getHeldItem()));
                }
            }
        }
        KillAura aura = this.getKillAura();
        if (aura != null && aura.getTarget() != null) {
            return disable;
        }
        if (this.miauAnyActive(mode)) {
            this.miauApplyMotion();
        }
        return disable;
    }

    private void updateMiauWatchdog(UpdateEvent event) {
        if (event.getType() != EventType.PRE) {
            return;
        }

        if (mc.theWorld.getBlockState(new BlockPos(mc.thePlayer.posX, mc.thePlayer.posY - 1, mc.thePlayer.posZ)).getBlock() != Blocks.air
                && !mc.thePlayer.isUsingItem()) {
            this.wdDisable = false;
        }

        double posY = mc.thePlayer.posY;
        if (Math.abs(posY - Math.round(posY)) > 0.03 && mc.thePlayer.onGround) {
            this.wdDisable = true;
        }

        if (mc.thePlayer.isUsingItem()
                && !(mc.thePlayer.getHeldItem() != null && mc.thePlayer.getHeldItem().getItem() instanceof ItemSword)) {
            if (mc.thePlayer.onGround) {
                this.wdOffGroundTicks = 0;
            } else {
                this.wdOffGroundTicks++;
            }
            if (this.wdOffGroundTicks >= 2) {
                this.wdStop = false;
            } else if (mc.thePlayer.onGround && !this.wdDisable) {
                mc.thePlayer.posY += 1E-14;
            }
        }

        if (!this.wdDisable) {
            if (this.miauFoodActive(MIAU_WATCHDOG) || this.miauBowActive(MIAU_WATCHDOG) || this.miauPotionActive(MIAU_WATCHDOG)) {
                mc.thePlayer.movementInput.moveForward *= 5.0f;
                mc.thePlayer.movementInput.moveStrafe *= 5.0f;
            }
        }

        if (this.miauSwordActive(MIAU_WATCHDOG)) {
            int currentSlot = mc.thePlayer.inventory.currentItem;
            PacketUtil.sendPacket(new C09PacketHeldItemChange(currentSlot % 7 + (int) (Math.random() * 2) + 1));
            PacketUtil.sendPacket(new C09PacketHeldItemChange(currentSlot));
            mc.thePlayer.movementInput.moveForward *= 5.0f;
            mc.thePlayer.movementInput.moveStrafe *= 5.0f;
        }
    }

    private void watchdogOnRightClick(RightClickMouseEvent event) {
        if (mc.thePlayer.getHeldItem() == null) {
            return;
        }
        if (mc.thePlayer.isUsingItem()
                || (mc.thePlayer.getHeldItem().getItem() instanceof ItemPotion
                && !ItemPotion.isSplash(mc.thePlayer.getHeldItem().getMetadata()))
                || mc.thePlayer.getHeldItem().getItem() instanceof ItemFood
                || mc.thePlayer.getHeldItem().getItem() instanceof ItemBow) {
            if (this.wdOffGroundTicks < 2 && this.wdOffGroundTicks != 0 && !this.wdDisable) {
                event.setCancelled(true);
            } else if (mc.thePlayer.onGround) {
                mc.thePlayer.jump();
                event.setCancelled(true);
            }
        }
    }

    private void updateMiauGrim(UpdateEvent event) {
        if (this.miauAnyActive(MIAU_GRIM)) {
            if (event.getType() == EventType.PRE) {
                int currentSlot = mc.thePlayer.inventory.currentItem;
                PacketUtil.sendPacket(new C09PacketHeldItemChange(currentSlot % 8 + 1));
                PacketUtil.sendPacket(new C09PacketHeldItemChange(currentSlot));
            }
            this.miauApplyMotion();
        }
    }

    private void updateMiauVerus(UpdateEvent event) {
        if (this.miauSwordActive(MIAU_VERUS)) {
            if (event.getType() == EventType.PRE) {
                PacketUtil.sendPacket(new C07PacketPlayerDigging(
                        C07PacketPlayerDigging.Action.RELEASE_USE_ITEM, BlockPos.ORIGIN, EnumFacing.DOWN));
            } else {
                if (mc.thePlayer.getHeldItem() != null && mc.thePlayer.getHeldItem().getItem() instanceof ItemSword) {
                    PacketUtil.sendPacket(new C08PacketPlayerBlockPlacement(mc.thePlayer.getHeldItem()));
                }
            }
        }
        if (this.miauAnyActive(MIAU_VERUS)) {
            this.miauApplyMotion();
        }
    }

    private void updateMiauAAC(UpdateEvent event) {
        if (this.miauSwordActive(MIAU_AAC)) {
            if (event.getType() == EventType.PRE) {
                int currentSlot = mc.thePlayer.inventory.currentItem;
                PacketUtil.sendPacket(new C09PacketHeldItemChange(currentSlot % 8 + 1));
                PacketUtil.sendPacket(new C09PacketHeldItemChange(currentSlot));
                if (mc.thePlayer.getHeldItem() != null && mc.thePlayer.getHeldItem().getItem() instanceof ItemSword) {
                    PacketUtil.sendPacket(new C08PacketPlayerBlockPlacement(mc.thePlayer.getHeldItem()));
                }
            }
        }
        if (this.miauAnyActive(MIAU_AAC)) {
            this.miauApplyMotion();
        }
    }

    private void updateRaven(UpdateEvent event) {
        if (event.getType() != EventType.PRE || mc.thePlayer == null) return;
        if (mc.thePlayer.onGround) {
            this.ravenHypOffTicks = 0;
        } else {
            this.ravenHypOffTicks++;
        }
        if (this.isRavenModeUsed(RAVEN_HYPIXEL)) {
            this.updateRavenHypixel();
        }
        if (this.isRavenModeUsed(RAVEN_INTAVE)) {
            this.updateRavenIntave();
        }
        if (this.isRavenModeUsed(RAVEN_OLD_GRIM)) {
            this.updateRavenOldGrim();
        }
    }

    // Ported from Raven HypixelNoSlow.java
    private void updateRavenHypixel() {
        if (this.ravenHypOffTicks == 4 && this.ravenHypSend) {
            this.ravenHypSend = false;
            if (mc.thePlayer.getHeldItem() != null) {
                PacketUtil.sendPacket(new C08PacketPlayerBlockPlacement(mc.thePlayer.getHeldItem()));
            }
        }
    }

    // Ported from Raven IntaveNoSlow.java
    private void updateRavenIntave() {
        if (mc.thePlayer.isUsingItem() && mc.thePlayer.getHeldItem() != null && MoveUtil.isMoving()) {
            if (ItemUtil.isHoldingSword()) {
                if (this.ravenSwordActive(RAVEN_INTAVE)) {
                    PacketUtil.sendPacket(new C08PacketPlayerBlockPlacement(mc.thePlayer.getHeldItem()));
                }
            } else if (ItemUtil.isEating() && !this.ravenLastUsing
                    && (this.ravenFoodActive(RAVEN_INTAVE) || this.ravenBowActive(RAVEN_INTAVE))) {
                PacketUtil.sendPacket(new C07PacketPlayerDigging(
                        C07PacketPlayerDigging.Action.RELEASE_USE_ITEM, BlockPos.ORIGIN, EnumFacing.UP));
            }
            this.ravenLastUsing = true;
        } else {
            this.ravenLastUsing = false;
        }
    }

    // Ported from Raven OldGrimNoSlow.java and Miau OMOldGrimNoSlow.java
    private void updateRavenOldGrim() {
        if (mc.thePlayer.isUsingItem() && this.ravenAnyActive(RAVEN_OLD_GRIM)) {
            int currentSlot = mc.thePlayer.inventory.currentItem;
            PacketUtil.sendPacket(new C09PacketHeldItemChange(currentSlot % 8 + 1));
            PacketUtil.sendPacket(new C09PacketHeldItemChange(currentSlot % 7 + 2));
            PacketUtil.sendPacket(new C09PacketHeldItemChange(currentSlot));
        }
    }

    private int donorIdx(ModeProperty property) {
        int v = property.getValue();
        return v >= DONOR_BASE && v < DONOR_BASE + 10 ? v - DONOR_BASE : -1;
    }

    private boolean isDonorModeUsed(int mode) {
        return this.donorIdx(this.swordMode) == mode
                || this.donorIdx(this.foodMode) == mode
                || this.donorIdx(this.bowMode) == mode;
    }

    private boolean donorSwordActive(int mode) {
        return this.donorIdx(this.swordMode) == mode && ItemUtil.isHoldingSword() && !swordYields()
                && (!this.onlyKillAuraAutoBlock.getValue() || this.isKillAuraAutoBlocking());
    }

    private boolean donorFoodActive(int mode) {
        return this.donorIdx(this.foodMode) == mode && ItemUtil.isEating();
    }

    private boolean donorBowActive(int mode) {
        return this.donorIdx(this.bowMode) == mode && ItemUtil.isUsingBow();
    }

    private boolean donorAnyActive(int mode) {
        return mc.thePlayer != null && mc.thePlayer.isUsingItem()
                && (this.donorSwordActive(mode) || this.donorFoodActive(mode) || this.donorBowActive(mode));
    }

    private void updateDonor(UpdateEvent event) {
        if (event.getType() != EventType.PRE || mc.thePlayer == null) return;
        if (this.isDonorModeUsed(DONOR_EXHI)) {
            this.updateDonorExhi();
        }
        if (this.isDonorModeUsed(DONOR_GRIMTEST)) {
            this.updateDonorGrimTest();
        }
        if (this.isDonorModeUsed(DONOR_GRIMSEMI)) {
            this.updateDonorGrimSemi();
        }
        if (this.isDonorModeUsed(DONOR_LUCKYVN)) {
            this.updateDonorLuckyvn();
        }
        if (this.isDonorModeUsed(DONOR_OLDINTAVE)) {
            this.updateDonorOldIntave();
        }
        if (this.isDonorModeUsed(DONOR_INTAVE14)) {
            this.updateDonorIntave14();
        }
        if (this.isDonorModeUsed(DONOR_INTAVEBLINK)) {
            this.updateDonorIntaveBlink();
        }
        if (this.isDonorModeUsed(DONOR_OLDINTAVEV2)) {
            this.updateDonorOldIntaveV2();
        }
        if (this.isDonorModeUsed(DONOR_VULCAN)) {
            this.updateDonorVulcan();
        }
        if (this.isDonorModeUsed(DONOR_GRIM19)) {
            this.updateDonorGrim19();
        }
    }

    private void updateDonorExhi() {
        this.exhiTicks++;
        if (!this.donorAnyActive(DONOR_EXHI)) return;
        int interval = Math.max(1, this.exhiInterval.getValue());
        if (this.exhiTicks % interval != 0) return;
        int currentSlot = mc.thePlayer.inventory.currentItem;
        PacketUtil.sendPacket(new C09PacketHeldItemChange(currentSlot % 8 + 1));
        PacketUtil.sendPacket(new C09PacketHeldItemChange(currentSlot));
        if (this.exhiPacket.getValue()) {
            PacketUtil.sendPacket(new C07PacketPlayerDigging(
                    C07PacketPlayerDigging.Action.RELEASE_USE_ITEM, BlockPos.ORIGIN, EnumFacing.DOWN));
            if (mc.thePlayer.getHeldItem() != null) {
                PacketUtil.sendPacket(new C08PacketPlayerBlockPlacement(mc.thePlayer.getHeldItem()));
            }
        }
    }

    private void updateDonorGrimTest() {
        if (this.grimTestPending) {
            this.grimTestPending = false;
            this.grimTestFake = true;
            PacketUtil.sendPacketNoEvent(new C07PacketPlayerDigging(
                    C07PacketPlayerDigging.Action.RELEASE_USE_ITEM, BlockPos.ORIGIN, EnumFacing.DOWN));
            this.grimTestFake = false;
        }
        boolean active = this.donorAnyActive(DONOR_GRIMTEST);
        if (!active) {
            if (this.grimTestHolding) {
                this.grimTestHolding = false;
                this.flushGrimTest();
            }
            this.grimTestTicks = 0;
            return;
        }
        if (!this.grimTestHolding) {
            this.grimTestHolding = true;
            this.grimTestPending = true;
            this.grimTestTicks = 0;
            return;
        }
        this.grimTestTicks++;
        if (this.grimTestTicks >= Math.max(1, this.grimTestMaxTicks.getValue())) {
            this.grimTestHolding = false;
            this.grimTestTicks = 0;
            this.flushGrimTest();
            if (this.donorAnyActive(DONOR_GRIMTEST) && mc.thePlayer.getHeldItem() != null) {
                PacketUtil.sendPacketNoEvent(new C08PacketPlayerBlockPlacement(
                        new BlockPos(-1, -1, -1), 255, mc.thePlayer.getHeldItem(), 0.0F, 0.0F, 0.0F));
            }
        }
    }

    private void updateDonorGrimSemi() {
        if (this.grimSemiWaitSwap) {
            this.grimSemiWaitSwap = false;
            PacketUtil.sendPacketNoEvent(new C09PacketHeldItemChange(this.grimSemiSlot));
        }
        if (this.grimSemiPendingClear) {
            this.grimSemiPendingClear = false;
            this.grimSemiSlot = mc.thePlayer.inventory.currentItem;
            int other = (this.grimSemiSlot + 1) % 9;
            PacketUtil.sendPacketNoEvent(new C09PacketHeldItemChange(other));
            this.grimSemiWaitSwap = true;
        }
        boolean active = this.donorAnyActive(DONOR_GRIMSEMI);
        if (!active) {
            if (this.grimSemiHolding) {
                this.grimSemiHolding = false;
                this.flushGrimSemi();
            }
            this.grimSemiTicks = 0;
            return;
        }
        if (!this.grimSemiHolding) {
            this.grimSemiHolding = true;
            this.grimSemiPendingClear = this.grimSemiSwap.getValue();
            this.grimSemiTicks = 0;
            return;
        }
        this.grimSemiTicks++;
        if (this.grimSemiTicks >= Math.max(1, this.grimSemiInterval.getValue())) {
            this.grimSemiTicks = 0;
            this.flushGrimSemi();
            if (mc.thePlayer.getHeldItem() != null) {
                PacketUtil.sendPacketNoEvent(new C08PacketPlayerBlockPlacement(
                        new BlockPos(-1, -1, -1), 255, mc.thePlayer.getHeldItem(), 0.0F, 0.0F, 0.0F));
            }
            this.grimSemiPendingClear = this.grimSemiSwap.getValue();
        }
    }

    private void updateDonorLuckyvn() {
        this.luckyvnTicks++;
        if (!this.donorAnyActive(DONOR_LUCKYVN)) return;
        if (!this.luckyvnSwap.getValue()) return;
        int interval = Math.max(1, this.luckyvnInterval.getValue());
        if (this.luckyvnTicks % interval != 0) return;
        int currentSlot = mc.thePlayer.inventory.currentItem;
        PacketUtil.sendPacket(new C09PacketHeldItemChange(currentSlot == 8 ? 0 : currentSlot + 1));
        PacketUtil.sendPacket(new C09PacketHeldItemChange(currentSlot));
    }

    private void updateDonorOldIntave() {
        this.oldIntaveTicks++;
        if (!this.donorAnyActive(DONOR_OLDINTAVE)) return;
        if (this.oldIntaveTicks < Math.max(1, this.oldIntaveDelay.getValue())) return;
        int currentSlot = mc.thePlayer.inventory.currentItem;
        PacketUtil.sendPacket(new C09PacketHeldItemChange(currentSlot % 8 + 1));
        PacketUtil.sendPacket(new C09PacketHeldItemChange(currentSlot));
        if (this.oldIntavePacket.getValue()) {
            PacketUtil.sendPacket(new C07PacketPlayerDigging(
                    C07PacketPlayerDigging.Action.RELEASE_USE_ITEM, BlockPos.ORIGIN, EnumFacing.DOWN));
            if (mc.thePlayer.getHeldItem() != null) {
                PacketUtil.sendPacket(new C08PacketPlayerBlockPlacement(
                        new BlockPos(-1, -1, -1), 255, mc.thePlayer.getHeldItem(), 0.0F, 0.0F, 0.0F));
            }
        }
    }

    private void updateDonorIntave14() {
        if (!this.donorAnyActive(DONOR_INTAVE14)) return;
        if (mc.thePlayer.getHeldItem() == null) return;
        long now = System.currentTimeMillis();
        if (now - this.intave14LastRelease >= Math.max(100, this.intave14Interval.getValue())) {
            PacketUtil.sendPacket(new C07PacketPlayerDigging(
                    C07PacketPlayerDigging.Action.RELEASE_USE_ITEM, BlockPos.ORIGIN, EnumFacing.DOWN));
            this.intave14LastRelease = now;
        }
        if (this.intave14Sprint.getValue()) {
            PacketUtil.sendPacket(new C0BPacketEntityAction(mc.thePlayer,
                    C0BPacketEntityAction.Action.START_SPRINTING));
        }
    }

    private void updateDonorIntaveBlink() {
        if (!this.donorAnyActive(DONOR_INTAVEBLINK)) return;
        if (mc.thePlayer.getHeldItem() == null) return;
        int interval = Math.max(1, this.intaveBlinkInterval.getValue());
        if (mc.thePlayer.ticksExisted % interval != 0) return;
        PacketUtil.sendPacket(new C07PacketPlayerDigging(
                C07PacketPlayerDigging.Action.RELEASE_USE_ITEM, BlockPos.ORIGIN, EnumFacing.DOWN));
        if (this.intaveBlinkPacket.getValue()) {
            PacketUtil.sendPacket(new C08PacketPlayerBlockPlacement(mc.thePlayer.getHeldItem()));
        }
    }

    private void updateDonorOldIntaveV2() {
        this.oldIntaveV2Ticks++;
        if (!this.donorAnyActive(DONOR_OLDINTAVEV2)) return;
        if (this.oldIntaveV2Ticks < Math.max(1, this.oldIntaveV2Delay.getValue())) return;
        int currentSlot = mc.thePlayer.inventory.currentItem;
        PacketUtil.sendPacket(new C09PacketHeldItemChange(currentSlot % 8 + 1));
        PacketUtil.sendPacket(new C09PacketHeldItemChange(currentSlot % 7 + 2));
        PacketUtil.sendPacket(new C09PacketHeldItemChange(currentSlot));
        if (this.oldIntaveV2Packet.getValue()) {
            PacketUtil.sendPacket(new C07PacketPlayerDigging(
                    C07PacketPlayerDigging.Action.RELEASE_USE_ITEM, BlockPos.ORIGIN, EnumFacing.DOWN));
            if (mc.thePlayer.getHeldItem() != null) {
                PacketUtil.sendPacket(new C08PacketPlayerBlockPlacement(
                        new BlockPos(-1, -1, -1), 255, mc.thePlayer.getHeldItem(), 0.0F, 0.0F, 0.0F));
            }
        }
    }

    private void updateDonorVulcan() {
        this.vulcanTicks++;
        if (!this.donorAnyActive(DONOR_VULCAN)) return;
        if (this.vulcanTicks < Math.max(1, this.vulcanInterval.getValue())) return;
        this.vulcanTicks = 0;
        PacketUtil.sendPacket(new C07PacketPlayerDigging(
                C07PacketPlayerDigging.Action.RELEASE_USE_ITEM, BlockPos.ORIGIN, EnumFacing.DOWN));
        if (mc.thePlayer.getHeldItem() != null) {
            PacketUtil.sendPacket(new C08PacketPlayerBlockPlacement(
                    new BlockPos(-1, -1, -1), 255, mc.thePlayer.getHeldItem(), 0.0F, 0.0F, 0.0F));
        }
    }

    private void updateDonorGrim19() {
        this.grim19Ticks++;
        if (!this.donorAnyActive(DONOR_GRIM19)) return;
        if (this.grim19Ticks < Math.max(1, this.grim19Interval.getValue())) return;
        this.grim19Ticks = 0;
        if (this.grim19Swap.getValue()) {
            int currentSlot = mc.thePlayer.inventory.currentItem;
            PacketUtil.sendPacket(new C09PacketHeldItemChange(currentSlot % 8 + 1));
            PacketUtil.sendPacket(new C09PacketHeldItemChange(currentSlot));
        }
        PacketUtil.sendPacket(new C07PacketPlayerDigging(
                C07PacketPlayerDigging.Action.RELEASE_USE_ITEM, BlockPos.ORIGIN, EnumFacing.DOWN));
        if (mc.thePlayer.getHeldItem() != null) {
            PacketUtil.sendPacket(new C08PacketPlayerBlockPlacement(
                    new BlockPos(-1, -1, -1), 255, mc.thePlayer.getHeldItem(), 0.0F, 0.0F, 0.0F));
        }
    }

    private void flushGrimTest() {
        for (Packet<?> p : new ArrayList<Packet<?>>(this.grimTestPackets)) {
            PacketUtil.sendPacketNoEvent(p);
        }
        this.grimTestPackets.clear();
    }

    private void flushGrimSemi() {
        for (Packet<?> p : new ArrayList<Packet<?>>(this.grimSemiPackets)) {
            PacketUtil.sendPacketNoEvent(p);
        }
        this.grimSemiPackets.clear();
    }

    private void donorOnPacket(PacketEvent event) {
        if (mc.thePlayer == null) return;
        if (event.getType() != EventType.SEND) return;
        if (this.isDonorModeUsed(DONOR_EXHI) && event.getPacket() instanceof C07PacketPlayerDigging) {
            C07PacketPlayerDigging digging = (C07PacketPlayerDigging) event.getPacket();
            if (digging.getStatus() == C07PacketPlayerDigging.Action.RELEASE_USE_ITEM
                    && this.donorAnyActive(DONOR_EXHI) && this.exhiPacket.getValue()) {
                event.setCancelled(true);
                if (mc.thePlayer.getHeldItem() != null) {
                    PacketUtil.sendPacket(new C08PacketPlayerBlockPlacement(mc.thePlayer.getHeldItem()));
                }
            }
        }
        if (this.isDonorModeUsed(DONOR_GRIMTEST)) {
            Packet<?> packet = event.getPacket();
            if (this.grimTestHolding && this.grimTestBuffer.getValue()) {
                if (atlas.management.ConfirmOrder.mayPass(packet) || packet instanceof C01PacketChatMessage) {
                    return;
                }
                if (!this.grimTestFake && packet instanceof C07PacketPlayerDigging) {
                    C07PacketPlayerDigging digging = (C07PacketPlayerDigging) packet;
                    if (digging.getStatus() == C07PacketPlayerDigging.Action.RELEASE_USE_ITEM) {
                        event.setCancelled(true);
                        this.grimTestHolding = false;
                        this.flushGrimTest();
                        return;
                    }
                }
                if (atlas.management.PacketHub.take(event, "NoSlow")) {
                    this.grimTestPackets.add(packet);
                }
            }
        }
        if (this.isDonorModeUsed(DONOR_GRIMSEMI)) {
            Packet<?> packet = event.getPacket();
            if (packet instanceof C07PacketPlayerDigging) {
                C07PacketPlayerDigging digging = (C07PacketPlayerDigging) packet;
                if (digging.getStatus() == C07PacketPlayerDigging.Action.RELEASE_USE_ITEM
                        && this.donorAnyActive(DONOR_GRIMSEMI)) {
                    event.setCancelled(true);
                    this.grimSemiHolding = false;
                    this.flushGrimSemi();
                    PacketUtil.sendPacketNoEvent(packet);
                    if (this.grimSemiWaitSwap) {
                        this.grimSemiWaitSwap = false;
                        PacketUtil.sendPacketNoEvent(new C09PacketHeldItemChange(this.grimSemiSlot));
                    }
                    return;
                }
            }
            if (this.grimSemiHolding && this.grimSemiSwap.getValue()) {
                if (!atlas.management.ConfirmOrder.mayPass(packet) && !(packet instanceof C01PacketChatMessage)) {
                    if (atlas.management.PacketHub.take(event, "NoSlow")) {
                        this.grimSemiPackets.add(packet);
                    }
                }
            }
        }
        if ((this.isDonorModeUsed(DONOR_OLDINTAVE) || this.isDonorModeUsed(DONOR_OLDINTAVEV2))
                && event.getPacket() instanceof C07PacketPlayerDigging) {
            C07PacketPlayerDigging digging = (C07PacketPlayerDigging) event.getPacket();
            if (digging.getStatus() == C07PacketPlayerDigging.Action.RELEASE_USE_ITEM) {
                boolean active = this.donorAnyActive(DONOR_OLDINTAVE) || this.donorAnyActive(DONOR_OLDINTAVEV2);
                boolean packetOn = (this.isDonorModeUsed(DONOR_OLDINTAVE) && this.oldIntavePacket.getValue())
                        || (this.isDonorModeUsed(DONOR_OLDINTAVEV2) && this.oldIntaveV2Packet.getValue());
                if (active && packetOn) {
                    event.setCancelled(true);
                }
            }
        }
        if ((this.isDonorModeUsed(DONOR_VULCAN) || this.isDonorModeUsed(DONOR_GRIM19))
                && event.getPacket() instanceof C07PacketPlayerDigging) {
            C07PacketPlayerDigging digging = (C07PacketPlayerDigging) event.getPacket();
            if (digging.getStatus() == C07PacketPlayerDigging.Action.RELEASE_USE_ITEM) {
                boolean vulcanActive = this.donorAnyActive(DONOR_VULCAN) && this.vulcanPacket.getValue();
                boolean grimActive = this.donorAnyActive(DONOR_GRIM19);
                if (vulcanActive || grimActive) {
                    event.setCancelled(true);
                    if (mc.thePlayer.getHeldItem() != null) {
                        PacketUtil.sendPacket(new C08PacketPlayerBlockPlacement(
                                new BlockPos(-1, -1, -1), 255, mc.thePlayer.getHeldItem(), 0.0F, 0.0F, 0.0F));
                    }
                }
            }
        }
    }

    private void ravenOnPacket(PacketEvent event) {
        if (mc.thePlayer == null) return;
        // Ported from Raven GrimACNoSlow.java
        if (this.isRavenModeUsed(RAVEN_GRIMAC)) {
            if (event.getType() == EventType.SEND && event.getPacket() instanceof C08PacketPlayerBlockPlacement) {
                net.minecraft.item.ItemStack held = mc.thePlayer.getHeldItem();
                if (held != null && held.getItem() instanceof net.minecraft.item.ItemFood && held.stackSize > 2
                        && this.ravenAnyActive(RAVEN_GRIMAC)) {
                    event.setCancelled(true);
                    PacketUtil.sendPacketNoEvent(event.getPacket());
                    PacketUtil.sendPacketNoEvent(new C07PacketPlayerDigging(
                            C07PacketPlayerDigging.Action.DROP_ITEM, BlockPos.ORIGIN, EnumFacing.DOWN));
                }
            }
            if (event.getType() == EventType.SEND && event.getPacket() instanceof C07PacketPlayerDigging) {
                C07PacketPlayerDigging digging = (C07PacketPlayerDigging) event.getPacket();

                if (digging.getStatus() == C07PacketPlayerDigging.Action.RELEASE_USE_ITEM
                        && mc.thePlayer.isUsingItem() && this.ravenFoodActive(RAVEN_GRIMAC)) {
                    event.setCancelled(true);
                }
            }
        }
        // Ported from Raven HypixelNoSlow.java
        if (this.isRavenModeUsed(RAVEN_HYPIXEL)
                && event.getType() == EventType.SEND
                && event.getPacket() instanceof C08PacketPlayerBlockPlacement
                && !mc.thePlayer.isUsingItem()
                && !ItemUtil.isHoldingSword()
                && mc.thePlayer.getHeldItem() != null
                && this.ravenHypOffTicks < 2) {
            if (mc.thePlayer.onGround) {
                mc.thePlayer.jump();
            }
            this.ravenHypSend = true;
            event.setCancelled(true);
        }
    }

    private void updateMiauOpalWatchdog(UpdateEvent event) {
        if (event.getType() != EventType.PRE) {
            return;
        }
        if (mc.currentScreen != null) {
            this.opalResetCycle();
            this.opalRelease();
            return;
        }

        if (this.opalStopUse) {
            if (mc.thePlayer.isUsingItem()) {
                this.opalBlock();
                mc.thePlayer.stopUsingItem();
            }
            this.opalStopUse = false;
        } else if (!this.miauSwordActive(MIAU_OPAL_WATCHDOG)) {
            if (!mc.thePlayer.isUsingItem()) {
                this.opalRelease();
            }
        }

        int age = mc.thePlayer.ticksExisted;
        boolean rightPressed = mc.gameSettings.keyBindUseItem.isKeyDown();

        if (this.miauSwordActive(MIAU_OPAL_WATCHDOG)) {
            if (rightPressed) {
                if (this.opalNextCycleTick < 0) {
                    this.opalNextCycleTick = age;
                }
                if (age >= this.opalNextCycleTick) {
                    if (this.opalBlocking) {
                        this.opalRelease();
                    }
                    this.opalRunThisTick = true;
                    this.opalNextCycleTick = age + 2;
                } else if (!this.opalBlocking) {
                    this.opalBlock();
                }
            } else {
                this.opalResetCycle();
                if (!mc.thePlayer.isUsingItem()) {
                    this.opalRelease();
                }
            }

            if (this.opalRunThisTick && this.miauSwordActive(MIAU_OPAL_WATCHDOG)) {
                if (rightPressed) {
                    if (!mc.thePlayer.isUsingItem() || !this.opalBlocking) {
                        if (mc.objectMouseOver != null
                                && mc.objectMouseOver.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK
                                && mc.objectMouseOver.getBlockPos() != null) {
                            Block block = mc.theWorld.getBlockState(mc.objectMouseOver.getBlockPos()).getBlock();
                            IAccessorPlayerControllerMP accessor = (IAccessorPlayerControllerMP) mc.playerController;
                            if (this.isMiauInteractableBlock(block) || accessor.getIsHittingBlock()) {
                                this.opalRunThisTick = false;
                                return;
                            }
                        }
                        this.opalStopUse = true;
                        ((IAccessorKeyBinding) mc.gameSettings.keyBindUseItem).setPressed(true);
                    } else {
                        ((IAccessorKeyBinding) mc.gameSettings.keyBindUseItem).setPressed(false);
                    }
                } else {
                    this.opalStopUse = false;
                }
                this.opalRunThisTick = false;
            }
        } else {
            if (this.miauFoodActive(MIAU_OPAL_WATCHDOG) || this.miauBowActive(MIAU_OPAL_WATCHDOG) || this.miauPotionActive(MIAU_OPAL_WATCHDOG)) {
                mc.thePlayer.movementInput.moveForward *= 5.0f;
                mc.thePlayer.movementInput.moveStrafe *= 5.0f;
            }
        }
    }

    private void opalOnPacket(PacketEvent event) {
        if (event.getType() == EventType.SEND && event.getPacket() instanceof C09PacketHeldItemChange) {
            if (mc.thePlayer.ticksExisted - this.opalSlotChangeTick != 1) {
                this.opalRelease();
                this.opalResetCycle();
            }
            this.opalSlotChangeTick = mc.thePlayer.ticksExisted;
        }

        if (event.getType() == EventType.RECEIVE && event.getPacket() instanceof S19PacketEntityStatus) {
            S19PacketEntityStatus statusPacket = (S19PacketEntityStatus) event.getPacket();
            if (statusPacket.getEntity(mc.theWorld) == mc.thePlayer && statusPacket.getOpCode() == 9) {
                this.opalRelease();
            }
        }
    }

    private void opalBlock() {
        if (mc.thePlayer.getHeldItem() != null && mc.thePlayer.getHeldItem().getItem() instanceof ItemSword) {
            PacketUtil.sendPacket(new C08PacketPlayerBlockPlacement(mc.thePlayer.getHeldItem()));
            mc.thePlayer.setItemInUse(mc.thePlayer.getHeldItem(), mc.thePlayer.getHeldItem().getMaxItemUseDuration());
            this.opalBlocking = true;
        }
    }

    private void opalRelease() {
        PacketUtil.sendPacket(new C07PacketPlayerDigging(
                C07PacketPlayerDigging.Action.RELEASE_USE_ITEM, BlockPos.ORIGIN, EnumFacing.DOWN));
        mc.thePlayer.stopUsingItem();
        this.opalBlocking = false;
    }

    private void opalResetCycle() {
        this.opalStopUse = false;
        this.opalRunThisTick = false;
        this.opalNextCycleTick = -1;
    }

    private boolean isMiauInteractableBlock(Block block) {
        return block instanceof net.minecraft.block.BlockDoor
                || block instanceof net.minecraft.block.BlockChest
                || block instanceof net.minecraft.block.BlockFurnace
                || block instanceof net.minecraft.block.BlockWorkbench
                || block instanceof net.minecraft.block.BlockAnvil
                || block instanceof net.minecraft.block.BlockEnchantmentTable
                || block instanceof net.minecraft.block.BlockBrewingStand
                || block instanceof net.minecraft.block.BlockBeacon
                || block instanceof net.minecraft.block.BlockLever
                || block instanceof net.minecraft.block.BlockButtonWood
                || block instanceof net.minecraft.block.BlockButtonStone
                || block instanceof net.minecraft.block.BlockTrapDoor
                || block instanceof net.minecraft.block.BlockFenceGate
                || block instanceof net.minecraft.block.BlockRedstoneRepeater
                || block instanceof net.minecraft.block.BlockRedstoneComparator
                || block instanceof net.minecraft.block.BlockHopper
                || block instanceof net.minecraft.block.BlockDropper
                || block instanceof net.minecraft.block.BlockDispenser
                || block instanceof net.minecraft.block.BlockEnderChest
                || block == Blocks.anvil
                || block == Blocks.enchanting_table
                || block == Blocks.brewing_stand;
    }

    @Override
    public String[] getSuffix() {
        return new String[]{swordMotion.getValue() + "%"};
    }
}
