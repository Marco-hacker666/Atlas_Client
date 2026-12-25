package atlas.module.modules;

import atlas.sim.PlayerSim;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import org.junit.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class StillBridgeTest {
    static final class Blocks implements PlayerSim.World, StillBridge.Cells {
        final Set<String> cells = new HashSet<String>();

        void put(int x, int y, int z) {
            this.cells.add(x + "," + y + "," + z);
        }

        @Override
        public int at(int x, int y, int z) {
            return this.cells.contains(x + "," + y + "," + z) ? CUBE : FREE;
        }

        @Override
        public List<AxisAlignedBB> boxes(AxisAlignedBB area) {
            List<AxisAlignedBB> boxes = new ArrayList<AxisAlignedBB>();
            for (int x = MathHelper.floor_double(area.minX) - 1; x <= MathHelper.floor_double(area.maxX); x++) {
                for (int y = MathHelper.floor_double(area.minY) - 1; y <= MathHelper.floor_double(area.maxY); y++) {
                    for (int z = MathHelper.floor_double(area.minZ) - 1; z <= MathHelper.floor_double(area.maxZ); z++) {
                        AxisAlignedBB box = new AxisAlignedBB(x, y, z, x + 1, y + 1, z + 1);
                        if (at(x, y, z) == CUBE && box.intersectsWith(area)) {
                            boxes.add(box);
                        }
                    }
                }
            }
            return boxes;
        }

        @Override
        public float slipperiness(int x, int y, int z) {
            return 0.6F;
        }

        @Override
        public boolean solid(int x, int y, int z) {
            return at(x, y, z) == CUBE;
        }
    }

    static final class Walk {
        final Blocks world = new Blocks();
        final PlayerSim player = new PlayerSim();
        final StillBridge bridge;
        final Random random;
        final StillBridge.Input in = new StillBridge.Input();
        float yaw;
        float pitch = 5.0F;
        double grid = 0.15;
        float camera;
        int placed;
        int jumps;
        int stops;
        int ticks;
        int lost;
        int snaps;

        String note = "";

        int lookMoves;
        double lookMoved;
        boolean wasSettled;
        int sinceJump;
        final List<Integer> gaps = new ArrayList<Integer>();

        double shove;
        boolean fell;
        long worst;
        long total;

        Walk(float camera, long seed) {
            this.camera = camera;
            this.yaw = camera;
            this.random = new Random(seed);
            this.bridge = new StillBridge(new Random(seed * 31 + 7));
            for (int x = -3; x <= 3; x++) {
                for (int z = -3; z <= 3; z++) {
                    this.world.put(x, 63, z);
                }
            }
            double px = 0.5 + this.random.nextDouble() * 2.0 - 1.0;
            double pz = 0.5 + this.random.nextDouble() * 2.0 - 1.0;
            this.player.box = new AxisAlignedBB(px - 0.3, 64.0, pz - 0.3, px + 0.3, 65.8, pz + 0.3);
            this.player.motionY = -0.0784000015258789;
            this.player.onGround = true;
            this.in.grid = (float) this.grid;
            this.in.layer = 63;
        }

        void tick() {
            this.in.player = this.player.copy();
            this.in.world = this.world;
            this.in.cells = this.world;
            this.in.moveYaw = this.camera;
            this.in.sentYaw = this.yaw;
            this.in.sentPitch = this.pitch;
            if (this.player.onGround) {
                this.in.layer = MathHelper.floor_double(this.player.y() - 0.01);
            }
            long from = System.nanoTime();
            StillBridge.Plan plan = this.bridge.tick(this.in);
            long took = System.nanoTime() - from;
            this.total += took;
            if (this.ticks > 200) {
                this.worst = Math.max(this.worst, took);
            }

            float beforeYaw = this.yaw;
            float beforePitch = this.pitch;
            this.yaw = turn(this.yaw, plan.yaw, plan.maxTurn, this.grid);
            this.pitch = turn(this.pitch, plan.pitch, plan.maxTurn, this.grid);
            if (this.wasSettled && (beforeYaw != this.yaw || beforePitch != this.pitch)) {
                this.lookMoves++;
                this.lookMoved += Math.abs(this.yaw - beforeYaw) + Math.abs(this.pitch - beforePitch);
            }
            this.wasSettled = plan.settled;

            this.note = "walk " + plan.walkLasts + " act in " + plan.actIn + (plan.snap ? " SNAP" : "");
            if (plan.snap) {
                this.snaps++;
            }
            if (plan.settled || plan.snap) {
                int[] hit = StillBridge.hit(this.world, this.player.x(), this.player.y() + 1.62, this.player.z(), this.yaw,
                        this.pitch, 4.5);
                if (hit != null && StillBridge.wanted(hit, this.player.box, this.in.layer, this.in.buildUp, this.world)) {
                    int[] cell = StillBridge.cell(hit);
                    this.world.put(cell[0], cell[1], cell[2]);
                    this.placed++;
                    this.sinceJump++;
                }
            }
            if (plan.lost) {
                this.lost++;
            }
            PlayerSim.Input keys = new PlayerSim.Input();
            keys.yaw = this.yaw;
            float[] turned = atlas.util.MoveUtil.turnInput(plan.way, this.yaw, 1.0F, 0.0F);
            keys.forward = turned[0];
            keys.strafe = turned[1];
            if (plan.act == StillBridge.Act.LET_GO) {
                keys = keys.released();
                this.stops++;
                if (plan.actIn == 0) {
                    this.gaps.add(this.sinceJump);
                    this.sinceJump = 0;
                }
            } else if (plan.act == StillBridge.Act.JUMP) {
                keys.jump = true;
                this.jumps++;
                this.gaps.add(this.sinceJump);
                this.sinceJump = 0;
            }
            if (this.shove > 0.0) {
                this.player.motionX += this.random.nextGaussian() * this.shove;
                this.player.motionZ += this.random.nextGaussian() * this.shove;
            }
            this.player.tick(this.world, keys);
            this.ticks++;
            if (this.player.y() < 62.9 && !this.in.buildUp || this.player.y() < 60.0) {
                this.fell = true;
            }
        }

        static float turn(float from, float to, float most, double grid) {
            float by = MathHelper.clamp_float(MathHelper.wrapAngleTo180_float(to - from), -most, most);
            return from + (float) (Math.round(by / grid) * grid);
        }

        void run(int blocks) {
            while (!this.fell && this.placed < blocks && this.ticks < blocks * 12 + 200) {
                tick();
            }
        }

        @Override
        public String toString() {
            double sum = 0;
            for (int gap : this.gaps) {
                sum += gap;
            }
            return String.format("camera %.0f placed %d ticks %d fell %s jumps %d (every %.1f) stops %d lost %d snaps %d look moved %d times %.1f deg"
                            + " %.2f b/s, plan %.0f us mean, %.0f worst", this.camera, this.placed, this.ticks, this.fell, this.jumps,
                    this.gaps.isEmpty() ? 0.0 : sum / this.gaps.size(), this.stops, this.lost, this.snaps, this.lookMoves, this.lookMoved,
                    this.placed * 20.0 / this.ticks, this.total / 1000.0 / this.ticks, this.worst / 1000.0);
        }
    }

    private static Walk walk(float camera, long seed) {
        return new Walk(camera, seed);
    }

    @Test
    public void straightBridgesDoNotFallAndTheLookStaysStill() {
        for (float camera : new float[]{0.0F, 90.0F, 180.0F, -90.0F, 12.0F, -70.0F}) {
            for (int seed = 0; seed < 4; seed++) {
                Walk walk = walk(camera, seed);
                walk.run(150);
                assertFalse(walk.toString(), walk.fell);
                assertEquals(walk.toString(), 150, walk.placed);
                assertTrue("a jump every eight blocks or more: " + walk, walk.jumps <= 150 / 8);
                assertTrue("never held up long: " + walk, walk.placed * 20.0 / walk.ticks > 3.8);
                assertTrue("the look: " + walk, walk.lookMoves <= 8 && walk.lookMoved < 20.0);
                assertEquals("no last-moment click is needed: " + walk, 0, walk.snaps);
            }
        }
    }

    @Test
    public void diagonalBridgesNeedNoJump() {
        for (float camera : new float[]{45.0F, 135.0F, -135.0F, -45.0F}) {
            for (int seed = 0; seed < 4; seed++) {
                Walk walk = walk(camera, seed);
                walk.run(200);
                assertFalse(walk.toString(), walk.fell);
                assertEquals(walk.toString(), 200, walk.placed);
                assertTrue(walk.toString(), walk.jumps <= 1);
                assertTrue("the look: " + walk, walk.lookMoves <= 8 && walk.lookMoved < 20.0);
            }
        }
    }

    @Test
    public void jumpsBuildUpWhenAsked() {
        for (int seed = 0; seed < 6; seed++) {
            Walk walk = walk(seed * 90.0F, seed);
            walk.in.buildUp = true;
            walk.run(150);
            assertFalse(walk.toString(), walk.fell);
            assertEquals(walk.toString(), 150, walk.placed);
            assertTrue("went up with the jumps: " + walk.player.y() + " " + walk, walk.player.y() >= 63.0 + walk.jumps * 0.8);
        }
    }

    @Test
    public void otherMiceAndSpeedEffectsDoNotFall() {
        for (double grid : new double[]{0.02, 0.61}) {
            Walk walk = walk(0.0F, 3);
            walk.grid = grid;
            walk.in.grid = (float) grid;
            walk.run(150);
            assertFalse(walk.toString(), walk.fell);
            assertEquals(walk.toString(), 150, walk.placed);
        }
        for (double speed : new double[]{0.085, 0.12, 0.14}) {
            for (float camera : new float[]{0.0F, -90.0F, 45.0F}) {
                Walk walk = walk(camera, 5);
                walk.player.walkSpeed = (double) (float) speed;
                walk.run(120);
                assertFalse(walk.toString(), walk.fell);
                assertEquals(walk.toString(), 120, walk.placed);
            }
        }
    }

    @Test
    public void turnsDoNotFall() {
        int seed = 0;
        for (float turn : new float[]{45.0F, -45.0F, 90.0F, -90.0F, 180.0F, 30.0F}) {
            for (int blocks = 20; blocks < 30; blocks++) {
                Walk walk = walk(0.0F, seed++);
                walk.run(blocks);
                walk.camera = turn;
                walk.run(blocks + 40);
                assertFalse("turn " + turn + " after " + blocks + ": " + walk, walk.fell);
            }
        }
    }

    @Test
    public void stopsAtTheEdgeWithoutBlocks() {
        for (int seed = 0; seed < 8; seed++) {
            Walk walk = walk(seed * 45.0F, seed);
            walk.in.blocks = 0;
            for (int i = 0; i < 200; i++) {
                walk.tick();
            }
            assertFalse(walk.toString(), walk.fell);
            assertEquals(0, walk.placed);
            assertTrue(walk.player.onGround);
        }
    }

    @Test
    public void walksOverAFloorAsAnybody() {
        Walk walk = walk(0.0F, 1);
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 80; z++) {
                walk.world.put(x, 63, z);
            }
        }
        for (int i = 0; i < 200; i++) {
            walk.tick();
        }
        assertEquals(walk.toString(), 0, walk.placed + walk.jumps + walk.stops);
    }

    @Test
    public void aTowerHoldsItsLook() {
        for (double grid : new double[]{0.15, 0.61}) {
            for (int seed = 0; seed < 20; seed++) {
                Random r = new Random(seed);
                Blocks world = new Blocks();
                world.put(0, 63, 0);
                PlayerSim player = new PlayerSim();
                double px = seed == 0 ? 0.5 : r.nextDouble();
                double pz = seed == 0 ? 0.5 : r.nextDouble();
                player.box = new AxisAlignedBB(px - 0.3, 64.0, pz - 0.3, px + 0.3, 65.8, pz + 0.3);
                player.onGround = true;
                player.motionY = -0.0784000015258789;
                StillBridge bridge = new StillBridge(r);
                float yaw = seed == 0 ? 0.0F : r.nextFloat() * 360.0F - 180.0F;
                float pitch = 10.0F;
                int layer = 63;
                int placed = 0;
                int looks = 0;
                for (int tick = 0; tick < 200; tick++) {
                    StillBridge.Input in = new StillBridge.Input();
                    in.player = player.copy();
                    in.world = world;
                    in.cells = world;
                    in.sentYaw = yaw;
                    in.sentPitch = pitch;
                    in.grid = (float) grid;
                    in.buildUp = true;
                    layer = player.onGround ? MathHelper.floor_double(player.y() - 0.01) : layer;
                    in.layer = layer;
                    StillBridge.Plan plan = bridge.tower(in);
                    assertTrue(plan.tower);
                    float wasYaw = yaw;
                    float wasPitch = pitch;
                    yaw = Walk.turn(yaw, plan.yaw, plan.maxTurn, grid);
                    pitch = Walk.turn(pitch, plan.pitch, plan.maxTurn, grid);
                    looks += yaw != wasYaw || pitch != wasPitch ? 1 : 0;
                    if (plan.settled) {
                        float past = yaw - Math.round(yaw / 45.0F) * 45.0F;
                        assertTrue("off the grid: " + yaw, Math.abs(past) > 0.1F);
                        int[] hit = StillBridge.hit(world, player.x(), player.y() + 1.62, player.z(), yaw, pitch, 4.5);
                        if (hit != null && StillBridge.wanted(hit, player.box, layer, true, world)) {
                            int[] cell = StillBridge.cell(hit);
                            world.put(cell[0], cell[1], cell[2]);
                            placed++;
                        }
                    }
                    PlayerSim.Input keys = new PlayerSim.Input();
                    keys.jump = true;
                    player.tick(world, keys);
                }
                assertTrue("a block a jump: " + placed + " from " + px + " " + pz, placed >= 14);
                assertTrue("one turn to the look: " + looks, looks <= 6);
            }
        }
    }

    @Test
    public void thePitchFollowsTheStride() {
        assertEquals(74.1F, StillBridge.basePitch(0.1F, false), 0.15F);
        assertEquals(75.8F, StillBridge.basePitch(0.1F, true), 0.15F);
        assertTrue("longer steps, a flatter look", StillBridge.basePitch(0.14F, false) < 72.5F);
    }

    @Test
    public void onlyWantedBlocks() {
        Blocks world = new Blocks();
        world.put(0, 63, 0);
        AxisAlignedBB player = new AxisAlignedBB(0.8, 64.0, 0.2, 1.4, 65.8, 0.8);
        assertTrue(StillBridge.wanted(new int[]{0, 63, 0, StillBridge.EAST}, player, 63, false, world));
        assertFalse("on top", StillBridge.wanted(new int[]{0, 63, 0, StillBridge.UP}, player, 63, true, world));
        AxisAlignedBB high = player.offset(0.0, 1.1, 0.0);
        assertTrue(StillBridge.wanted(new int[]{0, 63, 0, StillBridge.UP}, high, 63, true, world));
        assertFalse(StillBridge.wanted(new int[]{0, 63, 0, StillBridge.UP}, high, 63, false, world));
        assertFalse("another layer", StillBridge.wanted(new int[]{0, 63, 0, StillBridge.EAST}, player, 64, false, world));
        assertFalse("already sunk into it", StillBridge.wanted(new int[]{0, 63, 0, StillBridge.EAST},
                player.offset(0.0, -0.08, 0.0), 63, false, world));
    }
}
