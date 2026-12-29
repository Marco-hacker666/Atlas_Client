package atlas.module.modules;

import com.google.common.base.CaseFormat;
import atlas.event.EventTarget;
import atlas.event.types.EventType;
import atlas.event.types.Priority;
import atlas.events.KnockbackEvent;
import atlas.events.LoadWorldEvent;
import atlas.events.PacketEvent;
import atlas.events.StrafeEvent;
import atlas.events.TickEvent;
import atlas.events.UpdateEvent;
import atlas.mixin.IAccessorC03PacketPlayer;
import atlas.mixin.IAccessorMinecraft;
import atlas.module.Module;
import atlas.util.KeyBindUtil;
import atlas.util.MoveUtil;
import atlas.property.properties.BooleanProperty;
import atlas.property.properties.FloatProperty;
import atlas.property.properties.IntProperty;
import atlas.property.properties.ModeProperty;
import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.Vec3;

public class Fly extends Module {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private double verticalMotion = 0.0;
    private int startY = 0;
    private int flyTicks = 0;
    private int boostTicks = -1;
    private boolean boostActive = false;
    private boolean timerActive = false;
    public final ModeProperty mode = new ModeProperty("mode", 0, new String[]{"VANILLA", "VANILLA2", "AIR_WALK", "AIR_PLACE", "VULCAN", "MATRIX", "MATRIX_BOW", "MATRIX_TNT", "FAKE", "TEST", "CUSTOM", "STORED_KNOCKBACK", "GRIM", "GHOST_BLOCK", "GRIM_TUNNEL", "GRIM_RESPAWN", "INTAVE_RESPAWN", "INTAVE_GAP", "PUSH", "HOVER", "NCP_GLIDE", "FIREBALL_CHAIN", "FALL_PUSH", "OMNI_LEAP", "INTAVE_LEAP", "NCP_LEAP", "HAWK_LEAP", "OMNI_FLY", "PROBE", "NCP_FLY"})

            .hide("VANILLA2", "VULCAN", "MATRIX", "MATRIX_BOW", "MATRIX_TNT", "TEST");

    private static final int STORED = 11;

    private static final int GRIM = 12;

    private static final int GHOST = 13;

    private static final int TUNNEL = 14;

    private static final int GRIM_RESPAWN = 15;
    private static final int INTAVE_RESPAWN = 16;

    private static final int INTAVE_GAP = 17;

    private static final int PUSH = 18;
    private static final int HOVER = 19;
    private static final int NCP_GLIDE = 20;
    private static final int CHAIN = 21;
    private static final int FALL = 22;
    private static final int OMNI = 23;
    private static final int INTAVE = 24;
    private static final int NCP = 25;
    private static final int HAWK = 26;
    private static final int OMNI_FREE = 27;
    private static final int NCP_FREE = 29;
    private static final int PROBE = 28;

    private boolean real() {
        return this.mode.getValue() >= STORED;
    }

    private boolean windowed() {
        return this.mode.getValue() == GRIM_RESPAWN || this.mode.getValue() == INTAVE_RESPAWN;
    }

    public final FloatProperty hSpeed = new FloatProperty("horizontal-speed", 1.0F, 0.0F, 100.0F, () -> !real());
    public final FloatProperty vSpeed = new FloatProperty("vertical-speed", 1.0F, 0.0F, 100.0F, () -> !real());
    public final IntProperty maxPushes = new IntProperty("max-pushes", 3, 1, 8, () -> mode.getValue() == STORED);
    public final IntProperty maxHold = new IntProperty("max-hold", 5000, 500, 12000, () -> mode.getValue() == STORED);

    public final IntProperty fallMost = new IntProperty("fall-pushes", 12, 1, 12, () -> this.mode.getValue() == FALL);
    /** How many pushes are collected by itself, with three blocks each; 0 = only by hand. */
    public final IntProperty fallBuild = new IntProperty("fall-build", 4, 0, 10, () -> this.mode.getValue() == FALL);
    /** Off: also builds more than he would survive, for whoever lands in water or eats meanwhile. */
    public final BooleanProperty fallSafe = new BooleanProperty("fall-safe", true, () -> this.mode.getValue() == FALL && this.fallBuild.getValue() > 0);
    public final IntProperty fallHold = new IntProperty("fall-max-hold", 28000, 2000, 28000, () -> this.mode.getValue() == FALL);
    private final FallPush fallPush = new FallPush();
    private final FallBuild build = new FallBuild(this);
    private boolean collecting;
    /** Once each time the mode is switched on. A new world does not start it again: he may stand in a lobby by then. */
    private boolean built;

    int keptPushes() {
        return this.stored.kept();
    }

    long oldestPush() {
        return this.stored.oldestPush();
    }

    /** No key, no movement, nothing being built: a tick that would tell the server nothing. */
    boolean standsStill() {
        return !this.build.busy() && !this.fallPush.busy() && mc.currentScreen == null && !MoveUtil.isForwardPressed() && !mc.gameSettings.keyBindBack.isKeyDown() && !mc.gameSettings.keyBindLeft.isKeyDown()
                && !mc.gameSettings.keyBindRight.isKeyDown() && !mc.gameSettings.keyBindJump.isKeyDown() && Math.hypot(mc.thePlayer.motionX, mc.thePlayer.motionZ) < 0.003;
    }

    private boolean savesTime() {
        return this.keepsPushes() || this.mode.getValue() == CHAIN || this.mode.getValue() == INTAVE || this.mode.getValue() == TUNNEL;
    }

