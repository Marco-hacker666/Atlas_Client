package atlas.module.modules;

import atlas.sim.IncomingHit;
import atlas.sim.SimTargets;
import atlas.util.DiagNotes;
import atlas.util.Ping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.MathHelper;

final class AutoBlockFirstHit {
    private static final Minecraft mc = Minecraft.getMinecraft();

    private static final double NEAR = 10.0;

    private static final float FACING = 60.0F;

    private static final double REACH = 3.0;

    private static final double STILL = 0.8;

    private static final int AHEAD = 5;

    private static final int APART = 10;

    private static final int UNKNOWN_PING = 100;

    private static final double MOVED = 4.0;

    private final BlockHit module;
    private final IncomingHit.Trail trail = new IncomingHit.Trail();
    private final IncomingHit.FirstOf first = new IncomingHit.FirstOf(APART);
    private Object world;
    private double x;
    private double z;
    private EntityPlayer from;
    private long foreseenAt;
    private int tick;

    private int attackedAt = -1000;

    AutoBlockFirstHit(BlockHit module) {
        this.module = module;
    }

    void clear() {
        this.trail.clear();
        this.first.clear();
        this.from = null;
    }

    int due() {
        this.tick++;
        this.from = null;
        if (!this.module.sFirstHit.getValue() && !this.module.sBehind.getValue()) {
            if (!this.trail.empty()) {
                this.clear();
            }
            return -1;
        }
        if (this.world != mc.theWorld || Math.hypot(mc.thePlayer.posX - this.x, mc.thePlayer.posZ - this.z) > MOVED) {
            this.clear();
            this.world = mc.theWorld;
        }
        this.x = mc.thePlayer.posX;
        this.z = mc.thePlayer.posZ;
        this.trail.add(this.x, mc.thePlayer.posY, this.z);
        if (!this.module.sFirstHit.getValue() || Ping.known() < 0) {
            return -1;
        }
        int soonest = -1;
        for (EntityPlayer player : mc.theWorld.playerEntities) {
            if (player == mc.thePlayer || mc.thePlayer.getDistanceSqToEntity(player) > NEAR * NEAR || !BlockHit.hostile(player)
                    || !facesUs(player) || !mc.thePlayer.canEntityBeSeen(player)) {
                continue;
            }
            int due = this.due(player);
            if (due >= 0 && (soonest < 0 || due < soonest)) {
                soonest = due;
                this.from = player;
            }
        }
        return soonest;
    }

    private int due(EntityPlayer player) {
        int trip = MathHelper.ceiling_double_int(Ping.known() / 50.0);
        int age = Math.max(0, SimTargets.age(player));
        return IncomingHit.due(SimTargets.forecast(player, age + trip + AHEAD), age, trip, this.trail, Math.round(theirPing(player) / 50.0F),
                this.module.sFirstReach.getValue(), AHEAD);
    }

    boolean canHit(EntityPlayer player) {
        int age = SimTargets.age(player);
        if (Ping.known() < 0 || age < 0 || age > SimTargets.STALE) {
            return BlockHit.boxDistance(player) <= this.module.sFirstReach.getValue() + STILL;
        }
        return this.due(player) >= 0;
    }

    boolean now(int due, boolean may) {
        if (!this.module.sFirstHit.getValue()
                || !this.first.now(due, this.module.sFirstEarly.getValue(), may, this.oursGoesFirst(due))) {
            return false;
        }
        this.up("in " + due + "t");
        return true;
    }

    boolean attacked() {
        this.attackedAt = this.tick;
        if (!this.module.sFirstHit.getValue() || !this.first.hit()) {
            return false;
        }
        this.up("behind ours");
        return true;
    }

    private boolean oursGoesFirst(int due) {
        int mine = this.module.sFirstMine.getValue();
        if (mine == BlockHit.MINE_OFF || this.from == null || this.tick - this.attackedAt <= APART
                || BlockHit.boxDistance(this.from) <= this.module.sFirstClose.getValue()) {
            return false;
        }
        if (mine == BlockHit.MINE_ALWAYS) {
            return true;
        }
        int age = Math.max(0, SimTargets.age(this.from));
        return IncomingHit.oursCanWin(IncomingHit.ours(SimTargets.forecast(this.from, age + AHEAD), age, this.trail, REACH, AHEAD), due);
    }

    private void up(String when) {
        this.foreseenAt = System.currentTimeMillis();
        if (this.from != null) {
            DiagNotes.note("AutoBlock", String.format("first hit foreseen from %s, %.1fm away here, sword up %s | ping %d, theirs %d",
                    this.from.getName(), BlockHit.boxDistance(this.from), when, Ping.known(), theirPing(this.from)));
        }
    }

    String last() {
        long ago = System.currentTimeMillis() - this.foreseenAt;
        return this.foreseenAt == 0L || ago > 3000L ? ", none foreseen" : ", foreseen " + ago + " ms ago";
    }

    private static boolean facesUs(EntityPlayer player) {
        float toUs = (float) Math.toDegrees(Math.atan2(player.posX - mc.thePlayer.posX, mc.thePlayer.posZ - player.posZ));
        return mc.thePlayer.getDistanceToEntity(player) < 1.0F
                || Math.abs(MathHelper.wrapAngleTo180_float(player.rotationYawHead - toUs)) <= FACING;
    }

    private static int theirPing(EntityPlayer player) {
        NetworkPlayerInfo info = mc.getNetHandler() == null ? null : mc.getNetHandler().getPlayerInfo(player.getUniqueID());
        int ping = info == null ? 0 : info.getResponseTime();
        return ping > 1 && ping < 1500 ? ping : UNKNOWN_PING;
    }
}
