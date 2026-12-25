package atlas.module.modules;

import atlas.event.EventTarget;
import atlas.event.types.EventType;
import atlas.event.types.Priority;
import atlas.events.LeftClickMouseEvent;
import atlas.events.LoadWorldEvent;
import atlas.events.PacketEvent;
import atlas.events.TickEvent;
import atlas.hand.Body;
import atlas.hand.HandTrack;
import atlas.hand.MyHand;
import atlas.module.Module;
import atlas.lb.aiming.AimFeed;
import atlas.lb.aiming.AimLibrary;
import atlas.property.properties.BooleanProperty;
import atlas.property.properties.FloatProperty;
import atlas.property.properties.IntProperty;
import atlas.util.AsyncLog;
import atlas.util.ChatUtil;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.server.S14PacketEntity;
import net.minecraft.network.play.server.S18PacketEntityTeleport;
import net.minecraft.network.play.server.S23PacketBlockChange;
import net.minecraft.util.BlockPos;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;

public class TellyRecorder extends Module {
    private static final Minecraft mc = Minecraft.getMinecraft();
    static final File DIR = new File("./config/Atlas/recordings/");
    static final String HEADER = "tick,src,id,yaw,pitch,x,y,z,ground,fwd,strafe,jump,sneak,sprint,use,place,ping,assist";

    static final int PRE_ROLL = 40;

    static final int ACTIVE_TICKS = 60;

    public final BooleanProperty recordSelf = new BooleanProperty("record-self", true);
    public final BooleanProperty recordOthers = new BooleanProperty("record-others", true);
    public final IntProperty range = new IntProperty("range", 24, 4, 64, this.recordOthers::getValue);
    public final BooleanProperty onlyBridging = new BooleanProperty("only-bridging", true, this.recordOthers::getValue);
    public final IntProperty maxFileMb = new IntProperty("max-file-mb", 100, 5, 1000);
    public final BooleanProperty recordCombat = new BooleanProperty("record-combat", true);
    public final IntProperty combatRange = new IntProperty("combat-range", 8, 3, 16, this.recordCombat::getValue);
    public final BooleanProperty cleanRecording = new BooleanProperty("clean-recording", true);
    public final BooleanProperty recordWithAura = new BooleanProperty("record-with-aura", false,
            this.recordCombat::getValue);
    public final BooleanProperty auraTarget = new BooleanProperty("aura-target", true,
            () -> this.recordCombat.getValue() && this.recordWithAura.getValue());
    public final FloatProperty aimFov = new FloatProperty("aim-fov", 30.0F, 5.0F, 180.0F, this.recordCombat::getValue);
    public final BooleanProperty onlyWhenClicking = new BooleanProperty("only-when-clicking", true,
            this.recordCombat::getValue);

    public final BooleanProperty recordHand = new BooleanProperty("record-hand", true);

    static final String AIM_HEADER = AimLibrary.AIM_HEADER;

    static final String[] NOT_OWN = {"Silent Aura", "NoiseAura", "HumanAura", "AimAssist", "AutoClicker", "FreeLook", "Freecam", "Scaffold",
            "Clutch", "Tower", "AutoRod", "ProjectileAimBot", "AutoHeadHitter", "AutoBedDef", "ThrowAura", "HitSelect",
            "Hitflick", "NoDelay", "Piercing", "Reach", "HitBox", "BackTrack", "LagRange", "FakeLag", "ServerLag",
            "KnockbackDelay", "Blink", "PingFix", "PingSpoof", "Timer", "TimerRange", "TickBase", "KeepRange",
            "Velocity", "MoreKB", "SprintReset", "Wtap", "JumpReset", "Speed", "KeepSprint", "TargetStrafe",
            "AutoBlock", "ESP", "Pointers", "Indicators"};
    static final int ASSIST_OTHER = 8;
    static final int ASSIST_AURA = AimLibrary.ASSIST_AURA;

    static final long CLICK_WINDOW_MS = 1000L;
    private long lastClickAt;

    private boolean auraSession;
    private final List<Module> switchedOff = new ArrayList<Module>();
    private File aimFile;
    private final List<String> aimPending = new ArrayList<String>();
    private int aimRows;
    private final AtomicInteger swingsSent = new AtomicInteger();
    private final AtomicInteger attacksSent = new AtomicInteger();

