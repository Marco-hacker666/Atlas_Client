package atlas.module.modules;

import atlas.sim.PlayerSim;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

final class StillBridge {
    interface Cells {
        int FREE = 0;

        int CUBE = 1;

        int OTHER = 2;

        int at(int x, int y, int z);
    }

    enum Act {
        WALK,

        JUMP,

        LET_GO,

        BACK
    }

    static final class Input {
        PlayerSim player;
        PlayerSim.World world;
        Cells cells;

        float moveYaw;

        float sentYaw;
        float sentPitch;

        float grid;
        double reach = 4.5;

        int pause;

        boolean jumpKey;

        boolean buildUp;

        int blocks = Integer.MAX_VALUE;

        int layer;

        private int budget;
    }

    static final class Plan {
        float yaw;
        float pitch;

        float maxTurn;

        boolean settled;

        boolean snap;

        boolean tower;

        float way;
        float forward;
        float strafe;
        Act act = Act.WALK;

        boolean building;

        boolean adrift;

        boolean lost;

        boolean helpless;

        int walkLasts;
        int actIn = -1;
    }

    static final double EYE = 1.62;
    private static final double HALF = 0.3;
    private static final double GROUND_DRAG = 0.546;
    private static final double COS45 = Math.cos(Math.PI / 4.0);

    static final float TURN_STEP = 41.0F;
    private static final float TURN_MORE = 6.0F;

    private static final float OFF_GRID = 0.12F;

    private static final double TOWER_POINT = 0.2;
    private static final double TOWER_EYES = 2.7;

    static final int AHEAD = 14;

    static final int AHEAD_ACT = 44;

    static final int BUDGET = 3000;

    static final int ENOUGH = 22;

    static final float[] MARGINS = {0.3F, 0.08F};

    private static final float PITCH_INSIDE = 0.2F;
    private static final float PITCH_SPREAD = 0.12F;

    private static final int TAP_REST = 8;

    private static final int STAND = 12;
    private static final int HELPLESS = 80;

    private static final int TURN_WAIT = 12;

    private static final int AIMS = 24;

    private static final float SNAP_MOST = 14.0F;

    static final double LANE = 0.72;
    static final double LANE_LOW = 0.56;
    static final double LANE_HIGH = 0.9;

    static final double OTHER_SIDE = 0.4;

    static final double DIAGONAL_LANE = 0.5;
    static final double DIAGONAL_LOW = 0.22;
    static final double DIAGONAL_HIGH = 0.78;

    static final float OFFSET_MIN = 0.2F;
    static final float OFFSET_MAX = 1.5F;

    private static final class Held implements Cloneable {
        float backYaw;

        int side = 1;
        float yaw;
        float pitch;

        float basePitch;

        float offset;

        int calm;

        Held copy() {
            try {
                return (Held) clone();
            } catch (CloneNotSupportedException e) {
                throw new AssertionError(e);
            }
        }
    }

    private final Random random;
    private Held held;

    private Held pillar;
    private double pillarX;
    private double pillarZ;

    private int plannedIn = -1;
    private boolean plannedTap;

    private int sinceTap = TAP_REST;

    private int wayTicks;
    private int turnWait;

    private int stuck;
    private int lostFor;

    private int backing;
    private int backSide = 1;

    private boolean laid;

    private int aimsAsked;

    StillBridge() {
        this(new Random());
    }

    StillBridge(Random random) {
        this.random = random;
    }

    void release() {
        this.held = null;
        this.plannedIn = -1;
        this.stuck = 0;
        this.turnWait = 0;
    }

    float backYaw() {
        return this.held == null ? 0.0F : this.held.backYaw;
    }

    Plan tick(Input in) {
        Plan plan = think(in);
        this.laid |= (plan.settled || plan.snap) && in.pause == 0 && new Run(in, plan, 0).clicks(0.0F);
        return plan;
    }

