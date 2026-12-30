package atlas.management;

import atlas.Atlas;
import atlas.event.EventTarget;
import atlas.event.types.EventType;
import atlas.event.types.Priority;
import atlas.combat.BlockVerdict;
import atlas.events.LoadWorldEvent;
import atlas.events.TickEvent;
import atlas.module.modules.AutoWeapon;
import atlas.module.modules.BlockHit;
import atlas.module.modules.FlagDetector;
import atlas.module.modules.Logs;
import atlas.util.AsyncLog;
import atlas.util.Ping;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.client.C07PacketPlayerDigging;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.client.C09PacketHeldItemChange;
import net.minecraft.network.play.server.S09PacketHeldItemChange;
import net.minecraft.network.play.server.S19PacketEntityStatus;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;

public final class CombatLog {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final File LOG_DIR = new File("./config/Atlas/");

    static final long NEXT_MS = 900L;

    private static final int SETTLE_TICKS = 5;

    private static final double POINT_BLANK = 1.2;
    private static final byte HURT = 2;

    private static final long SERVER_MS = 50L;
    private static final int UNKNOWN = -1;

    private static final SwordTrace SWORD = new SwordTrace();
    private static final WeaponTrace WEAPON = new WeaponTrace();
    private static final CloseAimTrace CLOSE = new CloseAimTrace();
    private static final ConcurrentLinkedQueue<Long> HURTS = new ConcurrentLinkedQueue<Long>();
    private static final ConcurrentLinkedQueue<Attack> ATTACKS = new ConcurrentLinkedQueue<Attack>();
    private static volatile boolean on;

    private static volatile int slot = UNKNOWN;
    private static int tick;

    private final SimpleDateFormat lineStamp = new SimpleDateFormat("HH:mm:ss.SSS");
    private final List<Hit> open = new ArrayList<Hit>();
    private final HitTotals totals = new HitTotals();
    private File file;
    private float lastHealth;
    private long lastHit;

    private static final class Attack {
        final Entity target;
        final int slot;

        Attack(Entity target, int slot) {
            this.target = target;
            this.slot = slot;
        }
    }

    private static final class Hit {
        long at;
        long moment;
        long since;
        int left = SETTLE_TICKS;
        float before;
        float lowest;
        boolean sword;
        String from;
        String enemy;
        String weapon;
        float[][] costs;
        String module;
    }

    public static void sent(Packet<?> packet) {
        if (!on || mc.thePlayer == null) {
            return;
        }
        try {
            if (packet instanceof C09PacketHeldItemChange) {
                int now = ((C09PacketHeldItemChange) packet).getSlotId();
                if (now != slot) {
                    SWORD.down(System.currentTimeMillis());
                }
                slot = now;
            } else if (packet instanceof C08PacketPlayerBlockPlacement) {
                if (((C08PacketPlayerBlockPlacement) packet).getPlacedBlockDirection() == 255 && isSword(inSlot(slot))) {
                    SWORD.up(System.currentTimeMillis());
                }
            } else if (packet instanceof C07PacketPlayerDigging) {
                if (((C07PacketPlayerDigging) packet).getStatus() == C07PacketPlayerDigging.Action.RELEASE_USE_ITEM) {
                    SWORD.down(System.currentTimeMillis());
                }
            } else if (packet instanceof C02PacketUseEntity
                    && ((C02PacketUseEntity) packet).getAction() == C02PacketUseEntity.Action.ATTACK && mc.theWorld != null) {
                Entity target = ((C02PacketUseEntity) packet).getEntityFromWorld(mc.theWorld);
                if (target instanceof EntityLivingBase) {
                    ATTACKS.add(new Attack(target, slot));
                }
            }
        } catch (RuntimeException swallowed) {
            atlas.util.Swallowed.note("CombatLog.sent", swallowed);
        }
    }

