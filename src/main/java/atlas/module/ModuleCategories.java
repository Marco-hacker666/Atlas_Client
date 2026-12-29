package atlas.module;

import atlas.module.modules.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ModuleCategories {
    private static final Map<Class<? extends Module>, Category> CATEGORY =
            new LinkedHashMap<Class<? extends Module>, Category>();

    static {
        put(Category.COMBAT,
                AimAssist.class, AutoClicker.class, AutoWeapon.class, BackTrack.class, LongBackTrack.class, HitBox.class, HitSelect.class, KnockbackDelay.class, KnockbackMerge.class, LagRange.class,
                Piercing.class, Reach.class, SprintReset.class, TimerRange.class, TimerBurst.class, TimerBurstV2.class, Velocity.class, BlockHit.class,
                KillAura.class, NoiseAura.class, HumanAura.class, NoDelay.class, JumpReset.class, Wtap.class,
                MoreKB.class, KeepRange.class, Hitflick.class, InvulnTiming.class, InvulnBlink.class, FightBrain.class,
                SpeedBlocker.class,
                Humanization.class);
        put(Category.PLAYER,
                MLG.class, Blink.class, NoFall.class, AntiVoid.class, EdgeGuard.class, Clutch.class, AutoTool.class, AutoSwap.class,
                InvManager.class, Refill.class, AntiAFK.class, AntiFireball.class, AutoAnduril.class,
                InventoryClicker.class, FastUse.class, ItemUseFix.class,
                FakeLag.class, AutoRod.class, AutoHeal.class, FastBow.class, ArmorBreaker.class, PearlSaver.class, ThrowAura.class, ProjectileAimBot.class);
        put(Category.MOVEMENT,
                Fly.class, WallClimb.class, HighJump.class, Speed.class, LongJump.class, Jesus.class, NoSlow.class, NoItemRelease.class, SafeWalk.class, AntiBounce.class, Eagle.class, InvWalk.class, TargetStrafe.class, MoveFix.class,
                Stasis.class, Tower.class,
                FastAccel.class, InstantStop.class, NullMove.class, KeepSprint.class);
        put(Category.RENDER,
                BlockESP.class, ESP.class, Chams.class, NameTags.class, Tracers.class,
                TargetESP.class, TargetOrbit.class, TargetHUD.class, ItemESP.class, Xray.class,
                ViewClip.class, Trajectories.class, BlockOverlay.class,
                BreakProgress.class, Indicators.class, Radar.class, TeamHealthDisplay.class, RenderFixes.class,
                AntiDebuff.class, BedPlates.class, TNTTimer.class, DamageTags.class, ItemTags.class,
                EntityCulling.class, Freecam.class, FallIndicator.class, Pointers.class, AntiStrike.class);
        put(Category.WORLD,
                Scaffold.class, AutoBlockIn.class, AutoBedDef.class, AutoHeadHitter.class, BedNuker.class,
                ChestAura.class, ChestStealer.class, FastPlace.class, SpeedMine.class, Timer.class,
                AutoPlace.class);
        put(Category.MISC,
                AntiBot.class, TargetFilter.class, MCF.class, NickHider.class, Denick.class, AutoAuth.class, MommyIsHere.class,
                AutoHypixel.class, BedwarUtils.class, BedTracker.class, LightningTracker.class,
                AntiCheat.class, AntiObfuscate.class, MouseRawInput.class,
                ResourceSpoofer.class, NoRotate.class, ExploitFixer.class,
                AutoReconnect.class, StaffDetector.class,
                MurderMystery.class, PingFix.class, TellyRecorder.class);
        put(Category.EXPLOIT,
                Disabler.class, GhostHand.class, ClientSpoofer.class,
                PingSpoof.class, ServerLag.class, TickBase.class, Freeze.class, ResetVL.class);
        put(Category.CLIENT,
                ClickGUIModule.class, ThemeGUI.class, GuiModule.class, FlagDetector.class,
                FlagResponder.class, HitCheck.class, FightLog.class, Debug.class, Logs.class, PacketLogger.class,
                ServerFingerprint.class, AutoTune.class, Adaptive.class, ServerProfiles.class,
                LatencyGovernor.class, Panic.class, Rotations.class, Notifications.class);
        put(Category.LEGIT,
                Accessories.class, Ambience.class, Animations.class, ArmorHUD.class, AutoRespawn.class, Capes.class,
                DynamicIsland.class, EffectsHUD.class, FPScounter.class, FreeLook.class, FullBright.class,
                HUD.class, Hotbar.class,
                ItemPhysics.class, LegitHUD.class, NoHurtCam.class, Sprint.class, Statistics.class, PlayTracker.class,
                WaterMark.class, KeyStrokes.class, PotionHUD.class, InventoryHUD.class,
                PlayerList.class, ClosestPlayerHUD.class, FKCounter.class, KillEffect.class);

        put(Category.THEME,
                Theme.class, PlayerColors.class, TracerColors.class, TargetColors.class, BacktrackColors.class,
                BedColors.class, ChestColors.class, ItemColors.class, BlockColors.class, ProjectileColors.class,
                InterfaceColors.class, ChamsColors.class, NameTagColors.class, WidgetColors.class,
                EffectColors.class, HUDStyle.class);
    }

    private static final java.util.Set<Class<? extends Module>> TESTING =
            new java.util.HashSet<Class<? extends Module>>(java.util.Arrays.<Class<? extends Module>>asList(

                    GuiModule.class));

    private ModuleCategories() {
    }

    public static boolean testing(Class<?> type) {
        return TESTING.contains(type);
    }

    @SafeVarargs
    private static void put(Category category, Class<? extends Module>... types) {
        for (Class<? extends Module> type : types) {
            Category previous = CATEGORY.put(type, category);
            if (previous != null) {
                throw new IllegalStateException(type.getSimpleName() + " is in " + previous + " and " + category);
            }
        }
    }

    public static Category of(Class<?> type) {
        return CATEGORY.get(type);
    }

    public static List<Class<? extends Module>> typesIn(Category category) {
        List<Class<? extends Module>> out = new ArrayList<Class<? extends Module>>();
        for (Map.Entry<Class<? extends Module>, Category> entry : CATEGORY.entrySet()) {
            if (entry.getValue() == category) {
                out.add(entry.getKey());
            }
        }
        return out;
    }

    public static List<Module> modulesIn(Category category, Map<Class<?>, Module> registered) {
        List<Module> out = new ArrayList<Module>();
        for (Class<? extends Module> type : typesIn(category)) {
            Module module = registered.get(type);
            if (module != null && !TESTING.contains(type)) {
                out.add(module);
            }
        }
        if (category != Category.THEME) {
            out.sort((a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        }
        return out;
    }

    public static Map<Class<? extends Module>, Category> all() {
        return Collections.unmodifiableMap(CATEGORY);
    }
}