    private Plan think(Input in) {
        in.budget = BUDGET;
        if (this.held != null && this.backing > 0) {
            this.backing--;
            Plan back = stepBack(in);
            if (back != null) {
                return back;
            }
        }
        if (this.held == null) {
            start(in);
        } else if (wayChanged(in)) {
            Plan stop = turn(in);
            if (stop != null) {
                return stop;
            }
        } else {
            this.turnWait = 0;
        }
        Plan plan = keepLane(in);
        if (plan == null) {
            plan = decide(in);
        }
        if (plan.adrift && aimAgain(in, AHEAD)) {
            plan = decide(in);
        }
        if (!plan.lost) {
            this.stuck = 0;
            this.lostFor = 0;
            this.aimsAsked = plan.adrift ? this.aimsAsked : 0;
            return plan;
        }

        this.stuck++;
        this.lostFor++;
        plan.helpless = this.lostFor > HELPLESS;
        if (this.stuck > STAND && in.player.onGround) {
            this.stuck = 0;
            this.backing = 3 + this.random.nextInt(3);
            this.backSide = -this.backSide;
        }
        boolean ground = in.player.onGround;
        boolean over = ground && (plan.act != Act.LET_GO || in.player.speed() > 0.05);
        if (over) {
            Plan now = clickNow(in);
            if (now != null) {
                return now;
            }
        }
        if ((!ground || over || this.stuck >= 4) && aimAgain(in, plan.walkLasts)) {
            this.stuck = 0;
            this.aimsAsked = 0;
            return decide(in);
        }
        if (!ground && plan.walkLasts <= 3) {
            Plan now = clickNow(in);
            if (now != null) {
                return now;
            }
        }
        return plan;
    }

    private Plan stepBack(Input in) {
        Plan plan = decided(in);
        boolean diagonal = diagonal(this.held.backYaw);
        plan.way = this.held.backYaw + (diagonal ? this.backSide * 45.0F : 0.0F);
        plan.act = Act.BACK;
        plan.building = true;
        PlayerSim.Input keys = new PlayerSim.Input();
        keys.yaw = plan.way;
        keys.forward = 1.0F;
        if (!in.player.onGround || !PlayerSim.stopsOnFloor(in.player, in.world, keys, 0.02, 0.5)) {
            this.backing = 0;
            return null;
        }
        return plan;
    }

    private Plan decided(Input in) {
        Plan plan = look(in, this.held);
        plan.way = this.held.backYaw + 180.0F;
        plan.forward = -1.0F;
        plan.strafe = diagonal(this.held.backYaw) ? 0.0F : -this.held.side;
        return plan;
    }

    private Plan look(Input in, Held held) {
        Plan plan = new Plan();
        float sent = counted(in.sentYaw, in.sentYaw + MathHelper.wrapAngleTo180_float(held.yaw - in.sentYaw), in.grid);
        float past = sent - Math.round(sent / 45.0F) * 45.0F;
        if (Math.abs(past) < OFF_GRID) {
            float count = Math.max(in.grid, 0.01F);
            held.yaw = sent + (float) Math.ceil((OFF_GRID - Math.abs(past)) / count) * count * (past < 0.0F ? -1.0F : 1.0F);
        }
        plan.yaw = in.sentYaw + MathHelper.wrapAngleTo180_float(held.yaw - in.sentYaw);
        plan.pitch = held.pitch;
        float away = Math.max(Math.abs(plan.yaw - in.sentYaw), Math.abs(plan.pitch - in.sentPitch));
        plan.settled = away <= in.grid * 0.75F + 0.01F;
        plan.maxTurn = plan.settled ? 180.0F : TURN_STEP + this.random.nextFloat() * TURN_MORE;
        return plan;
    }

    private static float counted(float from, float to, float grid) {
        return grid > 0.0F ? from + Math.round((to - from) / grid) * grid : to;
    }

