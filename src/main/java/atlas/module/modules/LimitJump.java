package atlas.module.modules;

import atlas.Atlas;
import atlas.events.KnockbackEvent;
import atlas.events.StrafeEvent;
import atlas.management.RotationHelper;
import atlas.mixin.IAccessorEntityPlayerSP;
import atlas.mixin.IAccessorPlayerControllerMP;
import atlas.util.ChatUtil;
import atlas.util.LimitPath;
import atlas.util.MoveUtil;
import atlas.util.PacketUtil;
import atlas.util.Ping;
import net.minecraft.client.Minecraft;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBow;
import net.minecraft.item.ItemFireball;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.client.C07PacketPlayerDigging;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MathHelper;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

final class LimitJump {
    enum Kind { FIREBALL_DRAG, NCP_FIREBALL, NCP_JUMP, NCP_BOW }

    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final int PRIORITY = 4;
    private static final float BEHIND_PITCH = 45.0F;
    private static final int LOOK_AHEAD = 24;

    private static final double BEFORE_EDGE = 0.25;
    private static final double RUN = 0.28;
    private static final double SLOW = 0.1;
    private static final int SLOW_STEPS = 14;
    private static final double MORE = 0.2;
    private static final int KEEP_MOST = 13;
    private static final double DRAG = 0.96;

    private static final int PUSH_LIFE = 118;
    private static final int SHOT_EVERY = 11;
    private static final int DRAW = 4;
    private static final int UP_EVERY = 3;
    private static final int UP_UNTIL = 18;
    private static final int GOOD_UNTIL = 30;

    private enum Stage { OFF, AIM, WAIT, RUN, SLOW, AIR, CHARGE, SETTLE, LAUNCH }

    private static final class Push {
        final double across;
        final double up;
        final int at;

        Push(double across, double up, int at) {
            this.across = across;
            this.up = up;
            this.at = at;
        }
    }

    private final LongJump module;
    private final List<Push> pushes = new ArrayList<Push>();
    private Kind kind = Kind.FIREBALL_DRAG;
    private Stage stage = Stage.OFF;
    private LimitPath path;
    private int ticks;
    private int clock;
    private int looked;
    private int shots;
    private int slotBefore = -1;
    private double way;
    private double startY;
    private double fromX;
    private double fromZ;
    private double last;
    private double sum;
    private double up;
    private int sinceUp;

    LimitJump(LongJump module) {
        this.module = module;
    }

    private void over(String why) {
        if (why != null) {
            ChatUtil.sendFormatted(String.format("%s%s: &e%s&r", Atlas.clientName, this.module.getName(), why));
        }
        this.module.setEnabled(false);
    }