    public final FloatProperty leapSpeed = new FloatProperty("leap-speed", 1.5F, 0.3F, 3.0F, () -> this.mode.getValue() == OMNI);
    public final IntProperty leapEvery = new IntProperty("leap-every", 4, 2, 12, () -> this.mode.getValue() == OMNI);
    public final IntProperty leapBoosts = new IntProperty("leap-boosts", 2, 1, 5, () -> this.mode.getValue() == OMNI);
    public final IntProperty leapLifts = new IntProperty("leap-lifts", 1, 0, 6, () -> this.mode.getValue() == OMNI);
    public final FloatProperty leapLift = new FloatProperty("leap-lift", 0.29F, 0.1F, 1.0F, () -> this.mode.getValue() == OMNI && this.leapLifts.getValue() > 0);
    public final IntProperty leapAirJumps = new IntProperty("leap-air-jumps", 5, 0, 6, () -> this.mode.getValue() == INTAVE);
    /** Blocks in the step that comes out from under the roof. */
    public final FloatProperty roofSpeed = new FloatProperty("roof-speed", 4.0F, 1.0F, 8.0F, () -> this.mode.getValue() == NCP);
    public final BooleanProperty roofBuild = new BooleanProperty("roof-build", true, () -> this.mode.getValue() == NCP);
    public final FloatProperty ladderLaunch = new FloatProperty("ladder-launch", 7.0F, 1.0F, 7.5F, () -> this.mode.getValue() == HAWK);
    public final BooleanProperty ladderBuild = new BooleanProperty("ladder-build", true, () -> this.mode.getValue() == HAWK);
    public final BooleanProperty ladderSafe = new BooleanProperty("ladder-safe", true, () -> this.mode.getValue() == HAWK);
    public final IntProperty ladderBank = new IntProperty("ladder-time-bank", 38, 0, 39, () -> this.mode.getValue() == HAWK);
    public final FloatProperty omniSpeed = new FloatProperty("omni-speed", 1.0F, 0.1F, 3.0F, () -> this.mode.getValue() == OMNI_FREE);
    public final FloatProperty omniUp = new FloatProperty("omni-up", 0.5F, 0.1F, 1.0F, () -> this.mode.getValue() == OMNI_FREE);
    public final BooleanProperty omniKickSafe = new BooleanProperty("omni-kick-safe", true, () -> this.mode.getValue() == OMNI_FREE);
    private final OmniFly omniFly = new OmniFly(this);
    /** Blocks in the first tick of each glide; it slows down by itself from there. */
    public final FloatProperty ncpSpeed = new FloatProperty("ncp-speed", 3.0F, 0.5F, 9.0F, () -> this.mode.getValue() == NCP_FREE);
    /** Empty packets more in each tick while he rests in the air. */
    public final IntProperty ncpPackets = new IntProperty("ncp-packets", 2, 0, 2, () -> this.mode.getValue() == NCP_FREE);
    private final NcpFly ncpFly = new NcpFly(this);
    private boolean ncpFlying;
    private boolean omniFlying;
    public final ModeProperty probeSet = new ModeProperty("probe-set", 0, new String[]{"MOVES", "CLOCK", "PACKETS", "BLOCKS", "ALL"}, () -> this.mode.getValue() == PROBE);
    /** Only the one with this number in its set, 0 = all. */
    public final IntProperty probeOnly = new IntProperty("probe-only", 0, 0, 20, () -> this.mode.getValue() == PROBE);
    /** Switches itself off again. */
    public final BooleanProperty probeAgain = new BooleanProperty("probe-again", false, () -> this.mode.getValue() == PROBE);
    private final HoleProbe holeProbe = new HoleProbe(this);
    private boolean probing;
    private final NcpLeap ncpLeap = new NcpLeap(this);
    private final HawkLeap hawkLeap = new HawkLeap(this);
    private boolean ncpLeaping;
    private boolean hawkLeaping;
    private final OmniLeap omniLeap = new OmniLeap(this);
    private final IntaveLeap intaveLeap = new IntaveLeap(this);
    private boolean omniLeaping;
    private boolean intaveLeaping;

    private int lastMode = -1;

    /** Ends what the mode before was doing before the new one begins, so that it does not stand in its way. */
    private void modeChanged() {
        int now = this.isEnabled() ? this.mode.getValue() : -1;
        if (now != this.lastMode) {
            this.lastMode = now;
            // the mode before may have left the clock running fast; what is saved stays
            this.bank.normal();
            this.leaping(false, false);
            this.leapingFromBlocks(false, false);
            this.omniFlying(false);
            this.ncpFlying(false);
            this.probing(false);
            this.tunnelling(false);
            this.moving(false);
        }
    }

    private void leaping(boolean omni, boolean intave) {
        if (omni != this.omniLeaping) {
            this.omniLeaping = omni;
            if (omni) {
                this.omniLeap.start();
            } else {
                this.omniLeap.stop();
            }
        }
        if (intave != this.intaveLeaping) {
            this.intaveLeaping = intave;
            if (intave) {
                this.intaveLeap.start();
            } else {
                this.intaveLeap.stop();
            }
        }
    }

    private void ncpFlying(boolean on) {
        if (on != this.ncpFlying) {
            this.ncpFlying = on;
            if (on) {
                this.ncpFly.start();
            } else {
                this.ncpFly.stop();
            }
        }
    }

    private void omniFlying(boolean on) {
        if (on != this.omniFlying) {
            this.omniFlying = on;
            if (on) {
                this.omniFly.start();
            } else {
                this.omniFly.stop();
            }
        }
    }

    boolean probing() {
        return this.isEnabled() && this.probing;
    }

    private void probing(boolean on) {
        if (on != this.probing) {
            this.probing = on;
            if (on) {
                this.holeProbe.start();
            } else {
                this.holeProbe.stop();
            }
        }
    }

    private void leapingFromBlocks(boolean ncp, boolean hawk) {
        if (ncp != this.ncpLeaping) {
            this.ncpLeaping = ncp;
            if (ncp) {
                this.ncpLeap.start();
            } else {
                this.ncpLeap.stop();
            }
        }
        if (hawk != this.hawkLeaping) {
            this.hawkLeaping = hawk;
            if (hawk) {
                this.hawkLeap.start();
            } else {
                this.hawkLeap.stop();
            }
        }
    }

    /** STORED_KNOCKBACK, FALL_PUSH: pushes are kept and used over a drop. */
    private boolean keepsPushes() {
        return this.mode.getValue() == STORED || this.mode.getValue() == FALL;
    }

    int mostPushes() {
        return this.mode.getValue() == FALL ? this.fallMost.getValue() : this.maxPushes.getValue();
    }

    long pushHoldMs() {
        return this.mode.getValue() == FALL ? this.fallHold.getValue() : this.maxHold.getValue();
    }