    Plan tower(Input in) {
        release();
        double x = in.player.x();
        double z = in.player.z();
        int cellX = MathHelper.floor_double(x);
        int cellZ = MathHelper.floor_double(z);
        if (in.cells.at(cellX, in.layer, cellZ) != Cells.CUBE) {
            this.pillar = null;
            return null;
        }
        if (this.pillar == null || Math.abs(x - this.pillarX) > 0.15 || Math.abs(z - this.pillarZ) > 0.15) {
            double inX = frac(x);
            double inZ = frac(z);
            double toX = 0.5 + (inX < 0.5 ? TOWER_POINT : -TOWER_POINT) - inX;
            double toZ = 0.5 + (inZ < 0.5 ? TOWER_POINT : -TOWER_POINT) - inZ;
            this.pillar = new Held();
            this.pillar.yaw = (float) Math.toDegrees(Math.atan2(toZ, toX)) - 90.0F + 0.3F + this.random.nextFloat() * 0.4F;
            this.pillar.pitch = (float) Math.toDegrees(Math.atan2(TOWER_EYES, Math.sqrt(toX * toX + toZ * toZ)));
            this.pillarX = x;
            this.pillarZ = z;
        }
        Plan plan = look(in, this.pillar);
        plan.tower = true;
        plan.building = true;
        return plan;
    }

    private static int blind(Input in, Plan plan) {
        float away = Math.max(Math.abs(plan.yaw - in.sentYaw), Math.abs(plan.pitch - in.sentPitch));
        return Math.max(plan.settled ? 0 : Math.max(1, (int) Math.ceil(away / TURN_STEP)), in.pause);
    }

    private Plan decide(Input in) {
        Plan plan = decided(in);
        Run run = new Run(in, plan, blind(in, plan));

        Walk walk = run.walk(MARGINS[0], AHEAD);
        plan.walkLasts = walk.lasted;
        plan.building = walk.placed > 0;
        if (walk.lasted >= AHEAD) {
            this.plannedIn = -1;
            return plan;
        }
        plan.building = true;
        boolean ground = in.player.onGround;
        this.sinceTap++;
        for (int kind = 0; kind < (this.sinceTap > TAP_REST ? 2 : 1) && !in.jumpKey; kind++) {
            boolean tap = kind == 1;
            boolean kept = this.plannedIn > 0 && this.plannedTap == tap
                    && run.lasts(walk, this.plannedIn - 1, tap, MARGINS[0]) >= ENOUGH;
            int at = kept ? this.plannedIn - 1 : run.search(walk, tap);
            if (at >= 0) {
                plan.actIn = at;
                this.plannedIn = at;
                this.plannedTap = tap;
                if (at == 0) {
                    plan.act = tap ? Act.LET_GO : Act.JUMP;
                    this.sinceTap = tap ? 0 : this.sinceTap;
                }
                return plan;
            }
        }
        this.plannedIn = -1;

        Walk loose = run.walk(MARGINS[1], AHEAD);
        plan.walkLasts = loose.lasted;
        if (loose.lasted >= AHEAD) {
            return plan;
        }
        if (!ground) {
            plan.lost = true;
            return plan;
        }

        PlayerSim.Input keys = run.keys.copy();
        keys.jump = false;
        for (int at = 1; at <= Math.min(loose.lasted, loose.states.size() - 1); at++) {
            if (PlayerSim.stopsOnFloor(loose.states.get(at), loose.laid.get(at), keys.released(), 0.02, 0.5)) {
                plan.adrift = true;
                return plan;
            }
        }
        PlayerSim.World clicked = run.clicked();
        plan.lost = true;
        if (PlayerSim.stopsOnFloor(in.player, clicked, keys.released(), 0.0, 0.5)) {
            plan.act = Act.LET_GO;
        } else if (!in.jumpKey && run.lasts(loose, 0, false, 0.0F) > loose.lasted) {
            plan.act = Act.JUMP;
        }
        return plan;
    }

    static float wayOf(float moveYaw) {
        return Math.round((moveYaw + 180.0F) / 45.0F) * 45.0F;
    }

    static boolean diagonal(float yaw) {
        return Math.round(yaw) % 90 != 0;
    }

    private void start(Input in) {
        this.wayTicks = 0;
        this.turnWait = 0;
        this.plannedIn = -1;
        this.stuck = 0;
        this.lostFor = 0;
        this.backing = 0;
        this.laid = false;
        begin(in, wayOf(in.moveYaw));
    }