    private static int slot(Class<? extends Item> kind) {
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = mc.thePlayer.inventory.getStackInSlot(slot);
            if (stack != null && kind.isInstance(stack.getItem())) {
                return slot;
            }
        }
        return -1;
    }

    private void hand(int slot) {
        if (this.slotBefore < 0) {
            this.slotBefore = mc.thePlayer.inventory.currentItem;
        }
        mc.thePlayer.inventory.currentItem = slot;
        ((IAccessorPlayerControllerMP) mc.playerController).callSyncCurrentPlayItem();
    }

    void start(Kind kind) {
        this.kind = kind;
        this.pushes.clear();
        this.path = null;
        this.ticks = 0;
        this.clock = 0;
        this.looked = 0;
        this.shots = 0;
        this.way = LimitHop.way();
        if ((kind == Kind.FIREBALL_DRAG || kind == Kind.NCP_FIREBALL) && slot(ItemFireball.class) < 0) {
            this.over("no fireball in the hotbar");
        } else if (kind == Kind.NCP_BOW && (slot(ItemBow.class) < 0 || !mc.thePlayer.inventory.hasItem(net.minecraft.init.Items.arrow))) {
            this.over("needs a bow in the hotbar and arrows");
        } else if (kind != Kind.FIREBALL_DRAG && kind != Kind.NCP_BOW && !MoveUtil.isForwardPressed()) {
            this.over("run and switch it on");
        } else {
            this.stage = kind == Kind.FIREBALL_DRAG ? Stage.AIM : kind == Kind.NCP_BOW ? Stage.CHARGE : Stage.RUN;
        }
    }

    void end() {
        this.stage = Stage.OFF;
        if (this.slotBefore >= 0 && mc.thePlayer != null) {
            mc.thePlayer.inventory.currentItem = this.slotBefore;
        }
        this.slotBefore = -1;
    }

    boolean running() {
        return this.stage != Stage.OFF;
    }

    void push(KnockbackEvent event) {
        if (this.stage == Stage.OFF || event.isCancelled()) {
            return;
        }
        double across = Math.hypot(event.getX(), event.getZ());
        if (this.kind == Kind.FIREBALL_DRAG) {
            if (this.stage == Stage.WAIT) {
                this.stage = Stage.AIR;
                this.ticks = 0;
            }
        } else if (across > 0.05 || event.getY() > 0.05) {
            event.setCancelled(true);
            this.pushes.add(new Push(across, event.getY(), this.clock));
        }
    }

    private double edge() {
        double x = -Math.sin(this.way);
        double z = Math.cos(this.way);
        for (double far = 0.0; far <= LOOK_AHEAD; far += 0.1) {
            BlockPos under = new BlockPos(mc.thePlayer.posX + x * far, mc.thePlayer.posY - 0.5, mc.thePlayer.posZ + z * far);
            if (mc.theWorld.isAirBlock(under) && mc.theWorld.isAirBlock(under.down())) {
                return Math.max(0.0, far - BEFORE_EDGE);
            }
        }
        return -1.0;
    }

    private boolean look(double yaw, double pitch) {
        return RotationHelper.request(this, (float) yaw, (float) pitch, PRIORITY, RotationHelper.MOVE_FIX, false, RotationHelper.NO_LIMIT,
                RotationHelper.NO_LIMIT) != null;
    }

    private void fire() {
        this.hand(slot(ItemFireball.class));
        PacketUtil.sendPacket(new C08PacketPlayerBlockPlacement(mc.thePlayer.getHeldItem()));
        mc.thePlayer.swingItem();
    }

    void tick() {
        this.clock++;
        this.ticks++;
        double yaw = Math.toDegrees(this.way);
        switch (this.stage) {
            case AIM:
                this.look(yaw + 180.0, BEHIND_PITCH);
                boolean there = Math.abs(MathHelper.wrapAngleTo180_double(RotationHelper.serverYaw() - yaw - 180.0)) < 2.0
                        && Math.abs(RotationHelper.serverPitch() - BEHIND_PITCH) < 2.0F;
                this.looked = there ? this.looked + 1 : 0;
                if (this.looked >= 2) {
                    this.fire();
                    this.from();
                    this.stage = Stage.WAIT;
                    this.ticks = 0;
                } else if (this.ticks > 20) {
                    this.over("could not turn round");
                }
                break;
            case WAIT:
                if (this.ticks > 30) {
                    this.over("no push came");
                }
                break;
            case RUN:
                this.run(yaw);
                break;
            case SLOW:
                if (this.ticks >= SLOW_STEPS) {
                    this.leap();
                }
                break;
            case AIR:
                if (this.ticks > 3 && mc.thePlayer.onGround || this.ticks > 200) {
                    this.over(String.format("%.0f blocks", Math.hypot(mc.thePlayer.posX - this.fromX, mc.thePlayer.posZ - this.fromZ)));
                }
                break;
            case CHARGE:
                this.charge();
                break;
            case SETTLE:
                this.still();
                if (this.ticks > Math.max(0, Ping.own()) / 50 + 20) {
                    this.launch();
                }
                break;
            case LAUNCH:
                if (this.ticks > 4 && mc.thePlayer.onGround || this.ticks > 200) {
                    this.over(String.format("%.0f blocks", Math.hypot(mc.thePlayer.posX - this.fromX, mc.thePlayer.posZ - this.fromZ)));
                }
                break;
            default:
        }
    }

    private void from() {
        this.fromX = mc.thePlayer.posX;
        this.fromZ = mc.thePlayer.posZ;
        this.startY = mc.thePlayer.posY;
    }

    private void run(double yaw) {
        if (!mc.thePlayer.onGround) {
            return;
        }
        double left = this.edge();
        if (this.kind == Kind.NCP_JUMP) {
            if (left < 0.0 || left <= SLOW_STEPS * SLOW) {
                this.stage = Stage.SLOW;
                this.ticks = 0;
            }
            return;
        }
        if (left < 0.0 && this.looked == 0 || left >= 0.0 && left < RUN * 2.0 && left > 0.0 || this.looked == 1) {
            this.look(yaw + 180.0, BEHIND_PITCH + (this.looked == 0 ? 0.4 : 0.0));
            if (++this.looked == 2) {
                this.ticks = 0;
            }
            return;
        }
        if (this.looked >= 2) {
            this.fire();
            this.leap();
        }
    }

    private void leap() {
        this.from();
        this.path = new LimitPath(LimitPath.LIGHT, LimitPath.PLAIN, 0.612);
        this.stage = Stage.AIR;
        this.ticks = 0;
    }

    private void still() {
        ((IAccessorEntityPlayerSP) mc.thePlayer).setPositionUpdateTicks(0);
        this.look(mc.thePlayer.rotationYaw, -90.0);
    }

    private void charge() {
        this.still();
        if (RotationHelper.serverPitch() > -88.0F || !mc.thePlayer.onGround) {
            this.ticks = 0;
            this.looked = 0;
            return;
        }
        int at = this.ticks % SHOT_EVERY;
        if (at == 1) {
            if (this.shots >= this.module.bowShots.getValue() || mc.thePlayer.getHealth() < this.module.bowHealth.getValue() || slot(ItemBow.class) < 0) {
                this.stage = Stage.SETTLE;
                this.ticks = 0;
                return;
            }
            this.hand(slot(ItemBow.class));
            PacketUtil.sendPacket(new C08PacketPlayerBlockPlacement(mc.thePlayer.getHeldItem()));
            this.looked = 1;
        } else if (at == 1 + DRAW && this.looked == 1) {
            PacketUtil.sendPacket(new C07PacketPlayerDigging(C07PacketPlayerDigging.Action.RELEASE_USE_ITEM, BlockPos.ORIGIN, EnumFacing.DOWN));
            this.looked = 0;
            this.shots++;
        }
    }

    private void launch() {
        for (Iterator<Push> all = this.pushes.iterator(); all.hasNext(); ) {
            if (this.clock - all.next().at > PUSH_LIFE - Math.max(0, Ping.own()) / 25) {
                all.remove();
            }
        }
        if (this.pushes.isEmpty()) {
            this.over("no arrow has hit you");
            return;
        }
        this.sum = 0.0;
        for (Push push : this.pushes) {
            this.sum += push.across;
        }
        this.from();
        this.stage = Stage.LAUNCH;
        this.ticks = 0;
        this.sinceUp = 0;
        this.up = 0.0;
    }

    void strafe(StrafeEvent event) {
        switch (this.stage) {
            case RUN:
                if (this.looked > 0 && this.kind == Kind.NCP_FIREBALL) {
                    LimitHop.go(event, this.way, RUN, mc.thePlayer.motionY);
                }
                break;
            case SLOW:
                LimitHop.go(event, this.way, SLOW, mc.thePlayer.motionY);
                break;
            case AIR:
                if (this.kind == Kind.FIREBALL_DRAG) {
                    this.drag();
                } else {
                    this.air(event);
                }
                break;
            case CHARGE:
            case SETTLE:
                LimitHop.go(event, this.way, 0.0, mc.thePlayer.motionY);
                break;
            case LAUNCH:
                this.spend(event);
                break;
            default:
        }
    }

    private void drag() {
        double now = Math.hypot(mc.thePlayer.motionX, mc.thePlayer.motionZ);
        if (this.ticks >= 2 && !mc.thePlayer.onGround && now > 0.01) {
            double want = Math.max(now, this.last * DRAG);
            mc.thePlayer.motionX *= want / now;
            mc.thePlayer.motionZ *= want / now;
            now = want;
        }
        this.last = now;
    }

    private static double turned(double fallback) {
        return MoveUtil.isForwardPressed() ? LimitHop.way() : fallback;
    }

    private void air(StrafeEvent event) {
        this.way = turned(this.way);
        if (this.path.rides()) {
            this.path.ride();
        } else {
            Push push = this.pushes.isEmpty() ? null : this.pushes.get(0);
            boolean back = mc.thePlayer.posY + this.path.nextUp() <= this.startY + 0.02 && this.path.nextUp() < 0.0;
            if (push != null && this.path.step() > 0 && (back || this.clock - push.at > KEEP_MOST)) {
                this.path.push(push.across, push.up);
            } else {
                this.path.hop();
            }
        }
        double across = this.path.across();
        if (this.kind == Kind.NCP_JUMP && this.path.step() >= 3 && this.path.step() <= 6) {
            across += MORE;
        }
        LimitHop.go(event, this.way, across, this.path.up());
    }

    private void spend(StrafeEvent event) {
        int step = Math.max(1, this.ticks + 1);
        this.way = turned(this.way);
        double across;
        this.sinceUp++;
        if (this.up == 0.0 && step == 1 || !this.pushes.isEmpty() && step <= UP_UNTIL && this.sinceUp >= UP_EVERY) {
            this.up = this.pushes.remove(0).up;
            this.sinceUp = 0;
        } else {
            this.up = this.up * 0.98 - LimitPath.LIGHT;
        }
        across = step == 1 ? this.sum : step < GOOD_UNTIL ? LimitPath.reach(this.sum, step) - 0.004 : LimitPath.BASE - 0.004;
        LimitHop.go(event, this.way, across, this.up);
    }

    void input() {
        if (this.stage == Stage.OFF || this.stage == Stage.AIM || this.stage == Stage.WAIT || this.kind == Kind.FIREBALL_DRAG) {
            return;
        }
        if (this.stage == Stage.CHARGE || this.stage == Stage.SETTLE) {
            mc.thePlayer.movementInput.moveForward = 0.0F;
            mc.thePlayer.movementInput.moveStrafe = 0.0F;
        }
        mc.thePlayer.movementInput.jump = false;
        mc.thePlayer.movementInput.sneak = false;
    }
}
