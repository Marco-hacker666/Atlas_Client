package atlas.module.modules;

import atlas.management.RotationHelper;
import atlas.mixin.IAccessorPlayerControllerMP;

import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemFireball;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;

import java.util.List;

/** One key: throws fireballs behind the player while the pushes are kept back, then flies on them one after the other. */
public final class FireballChain {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final int PRIORITY = 4;

    public enum Stage {
        OFF,
        LOAD,
        FLY,
        LAND
    }

    /** What the store has to offer. Times in milliseconds. */
    public interface Store {
        int pushes();

        /** milliseconds since anything at all came from the server */
        long quiet();

        /** arrival, x, y, z of every kept push, oldest first */
        List<double[]> list();

        void releaseOne();

        void releaseAll();
    }

    private final Store store;
    private Stage stage = Stage.OFF;
    private int looked,
            sinceThrow,
            slotBefore = -1,
            ticks,
            rising,
            gap = 0,
            seen,
            empty,
            released,
            silentThrows;
    private float way;
    private double startY, fallen;
    public int thrown, want = 3, firstGap = 11;
    public long maxHold = 5000;
    public float pitch = 45;

    /** Milliseconds between two throws that the player asked for; 0 = as soon as the server takes the next one. */
    public long interval = 0;

    /** On: every fireball goes the way of the first one, so that turning the head while loading changes nothing. Off: each goes where the player looks at that moment. */
    public boolean keepWay = true;

    private boolean jumpWasDown;

    /** The server's own fireball cooldown. Switched on, no throw is sent before it is over; switched off, it is found out by being refused. */
    public boolean knownCooldown = true;

    private long cooldownLeft() {
        return this.knownCooldown ? atlas.management.FireballCooldown.left() : 0;
    }

    /** Until the next throw: the server's cooldown or the player's own pause, whichever is longer. */
    private long waitLeft() {
        return Math.max(
                this.cooldownLeft(), this.thrown == 0 ? 0 : this.interval - this.sinceThrow * 50L);
    }

    /** Blocks ahead that are loaded. What the server sends during the flight, new chunks too, is only read with the last push. */
    private double loadedAhead() {
        double x = -Math.sin(Math.toRadians(this.way)), z = Math.cos(Math.toRadians(this.way));
        int d = 0;
        while (d < 256 && loaded(mc.thePlayer.posX + x * (d + 8), mc.thePlayer.posZ + z * (d + 8)))
            d += 8;
        return d;
    }

    private static boolean loaded(double x, double z) {
        return !mc.theWorld
                .getChunkFromChunkCoords(
                        MathHelper.floor_double(x) >> 4, MathHelper.floor_double(z) >> 4)
                .isEmpty();
    }

    /** Servers without allow-flight kick after 80 ticks that do not go down; every push costs its climb. */
    public boolean kickSafe = true;

    /** Most fall damage to accept when landing at the same height, in health points; a plain 1.8 server adds up every fall of the flight. 0 = do not care. */
    public double mostDamage = 0;
    /** There is a bucket for the landing; only for what the display says, since water cannot be placed everywhere. */
    public boolean softLanding;

    public String why = "";
    private static final long SHORTLY_MS = 300;
    public final atlas.module.extra.TimeBank bank;

    /** Off: nothing is thrown, the pushes come from somewhere else (TNT, being hit, fireballs thrown by hand). */
    public boolean throwing = true;

    public FireballChain(Store store, atlas.module.extra.TimeBank bank) {
        this.store = store;
        this.bank = bank;
    }

    public Stage stage() {
        return this.stage;
    }

    public float way() {
        return this.way;
    }

    public void start() {
        this.stage = Stage.LOAD;
        this.looked = this.thrown = this.ticks = this.rising = this.seen = this.empty = 0;
        this.sinceThrow = 99;
        this.gap = Math.max(this.gap, this.firstGap);
        this.released = this.silentThrows = 0;
        this.way = mc.thePlayer.rotationYaw;
        this.startY = mc.thePlayer.posY;
        this.why = "";
        this.jumpWasDown = true;
        if (atlas.management.LagGuard.capMs("Fly") <= 0)
            this.stop("pulled back just now: nothing can be kept for a moment");
        else if (this.throwing && slot() < 0) this.stop("no fireball in the hotbar");
        else if (!mc.thePlayer.onGround) this.stop("stand on the ground");
    }