    /** How far down there must be nothing before a push is used. Jumping down to collect one must not use one up. */
    double pushDrop() {
        return this.mode.getValue() == FALL ? 5.0 : 3.0;
    }

    private boolean fallPushing() {
        return this.isEnabled() && this.mode.getValue() == FALL && mc.thePlayer != null && !mc.isSingleplayer();
    }

    @EventTarget(Priority.LOWEST)
    public void onMoved(atlas.events.PlayerUpdateEvent event) {
        if (this.fallPushing()) {
            this.fallPush.moved(!this.stored.flown());
        }
    }

    @EventTarget(value = Priority.LOWEST, whenDisabled = true)
    public void onTickEnd(TickEvent event) {
        if (event.getType() == EventType.POST) {
            this.fallPush.tickEnd();
        }
    }

    /** Kept pushes: ticks saved while standing still, and how fast they are used in the air. */
    public final IntProperty timeBank = new IntProperty("time-bank", 18, 0, 50, this::savesTime);
    public final FloatProperty flightSpeed = new FloatProperty("flight-speed", 2.0F, 1.0F, 3.0F, () -> this.savesTime() && this.timeBank.getValue() > 0 || this.mode.getValue() == HAWK && this.ladderBank.getValue() > 0);
    final atlas.module.extra.TimeBank bank = new atlas.module.extra.TimeBank();
    public final BooleanProperty waterLanding = new BooleanProperty("water-landing", true, () -> this.keepsPushes() || this.mode.getValue() == CHAIN || this.mode.getValue() == INTAVE || this.mode.getValue() == HAWK);
    private final atlas.module.extra.WaterLanding water = new atlas.module.extra.WaterLanding();

    /** Landing costs nothing: there is a bucket for it. */
    boolean landsInWater() {
        return this.waterLanding.getValue() && atlas.module.extra.WaterLanding.bucket() >= 0;
    }

    /** The server is told a look that is not his: running on at full speed would not fit to it. */
    boolean pouring() {
        return this.water.busy();
    }

    public final IntProperty chainPushes = new IntProperty("chain-pushes", 3, 1, 8, () -> this.mode.getValue() == CHAIN);
    public final IntProperty chainPitch = new IntProperty("chain-pitch", 45, 30, 60, () -> this.mode.getValue() == CHAIN);
    public final IntProperty chainHold = new IntProperty("chain-max-hold", 14000, 2000, 14000, () -> this.mode.getValue() == CHAIN);
    public final IntProperty chainInterval = new IntProperty("chain-interval", 0, 0, 5000, () -> this.mode.getValue() == CHAIN);
    public final BooleanProperty chainKeepWay = new BooleanProperty("chain-keep-direction", true, () -> this.mode.getValue() == CHAIN);
    public final BooleanProperty knownCooldown = new BooleanProperty("known-cooldown", true, () -> this.mode.getValue() == CHAIN);
    public final IntProperty fireballCooldown = new IntProperty("fireball-cooldown", 1500, 0, 5000, () -> this.mode.getValue() == CHAIN && this.knownCooldown.getValue());
    public final BooleanProperty chainKickSafe = new BooleanProperty("chain-kick-safe", true, () -> this.mode.getValue() == CHAIN);
    public final IntProperty chainMostDamage = new IntProperty("chain-most-fall-damage", 0, 0, 40, () -> this.mode.getValue() == CHAIN);
    public final BooleanProperty chainThrows = new BooleanProperty("chain-throws", true, () -> this.mode.getValue() == CHAIN);

    public final BooleanProperty ghostAnywhere = new BooleanProperty("ghost-anywhere", true, () -> this.mode.getValue() == GHOST);

    public final BooleanProperty punchBowOnly = new BooleanProperty("punch-bow-only", true, () -> this.mode.getValue() == GRIM);
    public final FloatProperty pushStep = new FloatProperty("push-step", 1.0F, 0.3F, 1.5F, () -> this.mode.getValue() == PUSH);
    public final IntProperty pushTicks = new IntProperty("push-ticks", 90, 20, 100, () -> this.mode.getValue() == PUSH);
    public final ModeProperty hoverFor = new ModeProperty("hover-for", 0, new String[]{"GRIM", "INTAVE", "NCP"}, () -> this.mode.getValue() == HOVER);
    public final FloatProperty tunnelTurn = new FloatProperty("tunnel-turn", 4.0F, 2.0F, 6.0F, () -> this.mode.getValue() == TUNNEL);
    public final FloatProperty windowStep = new FloatProperty("window-step", 8.0F, 1.0F, 8.0F, () -> this.mode.getValue() == GRIM_RESPAWN);
    public final FloatProperty windowSeconds = new FloatProperty("window-seconds", 20.0F, 1.0F, 35.0F, () -> this.mode.getValue() == INTAVE_RESPAWN);
    public final FloatProperty windowSpeed = new FloatProperty("window-speed", 1.5F, 0.3F, 9.0F, () -> this.mode.getValue() == INTAVE_RESPAWN);
    public final BooleanProperty windowKickSafe = new BooleanProperty("window-kick-safe", true, () -> this.mode.getValue() == INTAVE_RESPAWN);
    public final BooleanProperty groundSpoof = new BooleanProperty("ground-spoof", false, () -> mode.getValue() == 1);
    public final BooleanProperty timerBoost = new BooleanProperty("timer-boost", false, () -> mode.getValue() == 4);
    public final FloatProperty timerSpeed = new FloatProperty("timer-speed", 2.0F, 1.5F, 5.0F, () -> mode.getValue() == 4 && timerBoost.getValue());
    public final FloatProperty boost = new FloatProperty("boost", 1.2F, 1.0F, 1.5F, () -> mode.getValue() == 7);
    public final FloatProperty motionCap = new FloatProperty("motion-cap", -0.2F, -0.4F, 0.0F, () -> mode.getValue() == 9);
    public final BooleanProperty autoDisable = new BooleanProperty("auto-disable", true, () -> mode.getValue() == 7 || keepsPushes());
    public final BooleanProperty stopAtEnd = new BooleanProperty("stop-at-end", false, () -> !real());
    private final StoredKnockback stored;

