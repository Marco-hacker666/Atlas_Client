package atlas.module.modules;

import atlas.Atlas;
import atlas.event.types.EventType;
import atlas.events.PacketEvent;
import atlas.events.StrafeEvent;
import atlas.util.AsyncLog;
import atlas.util.ChatUtil;
import atlas.util.PacketUtil;
import atlas.util.Ping;
import atlas.util.ProbeBook;
import atlas.util.ProbeBook.Group;
import atlas.util.ProbeBook.Probe;
import atlas.util.ProbeBook.Result;
import atlas.util.ProbeProgress;
import atlas.util.ReplyLog;
import atlas.util.TimerControl;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.network.play.client.C16PacketClientStatus;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.network.play.server.S37PacketStatistics;
import net.minecraft.network.play.server.S40PacketDisconnect;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.Vec3;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Tries on a server with an unknown anticheat which small odd things it lets pass, one after the other with a pause between them, and
 * says so. Nothing in it does anything to other players or to the server, and nothing leaves the ground by more than a few blocks.
 */
final class HoleProbe {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final File DIR = new File("./config/Atlas/");
    private static final File PROGRESS = new File(DIR, "probe-progress.txt");
    private static final int ROOM = 8;
    private static final int PAUSE = 30;
    /** After a put-back: some servers hold him in place for three seconds then. */
    private static final int LONG_PAUSE = 100;
    private static final int LONGEST = 260;
    private static final int UNKNOWN = 500;
    /** Farther away than this he goes back to where he began, without turning round. */
    private static final double AWAY = 0.3;
    private static final double NEAR = 0.12;
    private static final double SLOWLY = 1.2;
    private static final int EDGE = 3;
    /** Water runs this far. */
    private static final int RUNS = 8;
    /** After a window was closed. */
    private static final int WAIT = 30;
    private static final int TRIES = 3;
    /** He hurts himself only from higher than this. */
    private static final float FALL = 3.0F;
    private static final String WET = "there is water where you stand: take it away or go somewhere dry, then switch it on again, it goes on from here";

    private enum Stage { OFF, READY, HOME, BUILD, GO, WATCH, TIDY, PAUSED }

    private final Fly fly;
    private final LeapBuild build = new LeapBuild(true);
    private final ProbeBook book = new ProbeBook();
    private final ReplyLog replies = new ReplyLog();
    private List<Probe> plan = new ArrayList<Probe>();
    private int at;
    private volatile Stage stage = Stage.OFF;
    private volatile Trial trial;
    private volatile boolean back;
    private volatile int ticks;
    private int still;
    private int pause = PAUSE;
    private double homeX;
    private double homeZ;
    private Result verdict;
    private boolean tired;
    private File file;
    private ProbeProgress progress;
    /** Of every server since the game was started: what is in the file may lag behind. */
    private final Map<String, ProbeProgress> seen = new HashMap<String, ProbeProgress>();
    /** Somebody hit him in the middle of it: that one says nothing. */
    private boolean hit;
    private float fell;
    private int tries;
    /** Has to clear away first, and is then done again from the start. */
    private boolean redo;
    private boolean ran;
    /** Measured before the first probe, with what the client asks for when somebody opens the statistics. */
    private volatile long askedAt;
    private static volatile int trip = -1;
    private String later;
    /** What the server said when it threw him out. */
    private volatile String reason;

    HoleProbe(Fly fly) {
        this.fly = fly;
    }

    private void say(String what) {
        ChatUtil.sendFormatted(String.format("%s%s: &e%s&r", Atlas.clientName, this.fly.getName(), what));
    }

    private void write(String line) {
        if (this.file != null) {
            AsyncLog.append(this.file, line.replaceAll("&[0-9a-fr]", ""));
        }
    }

    private void writeReplies() {
        for (String reply : this.replies.lines()) {
            this.write("    " + reply);
        }
    }

    private Probe probe() {
        return this.plan.get(this.at);
    }

