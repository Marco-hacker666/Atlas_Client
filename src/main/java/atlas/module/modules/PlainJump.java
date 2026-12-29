package atlas.module.modules;

import atlas.Atlas;
import atlas.management.RotationHelper;
import atlas.mixin.IAccessorPlayerControllerMP;
import atlas.util.ChatUtil;
import atlas.util.JumpBudget;
import atlas.util.KeyBindUtil;
import atlas.util.MoveUtil;
import atlas.util.SneakPulse;
import atlas.util.VanillaInput;
import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemFireball;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;

final class PlainJump {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final float BEHIND_PITCH = 45.0F;
    private static final int PRIORITY = 4;

    private static final int AIM_MOST = 12;
    private static final int WAIT = 30;
    private static final double FORWARD = 0.60;
    private static final double UP = 0.11;

    private static final int HOPS = 3;
    private static final int PUSH_AT = 3;
    private static final double LOOK_AHEAD = 24.0;

    private static final double[] HOP_LENGTHS = {4.55, 10.3, 16.3};
    private static final double HOP_MOST = 6.2;

    private static final double SPARE = 0.5;

    private static final double AIR_FALL = -0.42;
    private static final double AIR_UP = 0.50;
    private static final double AIR_FORWARD = 0.45;

    private static final int AFTER_PUSH = 4;

    private static final long FORGIVEN_MS = 33000L;
    private static final long JOINED_MS = 5000L;

    private enum Stage { NONE, AIM, THROWN, FLYING, JUMP, SNEAK, PUSH, RUN_UP, AWAY }

    private final PulseHop hop = new PulseHop();
    private int hops;
    private boolean hopping;
    private boolean big;
    private boolean grounded;
    private int airJumps;
    private boolean budgetOnTop;

    /** What the jump belongs to. */
    interface Host {
        String name();

        void over();

        /** 4 = fireball alone, 5 = jump, 6 = both. */
        int kind();

        int airJumps();

        boolean runUp();

        default void jumpedInTheAir() {
        }

        default void steppedFar() {
        }

        /** Steered with the mouse, whatever keys are down. */
        default boolean viewOnly() {
            return false;
        }

        /** A jump in the air: when he falls this fast, up and forward with that. */
        default double[] airJump() {
            return new double[]{AIR_FALL, AIR_UP, AIR_FORWARD};
        }
    }

    private final Host host;
    private Stage stage = Stage.NONE;
    private int ticks;
    private int looked;
    private int slotBefore = -1;
    private float way;
    /** What the server forgives is spent for every module that jumps like this. */
    private static volatile long used = -1L;
    private static volatile long joined = System.currentTimeMillis();
    private boolean sneaks;

    PlainJump(Host host) {
        this.host = host;
    }

    void world() {
        this.end();
    }

    /** How much of the big step the server forgives by now, 0 to 1. */
    static double ready() {
        long now = System.currentTimeMillis();
        return JumpBudget.part(JumpBudget.cost(FORWARD, UP), JumpBudget.there(used < 0L ? -1L : now - used, now - joined));
    }

    /** Seconds until all of it is forgiven again. */
    static int readyIn() {
        long now = System.currentTimeMillis();
        return (int) Math.max(0L, Math.max(used < 0L ? 0L : used + FORGIVEN_MS - now, joined + JOINED_MS - now) + 999L) / 1000;
    }

    void joined() {
        joined = System.currentTimeMillis();
        used = -1L;
    }

    private void say(String what) {
        ChatUtil.sendFormatted(String.format("%s%s: &e%s&r", Atlas.clientName, this.host.name(), what));
    }

    void start(boolean fireball) {
        this.ticks = 0;
        this.looked = 0;
        this.way = mc.thePlayer.rotationYaw;
        this.airJumps = this.host.kind() == 4 ? 0 : this.host.airJumps();
        this.budgetOnTop = this.host.kind() == 6;
        this.hops = 0;
        this.hopping = false;
        this.big = false;
        this.grounded = true;
        this.hop.reset();
        if (fireball) {
            if (fireball() < 0) {
                this.say("no fireball in the hotbar");
                this.host.over();
                return;
            }
            this.stage = Stage.AIM;
            return;
        }
        double there = JumpBudget.there(used < 0L ? -1L : System.currentTimeMillis() - used, System.currentTimeMillis() - joined);
        if (there < 0.3) {
            this.say("not yet, some " + (System.currentTimeMillis() - joined < 5000L ? 5 : Math.max(1, (15000L - (System.currentTimeMillis() - used)) / 1000L)) + " seconds more");
            this.host.over();
            return;
        }
        this.stage = this.host.runUp() && MoveUtil.isForwardPressed() && SneakPulse.aligned(MoveUtil.adjustYaw(mc.thePlayer.rotationYaw,
                MoveUtil.getForwardValue(), MoveUtil.getLeftValue())) ? Stage.RUN_UP : Stage.JUMP;
    }