    private boolean storing;
    private final BowFlight bow = new BowFlight(this);
    private boolean bowing;
    private final GhostWalk ghost = new GhostWalk(this);
    private boolean ghosting;
    private final TunnelWalk tunnel = new TunnelWalk(this);
    private boolean tunnelling;
    private final FreeFlight free = new FreeFlight(this);

    private int freeMode;
    private final GapWalk gap = new GapWalk(this);
    private boolean gapping;
    private final WindowFlight window = new WindowFlight(this);
    private final DeathWindow death = new DeathWindow(this);

    private int windowMode;

    public Fly() {
        super("Fly", false, false, "Lets you fly using several bypass and vanilla modes.");
        this.stored = new StoredKnockback(this);
    }

    private boolean chained;

    private void chaining() {
        if (!this.isEnabled() || this.mode.getValue() != CHAIN) {
            this.endChain();
            return;
        }
        FireballChain chain = this.chain();
        chain.softLanding = this.landsInWater();
        if (!this.chained) {
            this.chained = true;
            chain.want = this.chainPushes.getValue();
            chain.pitch = this.chainPitch.getValue();
            chain.maxHold = this.chainHold.getValue();
            chain.knownCooldown = this.knownCooldown.getValue();
            chain.kickSafe = this.chainKickSafe.getValue();
            chain.mostDamage = this.chainMostDamage.getValue();
            chain.throwing = this.chainThrows.getValue();
            chain.interval = this.chainInterval.getValue();
            chain.keepWay = this.chainKeepWay.getValue();
            chain.firstGap = 12;
            atlas.management.FireballCooldown.length = this.fireballCooldown.getValue();
            chain.start();
        } else if (chain.stage() == FireballChain.Stage.OFF) {
            if (!"landed".equals(chain.why)) {
                atlas.util.ChatUtil.sendFormatted(String.format("%s%s: &e%s&r", atlas.Atlas.clientName, this.getName(), chain.why));
            }
            this.setEnabled(false);
        }
    }

    /** Switched off or to another mode in the middle: no more throws, the slot he had, and what was kept goes on. */
    private void endChain() {
        this.chained = false;
        if (this.stored.chain != null && this.stored.chain.stage() != FireballChain.Stage.OFF) {
            this.stored.chain.stop("stopped");
        }
    }

    /** Throw, keep, fly. */
    public FireballChain chain() {
        if (this.stored.chain == null) this.stored.chain = new FireballChain(this.stored.asStore(), this.bank);
        return this.stored.chain;
    }

    private void storing(boolean on) {
        if (on != this.storing) {
            this.storing = on;
            if (on) {
                this.stored.start();
            } else {
                this.stored.stop();
            }
        }
    }

    private void bowing(boolean on) {
        if (on != this.bowing) {
            this.bowing = on;
            if (on) {
                this.bow.start();
            } else {
                this.bow.stop();
            }
        }
    }

    @EventTarget(value = Priority.HIGHEST, whenDisabled = true)
    public void onAnyPacket(PacketEvent event) {
        this.tunnel.arrives(event);
        this.omniFly.packet(event);
        this.ncpFly.packet(event);
        if (event.getType() == EventType.RECEIVE && event.getPacket() instanceof net.minecraft.network.play.server.S01PacketJoinGame) {
            this.intaveLeap.joined();
            this.omniLeap.joined();
        }
    }

    @EventTarget(value = Priority.HIGHEST, whenDisabled = true)
    public void onEveryTick(TickEvent event) {
        if (event.getType() == EventType.PRE) {
            this.tunnel.finish();
            this.omniFly.always();
            this.holeProbe.always();
            if (!this.isEnabled()) {
                // he may have landed and be off already: back to what he held
                this.water.tick(false);
            }
        }
        if (event.getType() == EventType.POST) {
            this.intaveLeap.count();
        }
    }

    @EventTarget(Priority.HIGH)
    public void onTick(TickEvent event) {
        if (event.getType() == EventType.PRE && mc.thePlayer != null && mc.theWorld != null) {
            this.storing(this.isEnabled() && (this.keepsPushes() || this.mode.getValue() == CHAIN));
            this.modeChanged();
            if (this.ncpFly.leaves() && this.mode.getValue() != NCP_FREE) {
                // another mode waits until he has come out of the rest, or both would send
                this.ncpFly.tick();
                return;
            }
            // at normal speed nothing would ever use it up
            this.bank.most = this.flightSpeed.getValue() <= 1.0F ? 0 : this.mode.getValue() == HAWK ? this.ladderBank.getValue() : this.timeBank.getValue();
            this.bank.speed = this.flightSpeed.getValue();
            this.chaining();
            if (!this.fallPushing()) {
                if (this.collecting) {
                    this.fallPush.flush();
                }
                this.collecting = this.built = false;
            } else if (!this.collecting) {
                this.collecting = true;
                this.fallPush.begin();
            }
            if (this.fallPushing() && !this.built) {
                this.built = true;
                this.build.start(this.fallBuild.getValue());
            }
            if (this.build.busy() && !this.fallPushing()) {
                this.build.stop(null);
            }
            this.build.tick();
            // before the pushes are looked at: with the last round done nothing else may seem to catch him
            this.buildingMarks(this.build.busy());
            this.stored.tick();
            this.water.tick(this.waterLanding.getValue() && this.isEnabled() && !this.build.busy() && (this.stored.comingDown() || this.intaveLeap.comingDown() || this.hawkLeap.comingDown()));
            this.bowing(this.isEnabled() && this.mode.getValue() == GRIM);
            if (this.bowing) {
                this.bow.tick();
            }
            this.ghosting(this.isEnabled() && this.mode.getValue() == GHOST);
            if (this.ghosting) {
                this.ghost.tick();
            }
            this.leaping(this.isEnabled() && this.mode.getValue() == OMNI, this.isEnabled() && this.mode.getValue() == INTAVE);
            this.omniLeap.tick();
            this.intaveLeap.tick();
            this.leapingFromBlocks(this.isEnabled() && this.mode.getValue() == NCP, this.isEnabled() && this.mode.getValue() == HAWK);
            this.omniFlying(this.isEnabled() && this.mode.getValue() == OMNI_FREE);
            this.omniFly.tick();
            this.ncpFlying(this.isEnabled() && this.mode.getValue() == NCP_FREE);
            this.ncpFly.tick();
            this.probing(this.isEnabled() && this.mode.getValue() == PROBE);
            this.holeProbe.tick();
            this.ncpLeap.tick();
            this.hawkLeap.tick();
            this.tunnelling(this.isEnabled() && this.mode.getValue() == TUNNEL);
            if (this.tunnelling) {
                this.tunnel.tick();
            }
            this.freeing(this.isEnabled() && this.mode.getValue() >= PUSH && this.mode.getValue() <= NCP_GLIDE ? this.mode.getValue() : 0);
            if (this.freeMode == HOVER) {
                this.free.hover();
            }
            this.gapping(this.isEnabled() && this.mode.getValue() == INTAVE_GAP);
            if (this.gapping) {
                this.gap.tick();
            }
            this.windowing(this.isEnabled() && this.windowed() ? this.mode.getValue() : 0);
            if (this.windowMode != 0 && !this.death.isOpen()) {
                this.window.tick();
            }
            this.moving(this.omniLeap.running() || this.intaveLeap.running() || this.ncpLeap.running() || this.hawkLeap.running() || this.omniFly.running() || this.ncpFly.running() || this.holeProbe.running() || this.tunnelling && this.tunnel.flying() || this.gapping && this.gap.isCrossing() || this.windowMode != 0 && (this.window.isMoving()
                    || this.death.isOpen()) || this.freeMode != 0 && this.free.isMoving());
            this.waitsForPush(this.freeMode == PUSH);
        }
    }

