package atlas.module.modules;

import atlas.Atlas;
import atlas.event.types.EventType;
import atlas.events.PacketEvent;
import atlas.module.extra.HeldArrivals;
import atlas.util.ChatUtil;
import atlas.util.KeyBindUtil;
import atlas.util.MoveUtil;
import atlas.util.PacketUtil;
import atlas.util.Ping;
import atlas.util.SilentTick;
import net.minecraft.client.Minecraft;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.network.play.server.S39PacketPlayerAbilities;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MathHelper;

import java.util.HashSet;
import java.util.Set;

final class WindowFlight {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final int STEPS_MOST = 12;

    private static final int COUNTED_MOST = 62;
    private static final double LEVEL = -0.03125;
    private static final int RISE = 10;
    private static final int TOLD = 6;
    private static final int ALOFT = 3;

    private enum Stage { OFF, WAITING, FLYING, STEPS, GLIDE, OPEN }

    private final Fly fly;
    private final HeldArrivals hold = new HeldArrivals("FlyWindow", "Fly", 26000L, "the end of the flight waits until you are there");
    private Stage stage = Stage.OFF;
    private boolean grim;
    private int ticks;
    private int left;
    private int counted;
    private int tap;
    private int since;
    private int aloft;
    private boolean lifts;
    private boolean sneaks;
    private long opened;
    private double fromX;
    private double fromZ;
    private double lastY;
    private volatile boolean flying;
    private volatile boolean ended;
    private volatile boolean pulled;
    private final Set<Long> known = new HashSet<Long>();

    WindowFlight(Fly fly) {
        this.fly = fly;
    }

    private void say(String what) {
        ChatUtil.sendFormatted(String.format("%s%s: &e%s&r", Atlas.clientName, this.fly.getName(), what));
    }

    void start(boolean grim) {
        this.grim = grim;
        this.stage = Stage.WAITING;
        this.ended = false;
        this.flying = false;
        this.pulled = false;
        if (mc.thePlayer != null && !mc.thePlayer.capabilities.allowFlying) {
            this.say((grim ? "GRIM_RESPAWN" : "INTAVE_RESPAWN") + " waits: it works when the server lets you fly and takes it back"
                    + (grim ? "" : ", or after a death"));
        }
    }

    void stop() {
        if (this.stage != Stage.OFF) {
            this.over();
            this.stage = Stage.OFF;
        }
    }

    void newWorld() {
        this.hold.forget();
        this.flying = false;
        this.ended = false;
        this.sneakUp();
        if (this.stage != Stage.OFF) {
            this.stage = Stage.WAITING;
        }
    }

    private void sneakUp() {
        if (this.sneaks) {
            this.sneaks = false;
            KeyBindUtil.updateKeyState(mc.gameSettings.keyBindSneak.getKeyCode());
        }
    }

    private void over() {
        this.sneakUp();
        this.flying = false;
        this.ended = false;
        this.hold.end();
        this.stage = Stage.WAITING;
    }

    private static boolean lent() {
        return mc.thePlayer.capabilities.allowFlying && !mc.thePlayer.capabilities.isCreativeMode && !mc.playerController.isInCreativeMode();
    }

    void tick() {
        if (this.stage == Stage.OFF) {
            return;
        }
        if (this.pulled) {
            this.pulled = false;
            if (this.stage == Stage.STEPS || this.stage == Stage.OPEN) {
                this.over();
                return;
            }
        }
        this.ticks++;
        switch (this.stage) {
            case WAITING:
                this.waiting();
                break;
            case FLYING:
                this.flyingAsGiven();
                break;
            case STEPS:
                this.stepAhead();
                break;
            case GLIDE:
                if (mc.thePlayer.onGround || this.ticks > 400) {
                    this.say(String.format("%.0f blocks", Math.hypot(mc.thePlayer.posX - this.fromX, mc.thePlayer.posZ - this.fromZ)));
                    this.stage = Stage.WAITING;
                }
                break;
            case OPEN:
                this.flyOn();
                break;
            default:
        }
    }