    private File handFile;
    private final List<String> handPending = new ArrayList<String>();
    private int handTick;
    private int handRows;
    private int handOwnRows;
    private int handClicks;
    private EntityPlayer handEnemy;

    private final Map<Integer, float[]> looks = new ConcurrentHashMap<Integer, float[]>();
    private final ConcurrentLinkedQueue<BlockPos> appeared = new ConcurrentLinkedQueue<BlockPos>();
    private final AtomicInteger placesSent = new AtomicInteger();

    private final Map<Integer, ArrayDeque<String>> preRoll = new HashMap<Integer, ArrayDeque<String>>();
    private final Map<Integer, Integer> activeUntil = new HashMap<Integer, Integer>();
    private final List<String> pending = new ArrayList<String>();
    private File file;
    private int tick;
    private int world;
    private long bytes;
    private int selfRows;
    private int otherRows;

    public TellyRecorder() {
        super("Recorder", false);
    }

    @Override
    public void onEnabled() {
        DIR.mkdirs();
        this.file = new File(DIR, "telly-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(new Date()) + ".csv");
        this.tick = 0;
        this.world = 0;
        this.bytes = 0L;
        this.selfRows = 0;
        this.otherRows = 0;
        this.clearWorld();
        this.placesSent.set(0);
        String version = String.format(Locale.ROOT, "# atlas telly-recorder v1, sensitivity=%.4f",
                mc.gameSettings == null ? 0.0F : mc.gameSettings.mouseSensitivity);
        if (!this.auraSession) {
            this.pending.add(version);
            this.pending.add(HEADER);
        }
        this.aimRows = 0;
        this.aimFile = new File(DIR, this.file.getName().replace("telly-", "aim-"));
        this.aimPending.add(version.replace("telly-recorder", "aim-recorder"));
        this.aimPending.add(AIM_HEADER);
        AimFeed.publish(AIM_HEADER);
        this.swingsSent.set(0);
        this.attacksSent.set(0);
        this.handRows = 0;
        this.handOwnRows = 0;
        this.handClicks = 0;
        this.handEnemy = null;
        this.handFile = null;
        if (!this.auraSession && this.recordHand.getValue()) {
            this.handFile = new File(DIR, this.file.getName().replace("telly-", "hand-"));
            this.handPending.add(HandTrack.title(mc.gameSettings == null ? 0.5 : mc.gameSettings.mouseSensitivity));
            this.handPending.add(HandTrack.HEADER);
        }
        this.switchedOff.clear();
        if (this.auraSession) {
            say("Recording your aim for Silent Aura's Recorded turn; nothing is switched off. It stops with the aura.");
            return;
        }
        if (this.cleanRecording.getValue()) {
            StringBuilder names = new StringBuilder();
            for (String name : NOT_OWN) {
                Module module = atlas.Atlas.moduleManager.getModule(name);
                if (module != null && module != this && module.isEnabled() && !keptForAura(module)) {
                    module.setEnabled(false);
                    this.switchedOff.add(module);
                    names.append(names.length() == 0 ? "" : ", ").append(module.getName());
                }
            }
            if (names.length() > 0) {
                say("Switched off for a clean recording: &f" + names + "&7 (back on when you stop).");
            }
        }
        say("Recording to &f" + this.file.getPath() + "&7. Turn it off to save.");
        if (this.handFile != null) {
            say("Your hand is recorded too: fight as you always do, with nothing helping you.");
        }
    }

    @Override
    public void onDisabled() {
        this.flush();

        if (!this.aimPending.isEmpty() && this.aimFile != null) {
            AsyncLog.append(this.aimFile, new ArrayList<String>(this.aimPending));
            this.aimPending.clear();
        }
        this.closeHand();
        boolean session = this.auraSession;
        this.auraSession = false;
        if (session) {
            if (this.aimRows > 0) {
                say(String.format("Saved &f%d&7 aim rows to &f%s", this.aimRows, this.aimFile.getPath()));
            }
            this.clearWorld();
            return;
        }
        if (this.file != null) {
            say(String.format("Saved &f%d&7 rows of you and &f%d&7 of others to &f%s", this.selfRows,
                    this.otherRows, this.file.getPath()));
        }
        if (this.aimFile != null && this.aimRows > 0) {
            say(String.format("Saved &f%d&7 aim rows to &f%s", this.aimRows, this.aimFile.getPath()));
        }
        for (Module module : this.switchedOff) {
            if (!module.isEnabled()) {
                module.setEnabled(true);
            }
        }
        if (!this.switchedOff.isEmpty()) {
            say("Switched back on: the modules turned off for the recording.");
        }
        this.switchedOff.clear();
        this.clearWorld();
    }

    @EventTarget
    public void onLoadWorld(LoadWorldEvent event) {
        this.world++;
        this.clearWorld();
    }

    private void clearWorld() {
        this.looks.clear();
        this.appeared.clear();
        this.preRoll.clear();
        this.activeUntil.clear();
    }

    @EventTarget(Priority.LOWEST)
    public void onPacket(PacketEvent event) {
        if (event.getType() == EventType.SEND) {
            if (event.getPacket() instanceof net.minecraft.network.play.client.C0APacketAnimation && !event.isCancelled()) {
                this.swingsSent.incrementAndGet();
            } else if (event.getPacket() instanceof net.minecraft.network.play.client.C02PacketUseEntity
                    && !event.isCancelled()
                    && ((net.minecraft.network.play.client.C02PacketUseEntity) event.getPacket()).getAction()
                    == net.minecraft.network.play.client.C02PacketUseEntity.Action.ATTACK) {
                this.attacksSent.incrementAndGet();
            }
            if (event.getPacket() instanceof C08PacketPlayerBlockPlacement && !event.isCancelled()) {
                BlockPos pos = ((C08PacketPlayerBlockPlacement) event.getPacket()).getPosition();
                if (pos != null && pos.getY() >= 0) {
                    this.placesSent.incrementAndGet();
                }
            }
            return;
        }
        if (!this.recordOthers.getValue()) {
            return;
        }
        if (event.getPacket() instanceof S14PacketEntity.S16PacketEntityLook
                || event.getPacket() instanceof S14PacketEntity.S17PacketEntityLookMove) {
            S14PacketEntity look = (S14PacketEntity) event.getPacket();
            if (mc.theWorld != null && look.getEntity(mc.theWorld) instanceof EntityPlayer) {
                this.looks.put(look.getEntity(mc.theWorld).getEntityId(),
                        new float[]{angle(look.func_149066_f()), angle(look.func_149063_g())});
            }
        } else if (event.getPacket() instanceof S18PacketEntityTeleport) {
            S18PacketEntityTeleport teleport = (S18PacketEntityTeleport) event.getPacket();
            this.looks.put(teleport.getEntityId(), new float[]{angle(teleport.getYaw()), angle(teleport.getPitch())});
        } else if (event.getPacket() instanceof S23PacketBlockChange) {
            S23PacketBlockChange change = (S23PacketBlockChange) event.getPacket();
            if (change.getBlockPosition() != null && change.getBlockState() != null
                    && change.getBlockState().getBlock().getMaterial() != Material.air) {
                this.appeared.add(change.getBlockPosition());
            }
        }
    }

    static float angle(byte value) {
        return value * 360.0F / 256.0F;
    }

    @EventTarget
    public void onTick(TickEvent event) {
        if (event.getType() != EventType.POST || mc.thePlayer == null || mc.theWorld == null || this.file == null) {
            return;
        }
        this.tick++;
        int places = this.placesSent.getAndSet(0);
        if (this.recordSelf.getValue() && !this.auraSession) {
            this.recordSelf(places);
        }
        if (this.recordOthers.getValue() && !this.auraSession) {
            this.recordOthers();
        } else {
            this.appeared.clear();
        }
        int swings = this.swingsSent.getAndSet(0);
        int attacks = this.attacksSent.getAndSet(0);
        if (this.recordCombat.getValue() || this.auraSession) {
            this.recordAim(swings, attacks);
        }
        if (this.tick % 20 == 0) {
            this.flush();
        }
        if (this.tick % 20 == 0 && !this.aimPending.isEmpty() && this.aimFile != null) {
            AsyncLog.append(this.aimFile, new ArrayList<String>(this.aimPending));
            this.aimPending.clear();
        }
        if (this.bytes > this.maxFileMb.getValue() * 1024L * 1024L) {
            say("The file reached max-file-mb.");
            this.setEnabled(false);
        }
    }

    private static final int HAND_SCREEN = 32;

    @EventTarget
    public void onHandClick(LeftClickMouseEvent event) {
        this.handClicks++;
    }

    @EventTarget(Priority.HIGHEST)
    public void onHandTick(TickEvent event) {
        if (event.getType() != EventType.PRE || this.handFile == null || mc.thePlayer == null || mc.theWorld == null) {
            return;
        }
        this.handTick++;
        int clicks = this.handClicks;
        this.handClicks = 0;
        EntityPlayer enemy = this.handEnemy();
        this.handEnemy = enemy;
        if (enemy == null) {
            return;
        }
        double border = enemy.getCollisionBorderSize();
        Body body = new Body(enemy.posX, enemy.posY - border, enemy.posZ, enemy.width / 2.0 + border, enemy.height + 2.0 * border);

        int flags = this.assisted() & ~ASSIST_EDGE | (mc.currentScreen != null ? HAND_SCREEN : 0)
                | (mc.thePlayer.canEntityBeSeen(enemy) ? 0 : HandTrack.HIDDEN);
        String line = HandTrack.row(this.handTick, enemy.getEntityId() + 100000 * this.world, mc.thePlayer.rotationYaw,
                mc.thePlayer.rotationPitch, mc.thePlayer.posX, mc.thePlayer.posY + mc.thePlayer.getEyeHeight(), mc.thePlayer.posZ,
                body, clicks, enemy.hurtTime, mc.thePlayer.hurtTime, flags);
        this.handPending.add(line);
        this.bytes += line.length() + 1;
        this.handRows++;
        this.handOwnRows += flags == 0 ? 1 : 0;
        if (this.handPending.size() >= 40) {
            this.flushHand();
        }
    }

    private EntityPlayer handEnemy() {
        EntityPlayer best = null;
        double bestOff = Double.MAX_VALUE;
        double keptOff = Double.MAX_VALUE;
        for (EntityPlayer player : mc.theWorld.playerEntities) {
            if (player == mc.thePlayer || player.isDead || player.getHealth() <= 0.0F
                    || player.getDistanceToEntity(mc.thePlayer) > this.combatRange.getValue() || atlas.util.TeamUtil.isFriend(player)
                    || atlas.util.TeamUtil.isSameTeam(player) || atlas.util.TeamUtil.isBot(player)) {
                continue;
            }
            float[] err = aimError(mc.thePlayer.rotationYaw, mc.thePlayer.rotationPitch, mc.thePlayer.posX,
                    mc.thePlayer.posY + mc.thePlayer.getEyeHeight(), mc.thePlayer.posZ, player.posX,
                    player.posY + player.height / 2.0, player.posZ);
            double off = Math.hypot(err[0], err[1]);
            if (player == this.handEnemy) {
                keptOff = off;
            }
            if (off < bestOff) {
                bestOff = off;
                best = player;
            }
        }
        return keptOff < Double.MAX_VALUE && keptOff <= bestOff * 2.0 + 8.0 ? this.handEnemy : best;
    }

    private void flushHand() {
        if (this.handFile != null && !this.handPending.isEmpty()) {
            AsyncLog.append(this.handFile, new ArrayList<String>(this.handPending));
        }
        this.handPending.clear();
    }

    private void closeHand() {
        if (this.handFile == null) {
            return;
        }
        this.flushHand();
        File written = this.handFile;
        this.handFile = null;
        this.handEnemy = null;
        if (this.handRows == 0) {
            say("No enemy came within combat-range: nothing of your hand was recorded.");
            return;
        }
        say(String.format("Your hand: &f%.1f&7 minutes near an enemy, &f%.1f&7 of them your own (no helper, no screen, in sight), in &f%s",
                this.handRows / 1200.0, this.handOwnRows / 1200.0, written.getPath()));
        MyHand.refresh(1500L, text -> mc.addScheduledTask(() -> say(text)));
    }

    private void recordSelf(int places) {
        boolean moving = Math.abs(mc.thePlayer.posX - mc.thePlayer.prevPosX) > 1.0E-3
                || Math.abs(mc.thePlayer.posZ - mc.thePlayer.prevPosZ) > 1.0E-3
                || mc.thePlayer.rotationYaw != mc.thePlayer.prevRotationYaw || places > 0;
        if (!moving) {
            return;
        }
        int ping = 0;
        if (mc.getNetHandler() != null) {
            NetworkPlayerInfo info = mc.getNetHandler().getPlayerInfo(mc.thePlayer.getUniqueID());
            ping = info == null ? 0 : info.getResponseTime();
        }
        this.add(row(this.tick, "S", "me", mc.thePlayer.rotationYaw, mc.thePlayer.rotationPitch,
                mc.thePlayer.posX, mc.thePlayer.posY, mc.thePlayer.posZ, mc.thePlayer.onGround,
                mc.thePlayer.movementInput.moveForward, mc.thePlayer.movementInput.moveStrafe,
                mc.gameSettings.keyBindJump.isKeyDown(), mc.gameSettings.keyBindSneak.isKeyDown(),
                mc.thePlayer.isSprinting(), mc.gameSettings.keyBindUseItem.isKeyDown(), places, ping,
                this.assisted()), true);
    }

    static final int ASSIST_PLACING = 1;
    static final int ASSIST_EDGE = 2;
    static final int ASSIST_LOOK = 4;

    private int assisted() {
        return (on(Scaffold.class) || on(Clutch.class) ? ASSIST_PLACING : 0) | (on(Eagle.class) ? ASSIST_EDGE : 0)
                | (lookMoved() ? ASSIST_LOOK : 0) | (notOwnOn() ? ASSIST_OTHER : 0);
    }

    private boolean notOwnOn() {
        for (String name : NOT_OWN) {
            Module module = atlas.Atlas.moduleManager.getModule(name);
            if (module != null && module != this && module.isEnabled() && !keptForAura(module)) {
                return true;
            }
        }
        return false;
    }

    private boolean keptForAura(Module module) {
        return withAuraAllowed() && (module instanceof KillAura || module instanceof KillAuraLB);
    }

    private boolean withAuraAllowed() {
        return this.auraSession || this.recordWithAura.getValue();
    }

    public boolean startForAura() {
        if (this.isEnabled()) {
            return false;
        }
        this.auraSession = true;
        this.setEnabled(true);
        if (!this.isEnabled()) {
            this.auraSession = false;
            return false;
        }
        return true;
    }

    public void stopForAura() {
        if (this.auraSession && this.isEnabled()) {
            this.setEnabled(false);
        }
    }

    public boolean inAuraSession() {
        return this.auraSession && this.isEnabled();
    }

    private static KillAura aura() {
        Module module = atlas.Atlas.moduleManager.modules.get(KillAura.class);
        return module != null && module.isEnabled() ? (KillAura) module : null;
    }

    private static boolean auraMovesCamera(KillAura aura) {
        if (aura == null) {
            return false;
        }
        KillAuraLB lb = aura.liquidBounce();
        if (lb != null) {
            return lb.movementCorrection.getValue() == 3;
        }
        String rotations = aura.rotations.getModeString();
        return aura.atlasEngine() && ("Legit".equals(rotations) || "LockView".equals(rotations));
    }

    private void recordAim(int swings, int attacks) {
        long now = System.currentTimeMillis();
        if (swings > 0 || attacks > 0 || mc.gameSettings.keyBindAttack.isKeyDown()) {
            this.lastClickAt = now;
        }
        if (this.onlyWhenClicking.getValue() && now - this.lastClickAt > CLICK_WINDOW_MS) {
            return;
        }
        KillAura aura = aura();
        boolean withAura = aura != null && withAuraAllowed();
        if (withAura && auraMovesCamera(aura)) {
            return;
        }
        EntityPlayer auraPick = null;
        if (withAura && this.auraTarget.getValue() && aura.getTarget() instanceof EntityPlayer) {
            auraPick = (EntityPlayer) aura.getTarget();
        }
        double range = this.combatRange.getValue();
        double ex = mc.thePlayer.posX;
        double ey = mc.thePlayer.posY + mc.thePlayer.getEyeHeight();
        double ez = mc.thePlayer.posZ;
        float yaw = mc.thePlayer.rotationYaw;
        float pitch = mc.thePlayer.rotationPitch;
        EntityPlayer best = null;
        float[] bestErr = null;
        float bestOff = Float.MAX_VALUE;
        for (EntityPlayer player : mc.theWorld.playerEntities) {
            if (auraPick != null && player != auraPick) {
                continue;
            }
            if (player == mc.thePlayer || player.isDead || player.getHealth() <= 0.0F
                    || player.getDistanceToEntity(mc.thePlayer) > range || atlas.util.TeamUtil.isFriend(player)
                    || atlas.util.TeamUtil.isSameTeam(player) || atlas.util.TeamUtil.isBot(player)) {
                continue;
            }
            net.minecraft.util.AxisAlignedBB box = player.getEntityBoundingBox();
            float[] err = aimError(yaw, pitch, ex, ey, ez, (box.minX + box.maxX) / 2.0, (box.minY + box.maxY) / 2.0,
                    (box.minZ + box.maxZ) / 2.0);
            float off = err[0] * err[0] + err[1] * err[1];
            if (off < bestOff) {
                bestOff = off;
                best = player;
                bestErr = err;
            }
        }
        if (best == null) {
            return;
        }
        if (Math.abs(bestErr[0]) > this.aimFov.getValue() || Math.abs(bestErr[1]) > this.aimFov.getValue()) {
            return;
        }
        int ping = 0;
        if (mc.getNetHandler() != null) {
            NetworkPlayerInfo info = mc.getNetHandler().getPlayerInfo(mc.thePlayer.getUniqueID());
            ping = info == null ? 0 : info.getResponseTime();
        }
        String line = String.format(Locale.ROOT,
                "%d,e%dw%d,%.4f,%.4f,%.4f,%.4f,%.4f,%.4f,%.4f,%.4f,%.4f,%.4f,%.4f,%d,%d,%d,%d,%d,%d,%d,%d,%d",
                this.tick, best.getEntityId(), this.world, yaw, pitch, bestErr[0], bestErr[1],
                best.getDistanceToEntity(mc.thePlayer), best.posX, best.posY, best.posZ, mc.thePlayer.posX,
                mc.thePlayer.posY, mc.thePlayer.posZ, best.onGround ? 1 : 0, mc.thePlayer.onGround ? 1 : 0,
                best.hurtTime, mc.thePlayer.hurtTime, swings, attacks,
                mc.gameSettings.keyBindAttack.isKeyDown() ? 1 : 0, ping,
                assisted() | (withAura ? ASSIST_AURA : aura != null ? ASSIST_OTHER : 0));
        this.aimPending.add(line);
        AimFeed.publish(line);
        this.bytes += line.length() + 1;
        this.aimRows++;
    }

    static float[] aimError(float yaw, float pitch, double ex, double ey, double ez, double x, double y, double z) {
        double dx = x - ex;
        double dy = y - ey;
        double dz = z - ez;
        float wantYaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        float wantPitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        float yawErr = wrap(wantYaw - yaw);
        return new float[]{yawErr, wantPitch - pitch};
    }

    static float wrap(float degrees) {
        float d = degrees % 360.0F;
        if (d >= 180.0F) {
            d -= 360.0F;
        }
        if (d < -180.0F) {
            d += 360.0F;
        }
        return d;
    }

    private static boolean lookMoved() {
        if (on(AimAssist.class) || on(AutoClicker.class) || on(Tower.class) || on(AutoHeadHitter.class)
                || on(AutoBedDef.class) || on(ProjectileAimBot.class) || on(AutoRod.class) || on(Freecam.class)) {
            return true;
        }
        Module aura = atlas.Atlas.moduleManager.getModule(KillAura.class);
        if (aura == null || !aura.isEnabled()) {
            return false;
        }

        String rotations = ((KillAura) aura).rotations.getModeString();
        return ((KillAura) aura).atlasEngine() && ("Legit".equals(rotations) || "LockView".equals(rotations));
    }

    private static boolean on(Class<?> type) {
        Module module = atlas.Atlas.moduleManager.getModule(type);
        return module != null && module.isEnabled();
    }

    private void recordOthers() {
        double range = this.range.getValue();
        List<EntityPlayer> near = new ArrayList<EntityPlayer>();
        for (EntityPlayer player : mc.theWorld.playerEntities) {
            if (player != mc.thePlayer && !player.isDead && player.getDistanceToEntity(mc.thePlayer) <= range) {
                near.add(player);
            }
        }
        Map<Integer, Integer> placed = new HashMap<Integer, Integer>();
        for (BlockPos pos; (pos = this.appeared.poll()) != null; ) {
            EntityPlayer by = placer(pos, near);
            if (by != null) {
                Integer count = placed.get(by.getEntityId());
                placed.put(by.getEntityId(), count == null ? 1 : count + 1);
            }
        }
        for (EntityPlayer player : near) {
            int id = player.getEntityId();
            Integer count = placed.get(id);
            if (count != null) {
                this.activeUntil.put(id, this.tick + ACTIVE_TICKS);
            }
            float[] look = this.looks.get(id);
            String line = row(this.tick, "O", "e" + id + "w" + this.world,
                    look == null ? player.rotationYaw : look[0], look == null ? player.rotationPitch : look[1],
                    player.serverPosX / 32.0, player.serverPosY / 32.0, player.serverPosZ / 32.0, player.onGround,
                    Float.NaN, Float.NaN, false, player.isSneaking(), player.isSprinting(), false,
                    count == null ? 0 : count, -1, 0);
            Integer until = this.activeUntil.get(id);
            boolean active = !this.onlyBridging.getValue() || until != null && until >= this.tick;
            if (active) {
                ArrayDeque<String> before = this.preRoll.remove(id);
                if (before != null) {
                    for (String earlier : before) {
                        this.add(earlier, false);
                    }
                }
                this.add(line, false);
            } else {
                ArrayDeque<String> before = this.preRoll.get(id);
                if (before == null) {
                    before = new ArrayDeque<String>();
                    this.preRoll.put(id, before);
                }
                before.addLast(line);
                while (before.size() > PRE_ROLL) {
                    before.removeFirst();
                }
            }
        }

        for (Iterator<Integer> it = this.preRoll.keySet().iterator(); it.hasNext(); ) {
            int id = it.next();
            boolean present = false;
            for (EntityPlayer player : near) {
                present |= player.getEntityId() == id;
            }
            if (!present) {
                it.remove();
                this.activeUntil.remove(id);
            }
        }
    }

    static EntityPlayer placer(BlockPos pos, List<EntityPlayer> near) {
        double cx = pos.getX() + 0.5;
        double cy = pos.getY() + 0.5;
        double cz = pos.getZ() + 0.5;
        EntityPlayer best = null;
        double bestDistance = 4.5 * 4.5;
        for (EntityPlayer player : near) {
            double feet = player.serverPosY / 32.0;
            if (feet < pos.getY() + 0.5 || feet > pos.getY() + 2.5) {
                continue;
            }
            double dx = player.serverPosX / 32.0 - cx;
            double dy = feet + player.getEyeHeight() - cy;
            double dz = player.serverPosZ / 32.0 - cz;
            double distance = dx * dx + dy * dy + dz * dz;
            if (distance < bestDistance) {
                bestDistance = distance;
                best = player;
            }
        }
        if (best != null && mc != null && mc.thePlayer != null) {
            double dx = mc.thePlayer.posX - cx;
            double dy = mc.thePlayer.posY + mc.thePlayer.getEyeHeight() - cy;
            double dz = mc.thePlayer.posZ - cz;
            if (dx * dx + dy * dy + dz * dz < bestDistance) {
                return null;
            }
        }
        return best;
    }

    static String row(int tick, String src, String id, float yaw, float pitch, double x, double y, double z,
                      boolean ground, float forward, float strafe, boolean jump, boolean sneak, boolean sprint,
                      boolean use, int place, int ping, int assist) {
        return String.format(Locale.ROOT, "%d,%s,%s,%.4f,%.4f,%.4f,%.4f,%.4f,%d,%s,%s,%d,%d,%d,%d,%d,%d,%d",
                tick, src, id, yaw, pitch, x, y, z, ground ? 1 : 0, Float.isNaN(forward) ? "" : key(forward),
                Float.isNaN(strafe) ? "" : key(strafe), jump ? 1 : 0, sneak ? 1 : 0, sprint ? 1 : 0, use ? 1 : 0,
                place, ping, assist);
    }

    private static String key(float input) {
        return input > 0.0F ? "1" : input < 0.0F ? "-1" : "0";
    }

    private void add(String line, boolean self) {
        this.pending.add(line);
        this.bytes += line.length() + 1;
        if (self) {
            this.selfRows++;
        } else {
            this.otherRows++;
        }
    }

    private void flush() {
        if (this.file == null || this.pending.isEmpty()) {
            return;
        }
        AsyncLog.append(this.file, new ArrayList<String>(this.pending));
        this.pending.clear();
    }

    private static void say(String message) {
        ChatUtil.sendFormatted("&7[&bTellyRecorder&7] &7" + message);
    }
}