    private void tunnelling(boolean on) {
        if (on != this.tunnelling) {
            this.tunnelling = on;
            if (on) {
                this.tunnel.start();
            } else {
                this.tunnel.stop();
            }
        }
    }

    private static final String MOVES = "Fly moves";
    static final String BUILDS = "Fly steps";
    private boolean moving;
    private boolean waitsForPush;

    private void moving(boolean on) {
        if (on != this.moving) {
            this.moving = on;
            atlas.management.Arbiter.setCarried(MOVES, on);
            atlas.management.Arbiter.setCatching(MOVES, on);
        }
    }

    private boolean buildMarks;

    private void buildingMarks(boolean on) {
        if (on != this.buildMarks) {
            this.buildMarks = on;
            atlas.management.Arbiter.setCarried(BUILDS, on);
            atlas.management.Arbiter.setCatching(BUILDS, on);
        }
    }

    private void waitsForPush(boolean on) {
        if (on != this.waitsForPush) {
            this.waitsForPush = on;
            atlas.management.Arbiter.setPushOwner(MOVES, on);
        }
    }

    private void freeing(int mode) {
        if (mode != this.freeMode) {
            if (this.freeMode != 0) {
                this.free.stop();
            }
            this.freeMode = mode;
            if (mode != 0) {
                this.free.start(mode == PUSH);
            }
        }
    }

    private void gapping(boolean on) {
        if (on != this.gapping) {
            this.gapping = on;
            if (on) {
                this.gap.start();
            } else {
                this.gap.stop();
            }
        }
    }

    private void windowing(int mode) {
        if (mode != this.windowMode) {
            if (this.windowMode != 0) {
                this.window.stop();
                this.death.stop();
            }
            this.windowMode = mode;
            if (mode != 0) {
                this.window.start(mode == GRIM_RESPAWN);
                if (mode == INTAVE_RESPAWN) {
                    this.death.start();
                }
            }
        }
    }

    @EventTarget(Priority.LOWEST)
    public void onKeys(atlas.events.MoveInputEvent event) {
        if (mc.thePlayer == null) {
            return;
        }
        this.omniLeap.input();
        this.omniFly.input();
        this.holeProbe.input();
        this.ncpLeap.input();
        this.hawkLeap.input();
        if (this.intaveLeaping) {
            this.intaveLeap.input();
        }
        if (this.tunnelling) {
            this.tunnel.input();
        }
        if (this.isEnabled() && this.mode.getValue() == CHAIN && this.chain().throwsNow()) {
            // stay where the blasts are meant for
            mc.thePlayer.movementInput.moveForward = 0.0F;
            mc.thePlayer.movementInput.moveStrafe = 0.0F;
            mc.thePlayer.movementInput.jump = false;
        }
        if (this.fallPushing() && this.fallPush.jumpNow()) {
            mc.thePlayer.movementInput.jump = true;
        }
        this.build.input();
        if (this.gapping) {
            this.gap.input();
        }
        if (this.freeMode == NCP_GLIDE) {
            mc.thePlayer.movementInput.jump = false;
        }
        if (this.windowMode != 0) {
            this.window.input();
        }
        this.death.input();
    }

    private void ghosting(boolean on) {
        if (on != this.ghosting) {
            this.ghosting = on;
            if (on) {
                this.ghost.start();
            } else {
                this.ghost.stop();
            }
        }
    }

    /** While the chain throws or the steps are built, the view for the server is not the player's: his clicks and slot changes would go to the wrong place. */
    private boolean loadingChain() {
        return this.build.busy() || this.ncpLeap.building() || this.hawkLeap.building() || this.holeProbe.running() || this.tunnelling && this.tunnel.flying() || this.isEnabled() && this.mode.getValue() == CHAIN && this.stored.chain != null && this.stored.chain.throwsNow();
    }

    @EventTarget(Priority.HIGHEST)
    public void onRightClick(atlas.events.RightClickMouseEvent event) {
        if (this.loadingChain()) {
            event.setCancelled(true);
            return;
        }
        this.stored.seeThrough();
    }

    @EventTarget(Priority.HIGHEST)
    public void onLeftClick(atlas.events.LeftClickMouseEvent event) {
        if (this.loadingChain()) {
            event.setCancelled(true);
        }
    }

    @EventTarget(Priority.HIGHEST)
    public void onDig(atlas.events.HitBlockEvent event) {
        if (this.loadingChain()) {
            event.setCancelled(true);
        }
    }