    private void waiting() {
        if (!lent()) {
            this.since = 0;
            this.lifts = false;
            return;
        }
        if (!this.grim && ++this.since < TOLD) {
            return;
        }
        if (!this.grim && !mc.thePlayer.capabilities.isFlying && (mc.thePlayer.onGround || ++this.aloft < ALOFT)) {
            this.aloft = mc.thePlayer.onGround ? 0 : this.aloft;
            this.lifts = true;
            return;
        }
        this.lifts = false;
        this.aloft = 0;
        if (!mc.thePlayer.capabilities.isFlying) {
            mc.thePlayer.capabilities.isFlying = true;
            mc.thePlayer.sendPlayerAbilities();
        }
        this.ticks = 0;
        this.ended = false;
        this.flying = true;
        this.stage = Stage.FLYING;
        if (this.grim) {
            this.hold.begin(HeldArrivals.UNTIL_TOLD);
        }
    }

    private void flyingAsGiven() {
        this.hold.landingIsTheEnd = this.ticks > 20;
        if (this.grim ? this.hold.pumpBeforeFlightEnds() : this.ended) {
            this.fromX = mc.thePlayer.posX;
            this.fromZ = mc.thePlayer.posZ;
            this.ticks = 0;
            if (this.grim) {
                this.left = Math.min(STEPS_MOST, 17 - (int) Math.ceil(Math.max(0, Ping.own()) / 50.0));
                this.remember();
                this.stage = Stage.STEPS;
                this.stepAhead();
            } else {
                this.opened = System.currentTimeMillis();
                this.counted = 0;
                this.tap = 0;
                this.lastY = mc.thePlayer.posY;
                this.stage = Stage.OPEN;
            }
            return;
        }
        if (!lent()) {
            this.over();
        } else if (!mc.thePlayer.capabilities.isFlying) {
            this.flying = false;
            this.stage = Stage.WAITING;
        }
    }

    private static long key(int x, int z) {
        return (long) x << 32 | z & 0xFFFFFFFFL;
    }

    private void remember() {
        this.known.clear();
        int chunkX = MathHelper.floor_double(mc.thePlayer.posX) >> 4;
        int chunkZ = MathHelper.floor_double(mc.thePlayer.posZ) >> 4;
        for (int x = chunkX - 16; x <= chunkX + 16; x++) {
            for (int z = chunkZ - 16; z <= chunkZ + 16; z++) {
                if (mc.theWorld.getChunkProvider().chunkExists(x, z) && !mc.theWorld.getChunkFromChunkCoords(x, z).isEmpty()) {
                    this.known.add(key(x, z));
                }
            }
        }
    }

    private void stepAhead() {
        double angle = Math.toRadians(MoveUtil.adjustYaw(mc.thePlayer.rotationYaw, MoveUtil.getForwardValue(), MoveUtil.getLeftValue()));
        double step = this.fly.windowStep.getValue();
        double dx = -Math.sin(angle) * step;
        double dz = Math.cos(angle) * step;
        double dy = KeyBindUtil.isKeyDown(mc.gameSettings.keyBindJump.getKeyCode()) ? 0.5
                : KeyBindUtil.isKeyDown(mc.gameSettings.keyBindSneak.getKeyCode()) ? -0.2 : 0.02;
        AxisAlignedBB box = mc.thePlayer.getEntityBoundingBox();
        boolean free = mc.theWorld.getCollidingBoundingBoxes(mc.thePlayer, box.addCoord(dx, dy, dz)).isEmpty()
                && this.known.contains(key(MathHelper.floor_double(mc.thePlayer.posX + dx) >> 4, MathHelper.floor_double(mc.thePlayer.posZ + dz) >> 4));
        if (this.left-- > 0 && free) {
            mc.thePlayer.setPosition(mc.thePlayer.posX + dx, mc.thePlayer.posY + dy, mc.thePlayer.posZ + dz);
            PacketUtil.sendPacketNoEvent(new C03PacketPlayer.C04PacketPlayerPosition(mc.thePlayer.posX, mc.thePlayer.posY, mc.thePlayer.posZ, false));
            SilentTick.ask();
            return;
        }
        mc.thePlayer.motionX = dx * 0.91;
        mc.thePlayer.motionY = (dy - 0.08) * 0.98;
        mc.thePlayer.motionZ = dz * 0.91;
        mc.thePlayer.capabilities.isFlying = false;
        this.flying = false;
        this.hold.end();
        this.ticks = 0;
        this.stage = Stage.GLIDE;
    }

