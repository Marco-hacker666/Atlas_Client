package atlas.module.modules;

import atlas.event.EventTarget;
import atlas.event.types.EventType;
import atlas.events.PacketEvent;
import atlas.events.TickEvent;
import atlas.module.Module;
import atlas.property.properties.BooleanProperty;
import atlas.property.properties.ModeProperty;
import atlas.sim.PlayerSim;
import atlas.sim.SimPlayer;
import atlas.util.Allowance;
import atlas.util.JumpHeight;
import net.minecraft.client.Minecraft;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.potion.Potion;

public class HighJump extends Module {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static volatile HighJump instance;
    private static final int INTAVE = 0;
    private static final int OMNI = 1;

    private static final double[][] MOST = {{0.53, 0.025}, {0.57, 0.0}, {0.6, 0.0}};

    private static final double FENCE = 1.503;
    private static final double TWO = 2.003;
    private static final double BESIDE = 0.05;
    private static final double SAME = 1.0E-4;
    private static final long WATCHED = 1500L;
    private static final long PAUSE = 5000L;

    public final ModeProperty mode = new ModeProperty("mode", 0, new String[]{"INTAVE", "OMNI", "POLAR_UNTESTED"});
    public final BooleanProperty onlyWalls = new BooleanProperty("only-walls", true);
    public final BooleanProperty noNotes = new BooleanProperty("no-notes", true, () -> this.mode.getValue() == INTAVE);

    private final Allowance quiet = new Allowance(2, 10000L);
    private volatile long jumped;
    private volatile long pausedUntil;

    private double rest;
    private double expected;

    public HighJump() {
        super("HighJump", false, false, "Jump onto walls of two blocks.");
        instance = this;
    }

    public static float jump(float usual) {
        HighJump jump = instance;
        return jump == null || !jump.isEnabled() || mc.thePlayer == null ? usual : jump.wanted(usual);
    }

    private float wanted(float usual) {
        this.rest = 0.0;
        if (usual > JumpHeight.ORDINARY + SAME || mc.thePlayer.isPotionActive(Potion.jump) || System.currentTimeMillis() < this.pausedUntil
                || !SimPlayer.supported(mc.thePlayer) || mc.thePlayer.isInWater() || mc.thePlayer.isInLava()) {
            return usual;
        }
        long now = System.currentTimeMillis();
        boolean intave = this.mode.getValue() == INTAVE;
        if (intave && this.noNotes.getValue() && !this.quiet.has(now)) {
            return usual;
        }
        double[] most = MOST[this.mode.getValue()];
        double[] way = this.onlyWalls.getValue() ? this.over(most) : most;
        if (way == null) {
            return usual;
        }
        this.jumped = now;
        if (intave) {
            this.quiet.take(now);
        }
        this.rest = way[1];
        this.expected = JumpHeight.after(way[0]);
        return (float) way[0];
    }

    private double[] over(double[] most) {
        SimPlayer.Snapshot now = SimPlayer.snapshot(mc.thePlayer, PlayerSim.Stage.MOVE);
        JumpHeight.Landing ordinary = JumpHeight.land(now.sim, now.world, now.input, JumpHeight.ORDINARY, 0.0, BESIDE);
        for (double[] way : new double[][]{{JumpHeight.first(FENCE), 0.0}, {JumpHeight.first(TWO), 0.0}, most}) {
            if (way[0] > most[0]) {
                continue;
            }
            JumpHeight.Landing high = JumpHeight.land(now.sim, now.world, now.input, way[0], way[1], BESIDE);
            if (JumpHeight.needed(ordinary, high) && (this.mode.getValue() != OMNI || !high.along)) {
                return way;
            }
        }
        return null;
    }

    @EventTarget
    public void onTick(TickEvent event) {
        if (event.getType() != EventType.PRE || this.rest == 0.0 || mc.thePlayer == null) {
            return;
        }
        if (this.isEnabled() && System.currentTimeMillis() >= this.pausedUntil && !mc.thePlayer.onGround && Math.abs(mc.thePlayer.motionY - this.expected) < SAME) {
            mc.thePlayer.motionY += this.rest;
        }
        this.rest = 0.0;
    }

    @EventTarget
    public void onPacket(PacketEvent event) {
        long now = System.currentTimeMillis();
        if (event.getType() == EventType.RECEIVE && event.getPacket() instanceof S08PacketPlayerPosLook && now - this.jumped < WATCHED) {
            this.pausedUntil = now + PAUSE;
        }
    }

    @Override
    public void onDisabled() {
        this.rest = 0.0;
        this.pausedUntil = 0L;
    }

    @Override
    public String[] getSuffix() {
        return new String[]{this.mode.getModeString()};
    }
}
