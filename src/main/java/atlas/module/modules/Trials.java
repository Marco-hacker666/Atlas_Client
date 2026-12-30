package atlas.module.modules;

import atlas.events.PacketEvent;
import atlas.events.StrafeEvent;
import atlas.management.RotationHelper;
import atlas.mixin.IAccessorC03PacketPlayer;
import atlas.mixin.IAccessorPlayerControllerMP;
import atlas.module.extra.HeldArrivals;
import atlas.module.extra.LockedInventory;
import atlas.util.ItemUtil;
import atlas.util.KeyBindUtil;
import atlas.util.LostMoves;
import atlas.util.PacketUtil;
import atlas.util.ProbeBook.Probe;
import atlas.util.ProbeBook.Result;
import atlas.util.RoofExit;
import atlas.util.SilentTick;
import atlas.util.TimerControl;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.init.Items;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C00PacketKeepAlive;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C07PacketPlayerDigging;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.client.C09PacketHeldItemChange;
import net.minecraft.network.play.client.C0APacketAnimation;
import net.minecraft.network.play.client.C0BPacketEntityAction;
import net.minecraft.network.play.client.C0CPacketInput;
import net.minecraft.network.play.client.C0DPacketCloseWindow;
import net.minecraft.network.play.client.C0FPacketConfirmTransaction;
import net.minecraft.network.play.client.C13PacketPlayerAbilities;
import net.minecraft.network.play.client.C16PacketClientStatus;
import net.minecraft.network.play.client.C18PacketSpectate;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.network.play.server.S23PacketBlockChange;
import net.minecraft.network.play.server.S30PacketWindowItems;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.Vec3;

import java.util.ArrayList;
import java.util.List;

final class Trials {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final int PRIORITY = 5;
    private static final float FULL_TURN = 360.0F;
    private static final double DRAG = 0.98;

    private static final double[] RUN = {0.127, 0.197, 0.235, 0.256, 0.267, 0.273, 0.277, 0.279, 0.280};
    private static final double WALKING = 0.77;
    private static final double FAR = 1.2;
    private static final double HIGH = 0.7;
    private static final double INTO = 0.0784;
    private static final double AIR_FALL = -0.42;
    private static final double NOWHERE = -999.0;

    private Trials() {
    }

    private static final class Late {
        static final HeldArrivals LINE = new HeldArrivals("FlyProbe", "Fly", 20000L, "a probe lets nothing in for a moment");
    }

    static Trial of(Probe probe, HoleProbe run) {
        switch (probe) {
            case JUMP:
                return new Hop(run, 0);
            case SLOW_FALL:
                return new Hop(run, 1);
            case AIR_JUMP:
                return new Hop(run, 2);
            case LOW_HOP:
                return new Hop(run, 3);
            case FAST_FALL:
                return new Hop(run, 4);
            case GROUND_CLAIM:
                return new Hop(run, 5);
            case HOVER:
                return new Hop(run, 6);
            case LATE_JUMP:
                return new Hop(run, 7);
            case AIR_TURN:
                return new AirTurn(run);
            case TOO_FAST:
                return new Pace(run, 1.08, false, false, 0);
            case BACKWARDS:
                return new Pace(run, 1.0, true, false, 0);
            case SNEAK_FAST:
                return new Pace(run, WALKING, false, true, 0);
            case USE_FAST:
                return new Pace(run, WALKING, false, false, 1);
            case FAR_STEP:
                return new Step(run, FAR, false);
            case HIGH_STEP:
                return new Step(run, HIGH, true);
            case LADDER:
                return new LadderStep(run);
            case WATER:
                return new WaterStep(run);
            case ONTO_BLOCK:
                return new OntoBlock(run);
            case ROOF:
                return new FromRoof(run);
            case SAVED_TIME:
                return new Saved(run, 14, 1.5F);
            case SAVED_LONG:
                return new Saved(run, 36, 2.0F);
            case SAVED_TRIPLE:
                return new Saved(run, 36, 3.0F, 30);
            case SAVED_3:
                return new Saved(run, 60, 2.0F, 72);
            case CLOCK_FOLLOW:
                return new Clock(run, 1.5F, 30);
            case USE_LONG:
                return new Pace(run, WALKING, false, false, 1, 60);
            case USE_EAT:
                return new Pace(run, WALKING, false, false, Pace.EATS, 42);
            case USE_RUN:
                return new Pace(run, 1.0, false, false, 1);
            case HOVER_3:
                return new Hop(run, 6, 60, 0);
            case SILENT_FLOAT:
                return new Unanswered(run, new Afloat(run, false), true);
            case SILENT_PLACE:
                return new Unanswered(run, new Afloat(run, true), true);
            case QUIET_JUMP:
                return new Hop(run, 7, 1, 32);
            case QUIET_JUMPS:
                return new Hop(run, 7, 3, 12);
            case CLOCK_10:
                return new Clock(run, 1.1F, 66);
            case CLOCK_50:
                return new Clock(run, 1.5F, 30);
            case KEPT_STEPS:
                return new KeptSteps(run);
            case PUSH_TAKEN:
            case PUSH_LINE:
            case PUSH_LATE:
            case PUSH_CONFIRMS:
            case PUSH_LONG:
            case PUSH_NEVER:
            case PUSH_PLAIN:
            case PUSH_LATE_PLAIN:
                return new OwnPush(run, probe);
            case QUIET_2:
                return new Quiet(run, 40);
            case QUIET_8:
                return new Quiet(run, 160);
            case FACTS:
                return new Facts(run);
            case EXTRA_STEPS:
                return new ExtraSteps(run);
            case PLACE:
            case PLACE_NO_ARM:
            case PLACE_BLIND:
            case PLACE_TWO:
            case PLACE_AIR:
                return new Place(run, probe);
            case BREAK_EARLY:
            case BREAK_BLIND:
                return new Break(run, probe == Probe.BREAK_BLIND);
            case GHOST:
                return new Ghost(run);
            case USE_PLAIN:
            case USE_SPRINTS:
                return new Pace(run, WALKING, false, false, probe == Probe.USE_PLAIN ? 1 : Pace.SPRINTS);
            case USE_DIG:
                return new Pace(run, WALKING, false, false, Pace.DIG);
            case USE_UNANSWERED:
                return new Unanswered(run, new Pace(run, WALKING, false, false, 1));
            case CLOCK_PLAIN:
                return new Clock(run, 1.5F, 30);
            case CLOCK_UNANSWERED:
                return new Unanswered(run, new Clock(run, 1.5F, 30));
            case CLOCK_PUT_BACK:
                return new AfterPutBack(run, new Clock(run, 1.5F, 30));
            case DRIFT_UNANSWERED:
                return new Unanswered(run, new Drift(run, Probe.DRIFT));
            case JUMP_44:
                return new Idea(run, probe, 0.44);
            case JUMP_48:
                return new Idea(run, probe, 0.48);
            case JUMP_52:
                return new Idea(run, probe, 0.52);
            case JUMP_56:
                return new Idea(run, probe, 0.56);
            case JUMP_60:
                return new Idea(run, probe, 0.60);
            case FALL_1:
                return new Idea(run, probe, 0.0008);
            case FALL_3:
                return new Idea(run, probe, 0.0024);
            case FALL_10:
                return new Idea(run, probe, 0.008);
            case RUN_1:
                return new Pace(run, 1.01, false, false, 0);
            case RUN_3:
                return new Pace(run, 1.03, false, false, 0);
            case RUN_5:
                return new Pace(run, 1.05, false, false, 0);
            case CLOCK_1:
                return new Clock(run, 1.01F, 100);
            case CLOCK_3:
                return new Clock(run, 1.03F, 100);
            case CLOCK_5:
                return new Clock(run, 1.05F, 100);
            case LONG_UNANSWERED:
                return new Unanswered(run, new Hops(run));
            case FAST_UNANSWERED:
                return new Unanswered(run, new Pace(run, 1.08, false, false, 0));
            case POTION_RUN:
                return new Pace(run, 1.2, false, false, 0);
            case SMALL_UP:
            case SMALL_AHEAD:
            case WEAK_6:
            case WEAK_25:
            case POTION_JUMP:
            case LOW_ROOF:
            case PULSE:
            case NO_CHUNK:
            case CLIMB:
            case CREEP:
            case CREEP_FAST:
            case OUT_BACK:
            case REST_STEP:
            case SILENT_STEP:
            case FORGOTTEN:
                return new Idea(run, probe);
            default:
                return new Drift(run, probe);
        }
    }

    static boolean weak(Probe probe) {
        return probe.group == atlas.util.ProbeBook.Group.PUSHES && OwnPush.weak();
    }

    static void watchHealth() {
        OwnPush.see();
    }

    static void forgetHealth() {
        OwnPush.COST.forget();
    }

    private static void send(Packet<?> packet) {
        PacketUtil.sendPacketNoEvent(packet);
    }

    private static double feet() {
        return mc.thePlayer.getEntityBoundingBox().minY;
    }

    private static void hand(int slot) {
        mc.thePlayer.inventory.currentItem = slot;
        ((IAccessorPlayerControllerMP) mc.playerController).callSyncCurrentPlayItem();
    }

