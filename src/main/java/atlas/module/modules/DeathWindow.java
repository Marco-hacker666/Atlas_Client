package atlas.module.modules;

import atlas.Atlas;
import atlas.event.types.EventType;
import atlas.events.PacketEvent;
import atlas.mixin.IAccessorC03PacketPlayer;
import atlas.util.ChatUtil;
import atlas.util.KeyBindUtil;
import atlas.util.MoveUtil;
import atlas.util.PacketUtil;
import atlas.util.SilentTick;
import net.minecraft.client.Minecraft;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C0FPacketConfirmTransaction;
import net.minecraft.network.play.server.S01PacketJoinGame;
import net.minecraft.network.play.server.S07PacketRespawn;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.network.play.server.S32PacketConfirmTransaction;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

final class DeathWindow {
    private static final Minecraft mc = Minecraft.getMinecraft();

    static final int MOST = 35;

    private static final double STEP_MOST = 9.0;
    private static final double SINK = 0.05;
    private static final double SUNK = 0.8;

    private static final double LANDING = 2.0;
    private static final int QUIET = 60;

    private final Fly fly;
    private final Queue<C0FPacketConfirmTransaction> late = new ConcurrentLinkedQueue<C0FPacketConfirmTransaction>();
    private volatile boolean on;
    private volatile boolean dead;
    private volatile boolean holding;
    private volatile long since;
    private volatile int positions;
    private int before;
    private int quiet;
    private double sunk;
    private boolean told;

    DeathWindow(Fly fly) {
        this.fly = fly;
    }

    void start() {
        this.on = true;
        this.dead = mc.thePlayer != null && mc.thePlayer.getHealth() <= 0.0F;
    }

    void stop() {
        this.on = false;
        if (this.holding) {
            this.answer();
        }
    }

    boolean isOpen() {
        return this.holding;
    }

    private double left() {
        return this.fly.windowSeconds.getValue() - (System.currentTimeMillis() - this.since) / 1000.0;
    }

    private void answer() {
        this.holding = false;
        this.before = this.positions;
        if (mc.getNetHandler() == null) {
            this.late.clear();
        }
        C0FPacketConfirmTransaction one;
        while ((one = this.late.poll()) != null) {
            PacketUtil.sendPacketNoEvent(one);
        }
        if (mc.thePlayer != null) {
            mc.thePlayer.motionX = 0.0;
            mc.thePlayer.motionY = 0.0;
            mc.thePlayer.motionZ = 0.0;
        }
        this.quiet = QUIET;
    }

    void tick() {
        if (this.quiet > 0) {
            if (this.positions > this.before) {
                this.quiet = 0;
            } else {
                this.quiet--;
                SilentTick.ask();
            }
            return;
        }
        if (this.on && !this.holding) {
            this.dead = mc.thePlayer.getHealth() <= 0.0F || mc.thePlayer.isDead;
        }
        if (!this.holding) {
            return;
        }
        double left = this.left();
        if (left <= 0.0) {
            this.answer();
            return;
        }
        if (this.positions == 0) {
            return;
        }
        if (!this.told) {
            this.told = true;
            ChatUtil.sendFormatted(String.format("%s%s: &e%.0f seconds to fly, W A S D, jump and sneak; land before they are over&r", Atlas.clientName, this.fly.getName(), left));
        }
        boolean keys = mc.currentScreen == null;
        double speed = Math.min(STEP_MOST, this.fly.windowSpeed.getValue());
        boolean moving = keys && MoveUtil.isForwardPressed();
        double angle = Math.toRadians(MoveUtil.adjustYaw(mc.thePlayer.rotationYaw, MoveUtil.getForwardValue(), MoveUtil.getLeftValue()));
        mc.thePlayer.motionX = moving ? -Math.sin(angle) * speed : 0.0;
        mc.thePlayer.motionZ = moving ? Math.cos(angle) * speed : 0.0;
        if (mc.thePlayer.onGround && !(keys && KeyBindUtil.isKeyDown(mc.gameSettings.keyBindJump.getKeyCode())) && !moving) {
            this.sunk = 0.0;
            return;
        }
        if (left < LANDING) {
            mc.thePlayer.motionY = -1.0;
        } else if (keys && KeyBindUtil.isKeyDown(mc.gameSettings.keyBindJump.getKeyCode())) {
            mc.thePlayer.motionY = 0.5;
            this.sunk = 0.0;
        } else if (keys && KeyBindUtil.isKeyDown(mc.gameSettings.keyBindSneak.getKeyCode())) {
            mc.thePlayer.motionY = -0.5;
        } else if (this.sunk >= SUNK) {
            mc.thePlayer.motionY = this.sunk;
            this.sunk = 0.0;
        } else {
            mc.thePlayer.motionY = -SINK;
            this.sunk += SINK;
        }
    }

    void input() {
        if (this.holding && this.positions > 0) {
            mc.thePlayer.movementInput.moveForward = 0.0F;
            mc.thePlayer.movementInput.moveStrafe = 0.0F;
            mc.thePlayer.movementInput.jump = false;
            mc.thePlayer.movementInput.sneak = false;
        }
    }

    void packet(PacketEvent event) {
        Packet<?> packet = event.getPacket();
        if (event.getType() == EventType.SEND) {
            if (this.holding && packet instanceof C03PacketPlayer) {
                ((IAccessorC03PacketPlayer) packet).setOnGround(true);
            }
            return;
        }
        if (packet instanceof S01PacketJoinGame) {
            this.late.clear();
            this.holding = false;
            this.dead = false;
            this.quiet = 0;
            return;
        }
        if (packet instanceof S08PacketPlayerPosLook) {
            this.positions++;
        }
        if (!this.on) {
            return;
        }
        if (packet instanceof S07PacketRespawn && this.dead && !this.holding) {
            this.dead = false;
            this.late.clear();
            this.positions = 0;
            this.sunk = 0.0;
            this.told = false;
            this.since = System.currentTimeMillis();
            this.holding = true;
        } else if (this.holding && packet instanceof S32PacketConfirmTransaction && !event.isCancelled()) {
            S32PacketConfirmTransaction confirm = (S32PacketConfirmTransaction) packet;
            if (confirm.getWindowId() == 0 && !confirm.func_148888_e()) {
                this.late.add(new C0FPacketConfirmTransaction(0, confirm.getActionNumber(), true));
                event.setCancelled(true);
            }
        }
    }

    String suffix() {
        return this.holding ? "&cRespawn " + (int) Math.max(0.0, this.left()) + "s" : "Respawn";
    }
}
