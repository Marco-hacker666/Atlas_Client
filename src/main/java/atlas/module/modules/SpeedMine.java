package atlas.module.modules;

import me.ksyz.accountmanager.utils.Nan0EventRegister;
import atlas.event.EventTarget;
import atlas.event.types.EventType;
import atlas.event.types.Priority;
import atlas.events.HitBlockEvent;
import atlas.events.LoadWorldEvent;
import atlas.events.MoveInputEvent;
import atlas.events.TickEvent;
import atlas.events.UpdateEvent;
import atlas.management.RotationHelper;
import atlas.management.RotationState;
import atlas.mixin.IAccessorPlayerControllerMP;
import atlas.module.Module;
import atlas.module.extra.FastMine;
import atlas.module.extra.SecondBlock;
import atlas.property.properties.BooleanProperty;
import atlas.property.properties.FloatProperty;
import atlas.property.properties.IntProperty;
import atlas.property.properties.ModeProperty;
import atlas.property.properties.PercentProperty;
import atlas.util.AsyncLog;
import atlas.util.MoveUtil;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.MovingObjectPosition.MovingObjectType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;

public class SpeedMine extends Module implements FastMine.Helper {
    private static final Minecraft mc = Minecraft.getMinecraft();

    private static final int FAST = 2;

    private static final float SERVER_FINISH = 0.7F;
    private static final File LOG_DIR = new File("./config/Atlas/");
    private static final SimpleDateFormat FILE_STAMP = new SimpleDateFormat("yyyyMMdd-HHmmss");
    private static final SimpleDateFormat LINE_STAMP = new SimpleDateFormat("HH:mm:ss");

    public final ModeProperty mode = new ModeProperty("mode", 0, new String[]{"BreakSpeed", "FinishEarly", "Intave", "Grim", "NCP"});
    public final FloatProperty multiplier = new FloatProperty("multiplier", 1.4F, 1.0F, 3.0F,
            () -> this.mode.getValue() == 0);
    public final PercentProperty speed = new PercentProperty("speed", 15, () -> this.mode.getValue() == 1);
    public final IntProperty delay = new IntProperty("delay", 0, 0, 4, () -> this.mode.getValue() < FAST);

    public final IntProperty margin = new IntProperty("margin", 1, 0, 3, () -> this.mode.getValue() >= FAST);
    public final BooleanProperty silent = new BooleanProperty("silent-look", true, () -> this.mode.getValue() >= FAST);
    public final BooleanProperty two = new BooleanProperty("two-blocks", true, () -> this.mode.getValue() == FAST || this.mode.getValue() == FAST + 1);
    public final ModeProperty secondBlocks = new ModeProperty("next-blocks", 1, new String[]{"PATH", "TOUCHING"}, () -> this.mode.getValue() >= FAST && (this.silent.getValue() || this.two.getValue()));
    public final IntProperty maxTurn = new IntProperty("max-turn", 60, 20, 75, () -> this.mode.getValue() >= FAST && (this.silent.getValue() || this.two.getValue()));
    public final IntProperty holeDelay = new IntProperty("hole-delay", 3, 0, 4, () -> this.mode.getValue() == FAST);
    public final BooleanProperty log = new BooleanProperty("log", true);

    private int tick;
    private FastMine fast;
    private boolean letGo;
    private Object connection;
    private static final int LOOK_PRIORITY = 5;
    private static final int TUNNEL_TICKS = 10;
    private final java.util.Map<FastMine.Target, Integer> holes = new java.util.LinkedHashMap<FastMine.Target, Integer>();
    private SecondBlock look;
    private BlockPos shown;
    private boolean mining;
    private int sinceTunnel = TUNNEL_TICKS + 1;
    private float moveYaw = Float.NaN;
    private boolean wasHitting;
    private BlockPos digPos;
    private String digBlock;
    private String digTool;
    private int digStart;
    private BlockPos watchPos;
    private int watchUntil;
    private String watchLine;
    private File logTarget;

    public SpeedMine() {
        super("SpeedMine", false);
        try {
            Nan0EventRegister.register(MinecraftForge.EVENT_BUS, new ForgeHook(this));
        } catch (Throwable ignored) {
        }
    }