    private void begin(Input in, float back) {
        Held held = new Held();
        this.held = held;
        held.backYaw = MathHelper.wrapAngleTo180_float(back);
        boolean diagonal = diagonal(held.backYaw);
        if (!diagonal && lane(in.player.x(), in.player.z()) < 0.5) {
            held.side = -1;
        }
        held.basePitch = basePitch(in.player.walkSpeed, diagonal)
                + (this.random.nextFloat() * 2.0F - 1.0F) * PITCH_SPREAD;
        held.pitch = held.basePitch;
        steer(in.player.x(), in.player.z());
    }

    private Plan turn(Input in) {
        Held was = this.held;
        int planned = this.plannedIn;
        int waited = this.turnWait;
        start(in);
        if (in.player.onGround && (in.player.speed() < 0.02 || goesOn(decide(in)))) {
            return null;
        }
        this.held = was;
        this.plannedIn = planned;
        this.wayTicks = GodBridge.WAY_HOLD;
        this.turnWait = waited + 1;
        if (this.turnWait <= TURN_WAIT || !in.player.onGround) {
            return null;
        }
        Plan plan = decided(in);
        Run run = new Run(in, plan, blind(in, plan));
        if (!PlayerSim.stopsOnFloor(in.player, run.clicked(), run.keys.released(), 0.02, 0.5)) {
            return null;
        }
        plan.act = Act.LET_GO;
        plan.building = true;
        return plan;
    }

    private static boolean goesOn(Plan plan) {
        return plan.act == Act.WALK && !plan.lost && (plan.walkLasts >= AHEAD || plan.actIn > 1);
    }

    static float basePitch(double walkSpeed, boolean diagonal) {
        double stride = walkSpeed * (diagonal ? 0.98 * COS45 : 1.0) / (1.0 - GROUND_DRAG);
        double low = Math.toDegrees(Math.atan(COS45 * EYE / HALF));
        double high = Math.toDegrees(Math.atan(COS45 * (EYE + 1.0) / (HALF + stride)));
        return (float) (high >= low ? (low + high) / 2.0 : high - PITCH_INSIDE);
    }

    double lane(double x, double z) {
        double radians = Math.toRadians(this.held.backYaw);
        double cos = Math.cos(radians);
        double sin = Math.sin(radians);
        if (diagonal(this.held.backYaw)) {
            return frac(sin * -cos > 0.0 ? x - z : x + z);
        }
        double along = Math.abs(cos) > 0.5 ? this.held.side * cos * x : this.held.side * sin * z;
        return frac(along);
    }

    private double acrossSign() {
        if (!diagonal(this.held.backYaw)) {
            return this.held.side;
        }
        double back = Math.toRadians(this.held.backYaw);
        double dx = Math.cos(back);
        double dz = Math.sin(back);
        return Math.sin(back) * -Math.cos(back) > 0.0 ? dx - dz : dx + dz;
    }

    private static double frac(double value) {
        return value - Math.floor(value);
    }

    private void steer(double x, double z) {
        boolean diagonal = diagonal(this.held.backYaw);
        double off = (diagonal ? DIAGONAL_LANE : LANE) - lane(x, z);
        double toward = acrossSign();

        float hurry = diagonal || off < 0.0 ? 1.8F : 5.0F;
        float size = MathHelper.clamp_float((float) Math.abs(off) * hurry, OFFSET_MIN, OFFSET_MAX - 0.2F)
                + this.random.nextFloat() * 0.2F;
        this.held.offset = (float) Math.copySign(size, off * toward);
        this.held.yaw = this.held.backYaw + (diagonal ? 0.0F : this.held.side * 45.0F) + this.held.offset;
        this.held.calm = 0;
    }