    @EventTarget(Priority.HIGHEST)
    public void onSlot(atlas.events.SwapItemEvent event) {
        if (this.loadingChain()) {
            event.setCancelled(true);
        }
    }

    @EventTarget(Priority.LOWEST)
    public void onKnockback(KnockbackEvent event) {
        if (this.bowing) {
            this.bow.push();
        }
        if (this.freeMode == PUSH) {
            this.free.push(event);
        }
    }

    @EventTarget(Priority.HIGHEST)
    public void onIncoming(PacketEvent event) {
        if (event.getType() == EventType.SEND && !event.isCancelled() && this.fallPush.offer(event.getPacket())) {
            event.setCancelled(true);
            return;
        }
        this.omniFly.packet(event);
        if (event.getType() == EventType.RECEIVE && event.isCancelled() && event.getPacket() instanceof S08PacketPlayerPosLook) {
            // answered long ago: whatever flies by now has not been put back
            return;
        }
        this.stored.packet(event);
        if (this.bowing) {
            this.bow.packet(event);
        }
        this.ghost.packet(event);
        this.intaveLeap.packet(event);
        this.ncpLeap.packet(event);
        this.hawkLeap.packet(event);
        this.holeProbe.packet(event);
        if (event.getType() == EventType.RECEIVE && this.omniLeap.running() && event.getPacket() instanceof S08PacketPlayerPosLook) {
            mc.addScheduledTask(this.omniLeap::pulled);
        }
        if (event.getType() == EventType.RECEIVE && (this.ncpLeap.running() || this.hawkLeap.running()) && event.getPacket() instanceof S08PacketPlayerPosLook) {
            mc.addScheduledTask(this.ncpLeap::pulled);
            mc.addScheduledTask(this.hawkLeap::pulled);
        }
        if (this.tunnelling) {
            this.tunnel.packet(event);
        }
        if (this.gapping) {
            this.gap.packet(event);
        }
        if (this.build.busy() && event.getType() == EventType.RECEIVE && event.getPacket() instanceof S08PacketPlayerPosLook) {
            mc.addScheduledTask(() -> this.build.stop("the server put you back"));
        }
        if (this.freeMode != 0 && event.getType() == EventType.RECEIVE && event.getPacket() instanceof S08PacketPlayerPosLook) {
            this.free.moved();
        }
        this.window.packet(event);
    }

    /** After everybody who may still want to keep the packet. */
    @EventTarget(Priority.LOWEST)
    public void onOutgoing(PacketEvent event) {
        this.omniFly.send(event);
        this.holeProbe.send(event);
    }

    @EventTarget(value = Priority.HIGHEST, whenDisabled = true)
    public void onAnswers(PacketEvent event) {
        this.death.packet(event);
    }

    @EventTarget(value = Priority.HIGH, whenDisabled = true)
    public void onTickAnyway(TickEvent event) {
        if (event.getType() == EventType.PRE && mc.thePlayer != null && mc.theWorld != null) {
            this.death.tick();
            boolean closes = !this.isEnabled() && this.ncpFly.running();
            if (closes) {
                this.ncpFly.tick();
            }
            if (closes != this.closing) {
                this.closing = closes;
                this.moving(closes);
            }
        }
    }

    /** Switched off during a rest in the air, the flight for NoCheatPlus comes out of it first: these go on for it. */
    private boolean closing;

    @EventTarget(value = Priority.LOWEST, whenDisabled = true)
    public void onNcpKeys(atlas.events.MoveInputEvent event) {
        if (mc.thePlayer != null) {
            this.ncpFly.input();
        }
    }

    @EventTarget(value = Priority.LOWEST, whenDisabled = true)
    public void onNcpStrafe(StrafeEvent event) {
        this.ncpFly.strafe(event);
    }

    @EventTarget(value = Priority.LOWEST, whenDisabled = true)
    public void onNcpOutgoing(PacketEvent event) {
        this.ncpFly.send(event);
    }

    @EventTarget(whenDisabled = true)
    public void onLoadWorld(LoadWorldEvent event) {
        this.moving(false);
        this.stored.newWorld();
        this.water.newWorld();
        this.bank.close();
        // it stays marked as begun, so that Fly switches itself off instead of throwing again in the new world
        if (this.stored.chain != null && this.stored.chain.stage() != FireballChain.Stage.OFF) {
            this.stored.chain.stop("a new world");
        }
        this.ghost.newWorld();
        this.tunnel.newWorld();
        this.intaveLeap.newWorld();
        this.omniLeap.stop();
        this.omniFly.newWorld();
        this.ncpFly.newWorld();
        this.holeProbe.newWorld();
        this.ncpLeap.newWorld();
        this.hawkLeap.newWorld();
        this.gap.newWorld();
        this.build.stop(null);
        this.fallPush.newWorld(event.getWorld() != null);
        this.window.newWorld();
    }

    private void placeBlockBelow() {
        if (mc.thePlayer == null || mc.theWorld == null || mc.playerController == null) {
            return;
        }
        if (this.flyTicks % 2 != 0) {
            return;
        }
        BlockPos below = new BlockPos(mc.thePlayer.posX, mc.thePlayer.posY - 1.0, mc.thePlayer.posZ);
        if (!mc.theWorld.isAirBlock(below)) {
            return;
        }
        BlockPos support = below.down();
        if (mc.theWorld.isAirBlock(support)) {
            return;
        }
        int slot = -1;
        for (int i = 8; i >= 0; i--) {
            ItemStack stack = mc.thePlayer.inventory.getStackInSlot(i);
            if (stack != null && stack.getItem() instanceof ItemBlock && stack.stackSize > 0) {
                slot = i;
                break;
            }
        }
        if (slot == -1) {
            return;
        }
        int prevSlot = mc.thePlayer.inventory.currentItem;
        mc.thePlayer.inventory.currentItem = slot;
        mc.playerController.updateController();
        ItemStack stack = mc.thePlayer.inventory.getCurrentItem();
        if (stack != null && mc.playerController.onPlayerRightClick(mc.thePlayer, mc.theWorld, stack, support, EnumFacing.UP,
                new Vec3(support.getX() + 0.5, support.getY() + 1.0, support.getZ() + 0.5))) {
            mc.thePlayer.swingItem();
        }
        mc.thePlayer.inventory.currentItem = prevSlot;
        mc.playerController.updateController();
    }