    public static void received(Packet<?> packet) {
        if (!on || mc.thePlayer == null || mc.theWorld == null) {
            return;
        }
        try {
            if (packet instanceof S19PacketEntityStatus) {
                S19PacketEntityStatus status = (S19PacketEntityStatus) packet;
                if (status.getOpCode() == HURT && status.getEntity(mc.theWorld) == mc.thePlayer) {
                    HURTS.add(System.currentTimeMillis());
                }
            } else if (packet instanceof S09PacketHeldItemChange) {
                slot = ((S09PacketHeldItemChange) packet).getHeldItemHotbarIndex();
            }
        } catch (RuntimeException swallowed) {
            atlas.util.Swallowed.note("CombatLog.received", swallowed);
        }
    }

    private static ItemStack inSlot(int index) {
        return index < 0 || index > 8 ? mc.thePlayer.getHeldItem() : mc.thePlayer.inventory.getStackInSlot(index);
    }

    private static boolean isSword(ItemStack stack) {
        return stack != null && stack.getItem() instanceof ItemSword;
    }

    public static void weaponChanged(int waited, float drawn) {
        if (on) {
            WEAPON.changed(tick, waited, drawn);
        }
    }

    public static void turned(Entity target, float yaw, float pitch, float wanted, boolean keptYaw, boolean keptPitch) {
        if (!on || mc.thePlayer == null) {
            return;
        }
        double sideways = Math.hypot(target.posX - mc.thePlayer.posX, target.posZ - mc.thePlayer.posZ);
        if (sideways < POINT_BLANK) {
            CLOSE.turn(target.getEntityId(), target.getName(), sideways, mc.thePlayer.posY - target.posY, yaw, pitch,
                    wanted, keptYaw, keptPitch);
        }
    }

    @EventTarget(Priority.LOWEST)
    public void onTick(TickEvent event) {
        if (event.getType() != EventType.POST) {
            return;
        }
        boolean writing = Logs.writing() || FlagDetector.wantsHitsTaken();
        if (!writing || mc.thePlayer == null || mc.theWorld == null) {
            if (on && !writing) {
                this.forget();
            }
            on = writing;
            return;
        }
        float health = mc.thePlayer.getHealth() + mc.thePlayer.getAbsorptionAmount();
        if (!on) {
            on = true;
            slot = mc.thePlayer.inventory.currentItem;
            this.lastHealth = health;
        }
        this.hits(health);
        this.attacks();
        this.write("WEAPON", WEAPON.tick(tick));
        String close = CLOSE.tick(mc.thePlayer.rotationYaw, mc.thePlayer.rotationPitch);
        if (close != null) {
            this.write("CLOSE ", close);
        }
        this.lastHealth = health;
        tick++;
    }

    private void hits(float health) {
        Long arrived;
        while ((arrived = HURTS.poll()) != null) {
            Hit hit = new Hit();
            hit.at = arrived;
            hit.moment = arrived - Math.max(0, Ping.own()) - SERVER_MS;
            hit.since = this.lastHit == 0L ? Long.MAX_VALUE : arrived - this.lastHit;
            hit.before = this.lastHealth;
            hit.lowest = health;
            hit.sword = isSword(mc.thePlayer.getHeldItem());
            EntityPlayer enemy = nearest();
            hit.from = enemy == null ? "nobody near" : String.format("near %s %.1fm", enemy.getName(), mc.thePlayer.getDistanceToEntity(enemy));
            if (enemy != null) {
                ItemStack held = enemy.getHeldItem();
                hit.enemy = enemy.getName();
                hit.weapon = held == null ? "hand" : String.valueOf(Item.itemRegistry.getNameForObject(held.getItem()));
                hit.costs = BlockVerdict.ranges(enemy, mc.thePlayer);
            }
            BlockHit autoBlock = (BlockHit) Atlas.moduleManager.modules.get(BlockHit.class);
            hit.module = autoBlock == null ? "" : autoBlock.logState();
            this.lastHit = arrived;
            this.open.add(hit);
        }
        for (Iterator<Hit> it = this.open.iterator(); it.hasNext(); ) {
            Hit hit = it.next();
            hit.lowest = Math.min(hit.lowest, health);
            if (--hit.left <= 0) {
                it.remove();
                this.judge(hit);
            }
        }
    }