    public void stop(String why) {
        this.bank.close();
        this.why = why;
        this.stage = Stage.OFF;
        this.giveBack();
        this.store.releaseAll();
    }

    private void giveBack() {
        if (this.slotBefore >= 0 && mc.thePlayer != null) {
            mc.thePlayer.inventory.currentItem = this.slotBefore;
        }
        this.slotBefore = -1;
    }

    private static int slot() {
        for (int i = 0; i < 9; i++) {
            ItemStack s = mc.thePlayer.inventory.getStackInSlot(i);
            if (s != null && s.getItem() instanceof ItemFireball) return i;
        }
        return -1;
    }

    /** ticks from the push until the player is back at the height he was pushed at, and how many of them go up */
    static int[] arc(double up) {
        double y = 0, v = up;
        int n = 0, rise = 0;
        do {
            y += v;
            if (v >= -0.03125) rise++;
            v = (v - 0.08) * 0.9800000190734863;
            n++;
        } while (y > 0 && n < 200);
        return new int[]{n, rise};
    }

    static double climb(double up) {
        double y = 0, v = up;
        while (v > 0) {
            y += v;
            v = (v - 0.08) * 0.9800000190734863;
        }
        return y;
    }

    /** Pushes that are worth keeping: they have to be used before they are too old, and the climbs must stay under the kick. */
    private int most() {
        List<double[]> have = this.store.list();
        if (have.isEmpty()) return this.want;
        int[] arc = arc(have.get(0)[2]);
        int n = this.kickSafe ? Math.min(this.want, 76 / Math.max(1, arc[1])) : this.want;
        double each = atlas.util.PushForecast.of(have.subList(0, 1), this.way).blocks;
        if (each > 1) n = Math.min(n, 1 + (int) (Math.max(0, this.loadedAhead() - 8 - (this.bank.most > 0 ? each : 0)) / each));
        if (this.mostDamage > 0)
            n = Math.min(n, (int) ((this.mostDamage + 3) / Math.max(0.1, climb(have.get(0)[2]))));
        return Math.max(1, n);
    }

    /** Start of every tick. */
    public void tick() {
        if (this.stage == Stage.OFF) return;
        this.ticks++;
        this.sinceThrow++;
        if (this.stage == Stage.LAND) {
            this.bank.spend();
            // no reason to wait any longer, or a chunk ahead that is among what waits
            if (this.bank.saved() < 1.0
                    || !loaded(
                            mc.thePlayer.posX + mc.thePlayer.motionX * 4,
                            mc.thePlayer.posZ + mc.thePlayer.motionZ * 4)) {
                this.store.releaseAll();
                this.bank.close();
            }
        }
        if (this.stage == Stage.LOAD) this.load();
        else if (this.stage == Stage.FLY) this.fly();
        else if (this.store.pushes() > 0 && !mc.thePlayer.onGround) {
            this.stage = Stage.FLY;
            this.ticks = 4;
        } else if (mc.thePlayer.onGround || this.ticks > 200) this.stop("landed");
    }

    private int ping() {
        net.minecraft.client.network.NetworkPlayerInfo i =
                mc.getNetHandler().getPlayerInfo(mc.thePlayer.getUniqueID());
        return i == null ? 200 : Math.max(40, Math.min(800, i.getResponseTime()));
    }

    /** Would every push still be young enough when its turn comes, if one more were loaded? Each is used one arc after the one before. */
    private boolean timeForMore(List<double[]> have) {
        if (have.isEmpty()) return true;
        long arc = arc(have.get(0)[2])[0] * 50L,
                come =
                        System.currentTimeMillis()
                                + Math.max(
                                        this.waitLeft(),
                                        Math.max(0, this.gap - this.sinceThrow) * 50L)
                                + this.ping()
                                + 200;
        for (int j = 0; j < have.size(); j++)
            if (come - (long) have.get(j)[0] + j * arc > this.maxHold - 250) return false;
        return have.size() * arc <= this.maxHold - 250;
    }