    void start() {
        int set = this.fly.probeSet.getValue();
        Group group = set >= Group.values().length ? null : Group.values()[set];
        int only = group == null ? 0 : this.fly.probeOnly.getValue();
        List<Probe> wanted = ProbeBook.plan(group, only);
        this.at = 0;
        this.tries = 0;
        this.pause = PAUSE;
        this.plan = wanted;
        if (wanted.isEmpty()) {
            this.off("there is no probe with that number");
            return;
        }
        this.load();
        boolean anew = this.fly.probeAgain.getValue();
        if (anew || only > 0) {
            this.fly.probeAgain.setValue(false);
            for (String line : this.progress.again(wanted, anew)) {
                this.keep(line);
            }
        }
        this.plan = this.progress.left(wanted);
        this.book.clear();
        for (Map.Entry<Probe, Result> each : this.progress.results().entrySet()) {
            this.book.note(each.getKey(), each.getValue());
        }
        String report = this.progress.report();
        if (report == null || !new File(DIR, report).isFile()) {
            report = "probe-" + new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date()) + ".txt";
            this.keep(this.progress.report(report));
        }
        this.file = new File(DIR, report);
        if (this.plan.isEmpty()) {
            this.off("all of these are done here, probe-again starts them anew. result: &f" + this.lines() + "&e, all in config/Atlas/" + report);
            return;
        }
        trip = -1;
        this.askedAt = System.currentTimeMillis();
        PacketUtil.sendPacketNoEvent(new C16PacketClientStatus(C16PacketClientStatus.EnumState.REQUEST_STATS));
        this.settle();
        int done = wanted.size() - this.plan.size();
        this.say(String.format("%s%d probes, about %d seconds: keep your hands off", done > 0 ? "goes on with " + this.probe().key() + ", " : "", this.plan.size(), this.plan.size() * 8));
    }

    /** Here is where he begins each of them: in the middle of the block, where water runs away from him to all sides alike. */
    private void settle() {
        this.homeX = Math.floor(mc.thePlayer.posX) + 0.5;
        this.homeZ = Math.floor(mc.thePlayer.posZ) + 0.5;
        this.tired = false;
        this.next(Stage.READY);
    }

    private void load() {
        net.minecraft.client.multiplayer.ServerData server = mc.getCurrentServerData();
        String address = server == null ? String.valueOf(mc.getNetHandler().getNetworkManager().getRemoteAddress()) : server.serverIP;
        String key = ProbeProgress.key(mc.isSingleplayer() ? null : address);
        this.progress = this.seen.get(key);
        if (this.progress != null) {
            return;
        }
        this.progress = new ProbeProgress(key);
        this.seen.put(key, this.progress);
        try {
            if (PROGRESS.isFile()) {
                for (String line : Files.readAllLines(PROGRESS.toPath(), StandardCharsets.UTF_8)) {
                    this.progress.read(line);
                }
            }
        } catch (IOException e) {
            this.say("could not read what was done before, begins anew");
        }
    }

    private void keep(String line) {
        if (line != null) {
            AsyncLog.append(PROGRESS, line);
        }
    }

    private void next(Stage stage) {
        this.stage = stage;
        this.ticks = 0;
        this.still = 0;
    }

    void stop() {
        if (this.stage != Stage.OFF) {
            this.stage = Stage.OFF;
            this.endTrial();
            this.build.stop();
        }
    }

    private void endTrial() {
        TimerControl.release(this);
        Trial now = this.trial;
        this.trial = null;
        this.redo = false;
        if (now != null) {
            now.end();
        }
    }

    private void off(String why) {
        this.stop();
        if (why != null) {
            this.say(why);
        }
        this.fly.setEnabled(false);
    }

    /** Also when the connection is gone: then the one that was running is what he was thrown out for. */
    void newWorld() {
        if (this.stage != Stage.OFF) {
            Probe now = this.probe();
            boolean ran = this.stage == Stage.GO || this.stage == Stage.WATCH;
            // a game that ends takes him to another world as well: only what happens twice, or with a reason given, counts
            boolean tried = ran && (this.reason != null || this.progress.movedBefore(now));
            if (ran && !tried) {
                this.keep(this.progress.moved(now));
            }
            this.stage = Stage.OFF;
            Trial left = this.trial;
            this.trial = null;
            if (left != null) {
                left.gone();
            }
            TimerControl.release(this);
            String how = this.reason == null ? "thrown out, or taken to another world" : "thrown out: " + this.reason;
            if (tried) {
                this.book.note(now, Result.KICKED);
                this.keep(this.progress.note(now, Result.KICKED));
                this.write(now.key() + " " + now.title + ": " + how);
                this.writeReplies();
            }
            this.later = (tried ? "the last probe ended with " + now.key() + " " + now.title + ": " + how + ". " : "")
                    + "result: &f" + this.lines() + "&e. switch it on again and it goes on";
            this.write("result: " + this.lines());
        }
        this.build.newWorld();
    }

    boolean running() {
        return this.stage != Stage.OFF;
    }

    private String lines() {
        StringBuilder all = new StringBuilder();
        for (Group group : Group.values()) {
            if (this.book.tried(group)) {
                all.append(all.length() == 0 ? "" : " | ").append(this.book.line(group));
            }
        }
        return all.toString();
    }

    private void over() {
        this.stop();
        StringBuilder out = new StringBuilder();
        for (Probe each : this.plan) {
            if (this.book.of(each) == Result.SKIPPED) {
                out.append(out.length() == 0 ? "" : ", ").append(each.key()).append(' ').append(needs(each));
            }
        }
        if (out.length() > 0) {
            this.say("left out, switch it on again with what it needs: " + out);
        }
        for (Probe each : this.plan) {
            if (this.book.opening(each)) {
                this.say(String.format("&a%s %s passed", each.key(), each.title));
            }
        }
        String doubt = this.book.doubt();
        if (doubt != null) {
            this.say(doubt);
            this.write(doubt);
        }
        for (Group group : Group.values()) {
            if (this.book.tried(group)) {
                this.say("result: &f" + this.book.line(group));
                this.write("result: " + this.book.line(group));
            }
        }
        this.say("also in config/Atlas/" + this.file.getName());
        this.fly.setEnabled(false);
    }

    private void result(Result result) {
        Probe probe = this.probe();
        String detail = this.trial == null ? "" : this.trial.detail();
        this.endTrial();
        this.book.note(probe, result);
        this.keep(this.progress.note(probe, result));
        String line = String.format("%s %s: %s%s", probe.key(), probe.title, result.words, detail.isEmpty() ? "" : "&7 (" + detail + ")");
        String brief = result == Result.SKIPPED ? "" : this.replies.brief();
        this.say(line + (brief.isEmpty() || result == Result.PASSED && brief.startsWith(ReplyLog.BLOCK) ? "" : " &8" + brief));
        this.write(line);
        if (result != Result.SKIPPED || this.ran) {
            // also of one that came to nothing: they say why
            this.writeReplies();
        }
        this.ran = false;
        this.pause = result == Result.BACK ? LONG_PAUSE : PAUSE;
        this.tries = 0;
        if (++this.at >= this.plan.size()) {
            this.over();
        } else {
            this.next(Stage.READY);
        }
    }

    /** Off the thread of the game. */
    void packet(PacketEvent event) {
        this.build.packet(event);
        if (this.stage != Stage.OFF && trip < 0 && event.getType() == EventType.RECEIVE && event.getPacket() instanceof S37PacketStatistics) {
            trip = (int) (System.currentTimeMillis() - this.askedAt);
        }
        Trial now = this.trial;
        if (now == null || event.getType() != EventType.RECEIVE) {
            return;
        }
        if (event.getPacket() instanceof S40PacketDisconnect) {
            this.reason = ((S40PacketDisconnect) event.getPacket()).getReason().getUnformattedText();
        }
        if (this.stage == Stage.GO || this.stage == Stage.WATCH) {
            Replies.note(this.replies, event.getPacket(), System.currentTimeMillis());
        }
        boolean known = now.receive(event);
        if (!known && event.getPacket() instanceof S08PacketPlayerPosLook && (this.stage == Stage.GO || this.stage == Stage.WATCH) && !this.back) {
            this.back = true;
        }
    }

    /** The odd thing goes out now: what comes in after it is the answer. */
    void sent(String what) {
        this.replies.sent(what, System.currentTimeMillis());
    }

    ReplyLog replies() {
        return this.replies;
    }

    void send(PacketEvent event) {
        Trial now = this.trial;
        if (now != null && this.stage == Stage.GO && event.getType() == EventType.SEND && !event.isCancelled()) {
            now.send(event);
        }
    }

    static boolean room() {
        AxisAlignedBB box = mc.thePlayer.getEntityBoundingBox();
        double way = Math.toRadians(mc.thePlayer.rotationYaw);
        for (double far = 0.0; far <= ROOM; far += 0.5) {
            AxisAlignedBB there = box.offset(-Math.sin(way) * far, 0.0, Math.cos(way) * far);
            if (!mc.theWorld.getCollidingBoundingBoxes(mc.thePlayer, there.addCoord(0.0, 2.5, 0.0).offset(0.0, 0.01, 0.0)).isEmpty()
                    || mc.theWorld.getCollidingBoundingBoxes(mc.thePlayer, there.offset(0.0, -0.5, 0.0)).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    /** There and back, in milliseconds. */
    private static int trip() {
        return trip > 0 ? trip : Ping.own() > 0 ? Ping.own() : UNKNOWN;
    }

    /** Ticks after which an answer is there, with some more for a line that is not steady. */
    static int answer() {
        return 14 + Math.min(2000, trip() + trip() / 2) / 50;
    }

    /** Whether it is on or not: what was left to say when the connection was lost. */
    void always() {
        if (this.later != null && mc.thePlayer != null && mc.thePlayer.ticksExisted > 40) {
            this.say(this.later);
            this.later = null;
            if (this.stage == Stage.OFF && this.fly.probing()) {
                // still on from before: the next time he switches it on it has to begin again
                this.fly.setEnabled(false);
            }
        }
    }

    /** Start of a tick. */
    void tick() {
        if (this.stage == Stage.OFF) {
            return;
        }
        this.ticks++;
        if (this.stage == Stage.PAUSED) {
            boolean stands = mc.currentScreen == null && mc.thePlayer.isEntityAlive() && mc.thePlayer.onGround;
            this.still = stands ? this.still + 1 : 0;
            if (this.still >= WAIT && this.trial != null) {
                this.next(Stage.TIDY);
            } else if (this.still >= WAIT) {
                this.settle();
            }
            return;
        }
        if (mc.currentScreen != null || !mc.thePlayer.isEntityAlive()) {
            // the one that was running is done again afterwards
            if (this.trial != null && this.trial.owes()) {
                TimerControl.release(this);
                this.redo |= this.stage != Stage.TIDY;
            } else {
                this.endTrial();
            }
            this.build.stop();
            this.next(Stage.PAUSED);
            this.say("waits, and goes on with " + this.probe().key() + " when the window is closed");
            return;
        }
        this.watchForHits();
        if (this.trial != null) {
            this.trial.ahead = 0.0F;
            this.trial.jump = this.trial.sneak = this.trial.sprint = false;
        }
        switch (this.stage) {
            case READY:
                boolean rests = mc.thePlayer.onGround && Math.hypot(mc.thePlayer.motionX, mc.thePlayer.motionZ) < 0.01;
                this.still = rests ? this.still + 1 : 0;
                if (this.still >= this.pause && this.away() > AWAY && !this.tired) {
                    this.next(Stage.HOME);
                } else if (this.still >= this.pause) {
                    this.tired = false;
                    this.prepare();
                } else if (this.ticks > LONGEST) {
                    this.off("stand on flat ground");
                }
                break;
            case HOME:
                if (this.away() < NEAR || this.ticks > 80 || edge()) {
                    // once is enough, if something is in the way he goes on from where he is
                    this.tired = this.away() > AWAY;
                    this.next(Stage.READY);
                    this.still = this.pause;
                }
                break;
            case BUILD:
                this.build.tick();
                if (this.build.failed() != null) {
                    this.result(Result.SKIPPED);
                } else if (this.build.done()) {
                    this.go();
                }
                break;
            case GO:
                if (this.back) {
                    this.tidy(Result.BACK);
                } else if (this.trial.tick(this.ticks)) {
                    this.next(Stage.WATCH);
                } else if (this.ticks > LONGEST) {
                    this.tidy(Result.SKIPPED);
                }
                break;
            case WATCH:
                TimerControl.release(this);
                Result verdict = this.back ? Result.BACK : this.trial.verdict(this.ticks > answer() && mc.thePlayer.onGround);
                if (verdict != null) {
                    this.tidy(verdict);
                }
                break;
            default:
                if (this.trial.tidy(this.ticks) || this.ticks > this.trial.patience()) {
                    if (this.redo) {
                        this.endTrial();
                        this.settle();
                    } else if (this.hit && ++this.tries < TRIES) {
                        this.endTrial();
                        this.say(this.probe().key() + ": somebody hit you, once more");
                        this.next(Stage.READY);
                    } else {
                        this.result(this.hit ? Result.SKIPPED : this.verdict);
                    }
                }
        }
    }

    private void watchForHits() {
        if (this.stage == Stage.GO || this.stage == Stage.WATCH) {
            this.fell = Math.max(this.fell, mc.thePlayer.fallDistance);
            this.hit |= mc.thePlayer.hurtTime > 0 && mc.thePlayer.hurtTime == mc.thePlayer.maxHurtTime && this.fell < FALL;
        }
    }

    private static String needs(Probe probe) {
        switch (probe) {
            case WATER:
                return "(a water bucket)";
            case LADDER:
                return "(ladders)";
            case USE_FAST:
                return "(a sword or food)";
            case GHOST:
                return "(blocks and another item)";
            case ONTO_BLOCK:
            case ROOF:
                return "(blocks)";
            default:
                return probe.group == Group.BLOCKS ? "(blocks)" : "(room, and nobody near)";
        }
    }

    /** Whether there is water or lava within so many blocks of him. */
    static boolean wet(int far) {
        BlockPos feet = LeapBuild.feet();
        for (BlockPos at : BlockPos.getAllInBox(feet.add(-far, -1, -far), feet.add(far, 1, far))) {
            Material what = mc.theWorld.getBlockState(at).getBlock().getMaterial();
            if (what.isLiquid()) {
                return true;
            }
        }
        return false;
    }

    static int waterRuns() {
        return RUNS;
    }

    private void tidy(Result verdict) {
        TimerControl.release(this);
        this.verdict = verdict;
        this.next(Stage.TIDY);
    }

    private double away() {
        return Math.hypot(this.homeX - mc.thePlayer.posX, this.homeZ - mc.thePlayer.posZ);
    }

    /** Nothing to stand on a few blocks from here, in any direction. */
    private static boolean edge() {
        for (EnumFacing side : EnumFacing.HORIZONTALS) {
            boolean ground = false;
            for (int down = 1; down <= 3 && !ground; down++) {
                ground = !mc.theWorld.isAirBlock(LeapBuild.feet().offset(side, EDGE).down(down));
            }
            if (!ground) {
                return true;
            }
        }
        return false;
    }

    private void prepare() {
        if (wet(1)) {
            this.off(WET);
            return;
        }
        if (edge()) {
            this.off("too close to an edge, stopped. result: &f" + this.lines());
            return;
        }
        EnumFacing ahead = EnumFacing.fromAngle(mc.thePlayer.rotationYaw);
        if (this.at == 0) {
            this.write(this.plan.size() + " probes, " + (trip > 0 ? "" : "about ") + trip() + " ms there and back. > what he does, < what the server says, ms from the start of each");
        }
        if (this.at == 0 && !room()) {
            this.off("needs flat open ground, " + ROOM + " blocks ahead and " + EDGE + " to the sides");
            return;
        }
        this.trial = Trials.of(this.probe(), this);
        if (this.trial.goes() && !room() || !this.trial.ready()) {
            this.result(Result.SKIPPED);
            return;
        }
        BlockPos feet = LeapBuild.feet();
        boolean built;
        switch (this.trial.need()) {
            case LADDER:
                built = this.build.ladder(feet, ahead);
                break;
            case ROOF:
                built = this.build.roof(feet, ahead);
                break;
            case BLOCK:
                built = this.build.block(feet, ahead.rotateY());
                break;
            default:
                this.go();
                return;
        }
        if (built) {
            this.next(Stage.BUILD);
        } else {
            this.result(Result.SKIPPED);
        }
    }

    private void go() {
        this.back = false;
        this.hit = false;
        this.fell = 0.0F;
        this.reason = null;
        this.replies.begin(System.currentTimeMillis());
        this.ran = true;
        this.next(Stage.GO);
        this.trial.begin();
    }

    void input() {
        if (this.stage == Stage.OFF) {
            return;
        }
        if (this.stage == Stage.BUILD) {
            this.build.input();
            return;
        }
        if (this.stage == Stage.PAUSED) {
            return;
        }
        mc.thePlayer.movementInput.moveStrafe = 0.0F;
        if (this.stage == Stage.HOME) {
            walk(this.homeX, this.homeZ);
            return;
        }
        Trial now = this.stage == Stage.GO || this.stage == Stage.TIDY ? this.trial : null;
        if (now != null && now.toward != null) {
            walk(now.toward.xCoord, now.toward.zCoord);
            return;
        }
        mc.thePlayer.movementInput.moveForward = now == null ? 0.0F : now.ahead;
        mc.thePlayer.movementInput.sneak = now != null && now.sneak;
        mc.thePlayer.movementInput.jump = now != null && now.jump;
    }

    /** Towards a place without turning round. */
    private static void walk(double toX, double toZ) {
        double far = Math.hypot(toX - mc.thePlayer.posX, toZ - mc.thePlayer.posZ);
        mc.thePlayer.movementInput.moveForward = 0.0F;
        mc.thePlayer.movementInput.jump = false;
        if (far < NEAR) {
            return;
        }
        double x = (toX - mc.thePlayer.posX) / far;
        double z = (toZ - mc.thePlayer.posZ) / far;
        double yaw = Math.toRadians(mc.thePlayer.rotationYaw);
        double forward = z * Math.cos(yaw) - x * Math.sin(yaw);
        double left = x * Math.cos(yaw) + z * Math.sin(yaw);
        // the last bit slowly, which only somebody who sneaks can do; against water it takes all he has
        boolean near = far < SLOWLY && !mc.thePlayer.isInWater();
        float pace = near ? 0.3F : 1.0F;
        mc.thePlayer.movementInput.moveForward = Math.abs(forward) > 0.38 ? (float) Math.signum(forward) * pace : 0.0F;
        mc.thePlayer.movementInput.moveStrafe = Math.abs(left) > 0.38 ? (float) Math.signum(left) * pace : 0.0F;
        mc.thePlayer.movementInput.sneak = near;
    }

    void step() {
        if (this.stage == Stage.GO && this.trial != null && this.trial.sprint && mc.thePlayer.getFoodStats().getFoodLevel() > 6 && !mc.thePlayer.isSprinting()) {
            mc.thePlayer.setSprinting(true);
        }
    }

    void strafe(StrafeEvent event) {
        if (this.stage == Stage.GO && this.trial != null) {
            this.trial.strafe(event, this.ticks, Math.toRadians(mc.thePlayer.rotationYaw));
        }
    }

    String suffix() {
        return this.stage == Stage.OFF ? "Probe" : "Probe " + (this.at + 1) + "/" + this.plan.size();
    }
}