    private void flyOn() {
        double left = this.fly.windowSeconds.getValue() - (System.currentTimeMillis() - this.opened) / 1000.0;
        double y = mc.thePlayer.posY;
        if (y - this.lastY >= LEVEL) {
            this.counted++;
        }
        this.lastY = y;
        boolean safe = this.fly.windowKickSafe.getValue();
        if (left <= 0.0 || safe && this.counted >= COUNTED_MOST || !mc.thePlayer.capabilities.isFlying) {
            this.over();
            return;
        }
        if (!safe) {
            return;
        }

        this.sneakUp();
        if (left * 20.0 > COUNTED_MOST - this.counted && ++this.tap % 4 == 0 && mc.currentScreen == null && !this.near()) {
            this.sneaks = true;
            KeyBindUtil.setKeyBindState(mc.gameSettings.keyBindSneak.getKeyCode(), true);
        }
    }

    private boolean near() {
        double ahead = Math.hypot(mc.thePlayer.motionX, mc.thePlayer.motionZ) < 0.01 ? 0.0 : 1.5 / Math.hypot(mc.thePlayer.motionX, mc.thePlayer.motionZ);
        for (int down = 0; down <= 5; down++) {
            if (!mc.theWorld.isAirBlock(new BlockPos(mc.thePlayer.posX, mc.thePlayer.posY - down, mc.thePlayer.posZ))
                    || !mc.theWorld.isAirBlock(new BlockPos(mc.thePlayer.posX + mc.thePlayer.motionX * ahead, mc.thePlayer.posY - down,
                    mc.thePlayer.posZ + mc.thePlayer.motionZ * ahead))) {
                return true;
            }
        }
        return false;
    }

    void input() {
        if (this.stage == Stage.WAITING && this.lifts || this.stage == Stage.FLYING && this.ticks < RISE) {
            mc.thePlayer.movementInput.jump = true;
            mc.thePlayer.movementInput.sneak = false;
        }
    }

    void packet(PacketEvent event) {
        if (event.getType() != EventType.RECEIVE || this.stage == Stage.OFF) {
            return;
        }
        if (!this.grim && this.flying && !this.hold.isOn() && event.getPacket() instanceof S39PacketPlayerAbilities
                && (!((S39PacketPlayerAbilities) event.getPacket()).isAllowFlying() || this.ticks > 20 && !((S39PacketPlayerAbilities) event.getPacket()).isFlying())) {
            this.hold.begin(HeldArrivals.UNTIL_TOLD);
            this.ended = true;
        }
        if (event.getPacket() instanceof S08PacketPlayerPosLook && (this.stage == Stage.STEPS || this.stage == Stage.OPEN)) {
            this.pulled = true;
        }
        this.hold.offer(event);
    }

    boolean isMoving() {
        return this.stage == Stage.STEPS || this.stage == Stage.OPEN || this.stage == Stage.GLIDE;
    }

    String suffix() {
        return this.stage == Stage.STEPS || this.stage == Stage.OPEN ? "&cRespawn" : this.stage == Stage.FLYING ? "Respawn ready" : "Respawn";
    }
}
