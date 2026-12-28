package atlas.module.modules;

import atlas.Atlas;
import atlas.event.EventTarget;
import atlas.event.types.EventType;
import atlas.event.types.Priority;
import atlas.events.LoadWorldEvent;
import atlas.events.PacketEvent;
import atlas.events.TickEvent;
import atlas.module.Module;
import atlas.module.extra.HeldArrivals;
import atlas.module.extra.PacketQueue;
import atlas.property.properties.BooleanProperty;
import atlas.property.properties.IntProperty;
import atlas.property.properties.ModeProperty;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.network.play.server.S12PacketEntityVelocity;
import net.minecraft.network.play.server.S27PacketExplosion;

/**
 * Hits that arrive while the first one is still kept back all take effect in the same tick. A velocity packet replaces the motion instead of adding to it, so only the last one moves the player: one push instead of two or three.
 * Every push is taken in full and in order, as on a slow connection. The world stands still for as long as the hold lasts, which costs hits in a fair fight:
 * EDGE therefore only starts when a push would throw the player off, and ends as soon as the last push would not: because a later one points another way, or because the player has walked back meanwhile.
 */
public class KnockbackMerge extends Module {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final String NAME = "KnockbackMerge";

    private static final int EDGE = 0;
    public final ModeProperty mode = new ModeProperty("mode", EDGE, new String[]{"EDGE", "ALWAYS"});
    /** How far down there must be nothing to call it an edge. */
    public final IntProperty drop = new IntProperty("drop", 4, 2, 20, () -> this.mode.getValue() == EDGE);
    public final IntProperty maxHold = new IntProperty("max-hold", 1500, 300, 2000);
    public final IntProperty hits = new IntProperty("hits", 4, 2, 6);
    public final BooleanProperty onlyNearPlayers = new BooleanProperty("only-near-players", true);
    /** Fireballs, TNT and the like are wanted for jumps: never keep them. */
    public final IntProperty strongest = new IntProperty("strongest-push", 90, 40, 400);

    private final HeldArrivals hold = new HeldArrivals(NAME, NAME, 2500L, "the hits of the last moment count as one");
    private volatile long since;
    private volatile int kept;
    private volatile S12PacketEntityVelocity last;
    private volatile boolean fresh;
    private int merged;

    public KnockbackMerge() {
        super(NAME, false, false, "Several hits in a row push you only once.");
    }

    private boolean wanted(S12PacketEntityVelocity push) {
        double across = Math.hypot(push.getMotionX(), push.getMotionZ()) / 8000.0;
        if (across * 100.0 > this.strongest.getValue() || push.getMotionY() / 8000.0 * 100.0 > this.strongest.getValue() || push.getMotionY() <= 0) {
            return false;
        }
        Fly fly = (Fly) Atlas.moduleManager.modules.get(Fly.class);
        return fly == null || !fly.isEnabled();
    }

    /** Where this push alone would put the player, without any key pressed: is there something to land on? */
    private boolean landsWell(S12PacketEntityVelocity push) {
        double vx = push.getMotionX() / 8000.0;
        double vy = push.getMotionY() / 8000.0;
        double vz = push.getMotionZ() / 8000.0;
        double x = 0.0;
        double y = 0.0;
        double z = 0.0;
        for (int tick = 0; tick < 40; tick++) {
            x += vx;
            y += vy;
            z += vz;
            double drag = tick == 0 && mc.thePlayer.onGround ? 0.546 : 0.91;
            vx *= drag;
            vz *= drag;
            vy = (vy - 0.08) * 0.9800000190734863;
            if (vy < 0.0 && y + vy <= 0.0) {
                break;
            }
        }
        // the rest of the slide on the ground
        x += vx * 2.2;
        z += vz * 2.2;
        return this.ground(x, z) && this.ground(x * 0.6, z * 0.6);
    }

    private boolean ground(double x, double z) {
        return !mc.theWorld.getCollidingBoundingBoxes(mc.thePlayer, mc.thePlayer.getEntityBoundingBox().offset(x, 0.0, z).addCoord(0.0, -this.drop.getValue(), 0.0)).isEmpty();
    }

    private boolean near() {
        if (!this.onlyNearPlayers.getValue()) {
            return true;
        }
        for (EntityPlayer player : mc.theWorld.playerEntities) {
            if (player != mc.thePlayer && !player.isDead && mc.thePlayer.getDistanceToEntity(player) < 7.0F) {
                return true;
            }
        }
        return false;
    }

    /** Whether a packet is kept is decided under this lock, and so is the end of a hold: what comes meanwhile waits until the older ones are through. */
    private final Object lock = new Object();

    private void letGo() {
        // inside a task the game holds the lock of its tasks, which the network thread asks for second
        if (PacketQueue.insideTaskRun()) {
            this.end();
        } else {
            synchronized (this.lock) {
                this.end();
            }
        }
    }

    private void end() {
        this.hold.end();
        if (this.since != 0L) {
            this.merged = this.kept;
        }
        this.since = 0L;
        this.kept = 0;
        this.last = null;
        this.fresh = false;
    }

    /**
     * Start of every tick, before he moves. A push is kept as it comes and judged here, on the thread the world belongs
     * to; one that is let go here still works in the tick it would have worked in.
     */
    @EventTarget(Priority.HIGHEST)
    public void onTick(TickEvent event) {
        if (event.getType() != EventType.PRE || this.since == 0L) {
            return;
        }
        S12PacketEntityVelocity push = this.last;
        boolean first = this.fresh;
        this.fresh = false;
        if (mc.thePlayer == null || mc.thePlayer.getHealth() <= 0.0F || push == null) {
            this.letGo();
        } else if (first && !this.near()) {
            this.letGo();
        } else if (this.mode.getValue() == EDGE ? this.landsWell(push) : this.kept >= this.hits.getValue()) {
            this.letGo();
        } else if (System.currentTimeMillis() - this.since >= this.maxHold.getValue()) {
            this.letGo();
        }
    }

    @EventTarget(Priority.HIGHEST)
    public void onPacket(PacketEvent event) {
        if (!this.isEnabled() || event.getType() != EventType.RECEIVE || event.isCancelled() || mc.thePlayer == null || mc.theWorld == null) {
            return;
        }
        synchronized (this.lock) {
            if (event.getPacket() instanceof S08PacketPlayerPosLook || event.getPacket() instanceof S27PacketExplosion && HeldArrivals.isPush(event.getPacket())) {
                // a blast is wanted for a jump and comes at once, behind what was kept before it
                this.end();
                return;
            }
            if (event.getPacket() instanceof S12PacketEntityVelocity && ((S12PacketEntityVelocity) event.getPacket()).getEntityID() == mc.thePlayer.getEntityId()) {
                S12PacketEntityVelocity push = (S12PacketEntityVelocity) event.getPacket();
                if (!this.wanted(push)) {
                    this.end();
                    return;
                }
                if (this.since == 0L) {
                    this.since = System.currentTimeMillis();
                    this.fresh = true;
                    this.hold.begin(HeldArrivals.UNTIL_TOLD);
                }
                this.kept++;
                this.last = push;
            }
            if (this.since != 0L) {
                this.hold.offer(event);
            }
        }
    }

    @EventTarget
    public void onLoadWorld(LoadWorldEvent event) {
        this.since = 0L;
        this.kept = 0;
        this.hold.forget();
    }

    @Override
    public void onDisabled() {
        this.letGo();
    }

    @Override
    public String[] getSuffix() {
        return new String[]{this.since != 0L ? "&c" + this.kept : this.merged > 1 ? this.merged + "x" : ""};
    }
}