    private static int fireball() {
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = mc.thePlayer.inventory.getStackInSlot(slot);
            if (stack != null && stack.getItem() instanceof ItemFireball) {
                return slot;
            }
        }
        return -1;
    }

    /** Off the ground for good: the run-up is over. */
    boolean away() {
        return this.stage == Stage.AWAY || this.stage == Stage.FLYING;
    }

    /** No jump in the air left. */
    boolean comingDown() {
        return this.away() && this.airJumps == 0;
    }

    /** The one step in which he has to sneak. */
    boolean sneaking() {
        return this.sneaks;
    }

    boolean running() {
        return this.stage != Stage.NONE;
    }

    void tick() {
        this.ticks++;
        switch (this.stage) {
            case AIM:
                this.aim();
                break;
            case THROWN:
                if (this.slotBefore >= 0) {
                    mc.thePlayer.inventory.currentItem = this.slotBefore;
                    this.slotBefore = -1;
                }
                if (this.ticks > WAIT) {
                    this.say("no push came");
                    this.host.over();
                }
                break;
            case RUN_UP:
                this.runUp();
                break;
            case AWAY:
                this.hop.tick(true);
                if (this.airJumps > 0 && mc.thePlayer.motionY <= this.host.airJump()[0]) {
                    this.hop.upright();
                }
                if (mc.thePlayer.onGround && this.ticks > 3 || this.ticks > 300) {
                    this.host.over();
                }
                break;
            case FLYING:
                if (this.budgetOnTop && this.ticks == AFTER_PUSH) {
                    this.sneaks = true;
                    KeyBindUtil.setKeyBindState(mc.gameSettings.keyBindSneak.getKeyCode(), true);
                    this.stage = Stage.SNEAK;
                    break;
                }
                if (this.ticks > 3 && mc.thePlayer.onGround || this.ticks > 100) {
                    this.host.over();
                }
                break;
            case JUMP:

                if (!mc.thePlayer.onGround && mc.thePlayer.motionY > 0.0) {
                    this.stage = Stage.SNEAK;
                    this.sneaks = true;
                    KeyBindUtil.setKeyBindState(mc.gameSettings.keyBindSneak.getKeyCode(), true);
                } else if (this.ticks > 20) {
                    this.say("stand on the ground and run");
                    this.host.over();
                }
                break;
            case SNEAK:
                this.sneakUp();
                this.stage = Stage.PUSH;
                break;
            default:
        }
    }

    private void runUp() {
        boolean ground = mc.thePlayer.onGround;
        this.hop.aim();
        double edge = ground && !this.big ? this.edge() : -1.0;
        if (ground && !this.hopping && this.waits(edge)) {
            this.hop.tick(false);
            if (!MoveUtil.isForwardPressed()) {
                this.host.over();
            }
            return;
        }
        this.hopping = true;
        this.hop.tick(true);
        if (ground && !this.grounded) {
            this.hops++;
        }
        this.grounded = ground;
        if (!MoveUtil.isForwardPressed()) {
            this.host.over();
            return;
        }
        if (ground && !this.big && this.hops >= HOPS) {
            this.big = edge < 0.0 || edge <= HOP_MOST;
        } else if (ground && !this.big && this.hops > 0 && edge >= 0.0 && edge <= HOP_MOST) {
            this.big = true;
        }
    }

    private boolean waits(double edge) {
        if (edge < HOP_LENGTHS[0] + SPARE) {
            return false;
        }
        double hops = 0.0;
        for (double length : HOP_LENGTHS) {
            hops = length + SPARE <= edge ? length : hops;
        }
        return edge - hops > SPARE + 0.3 && edge < HOP_LENGTHS[2] + HOP_MOST;
    }

    private double edge() {
        for (double far = 0.1; far <= LOOK_AHEAD; far += 0.1) {
            double x = mc.thePlayer.posX + this.hop.wayX() * far;
            double z = mc.thePlayer.posZ + this.hop.wayZ() * far;
            boolean ground = false;
            for (int down = 1; down <= 3 && !ground; down++) {
                ground = !mc.theWorld.isAirBlock(new net.minecraft.util.BlockPos(x, mc.thePlayer.posY - down + 0.01, z));
            }
            if (!ground) {
                return far;
            }
        }
        return -1;
    }

    private void spend(double x, double z) {
        double there = JumpBudget.there(used < 0L ? -1L : System.currentTimeMillis() - used, System.currentTimeMillis() - joined);
        double up = this.budgetOnTop ? 0.0 : UP;
        double part = JumpBudget.part(JumpBudget.cost(FORWARD, up), there);
        mc.thePlayer.motionX += x * FORWARD * part;
        mc.thePlayer.motionZ += z * FORWARD * part;
        mc.thePlayer.motionY += up * part;
        used = System.currentTimeMillis();
        this.host.steppedFar();
    }

    void strafe() {
        if (this.stage == Stage.RUN_UP || this.stage == Stage.AWAY) {
            if (this.big && this.stage == Stage.RUN_UP && this.hop.airTicks() == PUSH_AT) {
                this.spend(this.hop.wayX(), this.hop.wayZ());
                this.stage = Stage.AWAY;
                this.ticks = 0;
                return;
            }
            this.hop.strafe();
        }
        if ((this.stage == Stage.AWAY || this.stage == Stage.FLYING && !this.budgetOnTop || this.stage == Stage.FLYING && this.ticks > AFTER_PUSH)
                && this.airJumps > 0 && !mc.thePlayer.onGround && mc.thePlayer.motionY <= this.host.airJump()[0]) {
            this.airJumps--;
            this.host.jumpedInTheAir();
            double yaw = Math.toRadians(this.host.viewOnly() ? mc.thePlayer.rotationYaw
                    : MoveUtil.adjustYaw(mc.thePlayer.rotationYaw, MoveUtil.getForwardValue(), MoveUtil.getLeftValue()));
            double[] jump = this.host.airJump();
            mc.thePlayer.motionX = -Math.sin(yaw) * jump[2];
            mc.thePlayer.motionZ = Math.cos(yaw) * jump[2];
            mc.thePlayer.motionY = jump[1];
        }
    }

    void input() {
        if (this.stage == Stage.RUN_UP || this.stage == Stage.AWAY) {
            this.hop.input();
            if (this.stage == Stage.AWAY) {
                mc.thePlayer.movementInput.jump = false;
            }
        }
    }

    void step() {
        if (this.stage == Stage.RUN_UP || this.stage == Stage.AWAY) {
            this.hop.step();
        }
    }

    private void aim() {
        float yaw = this.way + 180.0F;
        float pitch = BEHIND_PITCH + (this.looked > 0 ? 0.4F : 0.0F);
        boolean there = Math.abs(MathHelper.wrapAngleTo180_float(RotationHelper.serverYaw() - yaw)) < 2.0F
                && Math.abs(RotationHelper.serverPitch() - BEHIND_PITCH) < 2.0F;
        this.looked = there ? this.looked + 1 : 0;
        RotationHelper.request(this, yaw, pitch, PRIORITY, RotationHelper.MOVE_FIX, false, RotationHelper.NO_LIMIT);
        if (this.looked >= 2) {
            MovingObjectPosition over = VanillaInput.pick(RotationHelper.serverYaw(), RotationHelper.serverPitch());
            int slot = fireball();
            if (slot < 0 || over == null || over.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) {
                this.say(slot < 0 ? "no fireball in the hotbar" : "no ground behind to throw at");
                this.host.over();
                return;
            }
            this.slotBefore = mc.thePlayer.inventory.currentItem;
            mc.thePlayer.inventory.currentItem = slot;
            ((IAccessorPlayerControllerMP) mc.playerController).callSyncCurrentPlayItem();
            mc.playerController.onPlayerRightClick(mc.thePlayer, mc.theWorld, mc.thePlayer.getHeldItem(), over.getBlockPos(), over.sideHit, over.hitVec);
            mc.thePlayer.swingItem();
            this.stage = Stage.THROWN;
            this.ticks = 0;
        } else if (this.ticks > AIM_MOST) {
            this.say("could not turn round");
            this.host.over();
        }
    }

    void push() {
        if (this.stage == Stage.THROWN) {
            this.stage = Stage.FLYING;
            this.ticks = 0;
        }
    }

    boolean jumps() {
        return this.stage == Stage.JUMP && mc.thePlayer.onGround && mc.thePlayer.isSprinting();
    }

    void before() {
        if (this.stage != Stage.PUSH) {
            return;
        }
        double yaw = Math.toRadians(mc.thePlayer.rotationYaw);
        mc.thePlayer.setSprinting(true);
        this.spend(-Math.sin(yaw), Math.cos(yaw));
        this.stage = Stage.FLYING;
        this.ticks = AFTER_PUSH + 1;
    }

    private void sneakUp() {
        if (this.sneaks) {
            this.sneaks = false;
            KeyBindUtil.updateKeyState(mc.gameSettings.keyBindSneak.getKeyCode());
        }
    }

    void end() {
        this.stage = Stage.NONE;
        this.sneakUp();
        if (this.slotBefore >= 0 && mc.thePlayer != null) {
            mc.thePlayer.inventory.currentItem = this.slotBefore;
        }
        this.slotBefore = -1;
    }
}