    static float finishAt(int speedPercent) {
        float share = Math.max(0, Math.min(100, speedPercent)) / 100.0F;
        return 1.0F - (1.0F - SERVER_FINISH) * share;
    }

    private float factor() {
        return this.mode.getValue() == 0 ? this.multiplier.getValue() : 1.0F / finishAt(this.speed.getValue());
    }

    @EventTarget
    public void onTick(TickEvent event) {
        if (!this.isEnabled() || event.getType() != EventType.PRE || mc.thePlayer == null || mc.theWorld == null) {
            return;
        }
        this.tick++;
        if (this.mode.getValue() != FAST) {
            // only Intave's holes open late; one that is left over would open in whatever stands there by then
            this.holes.clear();
        }
        if (this.mode.getValue() >= FAST) {
            this.beforeMining();
            return;
        }
        IAccessorPlayerControllerMP controller = (IAccessorPlayerControllerMP) mc.playerController;
        this.watch();
        boolean hitting = controller.getIsHittingBlock();
        if (hitting && !this.wasHitting && mc.objectMouseOver != null
                && mc.objectMouseOver.typeOfHit == MovingObjectType.BLOCK) {
            this.digPos = mc.objectMouseOver.getBlockPos();
            Block block = mc.theWorld.getBlockState(this.digPos).getBlock();
            this.digBlock = Block.blockRegistry.getNameForObject(block).toString();
            ItemStack held = mc.thePlayer.getHeldItem();
            this.digTool = held == null ? "hand" : String.valueOf(net.minecraft.item.Item.itemRegistry.getNameForObject(held.getItem()));
            this.digStart = this.tick;
        } else if (!hitting && this.wasHitting && this.digPos != null) {
            if (mc.theWorld.getBlockState(this.digPos).getBlock().getMaterial() == Material.air) {
                int ticks = this.tick - this.digStart;
                this.watchPos = this.digPos;
                this.watchUntil = this.tick + 20;
                this.watchLine = String.format("%s with %s | %s %s | %d ticks (vanilla ~%d)", this.digBlock, this.digTool,
                        this.mode.getModeString(), this.mode.getValue() == 0
                                ? String.format("x%.2f", this.multiplier.getValue())
                                : this.speed.getValue() + "%", ticks, Math.round(ticks * this.factor()));
            }
            this.digPos = null;
        }
        this.wasHitting = hitting;

        if (!mc.playerController.isInCreativeMode() && mc.objectMouseOver != null
                && mc.objectMouseOver.typeOfHit == MovingObjectType.BLOCK) {
            controller.setBlockHitDelay(Math.min(controller.getBlockHitDelay(), this.delay.getValue() + 1));
            if (this.mode.getValue() == 1 && hitting
                    && controller.getCurBlockDamageMP() >= finishAt(this.speed.getValue())) {
                controller.setCurBlockDamageMP(1.0F);
            }
        }
    }

    private static boolean holding() {
        return mc.thePlayer != null && mc.theWorld != null && mc.currentScreen == null && mc.gameSettings.keyBindAttack.isKeyDown() && !mc.thePlayer.isUsingItem()
                && !mc.playerController.isInCreativeMode() && !mc.playerController.getCurrentGameType().isAdventure()
                && mc.playerController.getCurrentGameType() != net.minecraft.world.WorldSettings.GameType.SPECTATOR;
    }

    private static FastMine.Target cross() {
        MovingObjectPosition over = mc.objectMouseOver;
        return over == null || over.typeOfHit != MovingObjectType.BLOCK || mc.theWorld.getBlockState(over.getBlockPos()).getBlock().getMaterial() == Material.air
                ? null : new FastMine.Target(over.getBlockPos(), over.sideHit);
    }

    private SecondBlock.Shape shape() {
        return SecondBlock.Shape.values()[this.secondBlocks.getValue()];
    }

    private FastMine fast() {
        atlas.module.extra.MineRules.Kind kind = atlas.module.extra.MineRules.Kind.values()[this.mode.getValue() - FAST];
        if (this.fast == null || this.connection != mc.getNetHandler() || this.fast.kind() != kind) {
            this.connection = mc.getNetHandler();
            this.holes.clear();
            this.fast = new FastMine(kind, this);
        }
        return this.fast;
    }