    private Plan keepLane(Input in) {
        this.held.calm++;
        if (!in.player.onGround) {
            return null;
        }
        double lane = lane(in.player.x(), in.player.z());
        boolean diagonal = diagonal(this.held.backYaw);

        boolean cross = !diagonal && lane < (this.laid ? OTHER_SIDE : 0.5);
        if (this.held.calm < (cross && !this.laid ? 1 : cross || Math.abs(this.held.pitch - this.held.basePitch) > 0.4F ? 5 : 20)) {
            return null;
        }
        double low = diagonal ? DIAGONAL_LOW : LANE_LOW;
        double high = diagonal ? DIAGONAL_HIGH : LANE_HIGH;
        boolean pitched = Math.abs(this.held.pitch - this.held.basePitch) > 0.4F;
        if (!cross && !pitched && (lane >= low && lane <= high || (lane < low) == driftsUp())) {
            return null;
        }
        Held was = this.held;
        int planned = this.plannedIn;
        this.held = was.copy();
        if (cross) {
            this.held.side = -was.side;
        }
        this.held.pitch = was.basePitch;
        steer(in.player.x(), in.player.z());
        this.plannedIn = -1;
        Plan plan = decide(in);
        if (goesOn(plan)) {
            return plan;
        }
        this.held = was;
        this.plannedIn = planned;
        return null;
    }

    private boolean driftsUp() {
        return this.held.offset * acrossSign() > 0.0;
    }

    private boolean wayChanged(Input in) {
        float off = Math.abs(MathHelper.wrapAngleTo180_float(in.moveYaw + 180.0F - this.held.backYaw));
        if (off <= 22.5F + GodBridge.WAY_MARGIN) {
            this.wayTicks = 0;
            return false;
        }
        return ++this.wayTicks >= GodBridge.WAY_HOLD || off >= GodBridge.WAY_NOW;
    }

    private Plan clickNow(Input in) {
        if (in.pause > 0) {
            return null;
        }
        Plan plan = decided(in);
        float grid = Math.max(0.01F, in.grid);
        int most = (int) (SNAP_MOST / Math.min(0.5F, Math.max(grid, 0.25F)));
        float step = SNAP_MOST / most;
        for (int i = 0; i <= most * 2; i++) {
            float pitch = in.sentPitch + (i % 2 == 0 ? -1 : 1) * ((i + 1) / 2) * step;
            if (pitch < 55.0F || pitch > 88.0F) {
                continue;
            }
            plan.pitch = pitch;
            if (!new Run(in, plan, 0).clicks(grid * 0.6F)) {
                continue;
            }
            plan.snap = true;
            plan.building = true;
            plan.maxTurn = 180.0F;
            this.held.pitch = pitch;
            this.held.calm = 0;
            this.plannedIn = -1;
            return plan;
        }
        return null;
    }

    private boolean aimAgain(Input in, int lasts) {
        Held was = this.held;
        boolean diagonal = diagonal(was.backYaw);
        int longest = lasts + 3;
        float best = Float.NaN;

        int sides = !in.player.onGround ? 1 : diagonal ? 3 : 2;
        int first = sides == 2 && lane(in.player.x(), in.player.z()) < 0.5 ? AIMS : 0;
        for (int asked = 0; asked < AIMS * sides && in.budget > 0; asked++) {
            int at = (this.aimsAsked++ + first) % (AIMS * sides);
            boolean other = at >= AIMS;
            int i = at % AIMS + (other ? 0 : 1);
            this.held = was.copy();
            if (other && diagonal) {
                begin(in, was.backYaw + (at < 2 * AIMS ? 45.0F : -45.0F));
            } else if (other) {
                this.held.side = -was.side;
                steer(in.player.x(), in.player.z());
            }
            float pitch = (other ? this.held.basePitch : was.pitch) + (i % 2 == 0 ? -1 : 1) * ((i + 1) / 2) * 0.5F;
            this.held.pitch = pitch;
            Plan plan = decided(in);
            Run run = new Run(in, plan, Math.max(1, blind(in, plan)));
            Walk walk = run.walk(MARGINS[1], AHEAD);
            if (walk.lasted >= AHEAD || !in.jumpKey && (run.search(walk, false) >= 0 || run.search(walk, true) >= 0)) {
                return true;
            }
            if (!other && walk.lasted >= longest) {
                longest = walk.lasted + 1;
                best = pitch;
            }
        }
        this.held = was;
        if (Float.isNaN(best)) {
            return false;
        }
        was.pitch = best;
        return true;
    }