    private void pollVerticalKeys() {
        this.verticalMotion = 0.0;
        if (mc.currentScreen == null) {
            if (KeyBindUtil.isKeyDown(mc.gameSettings.keyBindJump.getKeyCode())) {
                this.verticalMotion = this.verticalMotion + this.vSpeed.getValue().doubleValue() * 0.42F;
            }
            if (KeyBindUtil.isKeyDown(mc.gameSettings.keyBindSneak.getKeyCode())) {
                this.verticalMotion = this.verticalMotion - this.vSpeed.getValue().doubleValue() * 0.42F;
            }
            KeyBindUtil.setKeyBindState(mc.gameSettings.keyBindSneak.getKeyCode(), false);
        }
    }

    @EventTarget
    public void onLiving(atlas.events.LivingUpdateEvent event) {
        if (this.ghosting && mc.thePlayer != null && this.ghost.walks() && mc.thePlayer.isSprinting()) {
            mc.thePlayer.setSprinting(false);
        }
        if (this.omniLeaping && mc.thePlayer != null) {
            this.omniLeap.step();
        }
        if (this.intaveLeaping && mc.thePlayer != null) {
            this.intaveLeap.step();
        }
        if (mc.thePlayer != null) {
            this.ncpLeap.step();
            this.hawkLeap.step();
            this.holeProbe.step();
        }
        if (this.tunnelling && mc.thePlayer != null) {
            this.tunnel.step();
        }
        if (this.gapping && mc.thePlayer != null) {
            this.gap.step();
        }
        if (mc.thePlayer != null) {
            this.build.step();
        }
    }

    @EventTarget
    public void onStrafe(StrafeEvent event) {
        if (this.ncpFly.running()) {
            return;
        }
        if (this.isEnabled() && this.omniLeaping) {
            this.omniLeap.strafe(event);
            return;
        }
        if (this.isEnabled() && this.intaveLeaping) {
            this.intaveLeap.strafe();
            return;
        }
        if (this.isEnabled() && this.probing) {
            this.holeProbe.strafe(event);
            return;
        }
        if (this.isEnabled() && this.omniFlying) {
            this.omniFly.strafe(event);
            return;
        }
        if (this.isEnabled() && this.ncpLeaping) {
            this.ncpLeap.strafe(event);
            return;
        }
        if (this.isEnabled() && this.hawkLeaping) {
            this.hawkLeap.strafe();
            return;
        }
        if (this.isEnabled() && this.bowing || this.bow.isResuming()) {
            this.bow.strafe(event);
        } else if (this.isEnabled() && this.freeMode != 0) {
            if (this.freeMode == PUSH) {
                this.free.afterPush(event);
            } else if (this.freeMode == NCP_GLIDE) {
                this.free.glide(event);
            }
        } else if (this.isEnabled() && !this.real()) {
            int m = this.mode.getValue();

            if ((m == 6 || m == 7) && this.boostActive) {
                return;
            }
            if (m == 10 || mc.thePlayer.posY % 1.0 != 0.0) {
                mc.thePlayer.motionY = this.verticalMotion;
            }
            MoveUtil.setSpeed(0.0);
            event.setFriction((float) MoveUtil.getBaseMoveSpeed() * this.hSpeed.getValue());
        }
    }

    @EventTarget
    public void onUpdate(UpdateEvent event) {
        if (this.isEnabled() && this.intaveLeaping && event.getType() == EventType.PRE) {
            this.intaveLeap.before();
        }
        if (this.isEnabled() && event.getType() == EventType.PRE && !this.real()) {
            this.flyTicks++;
            switch (this.mode.getValue()) {
                case 0:
                case 1:
                case 10:
                    this.pollVerticalKeys();
                    break;
                case 2:
                    this.pollVerticalKeys();
                    if (this.verticalMotion == 0.0 && mc.thePlayer.motionY < 0.0) {
                        mc.thePlayer.motionY = 0.0;
                        this.verticalMotion = 0.0;
                    }
                    break;
                case 3:
                    if (mc.thePlayer.onGround) {
                        if (!KeyBindUtil.isKeyDown(mc.gameSettings.keyBindSneak.getKeyCode())) {
                            mc.thePlayer.jump();
                        }
                        this.verticalMotion = 0.0;
                    } else if (mc.thePlayer.motionY < 0.0) {
                        mc.thePlayer.motionY = -0.12;
                        this.verticalMotion = -0.12;
                        this.placeBlockBelow();
                    }
                    break;
                case 4:
                    this.pollVerticalKeys();
                    if (this.verticalMotion == 0.0 && mc.thePlayer.motionY < 0.0) {
                        mc.thePlayer.motionY = 0.0;
                        this.verticalMotion = 0.0;
                    }
                    if (this.timerActive && this.timerBoost.getValue()) {
                        atlas.util.TimerControl.set(this, this.timerSpeed.getValue() - (float) (Math.random() / 1000.0));
                    } else if (this.timerActive && ((IAccessorMinecraft) mc).getTimer().timerSpeed != 1.0F) {
                        atlas.util.TimerControl.release(this);
                    }
                    break;
                case 5:
                    if (mc.thePlayer.posY < (double) this.startY) {
                        mc.thePlayer.motionY = 0.0;
                        this.verticalMotion = 0.0;
                        if (MoveUtil.isMoving()) {
                            MoveUtil.setSpeed(MoveUtil.getBaseMoveSpeed() * this.hSpeed.getValue());
                        }
                    } else {
                        this.pollVerticalKeys();
                    }
                    break;
                case 6:
                case 7:
                    if (!this.boostActive && mc.thePlayer.hurtTime > 0) {
                        this.boostActive = true;
                        this.boostTicks = 0;
                        mc.thePlayer.motionY = 0.6;
                    }
                    if (this.boostActive) {
                        this.boostTicks++;
                        double factor = this.mode.getValue() == 7 ? this.boost.getValue().doubleValue() - Math.random() / 1000.0 : 1.0;
                        mc.thePlayer.motionX *= factor;
                        mc.thePlayer.motionZ *= factor;
                        mc.thePlayer.motionY = 0.01 + (double) this.boostTicks * 0.003;
                        this.verticalMotion = mc.thePlayer.motionY;
                        if (this.boostTicks >= 30) {
                            this.boostActive = false;
                            this.boostTicks = -1;
                            if (this.mode.getValue() == 7 && this.autoDisable.getValue()) {
                                this.setEnabled(false);
                            }
                        }
                    } else {
                        mc.thePlayer.motionY = 0.0;
                        this.verticalMotion = 0.0;
                    }
                    break;
                case 8:
                    this.pollVerticalKeys();
                    if (!mc.thePlayer.onGround && mc.thePlayer.motionY < -0.15) {
                        mc.thePlayer.motionY = -0.15;
                        this.verticalMotion = -0.15;
                    }
                    break;
                case 9:
                    if (!mc.thePlayer.onGround) {
                        mc.thePlayer.motionY = Math.max(mc.thePlayer.motionY, this.motionCap.getValue().doubleValue());
                        this.verticalMotion = mc.thePlayer.motionY;
                    } else {
                        this.verticalMotion = 0.0;
                    }
                    break;
                default:
                    this.pollVerticalKeys();
                    break;
            }
        }
    }