    @Override
    public FastMine.Target other(BlockPos main, Block kind, java.util.Set<BlockPos> skip) {
        SecondBlock found = this.turnedByOthers() ? null : SecondBlock.pick(main, skip, false, this.shape(), kind, this.maxTurn.getValue(), RotationHelper.serverYaw(), RotationHelper.serverPitch());
        return found == null ? null : found.target;
    }

    /** While a tunnel is dug, the floor and the ceiling the crosshair sweeps over stay. Whoever stands still or keeps looking there means it. */
    @Override
    public boolean wanted(BlockPos pos) {
        return this.shape() != SecondBlock.Shape.PATH || this.sinceTunnel > TUNNEL_TICKS || mc.thePlayer.movementInput.moveForward <= 0.0F || SecondBlock.inPath(pos);
    }

    @Override
    public FastMine.Target look(FastMine.Target target) {
        if (this.look != null) {
            return this.look.target.pos.equals(target.pos) ? this.look.target : null;
        }
        if (this.turnedByOthers()) {
            return null;
        }
        this.look = SecondBlock.pick(target.pos, null, true, this.shape(), null, this.maxTurn.getValue() + 15.0F, RotationHelper.serverYaw(), RotationHelper.serverPitch());
        return this.look == null ? null : this.look.target;
    }

    /** Another module looks somewhere for the server. */
    private boolean turnedByOthers() {
        return RotationHelper.askedByOther(this, 0) || RotationState.isActived() && RotationState.getSmoothedYaw() != this.moveYaw;
    }

    @Override
    public FastMine.Target broken(FastMine.Target target) {
        if (SecondBlock.inPath(target.pos)) {
            this.sinceTunnel = 0;
        }
        mc.theWorld.sendBlockBreakProgress(mc.thePlayer.getEntityId(), target.pos, -1);
        if (this.fast.kind() == atlas.module.extra.MineRules.Kind.INTAVE && this.holeDelay.getValue() > 0) {
            this.holes.put(target, this.tick + this.holeDelay.getValue());
            return null;
        }
        mc.playerController.onPlayerDestroyBlock(target.pos, target.side);
        mc.entityRenderer.getMouseOver(1.0F);
        return cross();
    }

    /** Start of a tick: opens the holes that are due, and lets go when the button is up or somebody is under the crosshair. */
    private void beforeMining() {
        this.holes.entrySet().removeIf(hole -> {
            if (hole.getValue() > this.tick) {
                return false;
            }
            if (mc.theWorld.getBlockState(hole.getKey().pos).getBlock().getMaterial() != Material.air) {
                mc.playerController.onPlayerDestroyBlock(hole.getKey().pos, hole.getKey().side);
            }
            return true;
        });
        if (this.sinceTunnel <= TUNNEL_TICKS) {
            this.sinceTunnel++;
        }
        if (!this.mining && this.fast != null) {
            this.showProgress(null);
            this.fast.idle();
        }
        this.mining = false;
        this.look = null;
    }

    private void showProgress(BlockPos pos) {
        if (this.shown != null && !this.shown.equals(pos)) {
            mc.theWorld.sendBlockBreakProgress(mc.thePlayer.getEntityId(), this.shown, -1);
        }
        this.shown = pos;
        if (pos != null) {
            mc.theWorld.sendBlockBreakProgress(mc.thePlayer.getEntityId(), pos, (int) (this.fast.progress() * 10.0F) - 1);
        }
    }

    /** Called every tick where the game would go on digging. */
    @EventTarget(Priority.LOW)
    public void onHitBlock(HitBlockEvent event) {
        if (!this.isEnabled() || this.mode.getValue() < FAST || event.isCancelled() || !holding()
                || mc.objectMouseOver != null && mc.objectMouseOver.typeOfHit == MovingObjectType.ENTITY) {
            return;
        }
        event.setCancelled(true);
        if (((IAccessorPlayerControllerMP) mc.playerController).getIsHittingBlock()) {
            // switched on in the middle of the game's own digging: that ends first
            mc.playerController.resetBlockRemoving();
        }
        this.mining = true;
        FastMine mine = this.fast();
        mine.margin = this.margin.getValue();
        mine.silent = this.silent.getValue();
        mine.two = this.two.getValue();
        FastMine.Target over = cross();
        if (mine.tick(over)) {
            mc.thePlayer.swingItem();
        }
        this.showProgress(mine.target());
        if (over != null && over.pos.equals(mine.target())) {
            mc.effectRenderer.addBlockHitEffects(over.pos, over.side);
        }
    }