    private void load() {
        // one look at the store: the network thread may let everything go at any moment
        List<double[]> have = this.store.list();
        int now = have.size();
        if (now > this.seen) {
            this.seen = now;
            this.empty = 0;
        }
        // Some servers stop sending to whoever stops answering (Polar: "enforce latency"). The
        // blasts still happen, and their pushes come all at once as soon as we answer again: then
        // trust the throws.
        boolean silent = now > 0 && this.store.quiet() > 260;
        if (silent) this.silentThrows = Math.max(this.silentThrows, this.thrown - this.seen);
        boolean flying =
                this.thrown > this.seen && this.sinceThrow <= (silent ? 5 : this.ping() / 50 + 9);
        int count = silent ? this.thrown : now;
        if (!flying
                && (count >= this.most()
                        || now > 0 && !silent && !this.timeForMore(have)
                        || silent
                                && System.currentTimeMillis()
                                                + this.waitLeft()
                                                + 300
                                                - (long) have.get(0)[0]
                                        > this.maxHold - 250)) {
            this.go();
            return;
        }
        if (now >= this.most()) {
            this.go();
            return;
        }
        boolean jump = mc.currentScreen == null && mc.gameSettings.keyBindJump.isKeyDown(),
                pressed = jump && !this.jumpWasDown;
        this.jumpWasDown = jump;
        if (pressed && now > 0) {
            this.go();
            return;
        } // enough: fly with what is there
        if (!silent
                && this.thrown > this.seen
                && !flying) { // refused by a cooldown, or the blast did not reach us: again, a
                              // little later each time
            this.thrown = this.seen;
            if (++this.empty > 4) {
                if (now > 0) {
                    this.go();
                    return;
                }
                this.stop("no push came");
                return;
            }
            this.gap = Math.min(40, Math.max(this.gap, this.sinceThrow + 1));
        }
        if (!this.throwing) {
            if (now > 0
                    && this.store.quiet() > 0
                    && System.currentTimeMillis() - (long) have.get(now - 1)[0] > this.lastOne()) this.go();
            else if (this.ticks > 400) this.stop("no push came");
            return;
        }
        if (this.thrown == 0 || !this.keepWay) this.way = mc.thePlayer.rotationYaw;
        // nothing to do until shortly before the next throw: that time is saved for the flight
        if (now > 0 && this.waitLeft() > SHORTLY_MS && mc.thePlayer.onGround && this.bank.save()) return;
        this.look();
        if (this.looked >= 2
                && this.thrown < this.most()
                && this.sinceThrow >= this.gap
                && this.waitLeft() <= 0) this.throwOne();
    }

    /** Pushes from elsewhere: nothing new for this long means that there are no more. Fireballs thrown by hand cannot come faster than the cooldown. */
    private long lastOne() {
        return 700L + (this.knownCooldown ? atlas.management.FireballCooldown.length : 0);
    }

    /** What the flight that has just begun should reach. */
    public atlas.util.PushForecast forecast;

    private void go() {
        this.forecast = atlas.util.PushForecast.of(this.store.list(), mc.thePlayer.rotationYaw);
        this.giveBack();
        this.stage = Stage.FLY;
        this.ticks = 0;
        this.rising = 0;
        this.fallen = 0;
        this.startY = mc.thePlayer.posY;
        this.let();
    }

    private void let() {
        this.store.releaseOne();
        this.released++;
        this.ticks = 0;
    }

    private void look() {
        float yaw = this.way + 180, wanted = this.pitch + (this.ticks % 2 == 0 ? 0.4F : 0);
        boolean there =
                Math.abs(MathHelper.wrapAngleTo180_float(RotationHelper.serverYaw() - yaw)) < 2
                        && Math.abs(RotationHelper.serverPitch() - this.pitch) < 2;
        this.looked = there ? this.looked + 1 : 0;
        RotationHelper.request(
                this,
                yaw,
                wanted,
                PRIORITY,
                RotationHelper.MOVE_FIX,
                false,
                RotationHelper.NO_LIMIT);
    }