    private static final class Walk {
        final List<PlayerSim> states = new ArrayList<PlayerSim>();
        final List<Laid> laid = new ArrayList<Laid>();
        int lasted;
        int placed;
    }

    private static final class Laid implements PlayerSim.World, Cells {
        private final PlayerSim.World base;
        private final Cells cells;
        private int[] blocks = new int[24];
        private int size;

        Laid(PlayerSim.World base, Cells cells) {
            this.base = base;
            this.cells = cells;
        }

        Laid copy() {
            Laid laid = new Laid(this.base, this.cells);
            laid.blocks = this.blocks.clone();
            laid.size = this.size;
            return laid;
        }

        void add(int x, int y, int z) {
            if (this.size + 3 > this.blocks.length) {
                this.blocks = java.util.Arrays.copyOf(this.blocks, this.blocks.length * 2);
            }
            this.blocks[this.size++] = x;
            this.blocks[this.size++] = y;
            this.blocks[this.size++] = z;
        }

        private boolean has(int x, int y, int z) {
            for (int i = 0; i < this.size; i += 3) {
                if (this.blocks[i] == x && this.blocks[i + 1] == y && this.blocks[i + 2] == z) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public int at(int x, int y, int z) {
            return has(x, y, z) ? CUBE : this.cells.at(x, y, z);
        }

        @Override
        public List<AxisAlignedBB> boxes(AxisAlignedBB area) {
            List<AxisAlignedBB> boxes = this.base.boxes(area);
            List<AxisAlignedBB> with = null;
            for (int i = 0; i < this.size; i += 3) {
                int x = this.blocks[i];
                int y = this.blocks[i + 1];
                int z = this.blocks[i + 2];
                if (area.maxX > x && area.minX < x + 1 && area.maxY > y && area.minY < y + 1 && area.maxZ > z
                        && area.minZ < z + 1) {
                    if (with == null) {
                        with = new ArrayList<AxisAlignedBB>(boxes);
                    }
                    with.add(new AxisAlignedBB(x, y, z, x + 1, y + 1, z + 1));
                }
            }
            return with == null ? boxes : with;
        }

        @Override
        public float slipperiness(int x, int y, int z) {
            return has(x, y, z) ? 0.6F : this.base.slipperiness(x, y, z);
        }

        @Override
        public boolean water(AxisAlignedBB area, double[] flow) {
            return this.base.water(area, flow);
        }

        @Override
        public boolean lava(AxisAlignedBB area) {
            return this.base.lava(area);
        }

        @Override
        public boolean liquid(AxisAlignedBB area) {
            return this.base.liquid(area);
        }

        @Override
        public boolean climbable(int x, int y, int z) {
            return !has(x, y, z) && this.base.climbable(x, y, z);
        }

        @Override
        public boolean slime(int x, int y, int z) {
            return !has(x, y, z) && this.base.slime(x, y, z);
        }

        @Override
        public int touching(AxisAlignedBB area, PlayerSim.Touch kind) {
            return this.base.touching(area, kind);
        }

        @Override
        public boolean solid(int x, int y, int z) {
            return has(x, y, z) || this.base.solid(x, y, z);
        }

        @Override
        public boolean loaded(int x, int z) {
            return this.base.loaded(x, z);
        }
    }

    private static final class Run {
        final Input in;
        final float yaw;
        final float pitch;
        final int blind;
        final PlayerSim.Input keys;

        Run(Input in, Plan plan, int blind) {
            this.in = in;

            this.yaw = counted(in.sentYaw, plan.yaw, in.grid);
            this.pitch = counted(in.sentPitch, plan.pitch, in.grid);
            this.blind = blind;
            this.keys = new PlayerSim.Input();
            this.keys.yaw = this.yaw;
            this.keys.forward = plan.forward;
            this.keys.strafe = plan.strafe;
            this.keys.jump = in.jumpKey;
        }

        boolean clicks(float margin) {
            return click(this.in.player, new Laid(this.in.world, this.in.cells), margin);
        }

        PlayerSim.World clicked() {
            Laid laid = new Laid(this.in.world, this.in.cells);
            if (this.blind == 0) {
                click(this.in.player, laid, 0.0F);
            }
            return laid;
        }

        Walk walk(float margin, int ticks) {
            Walk walk = new Walk();
            PlayerSim sim = this.in.player.copy();
            Laid laid = new Laid(this.in.world, this.in.cells);
            double floor = this.in.layer + 1;
            for (int tick = 0; tick < ticks; tick++) {
                if (--this.in.budget < 0) {
                    walk.lasted = tick;
                    return walk;
                }
                walk.states.add(sim.copy());
                walk.laid.add(laid.copy());
                if (tick >= this.blind && click(sim, laid, margin)) {
                    walk.placed++;
                }
                sim.tick(laid, this.keys.copy());
                if (sim.onGround) {
                    floor = Math.max(sim.y(), floor - 1.01);
                }
                if (fallen(sim, laid, floor)) {
                    walk.lasted = tick;
                    return walk;
                }
            }
            walk.lasted = ticks;
            return walk;
        }

        private static boolean fallen(PlayerSim sim, Laid laid, double floor) {
            return sim.y() < floor - 0.01 && (sim.y() < floor - 1.05
                    || laid.boxes(sim.box.addCoord(0.0, floor - 1.05 - sim.y(), 0.0)).isEmpty());
        }

        int search(Walk walk, boolean tap) {
            for (float margin : MARGINS) {
                int best = -1;
                int longest = ENOUGH - 1;
                for (int at = Math.min(walk.lasted, walk.states.size() - 1); at >= 0; at--) {
                    if (!walk.states.get(at).onGround || tap && walk.states.get(at).speed() < 0.05) {
                        continue;
                    }
                    int lasts = lasts(walk, at, tap, margin);
                    if (lasts > longest) {
                        longest = lasts;
                        best = at;
                        if (lasts >= AHEAD_ACT) {
                            break;
                        }
                    }
                }
                if (best >= 0) {
                    return best;
                }
            }
            return -1;
        }

        int lasts(Walk walk, int at, boolean tap, float margin) {
            if (at < 0 || at >= walk.states.size() || !walk.states.get(at).onGround) {
                return -1;
            }
            PlayerSim sim = walk.states.get(at).copy();
            Laid laid = walk.laid.get(at).copy();
            double floor = sim.y();
            for (int tick = 0; tick < AHEAD_ACT; tick++) {
                if (--this.in.budget < 0) {
                    return tick;
                }
                if (at + tick >= this.blind) {
                    click(sim, laid, margin);
                }
                PlayerSim.Input keys = this.keys.copy();
                if (tick == 0) {
                    if (tap) {
                        keys = keys.released();
                    } else {
                        keys.jump = true;
                    }
                }
                sim.tick(laid, keys);
                if (sim.onGround) {
                    floor = Math.max(sim.y(), floor - 1.01);
                }
                if (fallen(sim, laid, floor)) {
                    return tick;
                }
            }
            return AHEAD_ACT;
        }

        private boolean click(PlayerSim sim, Laid laid, float margin) {
            int[] hit = hit(laid, sim.x(), sim.y() + EYE, sim.z(), this.yaw, this.pitch, this.in.reach);
            if (laid.size / 3 >= this.in.blocks || hit == null || !wanted(hit, sim.box, this.in.layer, this.in.buildUp, laid)) {
                return false;
            }
            if (margin > 0.0F) {
                for (int i = 0; i < 4; i++) {
                    float yawOff = i == 0 ? margin : i == 1 ? -margin : 0.0F;
                    float pitchOff = i == 2 ? margin : i == 3 ? -margin : 0.0F;
                    int[] near = hit(laid, sim.x(), sim.y() + EYE, sim.z(), this.yaw + yawOff, this.pitch + pitchOff,
                            this.in.reach);
                    if (near == null || near[0] != hit[0] || near[1] != hit[1] || near[2] != hit[2] || near[3] != hit[3]) {
                        return false;
                    }
                }
            }
            int[] cell = cell(hit);
            laid.add(cell[0], cell[1], cell[2]);
            return true;
        }
    }

    static final int DOWN = 0;
    static final int UP = 1;
    static final int NORTH = 2;
    static final int SOUTH = 3;
    static final int WEST = 4;
    static final int EAST = 5;

    static int[] cell(int[] hit) {
        int side = hit[3];
        return new int[]{hit[0] + (side == EAST ? 1 : side == WEST ? -1 : 0), hit[1] + (side == UP ? 1 : side == DOWN ? -1 : 0),
                hit[2] + (side == SOUTH ? 1 : side == NORTH ? -1 : 0)};
    }

    static boolean wanted(int[] hit, AxisAlignedBB player, int layer, boolean buildUp, Cells cells) {
        if (cells.at(hit[0], hit[1], hit[2]) != Cells.CUBE || hit[3] == DOWN) {
            return false;
        }
        int[] cell = cell(hit);
        if (cells.at(cell[0], cell[1], cell[2]) != Cells.FREE) {
            return false;
        }
        boolean high = buildUp && cell[1] == layer + 1 && player.minY >= (double) (layer + 2);
        if (hit[3] == UP ? !high : cell[1] != layer && !high) {
            return false;
        }
        return !(player.maxX > cell[0] && player.minX < cell[0] + 1 && player.maxY > cell[1] && player.minY < cell[1] + 1
                && player.maxZ > cell[2] && player.minZ < cell[2] + 1);
    }

    static int[] hit(Cells cells, double x, double y, double z, float yaw, float pitch, double reach) {
        float cosYaw = MathHelper.cos(-yaw * 0.017453292F - (float) Math.PI);
        float sinYaw = MathHelper.sin(-yaw * 0.017453292F - (float) Math.PI);
        float cosPitch = -MathHelper.cos(-pitch * 0.017453292F);
        double dx = (double) (sinYaw * cosPitch);
        double dy = (double) MathHelper.sin(-pitch * 0.017453292F);
        double dz = (double) (cosYaw * cosPitch);
        int cx = MathHelper.floor_double(x);
        int cy = MathHelper.floor_double(y);
        int cz = MathHelper.floor_double(z);
        double stepX = dx == 0.0 ? Double.MAX_VALUE : Math.abs(1.0 / dx);
        double stepY = dy == 0.0 ? Double.MAX_VALUE : Math.abs(1.0 / dy);
        double stepZ = dz == 0.0 ? Double.MAX_VALUE : Math.abs(1.0 / dz);
        double nextX = dx == 0.0 ? Double.MAX_VALUE : (dx > 0.0 ? cx + 1 - x : x - cx) * stepX;
        double nextY = dy == 0.0 ? Double.MAX_VALUE : (dy > 0.0 ? cy + 1 - y : y - cy) * stepY;
        double nextZ = dz == 0.0 ? Double.MAX_VALUE : (dz > 0.0 ? cz + 1 - z : z - cz) * stepZ;
        for (int i = 0; i < 32; i++) {
            double at;
            int side;
            if (nextX <= nextY && nextX <= nextZ) {
                at = nextX;
                nextX += stepX;
                cx += dx > 0.0 ? 1 : -1;
                side = dx > 0.0 ? WEST : EAST;
            } else if (nextY <= nextZ) {
                at = nextY;
                nextY += stepY;
                cy += dy > 0.0 ? 1 : -1;
                side = dy > 0.0 ? DOWN : UP;
            } else {
                at = nextZ;
                nextZ += stepZ;
                cz += dz > 0.0 ? 1 : -1;
                side = dz > 0.0 ? NORTH : SOUTH;
            }
            if (at > reach) {
                return null;
            }
            if (cells.at(cx, cy, cz) != Cells.FREE) {
                return new int[]{cx, cy, cz, side};
            }
        }
        return null;
    }
}