    @EventTarget
    public void onPacket(PacketEvent event) {
        if (event.getType() == EventType.RECEIVE && event.getPacket() instanceof S08PacketPlayerPosLook) {
            if (this.isEnabled()) {
                if (this.mode.getValue() == 4) {
                    this.timerActive = true;
                } else if (this.mode.getValue() == 5 || this.mode.getValue() == 6) {
                    this.setEnabled(false);
                }
            }
        } else if (this.isEnabled() && event.getType() == EventType.SEND && event.getPacket() instanceof C03PacketPlayer) {
            if (this.mode.getValue() == 1 && this.groundSpoof.getValue()) {
                ((IAccessorC03PacketPlayer) event.getPacket()).setOnGround(true);
            }
        }
    }

    @Override
    public void onEnabled() {
        this.verticalMotion = 0.0;
        this.flyTicks = 0;
        this.boostTicks = -1;
        this.boostActive = false;
        this.timerActive = false;
        this.storing((this.keepsPushes() || this.mode.getValue() == CHAIN) && mc.thePlayer != null);
        this.chained = false;
        this.collecting = this.built = false;
        if (mc.thePlayer != null && !this.real()) {
            this.startY = (int) mc.thePlayer.posY;
            mc.thePlayer.motionY = 0.0;
        }
    }

    @Override
    public void onDisabled() {
        this.endChain();
        this.bank.close();
        this.build.stop(null);
        this.buildingMarks(false);
        this.fallPush.flush();
        this.verticalMotion = 0.0;
        this.flyTicks = 0;
        this.boostTicks = -1;
        this.boostActive = false;
        this.timerActive = false;
        atlas.util.TimerControl.release(this);
        this.moving(false);
        this.waitsForPush(false);
        if (this.storing || this.bowing || this.ghosting || this.tunnelling || this.gapping || this.freeMode != 0 || this.windowMode != 0
                || this.omniLeaping || this.intaveLeaping || this.ncpLeaping || this.hawkLeaping || this.omniFlying || this.ncpFlying || this.probing) {
            this.leaping(false, false);
            this.leapingFromBlocks(false, false);
            this.omniFlying(false);
            this.ncpFlying(false);
            this.probing(false);
            this.storing(false);
            this.bowing(false);
            this.ghosting(false);
            this.tunnelling(false);
            this.gapping(false);
            this.freeing(0);
            this.windowing(0);
            return;
        }
        if (mc.thePlayer != null) {
            mc.thePlayer.motionY = 0.0;
            MoveUtil.setSpeed(0.0);
            if (this.stopAtEnd.getValue()) {
                mc.thePlayer.motionX = 0.0;
                mc.thePlayer.motionZ = 0.0;
            }
            KeyBindUtil.updateKeyState(mc.gameSettings.keyBindSneak.getKeyCode());
        }
    }

    @Override
    public void verifyValue(String name) {
        if (this.isEnabled() && (this.mode.getValue() != 4 || !this.timerBoost.getValue())) {
            atlas.util.TimerControl.release(this);
        }
    }

    @Override
    public String[] getSuffix() {
        if (this.build.busy()) {
            return new String[]{this.build.suffix()};
        }
        if (this.keepsPushes()) {
            return new String[]{(this.mode.getValue() == FALL ? "Fall " : "Stored ") + this.stored.suffix()};
        }
        if (this.mode.getValue() == CHAIN) {
            return new String[]{this.chain().status()};
        }
        if (this.mode.getValue() == GRIM) {
            return new String[]{this.bow.suffix()};
        }
        if (this.mode.getValue() == GHOST) {
            return new String[]{this.ghost.suffix()};
        }
        if (this.mode.getValue() == TUNNEL) {
            return new String[]{this.tunnel.suffix()};
        }
        if (this.mode.getValue() == OMNI || this.mode.getValue() == INTAVE) {
            return new String[]{this.mode.getValue() == OMNI ? this.omniLeap.suffix() : this.intaveLeap.suffix()};
        }
        if (this.mode.getValue() == PROBE) {
            return new String[]{this.holeProbe.suffix()};
        }
        if (this.mode.getValue() == NCP_FREE) {
            return new String[]{this.ncpFly.suffix()};
        }
        if (this.mode.getValue() == OMNI_FREE) {
            return new String[]{this.omniFly.suffix()};
        }
        if (this.mode.getValue() == NCP || this.mode.getValue() == HAWK) {
            return new String[]{this.mode.getValue() == NCP ? this.ncpLeap.suffix() : this.hawkLeap.suffix()};
        }
        if (this.mode.getValue() == INTAVE_GAP) {
            return new String[]{this.gap.suffix()};
        }
        if (this.windowed()) {
            return new String[]{this.death.isOpen() ? this.death.suffix() : this.window.suffix()};
        }
        return new String[]{CaseFormat.UPPER_UNDERSCORE.to(CaseFormat.UPPER_CAMEL, this.mode.getModeString())};
    }
}