    @EventTarget(Priority.LOWEST)
    public void onLook(UpdateEvent event) {
        if (event.getType() == EventType.POST) {
            return;
        }
        if (this.look != null && this.mining && event.getRotationPriority() < LOOK_PRIORITY) {
            event.setRotation(this.look.yaw, this.look.pitch, LOOK_PRIORITY);
            event.setPervRotation(this.look.yaw, LOOK_PRIORITY);
            this.moveYaw = this.look.yaw;
        } else {
            this.moveYaw = Float.NaN;
        }
    }

    @EventTarget(Priority.LOWEST)
    public void onInput(MoveInputEvent event) {
        if (!Float.isNaN(this.moveYaw) && RotationState.isActived() && RotationState.getSmoothedYaw() == this.moveYaw) {
            MoveUtil.fixStrafe(this.moveYaw);
        }
    }

    /** The holes that are due belong to the old world. */
    @EventTarget(whenDisabled = true)
    public void onLoadWorld(LoadWorldEvent event) {
        this.holes.clear();
        this.shown = null;
        this.look = null;
        this.fast = null;
    }

    /** The game's own digging stands aside for a block that is mined here. */
    public static boolean minesItself(BlockPos pos) {
        SpeedMine module = atlas.Atlas.moduleManager == null ? null : (SpeedMine) atlas.Atlas.moduleManager.modules.get(SpeedMine.class);
        return module != null && module.isEnabled() && module.mode.getValue() >= FAST && pos != null && holding();
    }

    @EventTarget(whenDisabled = true)
    public void onTickAnyway(TickEvent event) {
        if (this.letGo && event.getType() == EventType.PRE) {
            this.letGo = false;
            if (!this.isEnabled() && this.fast != null && this.connection == mc.getNetHandler() && mc.thePlayer != null && mc.theWorld != null) {
                this.fast.drop();
            }
        }
    }

    private void watch() {
        if (this.watchPos == null) {
            return;
        }
        boolean back = mc.theWorld.getBlockState(this.watchPos).getBlock().getMaterial() != Material.air;
        if (back || this.tick >= this.watchUntil) {
            this.writeLog(this.watchLine + " | " + (back ? "REVERTED by the server" : "KEPT"));
            this.watchPos = null;
        }
    }

    private void writeLog(String line) {
        if (!this.log.getValue()) {
            return;
        }
        if (this.logTarget == null) {
            this.logTarget = new File(LOG_DIR, "speedmine-" + FILE_STAMP.format(new Date()) + ".txt");
        }
        AsyncLog.append(this.logTarget, LINE_STAMP.format(new Date()) + "  " + line);
    }

    @Override
    public void onDisabled() {
        if (this.fast != null && mc.thePlayer != null && mc.theWorld != null) {
            this.showProgress(null);
            this.letGo = this.fast.target() != null;
        }
        this.holes.clear();
        this.look = null;
        this.mining = false;
        this.moveYaw = Float.NaN;
        this.digPos = null;
        this.watchPos = null;
        this.wasHitting = false;
    }

    @Override
    public String[] getSuffix() {
        if (this.mode.getValue() >= FAST) {
            return new String[]{this.mode.getModeString()};
        }
        return new String[]{this.mode.getValue() == 0
                ? String.format("x%.1f", this.multiplier.getValue()) : String.format("%d%%", this.speed.getValue())};
    }

    public static final class ForgeHook {
        private final SpeedMine module;

        public ForgeHook(SpeedMine module) {
            this.module = module;
        }

        @SubscribeEvent
        public void onBreakSpeed(PlayerEvent.BreakSpeed event) {
            if (!this.module.isEnabled() || this.module.mode.getValue() != 0
                    || mc.thePlayer == null || event.entityPlayer != mc.thePlayer) {
                return;
            }
            event.newSpeed *= this.module.multiplier.getValue();
        }
    }
}