    private void judge(Hit hit) {
        boolean next = hit.since <= NEXT_MS;
        float cost = Math.max(0.0F, hit.before - hit.lowest);
        SwordTrace.Verdict verdict = SWORD.at(hit.moment);
        if (hit.sword) {
            this.totals.add(next, verdict.up, cost);
        }
        this.write(hit.at, "HIT   ", (next ? "next +" + hit.since + "ms" : "first") + " | " + hit.from
                + (cost > 0.0F ? String.format(" | -%.1f hp | ", cost) : " | no hp lost | ") + (hit.sword ? verdict.toString() : "no sword in hand")
                + " | ping " + Ping.own() + " | " + hit.module);
        if (hit.costs != null && cost > 0.0F) {
            long up = !hit.sword || !verdict.up ? -1L : verdict.after < 0L ? verdict.before : Math.min(verdict.before, verdict.after);
            FlagDetector.tookHit(hit.at, hit.enemy, hit.weapon, cost, hit.costs, up);
        }
    }

    private static EntityPlayer nearest() {
        EntityPlayer best = null;
        double least = 6.0;
        for (EntityPlayer player : mc.theWorld.playerEntities) {
            double distance = player == mc.thePlayer ? Double.MAX_VALUE : mc.thePlayer.getDistanceToEntity(player);
            if (distance < least) {
                least = distance;
                best = player;
            }
        }
        return best;
    }

    private void attacks() {
        AutoWeapon module = (AutoWeapon) Atlas.moduleManager.modules.get(AutoWeapon.class);
        Attack attack;
        while ((attack = ATTACKS.poll()) != null) {
            if (module == null || !module.isEnabled()) {
                continue;
            }
            int best = module.bestSlot();
            ItemStack held = inSlot(attack.slot);
            this.write("WEAPON", WEAPON.attack(attack.target.getEntityId(), attack.target.getName(), tick,
                    held == null ? "an empty hand" : held.getDisplayName().replaceAll("\u00a7.", ""),
                    best == -1 || best == attack.slot));
        }
    }

    @EventTarget(Priority.LOWEST)
    public void onWorld(LoadWorldEvent event) {
        List<String> last = new ArrayList<String>();
        WEAPON.end(last);
        this.write("WEAPON", last);
        String close = CLOSE.end();
        if (close != null) {
            this.write("CLOSE ", close);
        }
        if (on && (this.totals.any() || WEAPON.fights > 0 || CLOSE.times > 0)) {
            HitTimer timer = HitTimer.get();
            this.write("TOTAL ", this.totals + " | fights " + WEAPON.fights + ", first attack without the weapon "
                    + WEAPON.wrongFirst + ", " + WEAPON.wrongAttacks + " attacks before it"
                    + String.format(" | point-blank %d times, most in a tick %.1f yaw %.1f pitch", CLOSE.times,
                    CLOSE.worstYaw, CLOSE.worstPitch)
                    + " | ping " + Ping.own() + ", hit delay " + (timer == null ? -1L : timer.measured()));
        }
        this.forget();
    }

    private void forget() {
        SWORD.clear();
        WEAPON.clear();
        CLOSE.clear();
        HURTS.clear();
        ATTACKS.clear();
        this.open.clear();
        this.totals.clear();
        this.lastHit = 0L;
        this.lastHealth = 0.0F;
    }

    private void write(String kind, String line) {
        this.write(System.currentTimeMillis(), kind, line);
    }

    private void write(long at, String kind, String line) {
        if (!Logs.writing()) {
            return;
        }
        if (this.file == null) {
            this.file = new File(LOG_DIR, "combat-" + new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date()) + ".txt");
        }
        AsyncLog.append(this.file, this.lineStamp.format(new Date(at)) + "  " + kind + " " + line);
    }

    private void write(String kind, List<String> lines) {
        for (String line : lines) {
            this.write(kind, line);
        }
    }
}