    /** Blocks only: while the world stands still the last fireball hangs in front of the crosshair, although the server has long blown it up. */
    private static MovingObjectPosition ground(float yaw, float pitch) {
        double a = Math.toRadians(yaw), b = Math.toRadians(pitch), c = Math.cos(b);
        net.minecraft.util.Vec3 eye = mc.thePlayer.getPositionEyes(1);
        return mc.theWorld.rayTraceBlocks(
                eye,
                eye.addVector(-Math.sin(a) * c * 4.5, -Math.sin(b) * 4.5, Math.cos(a) * c * 4.5),
                false,
                false,
                true);
    }

    private void throwOne() {
        MovingObjectPosition over =
                ground(RotationHelper.serverYaw(), RotationHelper.serverPitch());
        int slot = slot();
        if (slot < 0
                || over == null
                || over.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) {
            if (this.store.pushes() > 0) {
                this.go();
                return;
            }
            this.stop(slot < 0 ? "no fireball in the hotbar" : "no ground behind to throw at");
            return;
        }
        if (this.slotBefore < 0) this.slotBefore = mc.thePlayer.inventory.currentItem;
        mc.thePlayer.inventory.currentItem = slot;
        ((IAccessorPlayerControllerMP) mc.playerController).callSyncCurrentPlayItem();
        mc.playerController.onPlayerRightClick(
                mc.thePlayer,
                mc.theWorld,
                mc.thePlayer.getHeldItem(),
                over.getBlockPos(),
                over.sideHit,
                over.hitVec);
        mc.thePlayer.swingItem();
        this.thrown++;
        this.sinceThrow = 0;
    }

    private void fly() {
        this.bank.spend();
        if (mc.thePlayer.motionY < 0) this.fallen -= mc.thePlayer.motionY;
        double v = mc.thePlayer.motionY;
        if (v >= -0.03125) this.rising++;
        List<double[]> have = this.store.list();
        int left = have.size();
        if (left == 0) { // one that was thrown while nothing came is still on its way
            if (this.thrown > this.released
                    && this.ticks < this.ping() / 50 + 14
                    && !mc.thePlayer.onGround) return;
            this.stage = Stage.LAND;
            this.ticks = 0;
            return;
        }
        long now = System.currentTimeMillis(), margin = 250;
        long arcMs = arc(have.get(0)[2])[0] * 50L,
                last = (long) have.get(left - 1)[0] + this.maxHold - margin,
                next = (long) have.get(0)[0] + this.maxHold - margin;
        boolean
                land =
                        v < 0
                                && !mc.theWorld
                                        .getCollidingBoundingBoxes(
                                                mc.thePlayer,
                                                mc.thePlayer
                                                        .getEntityBoundingBox()
                                                        .addCoord(0, v, 0))
                                        .isEmpty(),
                low = land || v < 0 && mc.thePlayer.posY + v < this.startY,
                old = now >= next,
                hurry = left > 1 && now >= last - (left - 1) * arcMs && v < 0.35;
        if (!loaded(
                mc.thePlayer.posX + mc.thePlayer.motionX * 4,
                mc.thePlayer.posZ + mc.thePlayer.motionZ * 4)) {
            this.store.releaseAll();
            this.stage = Stage.LAND;
            this.ticks = 0;
            return;
        }
        if (this.ticks > 3 && (low || old || hurry)) {
            this.let();
        } else if (this.ticks > 3 && mc.thePlayer.onGround) this.let();
    }

    /** Throws by itself just now, so that keys and clicks of the player would spoil it. */
    public boolean throwsNow() {
        return this.throwing && this.loading();
    }

    public boolean loading() {
        return this.stage == Stage.LOAD;
    }

    public String status() {
        if (this.stage == Stage.FLY) return "Chain " + this.store.pushes() + " left";
        if (this.stage != Stage.LOAD) return "Chain";
        atlas.util.PushForecast there =
                atlas.util.PushForecast.of(this.store.list(), mc.thePlayer.rotationYaw);
        return "Chain "
                + this.store.pushes()
                + "/"
                + this.most()
                + String.format(" ~%.0fm -%.0f hearts", there.blocks, this.softLanding ? 0.0 : Math.ceil(there.damage / 2))
                + (this.waitLeft() > 0 ? String.format(" %.1fs", this.waitLeft() / 1000.0) : "");
    }
}