    private static int slot(java.util.function.Predicate<ItemStack> wanted) {
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = mc.thePlayer.inventory.getStackInSlot(slot);
            if (stack != null && stack.stackSize > 0 && wanted.test(stack)) {
                return slot;
            }
        }
        return -1;
    }

    private static int blocks() {
        return slot(stack -> ItemUtil.isBlock(stack) && stack.stackSize > 2 && ((ItemBlock) stack.getItem()).getBlock().isFullBlock());
    }

    private static final double SWAYS = 0.02;
    private static boolean sway;

    private static boolean look(Object who, Vec3 at) {
        sway = !sway;
        Vec3 way = at.addVector(sway ? SWAYS : 0.0, 0.0, 0.0).subtract(mc.thePlayer.getPositionEyes(1.0F));
        return RotationHelper.request(who, (float) -Math.toDegrees(Math.atan2(way.xCoord, way.zCoord)),
                (float) -Math.toDegrees(Math.atan2(way.yCoord, Math.hypot(way.xCoord, way.zCoord))), PRIORITY, RotationHelper.MOVE_LOOK, false,
                RotationHelper.NO_LIMIT, FULL_TURN) != null;
    }

    private static final class Idea extends Trial {
        private static final int RUN_UP = 8;
        private static final double ONCE = 0.1;
        private static final double POTION = 0.52;
        private static final double ROOF_HOP = 0.2;
        private static final double FALLS = -0.0784;
        private static final double NO_CHUNK_FALL = -0.098;
        private static final double LADDER = 0.1176;
        private static final double SMALL = 0.055;
        private static final double STEP = 0.6;
        private static final double OUT = 0.8;
        private static final int PER_TICK = 3;
        private final HoleProbe run;
        private final Probe probe;
        private final boolean runs;
        private int since;
        private int hops;
        private int inAir;
        private boolean jumped;
        private double fromX;
        private double fromY;
        private double fromZ;

        private final double amount;

        Idea(HoleProbe run, Probe probe) {
            this(run, probe, 0.0);
        }

        Idea(HoleProbe run, Probe probe, double amount) {
            this.run = run;
            this.probe = probe;
            this.amount = amount;
            this.runs = probe != Probe.CLIMB && probe != Probe.CREEP && probe != Probe.CREEP_FAST && probe != Probe.OUT_BACK
                    && probe != Probe.REST_STEP && probe != Probe.SILENT_STEP && probe != Probe.FORGOTTEN;
        }

        @Override
        boolean goes() {
            return true;
        }

        private int hopsWanted() {
            return this.probe == Probe.LOW_ROOF ? 4 : this.probe == Probe.PULSE ? 2 : 1;
        }

        private int length() {
            switch (this.probe) {
                case CLIMB:
                case OUT_BACK:
                    return 12;
                case CREEP:
                    return 30;
                case CREEP_FAST:
                    return 14;
                case FORGOTTEN:
                    return 24;
                case REST_STEP:
                case SILENT_STEP:
                    return 42;
                default:
                    return 0;
            }
        }

        @Override
        boolean tick(int t) {
            int start = this.runs ? RUN_UP : 1;
            this.ahead = this.runs ? 1.0F : 0.0F;
            this.sprint = this.runs;
            boolean ground = mc.thePlayer.onGround;
            this.inAir = ground ? 0 : this.inAir + 1;
            if (t >= start && ground && this.hops < this.hopsWanted()) {
                this.jump = true;
                this.jumped = true;
                this.hops++;
            } else if (this.jumped && !ground && mc.thePlayer.motionY < 0.0 || this.since > 0) {
                this.since++;
            }
            if (this.since == 1) {
                this.run.sent(this.probe.title);
            }
            this.fromX = mc.thePlayer.posX;
            this.fromY = feet();
            this.fromZ = mc.thePlayer.posZ;
            return this.hops >= this.hopsWanted() && ground && this.since > Math.max(1, this.length()) || t > 160;
        }

        @Override
        void strafe(StrafeEvent event, int t, double way) {
            boolean lifts = this.jumped && !mc.thePlayer.onGround && this.inAir == 0 || this.jump;
            switch (this.probe) {
                case SMALL_UP:
                    if (this.since == 3) {
                        mc.thePlayer.motionY += ONCE;
                    }
                    break;
                case SMALL_AHEAD:
                    if (this.since == 3) {
                        this.push(way, ONCE);
                    }
                    break;
                case WEAK_6:
                case WEAK_25:
                    if (this.inAir > 1) {
                        mc.thePlayer.motionY += this.probe == Probe.WEAK_6 ? 0.005 : 0.02;
                    }
                    break;
                case POTION_JUMP:
                case JUMP_44:
                case JUMP_48:
                case JUMP_52:
                case JUMP_56:
                case JUMP_60:
                    if (lifts) {
                        mc.thePlayer.motionY = this.amount > 0.0 ? this.amount : POTION;
                    }
                    break;
                case FALL_1:
                case FALL_3:
                case FALL_10:
                    if (this.inAir > 1) {
                        mc.thePlayer.motionY += this.amount;
                    }
                    break;
                case LOW_ROOF:
                    if (lifts) {
                        mc.thePlayer.motionY = ROOF_HOP;
                    } else if (this.inAir == 1) {
                        mc.thePlayer.motionY = FALLS;
                    }
                    break;
                case PULSE:
                    if (t % 5 == 0) {
                        this.push(way, 0.12);
                    }
                    break;
                case NO_CHUNK:
                    if (this.since > 0) {
                        mc.thePlayer.motionY = NO_CHUNK_FALL;
                    }
                    break;
                default:
                    this.still(event, way);
            }
        }

        private void push(double way, double by) {
            mc.thePlayer.motionX -= Math.sin(way) * by;
            mc.thePlayer.motionZ += Math.cos(way) * by;
        }

        private void still(StrafeEvent event, double way) {
            int k = this.since;
            int last = this.length();
            if (k < 1 || k > last) {
                return;
            }
            switch (this.probe) {
                case CLIMB:
                    LimitHop.go(event, way, 0.0, LADDER);
                    break;
                case CREEP:
                    LimitHop.go(event, way, SMALL, 0.0);
                    break;
                case CREEP_FAST:
                    LimitHop.go(event, way, SMALL * PER_TICK, 0.0);
                    break;
                case OUT_BACK:
                    LimitHop.go(event, way, 0.0, -SMALL);
                    break;
                default:
                    LimitHop.go(event, way, k == last ? STEP : 0.0, k == 1 ? -LostMoves.DOWN : k == last ? LostMoves.DOWN : 0.0);
            }
        }

        @Override
        void send(PacketEvent event) {
            int k = this.since;
            if (!(event.getPacket() instanceof C03PacketPlayer) || k < 1 || k > this.length()) {
                return;
            }
            double x = mc.thePlayer.posX;
            double y = feet();
            double z = mc.thePlayer.posZ;
            boolean rests = k > 1 && k < this.length();
            if (this.probe == Probe.SILENT_STEP && rests) {
                event.setCancelled(true);
            } else if (this.probe == Probe.FORGOTTEN && rests) {
                event.setCancelled(true);
                for (int i = 0; i < PER_TICK; i++) {
                    Trials.send(new C03PacketPlayer(false));
                }
            } else if (this.probe == Probe.CREEP_FAST) {
                event.setCancelled(true);
                for (int i = 1; i <= PER_TICK; i++) {
                    double part = i / (double) PER_TICK;
                    Trials.send(new C03PacketPlayer.C04PacketPlayerPosition(this.fromX + (x - this.fromX) * part, y, this.fromZ + (z - this.fromZ) * part, false));
                }
            } else if (this.probe == Probe.OUT_BACK) {
                double way = Math.toRadians(mc.thePlayer.rotationYaw);
                Trials.send(new C03PacketPlayer.C04PacketPlayerPosition(x - Math.sin(way) * OUT, this.fromY, z + Math.cos(way) * OUT, false));
            }
        }
    }

    private static final class Hop extends Trial {
        private static final int STOPS = 16;
        private final HoleProbe run;
        private final int kind;
        private final int most;
        private final int quiet;
        private final HeldArrivals hold = Late.LINE;
        private int used;
        private double up;

        Hop(HoleProbe run, int kind) {
            this(run, kind, kind == 6 ? STOPS : 1, 12);
        }

        Hop(HoleProbe run, int kind, int most, int quiet) {
            this.run = run;
            this.kind = kind;
            this.most = most;
            this.quiet = quiet;
        }

        @Override
        boolean tick(int t) {
            if (this.kind == 7 && t == 1) {
                this.hold.begin(HeldArrivals.UNTIL_TOLD);
            }
            int from = this.kind == 7 ? this.quiet : 1;
            this.jump = t == from;
            if (this.kind == 0 && t == 1) {
                this.run.sent("jumps");
            }
            if (this.kind == 6 && !mc.thePlayer.onGround && mc.thePlayer.motionY <= 0.0 && this.used < this.most) {
                if (this.used++ == 0) {
                    this.run.sent("says nothing for " + this.most + " ticks in the air");
                }
                SilentTick.ask();
            }
            boolean over = t > from + 3 && mc.thePlayer.onGround;
            if (over) {
                this.hold.end();
            }
            return over;
        }

        @Override
        void strafe(StrafeEvent event, int t, double way) {
            double falls = mc.thePlayer.motionY;
            boolean air = !mc.thePlayer.onGround;
            if (this.kind == 1) {
                this.up = !air || falls > 0.0 ? falls : this.up * DRAG - 0.05;
                if (air && falls <= 0.0 && this.used++ == 0) {
                    this.run.sent("falls with two thirds of the gravity");
                }
                mc.thePlayer.motionY = this.up;
            } else if ((this.kind == 2 || this.kind == 7) && air && this.used < this.most && falls <= AIR_FALL) {
                this.used++;
                this.run.sent("up 0.42 in the air");
                mc.thePlayer.motionY = -AIR_FALL;
            } else if (this.kind == 3 && this.used == 0 && falls > 0.3) {
                this.used = 1;
                this.run.sent("jumps with 0.25 instead of 0.42");
                mc.thePlayer.motionY = 0.25;
            } else if (this.kind == 4 && air && this.used == 0 && falls < 0.0) {
                this.used = 1;
                this.run.sent("down 0.6 at the top of the jump");
                mc.thePlayer.motionY = -0.6;
            }
        }

        @Override
        void send(PacketEvent event) {
            if (this.kind == 5 && event.getPacket() instanceof C03PacketPlayer && !mc.thePlayer.onGround) {
                if (this.used++ == 0) {
                    this.run.sent("claims ground all through the jump");
                }
                ((IAccessorC03PacketPlayer) event.getPacket()).setOnGround(true);
            }
        }

        @Override
        boolean receive(PacketEvent event) {
            this.hold.offer(event);
            return false;
        }

        @Override
        void end() {
            this.hold.end();
        }

        @Override
        void gone() {
            this.hold.forget();
        }
    }

    private static int begun = -1;

    private static void comeBack() {
        if (begun >= 0) {
            meanwhile(begun, 1, true);
        }
    }

    private static void meanwhile(int kind, int n, boolean last) {
        int hand = mc.thePlayer.inventory.currentItem;
        boolean back = n % 2 == 1;
        if (last && !back) {
            return;
        }
        begun = back ? -1 : kind;
        if (kind == Pace.SLOTS) {
            send(new C09PacketHeldItemChange(back ? hand : (hand + 1) % 9));
        } else if (kind == Pace.DIG) {
            BlockPos under = new BlockPos(mc.thePlayer.posX, feet() - 0.5, mc.thePlayer.posZ);
            send(new net.minecraft.network.play.client.C07PacketPlayerDigging(back
                    ? net.minecraft.network.play.client.C07PacketPlayerDigging.Action.ABORT_DESTROY_BLOCK
                    : net.minecraft.network.play.client.C07PacketPlayerDigging.Action.START_DESTROY_BLOCK, under, EnumFacing.UP));
        } else if (kind == Pace.SNEAKS) {
            send(new C0BPacketEntityAction(mc.thePlayer, back ? C0BPacketEntityAction.Action.STOP_SNEAKING
                    : C0BPacketEntityAction.Action.START_SNEAKING));
        } else {
            send(new C0BPacketEntityAction(mc.thePlayer, back ? C0BPacketEntityAction.Action.STOP_SPRINTING
                    : C0BPacketEntityAction.Action.START_SPRINTING));
        }
    }

    private static final class Hops extends Trial {
        private static final int TICKS = 130;
        private final HoleProbe run;

        Hops(HoleProbe run) {
            this.run = run;
        }

        @Override
        boolean tick(int t) {
            if (t == 1) {
                this.run.sent("hops for " + TICKS / 20 + " s more");
            }
            this.jump = t < TICKS - 15 && mc.thePlayer.onGround;
            return t > TICKS;
        }
    }

    private static final class Unanswered extends Trial {
        private static final int BEFORE = 30;
        private final Trial inner;
        private final java.util.Queue<Packet<?>> kept = new java.util.concurrent.ConcurrentLinkedQueue<Packet<?>>();
        private volatile boolean over;
        private final HoleProbe run;
        private final boolean forgives;
        private volatile boolean late;

        Unanswered(HoleProbe run, Trial inner) {
            this(run, inner, false);
        }

        Unanswered(HoleProbe run, Trial inner, boolean forgives) {
            this.run = run;
            this.inner = inner;
            this.forgives = forgives;
        }

        @Override
        int room() {
            return this.inner.room();
        }

        @Override
        boolean goes() {
            return this.inner.goes();
        }

        @Override
        boolean ready() {
            return this.inner.ready();
        }

        @Override
        void begin() {
            this.inner.begin();
        }

        @Override
        boolean tick(int t) {
            if (t <= BEFORE) {
                return false;
            }
            boolean done = this.inner.tick(t - BEFORE);
            this.ahead = this.inner.ahead;
            this.jump = this.inner.jump;
            this.sneak = this.inner.sneak;
            this.sprint = this.inner.sprint;
            if (done) {
                this.answer();
            }
            return done;
        }

        @Override
        void strafe(StrafeEvent event, int t, double way) {
            if (t > BEFORE) {
                this.inner.strafe(event, t - BEFORE, way);
            }
        }

        @Override
        void send(PacketEvent event) {
            if (CheckGaps.isAnswer(event.getPacket(), !this.kept.isEmpty())) {
                synchronized (this.kept) {
                    if (!this.over) {
                        event.setCancelled(true);
                        this.kept.add(event.getPacket());
                        return;
                    }
                }
            }
            this.inner.send(event);
        }

        @Override
        boolean receive(PacketEvent event) {
            boolean putBack = event.getPacket() instanceof S08PacketPlayerPosLook;
            boolean after = this.over;
            if (putBack) {
                this.late |= after;
                this.answer();
            }
            return this.inner.receive(event) || putBack && after && this.forgives;
        }

        private void answer() {
            synchronized (this.kept) {
                Packet<?> packet;
                while ((packet = this.kept.poll()) != null) {
                    Trials.send(packet);
                }
                if (!this.over) {
                    this.run.sent("answers again");
                }
                this.over = true;
            }
        }

        @Override
        Result verdict(boolean time) {
            return this.inner.verdict(time);
        }

        @Override
        String detail() {
            String more = this.inner.detail();
            return !this.late ? more : (more.isEmpty() ? "" : more + ", ") + "put back only when he answered again";
        }

        @Override
        void end() {
            this.answer();
            this.inner.end();
        }

        @Override
        void gone() {
            this.over = true;
            this.kept.clear();
            this.inner.gone();
        }
    }

    private static final class AfterPutBack extends Trial {
        private static final int PATIENCE = 60;
        private final HoleProbe run;
        private final Trial inner;
        private volatile boolean asked;
        private volatile boolean came;
        private boolean into;
        private int from;

        AfterPutBack(HoleProbe run, Trial inner) {
            this.run = run;
            this.inner = inner;
        }

        @Override
        boolean goes() {
            return true;
        }

        @Override
        boolean tick(int t) {
            this.into = t == 1;
            if (this.from == 0 && (this.came || t > PATIENCE)) {
                this.from = t;
            }
            if (this.from == 0) {
                return false;
            }
            boolean done = this.inner.tick(t - this.from + 1);
            this.ahead = this.inner.ahead;
            this.jump = this.inner.jump;
            this.sprint = this.inner.sprint;
            return done;
        }

        @Override
        void strafe(StrafeEvent event, int t, double way) {
            if (this.from > 0) {
                this.inner.strafe(event, t - this.from + 1, way);
            }
        }

        @Override
        void send(PacketEvent event) {
            if (this.into && event.getPacket() instanceof C03PacketPlayer) {
                this.into = false;
                this.asked = true;
                event.setCancelled(true);
                this.run.sent(INTO + " into the ground, so that the server puts him back");
                Trials.send(new C03PacketPlayer.C04PacketPlayerPosition(mc.thePlayer.posX, feet() - INTO, mc.thePlayer.posZ, true));
            }
        }

        @Override
        boolean receive(PacketEvent event) {
            boolean known = this.asked && event.getPacket() instanceof S08PacketPlayerPosLook;
            if (known) {
                this.asked = false;
                this.came = true;
            }
            return known;
        }

        @Override
        Result verdict(boolean time) {
            return this.came ? this.inner.verdict(time) : time ? Result.SKIPPED : null;
        }

        @Override
        String detail() {
            return this.came ? this.inner.detail() : "nobody put him back";
        }

        @Override
        void end() {
            this.inner.end();
        }

        @Override
        void gone() {
            this.inner.gone();
        }
    }

    private static final class Drift extends Trial {
        private static final int STEPS = 12;
        private static final double LEVEL = 0.4;
        private static final int BEFORE = 10;
        private final HoleProbe run;
        private final Probe probe;
        private final HeldArrivals hold = Late.LINE;
        private volatile boolean asked;
        private int from;
        private boolean into;
        private Packet<?> swapped;
        private int swaps;

        Drift(HoleProbe run, Probe probe) {
            this.run = run;
            this.probe = probe;
            this.from = probe.control ? 1 : probe == Probe.PUT_BACK ? 0 : probe == Probe.QUIET_DRIFT ? 3 * BEFORE : BEFORE;
        }

        @Override
        boolean goes() {
            return true;
        }

        @Override
        boolean tick(int t) {
            if (this.probe == Probe.PUT_BACK) {
                this.into = t == 1;
                if (t > 1 && !this.asked && this.from == 0) {
                    this.from = t;
                }
            } else if ((this.probe == Probe.LATE_DRIFT || this.probe == Probe.QUIET_DRIFT) && t == 1) {
                this.hold.begin(HeldArrivals.UNTIL_TOLD);
            }
            if (this.from == 0 || t < this.from + STEPS + 1) {
                this.odd(t);
            }
            if (t == this.from) {
                this.run.sent(STEPS + " steps of " + LEVEL + " level in the air");
            }
            boolean over = this.from > 0 && t > this.from + STEPS + 1 && mc.thePlayer.onGround;
            if (over) {
                this.close();
            }
            return over;
        }

        private void close() {
            comeBack();
            this.hold.end();
            if (this.swapped != null) {
                Trials.send(this.swapped);
                this.swapped = null;
            }
            if (this.probe == Probe.INVENTORY) {
                Trials.send(new C0DPacketCloseWindow(0));
            }
        }

        private void odd(int t) {
            Packet<?> packet = null;
            switch (this.probe) {
                case STEER:
                    packet = new C0CPacketInput(0.0F, 0.98F, false, false);
                    break;
                case FLY_CLAIM:
                    if (t == 1) {
                        C13PacketPlayerAbilities may = new C13PacketPlayerAbilities(mc.thePlayer.capabilities);
                        may.setFlying(true);
                        may.setAllowFlying(true);
                        packet = may;
                    }
                    break;
                case NOWHERE:
                    if (t % 3 == 1) {
                        packet = new C03PacketPlayer.C04PacketPlayerPosition(mc.thePlayer.posX, NOWHERE, mc.thePlayer.posZ, true);
                    }
                    break;
                case WAKE:
                    if (t % 5 == 1) {
                        packet = new C0BPacketEntityAction(mc.thePlayer, C0BPacketEntityAction.Action.STOP_SLEEPING);
                    }
                    break;
                case SPECTATE:
                    if (t % 5 == 1) {
                        packet = new C18PacketSpectate(mc.thePlayer.getUniqueID());
                    }
                    break;
                case RESPAWN:
                    if (t % 5 == 1) {
                        packet = new C16PacketClientStatus(C16PacketClientStatus.EnumState.PERFORM_RESPAWN);
                    }
                    break;
                case INVENTORY:
                    if (t == 1) {
                        packet = new C16PacketClientStatus(C16PacketClientStatus.EnumState.OPEN_INVENTORY_ACHIEVEMENT);
                    }
                    break;
                case SPRINTS:
                case DRIFT_SLOTS:
                case DRIFT_DIG:
                case DRIFT_SNEAKS:
                    meanwhile(this.probe == Probe.DRIFT_DIG ? Pace.DIG : this.probe == Probe.DRIFT_SNEAKS ? Pace.SNEAKS
                            : this.probe == Probe.SPRINTS ? Pace.SPRINTS : Pace.SLOTS, t - 1, t >= this.from + STEPS);
                    break;
                case SAME_SLOT:
                    packet = new C09PacketHeldItemChange(mc.thePlayer.inventory.currentItem);
                    break;
                case ALIVE:
                    if (t % 5 == 1) {
                        packet = new C00PacketKeepAlive(0);
                    }
                    break;
                case ANSWERS:
                    if (t % 5 == 1) {
                        packet = new C0FPacketConfirmTransaction(0, (short) (20000 + t), true);
                    }
                    break;
                default:
            }
            if (packet != null) {
                if (t == 1) {
                    this.run.sent(packet.getClass().getSimpleName());
                }
                Trials.send(packet);
            }
        }

        @Override
        void strafe(StrafeEvent event, int t, double way) {
            if (this.from > 0 && t >= this.from && t <= this.from + STEPS) {
                LimitHop.go(event, way, t == this.from + STEPS ? 0.0 : LEVEL, t == this.from ? LEVEL : 0.0);
            }
        }

        @Override
        void send(PacketEvent event) {
            Packet<?> packet = event.getPacket();
            if (this.into && packet instanceof C03PacketPlayer) {
                this.into = false;
                this.asked = true;
                event.setCancelled(true);
                this.run.sent(INTO + " into the ground, so that the server puts him back");
                Trials.send(new C03PacketPlayer.C04PacketPlayerPosition(mc.thePlayer.posX, feet() - INTO, mc.thePlayer.posZ, true));
            } else if (this.probe == Probe.ODD_ORDER && packet instanceof C0FPacketConfirmTransaction && this.swaps < 1) {
                event.setCancelled(true);
                if (this.swapped == null) {
                    this.swapped = packet;
                } else {
                    this.swaps++;
                    this.run.sent("two confirmations the wrong way round");
                    Trials.send(packet);
                    Trials.send(this.swapped);
                    this.swapped = null;
                }
            }
        }

        @Override
        boolean receive(PacketEvent event) {
            boolean known = this.asked && event.getPacket() instanceof S08PacketPlayerPosLook;
            if (known) {
                this.asked = false;
            }
            this.hold.offer(event);
            return known;
        }

        @Override
        void end() {
            this.close();
        }

        @Override
        void gone() {
            begun = -1;
            this.swapped = null;
            this.hold.forget();
        }

        @Override
        String detail() {
            return this.probe == Probe.ODD_ORDER && this.swaps == 0 ? "no two confirmations came, so nothing was swapped" : "";
        }
    }

    private static final class Pace extends Trial {
        private static final int TICKS = 16;
        static final int SLOTS = 2;
        static final int DIG = 3;
        static final int SPRINTS = 4;
        static final int SNEAKS = 5;
        static final int EATS = 6;
        private static final byte EATEN = 9;
        private volatile boolean eaten;
        private final HoleProbe run;
        private final double part;
        private final boolean backwards;
        private final boolean sneaks;
        private final int uses;
        private int slotBefore = -1;
        private volatile boolean fast;
        private volatile boolean reset;
        private final int ticks;

        Pace(HoleProbe run, double part, boolean backwards, boolean sneaks, int uses) {
            this(run, part, backwards, sneaks, uses, TICKS);
        }

        @Override
        int room() {
            return Math.max(super.room(), (int) Math.ceil(this.ticks * 0.29 * this.part) + 2);
        }

        Pace(HoleProbe run, double part, boolean backwards, boolean sneaks, int uses, int ticks) {
            this.ticks = ticks;
            this.run = run;
            this.part = part;
            this.backwards = backwards;
            this.sneaks = sneaks;
            this.uses = uses;
        }

        private static int thing() {
            int sword = slot(stack -> stack.getItem() instanceof ItemSword);
            return sword >= 0 ? sword : mc.thePlayer.getFoodStats().needFood() ? slot(stack -> stack.getItem() instanceof net.minecraft.item.ItemFood)
                    : slot(stack -> stack.getItem() == Items.potionitem || stack.getItem() == Items.milk_bucket || stack.getItem() == Items.golden_apple);
        }

        private int wanted() {
            return this.uses != EATS ? thing() : slot(stack -> stack.getItem() == Items.golden_apple || stack.getItem() == Items.potionitem
                    || stack.getItem() == Items.milk_bucket || stack.getItem() instanceof net.minecraft.item.ItemFood && mc.thePlayer.getFoodStats().needFood());
        }

        @Override
        boolean ready() {
            return this.uses == 0 || this.wanted() >= 0;
        }

        @Override
        boolean goes() {
            return true;
        }

        @Override
        void begin() {
            if (this.uses > 0) {
                this.slotBefore = mc.thePlayer.inventory.currentItem;
                hand(this.wanted());
            }
            if (this.backwards) {
                Trials.send(new C0BPacketEntityAction(mc.thePlayer, C0BPacketEntityAction.Action.START_SPRINTING));
            }
        }

        @Override
        boolean tick(int t) {
            this.sneak = this.sneaks;
            this.sprint = this.uses == 0 && !this.sneaks && !this.backwards;
            if (this.uses > 0) {
                KeyBindUtil.setKeyBindState(mc.gameSettings.keyBindUseItem.getKeyCode(), !this.eaten);
                if (t == 2) {
                    mc.playerController.sendUseItem(mc.thePlayer, mc.theWorld, mc.thePlayer.getHeldItem());
                }
            }
            if (t >= 4 && this.uses > 1 && this.uses != EATS) {
                meanwhile(this.uses, t - 4, t > 3 + this.ticks);
            }
            if (t == 4) {
                this.fast = true;
                this.run.sent(String.format(java.util.Locale.ROOT, "%.0f percent of a runner%s", this.part * 100.0, this.backwards ? ", backwards"
                        : this.sneaks ? ", sneaking" : this.uses > 0 ? ", using something" : ""));
            }
            return t > 3 + this.ticks;
        }

        @Override
        void strafe(StrafeEvent event, int t, double way) {
            int at = t - 4;
            double far = at < 0 || at >= this.ticks ? 0.0 : RUN[Math.min(at, RUN.length - 1)] * this.part;
            LimitHop.go(event, this.backwards ? way + Math.PI : way, far, mc.thePlayer.motionY);
        }

        @Override
        boolean receive(PacketEvent event) {
            this.reset |= this.uses > 0 && this.uses != EATS && this.fast && event.getPacket() instanceof S30PacketWindowItems;
            if (this.uses == EATS && event.getPacket() instanceof net.minecraft.network.play.server.S19PacketEntityStatus) {
                net.minecraft.network.play.server.S19PacketEntityStatus status = (net.minecraft.network.play.server.S19PacketEntityStatus) event.getPacket();
                this.eaten |= status.getOpCode() == EATEN && mc.theWorld != null && status.getEntity(mc.theWorld) == mc.thePlayer;
            }
            return false;
        }

        @Override
        Result verdict(boolean time) {
            return time && (this.reset || this.uses == EATS && !this.eaten) ? Result.REFUSED : super.verdict(time);
        }

        @Override
        String detail() {
            return this.reset ? "the server ended the use" : this.uses != EATS ? "" : this.eaten ? "eaten up" : "the server did not let him finish";
        }

        @Override
        void gone() {
            begun = -1;
            if (this.uses > 0) {
                KeyBindUtil.updateKeyState(mc.gameSettings.keyBindUseItem.getKeyCode());
            }
        }

        @Override
        void end() {
            comeBack();
            if (this.backwards) {
                Trials.send(new C0BPacketEntityAction(mc.thePlayer, C0BPacketEntityAction.Action.STOP_SPRINTING));
            }
            if (this.slotBefore >= 0) {
                KeyBindUtil.updateKeyState(mc.gameSettings.keyBindUseItem.getKeyCode());
                mc.playerController.onStoppedUsingItem(mc.thePlayer);
                hand(this.slotBefore);
                this.slotBefore = -1;
            }
        }
    }

    private static final class AirTurn extends Trial {
        private final HoleProbe run;
        private boolean turned;

        AirTurn(HoleProbe run) {
            this.run = run;
        }

        @Override
        boolean goes() {
            return true;
        }

        @Override
        boolean tick(int t) {
            this.ahead = t < 12 ? 1.0F : 0.0F;
            this.sprint = t < 12;
            this.jump = t == 8;
            return t > 12 && mc.thePlayer.onGround;
        }

        @Override
        void strafe(StrafeEvent event, int t, double way) {
            if (t == 12 && !this.turned) {
                this.turned = true;
                this.run.sent("turns at a right angle in the air");
                LimitHop.go(event, way + Math.PI / 2.0, Math.hypot(mc.thePlayer.motionX, mc.thePlayer.motionZ), mc.thePlayer.motionY);
            }
        }
    }

    private static class Step extends Trial {
        protected final HoleProbe run;
        private final double far;
        private final boolean up;

        Step(HoleProbe run, double far, boolean up) {
            this.run = run;
            this.far = far;
            this.up = up;
        }

        @Override
        boolean goes() {
            return !this.up;
        }

        @Override
        boolean tick(int t) {
            return t > 3 && mc.thePlayer.onGround;
        }

        @Override
        void strafe(StrafeEvent event, int t, double way) {
            if (t == 1) {
                this.run.sent((this.up ? "up " : "ahead ") + this.far);
                LimitHop.go(event, way, this.up ? 0.0 : this.far, this.up ? this.far : mc.thePlayer.motionY);
            } else if (!this.up) {
                LimitHop.go(event, way, 0.0, mc.thePlayer.motionY);
            }
        }
    }

    private static final class LadderStep extends Step {
        LadderStep(HoleProbe run) {
            super(run, HIGH, true);
        }

        @Override
        Need need() {
            return Need.LADDER;
        }
    }

    private static final class OntoBlock extends Trial {
        private final HoleProbe run;
        private double side;

        OntoBlock(HoleProbe run) {
            this.run = run;
        }

        @Override
        Need need() {
            return Need.BLOCK;
        }

        @Override
        void begin() {
            this.side = Math.toRadians(EnumFacing.fromAngle(mc.thePlayer.rotationYaw).rotateY().getHorizontalIndex() * 90.0);
        }

        @Override
        boolean tick(int t) {
            return t > 5 && mc.thePlayer.onGround;
        }

        @Override
        void strafe(StrafeEvent event, int t, double way) {
            if (t == 1) {
                this.run.sent("up 1.0 in one step");
                LimitHop.go(event, this.side, 0.0, 1.0);
            } else if (t <= 4) {
                LimitHop.go(event, this.side, 0.25, t == 2 ? 0.0 : mc.thePlayer.motionY);
            }
        }
    }

    private static final class WaterStep extends Trial {
        private static final int TRIES = 5;
        private static final int TURN = 4;
        private static final double FAR = 8.0;
        private final HoleProbe run;
        private int slotBefore = -1;
        private int wet;
        private boolean stepped;
        private BlockPos source;
        private int tries;
        private int next = TURN;

        WaterStep(HoleProbe run) {
            this.run = run;
        }

        private static int bucket(net.minecraft.item.Item item) {
            return slot(stack -> stack.getItem() == item);
        }

        @Override
        boolean ready() {
            return bucket(Items.water_bucket) >= 0;
        }

        private static void click(ItemStack bucket) {
            BlockPos under = LeapBuild.feet().down();
            Trials.send(new C08PacketPlayerBlockPlacement(under, EnumFacing.UP.getIndex(), bucket, 0.5F, 1.0F, 0.5F));
            Trials.send(new C08PacketPlayerBlockPlacement(bucket));
        }

        private Vec3 middle(double up) {
            return new Vec3(this.source.getX() + 0.5, this.source.getY() + up, this.source.getZ() + 0.5);
        }

        @Override
        boolean tick(int t) {
            if (t < 6) {
                look(this, new Vec3(mc.thePlayer.posX + 0.05, feet(), mc.thePlayer.posZ));
            }
            if (t == 2) {
                this.slotBefore = mc.thePlayer.inventory.currentItem;
                hand(bucket(Items.water_bucket));
            } else if (t == 4) {
                this.source = LeapBuild.feet();
                click(mc.thePlayer.getHeldItem());
            }
            this.wet = mc.thePlayer.isInWater() ? this.wet + 1 : 0;
            this.toward = this.source == null || this.stepped ? null : this.middle(0.0);
            return this.stepped && mc.thePlayer.onGround || t > 60 && !this.stepped;
        }

        @Override
        void strafe(StrafeEvent event, int t, double way) {
            if (!this.stepped && this.wet > 5) {
                this.stepped = true;
                this.run.sent("up " + HIGH + " out of the water");
                LimitHop.go(event, way, 0.0, HIGH);
            }
        }

        @Override
        Result verdict(boolean time) {
            return !this.stepped ? Result.SKIPPED : super.verdict(time);
        }

        @Override
        int patience() {
            return TRIES * (HoleProbe.answer() + 2 * TURN) + 120;
        }

        private boolean full() {
            net.minecraft.block.state.IBlockState there = mc.theWorld.getBlockState(this.source);
            return there.getBlock().getMaterial() == net.minecraft.block.material.Material.water && there.getBlock().getMetaFromState(there) == 0;
        }

        @Override
        boolean owes() {
            return this.source != null;
        }

        @Override
        boolean tidy(int t) {
            if (this.source == null) {
                return true;
            }
            if (t == 1) {
                this.tries = 0;
                this.next = TURN;
                if (mc.thePlayer.getDistanceSq(this.source) > FAR * FAR) {
                    this.source = null;
                    return true;
                }
            }
            this.toward = this.middle(0.0);
            if (!this.full()) {
                return t > TURN && !HoleProbe.wet(HoleProbe.waterRuns());
            }
            int empty = bucket(Items.bucket);
            if (empty < 0) {
                return t > TURN + HoleProbe.answer();
            }
            if (this.tries >= TRIES) {
                return t >= this.next;
            }
            if (mc.thePlayer.inventory.currentItem != empty) {
                hand(empty);
            }
            look(this, this.middle(0.5));
            if (t >= this.next) {
                this.tries++;
                this.next = t + HoleProbe.answer() + TURN;
                Trials.send(new C08PacketPlayerBlockPlacement(mc.thePlayer.getHeldItem()));
            }
            return false;
        }

        @Override
        void end() {
            if (this.slotBefore >= 0) {
                hand(this.slotBefore);
                this.slotBefore = -1;
            }
        }
    }

    private static final class FromRoof extends Trial {
        private static final int STEPS = 8;
        private static final double SPEED = 0.8;
        private final HoleProbe run;
        private final RoofExit exit = new RoofExit();
        private int used;
        private boolean covered;
        private double lastX;
        private double lastY;
        private double lastZ;

        FromRoof(HoleProbe run) {
            this.run = run;
        }

        @Override
        Need need() {
            return Need.ROOF;
        }

        @Override
        boolean goes() {
            return true;
        }

        private void remember() {
            this.lastX = mc.thePlayer.posX;
            this.lastY = mc.thePlayer.posY;
            this.lastZ = mc.thePlayer.posZ;
            this.covered = NcpLeap.under(0.0);
        }

        @Override
        void begin() {
            this.remember();
        }

        @Override
        boolean tick(int t) {
            if (this.used == 0) {
                this.exit.moved(this.covered, mc.thePlayer.posX - this.lastX, mc.thePlayer.posY - this.lastY, mc.thePlayer.posZ - this.lastZ);
                this.remember();
                this.ahead = 1.0F;
                this.sprint = true;
                if (this.exit.ready() && !NcpLeap.under(0.42) && mc.thePlayer.onGround) {
                    this.used = 1;
                    this.ahead = 0.0F;
                    this.jump = true;
                    this.run.sent("leaves the roof with a step of " + SPEED + ", " + STEPS + " steps");
                }
                return false;
            }
            this.used++;
            return this.used > 4 && mc.thePlayer.onGround;
        }

        @Override
        void strafe(StrafeEvent event, int t, double way) {
            if (this.used > 0) {
                LimitHop.go(event, way, this.used == 1 ? this.exit.first(SPEED) : this.used <= STEPS ? this.exit.next() : 0.0, mc.thePlayer.motionY);
            }
        }
    }

    private static final class Saved extends Trial {
        private static final int LENGTH = 20;
        private final HoleProbe run;
        private final int saved;
        private final float speed;
        private final int length;

        Saved(HoleProbe run, int saved, float speed) {
            this(run, saved, speed, LENGTH);
        }

        Saved(HoleProbe run, int saved, float speed, int length) {
            this.run = run;
            this.saved = saved;
            this.speed = speed;
            this.length = length;
        }

        @Override
        int room() {
            return Math.max(super.room(), (int) Math.ceil(this.length * 0.29) + 2);
        }

        @Override
        boolean goes() {
            return true;
        }

        @Override
        boolean tick(int t) {
            if (t <= this.saved) {
                SilentTick.ask();
                return false;
            }
            if (t == this.saved + 1) {
                this.run.sent("runs " + this.speed + " times as fast after " + this.saved + " silent ticks");
            }
            this.ahead = 1.0F;
            this.sprint = true;
            TimerControl.set(this.run, this.speed);
            return t > this.saved + this.length;
        }
    }

    private static final class Clock extends Trial {
        private final HoleProbe run;
        private final float speed;
        private final int length;

        Clock(HoleProbe run, float speed, int length) {
            this.run = run;
            this.speed = speed;
            this.length = length;
        }

        @Override
        boolean tick(int t) {
            if (t == 1) {
                this.run.sent("clock " + this.speed + " times as fast for " + this.length + " ticks");
            }
            this.jump = mc.thePlayer.onGround && t < this.length - 10;
            TimerControl.set(this.run, this.speed);
            return t > this.length && mc.thePlayer.onGround;
        }
    }

    private static final class KeptSteps extends Trial {
        private static final int LENGTH = 20;
        private final HoleProbe run;
        private final List<Packet<?>> kept = new ArrayList<Packet<?>>();
        private boolean over;

        KeptSteps(HoleProbe run) {
            this.run = run;
        }

        @Override
        boolean goes() {
            return true;
        }

        @Override
        boolean tick(int t) {
            this.ahead = t < LENGTH - 3 ? 1.0F : 0.0F;
            this.sprint = t < LENGTH - 3;
            if (t > LENGTH) {
                this.flush();
                return true;
            }
            return false;
        }

        @Override
        void send(PacketEvent event) {
            if (event.getPacket() instanceof C03PacketPlayer) {
                synchronized (this.kept) {
                    if (!this.over) {
                        event.setCancelled(true);
                        this.kept.add(event.getPacket());
                    }
                }
            }
        }

        private void flush() {
            synchronized (this.kept) {
                this.over = true;
                if (this.kept.isEmpty()) {
                    return;
                }
                this.run.sent(this.kept.size() + " steps at once");
                for (Packet<?> packet : this.kept) {
                    Trials.send(packet);
                }
                this.kept.clear();
            }
        }

        @Override
        void putBack() {
            this.flush();
        }

        @Override
        void end() {
            this.flush();
        }

        @Override
        void gone() {
            synchronized (this.kept) {
                this.over = true;
                this.kept.clear();
            }
        }
    }

    private static final class Quiet extends Trial {
        private static final long NOTHING = 1600L;
        private final HoleProbe run;
        private final int length;
        private final HeldArrivals hold = Late.LINE;
        private volatile boolean holds;
        private volatile long last;
        private long start;
        private long silentFrom = -1L;

        Quiet(HoleProbe run, int length) {
            this.run = run;
            this.length = length;
        }

        @Override
        boolean tick(int t) {
            if (t == 1) {
                this.hold.begin(HeldArrivals.UNTIL_TOLD);
                this.run.sent("answers nothing for " + this.length / 20 + " s");
                this.start = this.last = System.currentTimeMillis();
                this.holds = true;
            }
            if (t > this.length) {
                this.holds = false;
                if (System.currentTimeMillis() - this.last > NOTHING) {
                    this.silentFrom = this.last - this.start;
                }
                this.hold.end();
                this.run.sent("answers again");
                return true;
            }
            return false;
        }

        @Override
        boolean receive(PacketEvent event) {
            if (this.holds) {
                this.last = System.currentTimeMillis();
            }
            this.hold.offer(event);
            return false;
        }

        @Override
        String detail() {
            return this.silentFrom >= 0L ? String.format(java.util.Locale.ROOT, "the server stopped talking after %.1f s", this.silentFrom / 1000.0)
                    : "the server went on talking";
        }

        @Override
        void end() {
            this.hold.end();
        }

        @Override
        void gone() {
            this.hold.forget();
        }
    }

    private static final class OwnPush extends Trial {
        private static final int THROW = 6;
        private static final int TOGETHER = 3;
        private static final int SHORT = 30;
        private static final int LONG = 100;
        private static final float DOWN = 75.0F;
        private static final int ROOM = 14;
        private static final int SPARE = 4;
        private static double flown;
        private static final float HEALTH = 16.0F;
        private static final float LEFT_OVER = 6.0F;
        private static final HealthCost COST = new HealthCost();
        private final HoleProbe run;
        private final Probe probe;
        private final HeldArrivals line = Late.LINE;
        private final java.util.Queue<Packet<?>> kept = new java.util.concurrent.ConcurrentLinkedQueue<Packet<?>>();
        private final atlas.util.PendingPush push = new atlas.util.PendingPush();
        private volatile boolean keeps;
        private volatile boolean arrived;
        private volatile boolean thrown;
        private volatile double[] speed;
        private volatile int most;
        private int slotBefore = -1;
        private int since;
        private volatile boolean done;
        private double fromX;
        private double fromZ;

        OwnPush(HoleProbe run, Probe probe) {
            this.run = run;
            this.probe = probe;
        }

        private static int fireball() {
            return slot(stack -> stack.getItem() instanceof net.minecraft.item.ItemFireball);
        }

        @Override
        boolean ready() {
            return fireball() >= 0 && !weak();
        }

        @Override
        boolean goes() {
            return true;
        }

        @Override
        boolean hurts() {
            return true;
        }

        @Override
        int room() {
            return flown > 0.0 ? (int) Math.ceil(flown) + SPARE : ROOM;
        }

        @Override
        void begin() {
            this.fromX = mc.thePlayer.posX;
            this.fromZ = mc.thePlayer.posZ;
            COST.begin(mc.thePlayer.getHealth());
        }

        static void see() {
            COST.see(mc.thePlayer.getHealth());
        }

        static boolean weak() {
            float cost = COST.most();
            return mc.thePlayer.getHealth() < Math.min(mc.thePlayer.getMaxHealth(), cost > 0.0F ? cost + LEFT_OVER : HEALTH);
        }

        private boolean keepsAnswers() {
            return this.probe == Probe.PUSH_LATE || this.probe == Probe.PUSH_CONFIRMS || this.probe == Probe.PUSH_LONG || this.probe == Probe.PUSH_NEVER;
        }

        private boolean leavesOut() {
            return this.keepsAnswers() || this.probe == Probe.PUSH_PLAIN || this.probe == Probe.PUSH_LATE_PLAIN;
        }

        @Override
        boolean tick(int t) {
            if (t <= THROW) {
                RotationHelper.request(this, mc.thePlayer.rotationYaw + 180.0F, t % 2 == 0 ? DOWN : DOWN - 0.4F, PRIORITY, RotationHelper.MOVE_LOOK, false,
                        RotationHelper.NO_LIMIT, FULL_TURN);
            }
            if (t == 2) {
                this.slotBefore = mc.thePlayer.inventory.currentItem;
                hand(fireball());
            } else if (t == THROW) {
                net.minecraft.util.MovingObjectPosition ground = FireballChain.ground(RotationHelper.serverYaw(), RotationHelper.serverPitch());
                if (ground == null || ground.typeOfHit != net.minecraft.util.MovingObjectPosition.MovingObjectType.BLOCK) {
                    return true;
                }
                this.run.sent("throws a fireball at the ground behind him");
                this.thrown = true;
                mc.playerController.onPlayerRightClick(mc.thePlayer, mc.theWorld, mc.thePlayer.getHeldItem(), ground.getBlockPos(), ground.sideHit,
                        ground.hitVec);
                mc.thePlayer.swingItem();
            } else if (t == THROW + 2) {
                this.handBack();
            }
            synchronized (this.kept) {
                if (!this.arrived) {
                    this.done = t > THROW + HoleProbe.answer() + SHORT;
                    return this.done;
                }
            }
            if (this.probe == Probe.PUSH_TAKEN || this.probe == Probe.PUSH_PLAIN) {
                this.done = ++this.since > TOGETHER;
                return this.done;
            }
            if (++this.since < (this.probe == Probe.PUSH_LONG ? LONG : SHORT)) {
                return false;
            }
            this.release(this.probe != Probe.PUSH_NEVER);
            return true;
        }

        private void handBack() {
            if (this.slotBefore >= 0) {
                hand(this.slotBefore);
                this.slotBefore = -1;
            }
        }

        private void release(boolean take) {
            if (this.done) {
                return;
            }
            this.done = true;
            if (this.probe == Probe.PUSH_LINE) {
                this.run.sent("lets the server's packets in, " + this.line.size());
                this.line.end();
                return;
            }
            this.run.sent("answers again, " + this.kept.size());
            this.answer();
            double[] speed = take ? this.push.on(mc.thePlayer.motionX, mc.thePlayer.motionY, mc.thePlayer.motionZ) : null;
            if (speed != null) {
                mc.thePlayer.setVelocity(speed[0], speed[1], speed[2]);
            }
        }

        private void answer() {
            synchronized (this.kept) {
                this.keeps = false;
                Packet<?> packet;
                while ((packet = this.kept.poll()) != null) {
                    Trials.send(packet);
                }
            }
        }

        @Override
        void send(PacketEvent event) {
            Packet<?> packet = event.getPacket();
            boolean wanted = this.probe == Probe.PUSH_CONFIRMS ? packet instanceof C0FPacketConfirmTransaction : CheckGaps.isAnswer(packet, !this.kept.isEmpty());
            if (!wanted) {
                return;
            }
            synchronized (this.kept) {
                if (this.keeps) {
                    event.setCancelled(true);
                    this.kept.add(packet);
                    this.most = this.kept.size();
                }
            }
        }

        @Override
        void putBack() {
            this.answer();
        }

        @Override
        boolean receive(PacketEvent event) {
            Packet<?> packet = event.getPacket();
            if (HeldArrivals.isPush(packet)) {
                synchronized (this.kept) {
                    if (this.thrown && !this.done) {
                        this.pushed(event, packet);
                    }
                }
            }
            this.line.offer(event);
            return false;
        }

        private void pushed(PacketEvent event, Packet<?> packet) {
            if (packet instanceof net.minecraft.network.play.server.S12PacketEntityVelocity) {
                net.minecraft.network.play.server.S12PacketEntityVelocity one = (net.minecraft.network.play.server.S12PacketEntityVelocity) packet;
                this.push.set(one.getMotionX() / 8000.0, one.getMotionY() / 8000.0, one.getMotionZ() / 8000.0);
            } else {
                net.minecraft.network.play.server.S27PacketExplosion one = (net.minecraft.network.play.server.S27PacketExplosion) packet;
                this.push.add(one.func_149149_c(), one.func_149144_d(), one.func_149147_e());
            }
            this.speed = this.push.on(0.0, 0.0, 0.0);
            if (this.probe == Probe.PUSH_LINE && !this.arrived) {
                this.line.begin(HeldArrivals.UNTIL_TOLD);
            } else if (this.leavesOut()) {
                this.keeps |= this.keepsAnswers();
                if (packet instanceof net.minecraft.network.play.server.S12PacketEntityVelocity) {
                    event.setCancelled(true);
                } else {
                    atlas.mixin.IAccessorS27PacketExplosion one = (atlas.mixin.IAccessorS27PacketExplosion) packet;
                    one.setField_149152_f(0.0F);
                    one.setField_149153_g(0.0F);
                    one.setField_149159_h(0.0F);
                }
            }
            this.arrived = true;
        }

        @Override
        Result verdict(boolean time) {
            Result result = this.arrived ? super.verdict(time) : Result.SKIPPED;
            if (result == Result.PASSED && this.probe == Probe.PUSH_TAKEN) {
                flown = Math.max(flown, this.way());
            }
            return result;
        }

        private double way() {
            return Math.hypot(mc.thePlayer.posX - this.fromX, mc.thePlayer.posZ - this.fromZ);
        }

        @Override
        String detail() {
            double[] speed = this.speed;
            if (speed == null) {
                return "no push came";
            }
            return String.format(java.util.Locale.ROOT, "push %.2f up %.2f, %.1f blocks%s", Math.hypot(speed[0], speed[2]), speed[1],
                    this.way(), this.most > 0 ? ", " + this.most + " answers kept" : "");
        }

        @Override
        void end() {
            synchronized (this.kept) {
                this.done = true;
            }
            this.answer();
            this.line.end();
            this.handBack();
        }

        @Override
        void gone() {
            synchronized (this.kept) {
                this.done = true;
                this.keeps = false;
                this.kept.clear();
            }
            this.line.forget();
        }
    }

    private static final class Facts extends Trial {
        private static final int LENGTH = 80;
        private final HoleProbe run;

        Facts(HoleProbe run) {
            this.run = run;
        }

        @Override
        boolean tick(int t) {
            if (t == 1) {
                this.run.sent("stands and listens");
            }
            return t > LENGTH;
        }

        @Override
        String detail() {
            String rhythm = this.run.replies().rhythm();
            return rhythm == null ? "no confirmations are asked for" : rhythm;
        }
    }

    private static final class ExtraSteps extends Trial {
        private static final int MORE = 3;
        private final HoleProbe run;

        ExtraSteps(HoleProbe run) {
            this.run = run;
        }

        @Override
        boolean tick(int t) {
            if (t == 1) {
                this.run.sent(MORE + " empty steps more");
                for (int i = 0; i < MORE; i++) {
                    Trials.send(new C03PacketPlayer(true));
                }
            }
            return t > 5;
        }
    }

    private static final class Afloat extends Told {
        private static final double STEP = 0.4;
        private static final int AWAY = 28;
        private static final int LONG = 60;
        private static final int TURN = 10;
        private static final int LOOKS = 4;
        private final boolean places;
        private BlockPos ground;
        private int slotBefore = -1;
        private int clicked;

        Afloat(HoleProbe run, boolean places) {
            super(run);
            this.places = places;
        }

        @Override
        boolean goes() {
            return true;
        }

        @Override
        int room() {
            return this.places ? (int) Math.ceil(AWAY * STEP) + 4 : (int) Math.ceil(TURN * STEP) + 2;
        }

        @Override
        boolean ready() {
            return !this.places || blocks() >= 0;
        }

        private int length() {
            return this.places ? AWAY + LOOKS + HoleProbe.answer() : LONG;
        }

        @Override
        boolean tick(int t) {
            if (t == 1) {
                this.run.sent((this.places ? AWAY + " steps of " + STEP + " level in the air" : LONG + " steps to and fro in the air"));
                if (this.places) {
                    this.slotBefore = mc.thePlayer.inventory.currentItem;
                    hand(blocks());
                }
            }
            if (this.places && t == AWAY + 1) {
                BlockPos under = new BlockPos(mc.thePlayer.posX, feet() - 0.9, mc.thePlayer.posZ);
                this.ground = under.offset(EnumFacing.fromAngle(mc.thePlayer.rotationYaw), 2);
            }
            if (this.ground != null && t <= AWAY + LOOKS + 1) {
                look(this, new Vec3(this.ground).addVector(0.5, 1.0, 0.5));
                if (t == AWAY + LOOKS && mc.theWorld.isAirBlock(this.ground.up()) && mc.theWorld.getBlockState(this.ground).getBlock().isFullBlock()) {
                    this.clicked = t;
                    this.run.sent("places a block there");
                    this.watch(this.ground.up());
                    Trials.send(new C0APacketAnimation());
                    Trials.send(new C08PacketPlayerBlockPlacement(this.ground, EnumFacing.UP.getIndex(), mc.thePlayer.getHeldItem(), 0.5F, 1.0F, 0.5F));
                }
            }
            return t > this.length() && mc.thePlayer.onGround;
        }

        @Override
        void strafe(StrafeEvent event, int t, double way) {
            if (t <= this.length()) {
                boolean back = !this.places && (t - 1) / TURN % 2 == 1;
                LimitHop.go(event, back ? way + Math.PI : way, this.places && t > AWAY ? 0.0 : STEP, t == 1 ? STEP : 0.0);
            }
        }

        @Override
        Result verdict(boolean time) {
            return !this.places ? super.verdict(time) : this.clicked > 0 ? this.is(true, time) : Result.SKIPPED;
        }

        @Override
        void end() {
            if (this.slotBefore >= 0) {
                hand(this.slotBefore);
                this.slotBefore = -1;
            }
        }
    }

    private abstract static class Told extends Trial {
        private static final int LASTS = 14;
        protected final HoleProbe run;
        protected volatile BlockPos place;
        private volatile Boolean stands;
        private volatile boolean watched;
        private int since;

        Told(HoleProbe run) {
            this.run = run;
        }

        protected void watch(BlockPos at) {
            this.stands = null;
            this.place = at;
            this.watched = true;
        }

        @Override
        boolean receive(PacketEvent event) {
            if (this.watched && event.getPacket() instanceof S23PacketBlockChange) {
                S23PacketBlockChange change = (S23PacketBlockChange) event.getPacket();
                if (change.getBlockPosition().equals(this.place)) {
                    this.stands = change.getBlockState().getBlock().isFullBlock();
                }
            }
            return false;
        }

        @Override
        String detail() {
            return !this.watched ? "" : this.stands == null ? "the server says nothing about it" : this.stands ? "a block for the server" : "air for the server";
        }

        protected Result is(boolean wanted, boolean time) {
            if (!this.watched) {
                return Result.SKIPPED;
            }
            this.since = this.stands != null && this.stands == wanted ? this.since + 1 : 0;
            if (this.since > LASTS && time) {
                return Result.PASSED;
            }
            return time && this.since == 0 ? Result.REFUSED : null;
        }
    }

    private static final class Place extends Told {
        private final Probe probe;
        private int slotBefore = -1;
        private BlockPos ground;
        private boolean clicked;

        Place(HoleProbe run, Probe probe) {
            super(run);
            this.probe = probe;
        }

        @Override
        boolean ready() {
            return blocks() >= 0;
        }

        @Override
        void begin() {
            EnumFacing ahead = EnumFacing.fromAngle(mc.thePlayer.rotationYaw);
            BlockPos feet = LeapBuild.feet();
            EnumFacing side = this.probe == Probe.PLACE || this.probe == Probe.PLACE_NO_ARM ? ahead.rotateY() : ahead.rotateYCCW();
            int more = this.probe == Probe.PLACE_NO_ARM || this.probe == Probe.PLACE_TWO ? 1 : this.probe == Probe.PLACE_AIR ? 2 : 0;
            this.ground = feet.offset(side, 2).offset(ahead, more).down();
        }

        private void click(BlockPos at, EnumFacing face, ItemStack stack) {
            if (this.probe != Probe.PLACE_NO_ARM) {
                Trials.send(new C0APacketAnimation());
            }
            Trials.send(new C08PacketPlayerBlockPlacement(at, face.getIndex(), stack, 0.5F, face == EnumFacing.UP ? 1.0F : 0.5F, 0.5F));
        }

        @Override
        boolean tick(int t) {
            BlockPos into = this.probe == Probe.PLACE_AIR ? this.ground.up(3) : this.ground.up();
            if (t == 1 && (!mc.theWorld.isAirBlock(into) || !mc.theWorld.getBlockState(this.ground).getBlock().isFullBlock())) {
                return true;
            }
            if (this.probe != Probe.PLACE_BLIND) {
                look(this, this.probe == Probe.PLACE_AIR ? new Vec3(into).addVector(0.5, 0.5, 0.5) : new Vec3(this.ground).addVector(0.5, 1.0, 0.5));
            }
            if (t == 2) {
                this.slotBefore = mc.thePlayer.inventory.currentItem;
                hand(blocks());
            } else if (t == 5) {
                ItemStack stack = mc.thePlayer.getHeldItem();
                this.clicked = true;
                this.run.sent(this.probe.title);
                if (this.probe == Probe.PLACE_AIR) {
                    this.watch(into);
                    this.click(into, EnumFacing.UP, stack);
                } else {
                    this.watch(this.probe == Probe.PLACE_TWO ? into.up() : into);
                    this.click(this.ground, EnumFacing.UP, stack);
                    if (this.probe == Probe.PLACE_TWO) {
                        this.click(into, EnumFacing.UP, stack);
                    }
                }
            }
            return t > 6;
        }

        @Override
        Result verdict(boolean time) {
            return this.clicked ? this.is(true, time) : Result.SKIPPED;
        }

        @Override
        void end() {
            if (this.slotBefore >= 0) {
                hand(this.slotBefore);
                this.slotBefore = -1;
            }
        }
    }

    private static final class Break extends Told {
        private static final int LONGEST = 120;
        private static final double PART = 0.75;
        private final boolean blind;
        private BlockPos block;
        private int from;
        private int length;
        private Block kind;

        Break(HoleProbe run, boolean blind) {
            super(run);
            this.blind = blind;
        }

        private BlockPos own() {
            BlockPos feet = LeapBuild.feet();
            BlockPos found = null;
            for (BlockPos at : BlockPos.getAllInBox(feet.add(-3, 0, -3), feet.add(3, 2, 3))) {
                if (mc.theWorld.getBlockState(at).getBlock() == this.kind) {
                    found = at;
                    if (mc.theWorld.isAirBlock(at.up())) {
                        break;
                    }
                }
            }
            return found;
        }

        @Override
        boolean ready() {
            int slot = blocks();
            this.kind = slot < 0 ? null : ((ItemBlock) mc.thePlayer.inventory.getStackInSlot(slot).getItem()).getBlock();
            return this.kind != null;
        }

        @Override
        Need need() {
            return own() == null ? Need.BLOCK : Need.NOTHING;
        }

        @Override
        void begin() {
            super.begin();
            this.block = own();
            float each = this.block == null ? 0.0F : mc.theWorld.getBlockState(this.block).getBlock().getPlayerRelativeBlockHardness(mc.thePlayer, mc.theWorld, this.block);
            this.length = each <= 0.0F ? LONGEST + 1 : (int) Math.ceil(1.0F / each);
        }

        private boolean fits() {
            return this.block != null && this.length > 3 && this.length <= LONGEST;
        }

        private void dig(C07PacketPlayerDigging.Action action) {
            Trials.send(new C07PacketPlayerDigging(action, this.block, EnumFacing.UP));
        }

        @Override
        boolean tick(int t) {
            if (!this.fits()) {
                return true;
            }
            if (!this.blind) {
                look(this, new Vec3(this.block).addVector(0.5, 0.95, 0.5));
            }
            int stop = this.blind ? this.length + 2 : (int) Math.ceil(this.length * PART);
            if (t == 4) {
                this.from = t;
                this.dig(C07PacketPlayerDigging.Action.START_DESTROY_BLOCK);
            }
            if (this.from > 0) {
                Trials.send(new C0APacketAnimation());
                if (t == this.from + stop) {
                    this.watch(this.block);
                    this.run.sent(this.blind ? "breaks it, looking elsewhere" : "breaks it after " + stop + " of " + this.length + " ticks");
                    this.dig(C07PacketPlayerDigging.Action.STOP_DESTROY_BLOCK);
                    return true;
                }
            }
            return false;
        }

        @Override
        Result verdict(boolean time) {
            return this.is(false, time);
        }
    }

    private static final class Ghost extends Trial {
        private static final int LOCK_WAIT = 60;
        private static final int STANDS = 12;
        private final HoleProbe run;
        private final HeldArrivals hold = Late.LINE;
        private int blocks;
        private int other;
        private BlockPos ground;
        private int laidAt;
        private int stood;
        private double base;
        private boolean swapped;
        private boolean locked;

        Ghost(HoleProbe run) {
            this.run = run;
        }

        @Override
        boolean ready() {
            this.blocks = blocks();
            this.other = GhostWalk.other();
            return this.blocks >= 0 && this.other >= 0;
        }

        @Override
        boolean goes() {
            return true;
        }

        @Override
        void begin() {
            this.base = feet();
            this.ground = LeapBuild.feet().offset(EnumFacing.fromAngle(mc.thePlayer.rotationYaw), 2).down();
            LockedInventory.want(this, true);
        }

        private void back() {
            if (this.swapped) {
                this.swapped = false;
                LockedInventory.swap(36 + this.blocks, this.other);
                LockedInventory.close();
                hand(this.blocks);
            }
        }

        @Override
        boolean tick(int t) {
            this.back();
            LockedInventory.tick();
            if (this.laidAt == 0) {
                look(this, new Vec3(this.ground).addVector(0.5, 1.0, 0.5));
                if (LockedInventory.isLocked() && !LockedInventory.sprinting() && !LockedInventory.sneaking() && t > 4) {
                    this.locked = true;
                    this.laidAt = t;
                    this.lay();
                }
                return !this.locked && t > LOCK_WAIT;
            }
            BlockPos ghost = this.ground.up();
            boolean on = mc.thePlayer.onGround && feet() > this.base + 0.9;
            this.stood += on ? 1 : 0;
            this.ahead = on && this.stood > 1 ? 0.0F : 1.0F;
            this.jump = !on && mc.thePlayer.onGround && t > this.laidAt + 1;
            if (this.stood >= STANDS || t > this.laidAt + 60 || mc.theWorld.isAirBlock(ghost)) {
                this.ahead = 0.0F;
                this.close();
                return true;
            }
            return false;
        }

        private void lay() {
            ItemStack stack = mc.thePlayer.inventory.getStackInSlot(this.blocks);
            this.hold.begin(HeldArrivals.UNTIL_TOLD);
            hand(this.other);
            LockedInventory.swap(36 + this.blocks, this.other);
            this.swapped = true;
            this.run.sent("a block out of a hand that is empty for the server");
            Trials.send(new C0APacketAnimation());
            Trials.send(new C08PacketPlayerBlockPlacement(this.ground, EnumFacing.UP.getIndex(), stack, 0.5F, 1.0F, 0.5F));
            mc.theWorld.setBlockState(this.ground.up(), ((ItemBlock) stack.getItem()).getBlock().getDefaultState());
        }

        private void close() {
            this.back();
            this.hold.end();
            LockedInventory.want(this, false);
        }

        @Override
        void send(PacketEvent event) {
            LockedInventory.packet(event);
        }

        @Override
        boolean receive(PacketEvent event) {
            LockedInventory.packet(event);
            if (!event.isCancelled()) {
                this.hold.offer(event);
            }
            return false;
        }

        @Override
        Result verdict(boolean time) {
            return !this.locked || this.stood < STANDS ? time ? Result.REFUSED : null : super.verdict(time);
        }

        @Override
        String detail() {
            return !this.locked ? "the server does not answer inventory clicks" : this.stood == 0 ? "he could not get onto it" : "stood on it for " + this.stood + " ticks";
        }

        @Override
        void end() {
            this.close();
        }

        @Override
        void gone() {
            this.swapped = false;
            this.hold.forget();
            LockedInventory.want(this, false);
        }
    }
}
