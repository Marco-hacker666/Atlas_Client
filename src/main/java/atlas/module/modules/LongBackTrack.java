package atlas.module.modules;

import atlas.Atlas;
import atlas.event.EventTarget;
import atlas.event.types.EventType;
import atlas.event.types.Priority;
import atlas.events.AttackEvent;
import atlas.events.LoadWorldEvent;
import atlas.events.PacketEvent;
import atlas.events.Render3DEvent;
import atlas.events.TickEvent;
import atlas.mixin.IAccessorRenderManager;
import atlas.mixin.IAccessorS14PacketEntity;
import atlas.management.PacketHub;
import atlas.management.RawTrack;
import atlas.module.Module;
import atlas.module.extra.HeldArrivals;
import atlas.module.extra.PacketQueue;
import atlas.property.properties.BooleanProperty;
import atlas.property.properties.IntProperty;
import atlas.util.BestImage;
import atlas.util.RenderUtil;
import atlas.util.TeamUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S06PacketUpdateHealth;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.network.play.server.S13PacketDestroyEntities;
import net.minecraft.network.play.server.S14PacketEntity;
import net.minecraft.network.play.server.S18PacketEntityTeleport;
import net.minecraft.network.play.server.S19PacketEntityStatus;
import net.minecraft.util.AxisAlignedBB;

import java.util.ArrayList;
import java.util.List;

public class LongBackTrack extends Module {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final String NAME = "LongBackTrack";
    private static final double START = 4.0;
    private static final double REACH = 2.9;

    private static final long OVER_MS = 3000L;
    private static final double GONE = 12.0;
    private static final long PAUSE_MS = 250L;

    public final IntProperty maxFreeze = new IntProperty("max-freeze", 400, 100, 20000);
    public final BooleanProperty showReal = new BooleanProperty("show-real-position", true);

    private final HeldArrivals hold = new HeldArrivals(NAME, NAME, 20000L, "the opponent where he can still be hit");
    private final Object lock = new Object();
    private volatile Entity target;
    private volatile double x;
    private volatile double y;
    private volatile double z;
    private volatile boolean letGo;
    private volatile boolean behind;
    private volatile boolean withheld;
    private volatile float health = 20.0F;
    private volatile long lastHit;
    private volatile long ended;

    public LongBackTrack() {
        super(NAME, false, false, "Keeps the opponent within reach for a while after he has left it.");
    }

    private static boolean held(Class<? extends Module> other) {
        Module module = Atlas.moduleManager.modules.get(other);
        return module != null && module.isEnabled();
    }

    public static boolean shows(Entity entity) {
        LongBackTrack module = (LongBackTrack) Atlas.moduleManager.modules.get(LongBackTrack.class);
        return module != null && module.isEnabled() && module.target == entity && module.hold.isOn() && module.withheld;
    }

    @EventTarget(Priority.LOWEST)
    public void onAttack(AttackEvent event) {
        if (event.getTarget() == this.target) {
            this.lastHit = System.currentTimeMillis();
        } else if (this.target != null && event.getTarget() instanceof EntityPlayer && !event.isCancelled()) {
            this.letGo = true;
        }
        if (!this.isEnabled() || event.isCancelled() || this.target != null || !(event.getTarget() instanceof EntityPlayer) || mc.isSingleplayer()
                || System.currentTimeMillis() - this.ended < PAUSE_MS || mc.thePlayer.getDistanceToEntity(event.getTarget()) > START
                || TeamUtil.isFriend((EntityPlayer) event.getTarget()) || TeamUtil.isBot((EntityPlayer) event.getTarget())
                || held(BackTrack.class) || held(Scaffold.class) || Atlas.blinkManager.isBlinking() || PacketHub.holdingIncoming() != null) {
            return;
        }
        synchronized (this.lock) {
            Entity t = event.getTarget();
            this.newest(t, new double[]{t.serverPosX / 32.0, t.serverPosY / 32.0, t.serverPosZ / 32.0});
            this.health = mc.thePlayer.getHealth();
            this.letGo = false;
            this.lastHit = System.currentTimeMillis();
            this.behind = true;
            this.withheld = false;
            this.target = t;
            this.hold.begin(HeldArrivals.UNTIL_TOLD);
        }
    }

    @EventTarget(Priority.HIGHEST)
    public void onPacket(PacketEvent event) {
        if (event.getType() != EventType.RECEIVE || mc.thePlayer == null || mc.theWorld == null) {
            return;
        }
        synchronized (this.lock) {
            Entity t = this.target;
            if (t == null) {
                return;
            }
            Packet<?> packet = event.getPacket();
            if (packet instanceof S19PacketEntityStatus && ((S19PacketEntityStatus) packet).getEntity(mc.theWorld) == t) {
                return;
            }
            if (!this.hold.offer(event)) {
                return;
            }
            double[] now = moved(packet, t, this.x, this.y, this.z);
            if (now != null) {
                this.newest(t, now);
            } else if (packet instanceof S13PacketDestroyEntities) {
                for (int id : ((S13PacketDestroyEntities) packet).getEntityIDs()) {
                    if (id == t.getEntityId()) {
                        this.letGo = true;
                    }
                }
            } else if (packet instanceof S06PacketUpdateHealth) {
                this.health = ((S06PacketUpdateHealth) packet).getHealth();
                if (this.health <= 0.0F) {
                    this.letGo = true;
                }
            } else if (packet instanceof S08PacketPlayerPosLook) {
                this.letGo = true;
            }
        }
    }

    private static double[] moved(Packet<?> packet, Entity t, double x, double y, double z) {
        if (packet instanceof S14PacketEntity && ((IAccessorS14PacketEntity) packet).getEntityId() == t.getEntityId()) {
            S14PacketEntity move = (S14PacketEntity) packet;
            return new double[]{x + move.func_149062_c() / 32.0, y + move.func_149061_d() / 32.0, z + move.func_149064_e() / 32.0};
        }
        if (packet instanceof S18PacketEntityTeleport && ((S18PacketEntityTeleport) packet).getEntityId() == t.getEntityId()) {
            S18PacketEntityTeleport move = (S18PacketEntityTeleport) packet;
            return new double[]{move.getX() / 32.0, move.getY() / 32.0, move.getZ() / 32.0};
        }
        return null;
    }

    private void newest(Entity t, double[] otherwise) {
        double[] place = RawTrack.place(t.getEntityId());
        double[] now = place != null ? place : otherwise;
        this.x = now[0];
        this.y = now[1];
        this.z = now[2];
    }

    private double realDistance() {
        return mc.thePlayer.getDistance(this.x, this.y, this.z);
    }

    @EventTarget(Priority.HIGHEST)
    public void onTick(TickEvent event) {
        Entity t = this.target;
        if (event.getType() != EventType.PRE || t == null) {
            return;
        }
        if (mc.thePlayer == null || this.letGo || t.isDead || !this.hold.isOn() || othersHold() || Atlas.blinkManager.isBlinking()
                || System.currentTimeMillis() - this.lastHit > OVER_MS || this.realDistance() > GONE) {
            this.end();
        } else if (!this.behind || PacketQueue.allApplied()) {
            this.behind = false;
            this.follow(t);
        }
    }

    private static boolean othersHold() {
        String holder = PacketHub.holdingIncoming();
        return holder != null && !NAME.equals(holder);
    }

    private void follow(Entity t) {
        List<Packet<?>> kept = this.hold.packets();
        int old = Math.min(kept.size(), this.hold.olderThan(this.maxFreeze.getValue()));
        double[] at = {t.serverPosX / 32.0, t.serverPosY / 32.0, t.serverPosZ / 32.0};
        double shown = away(t, at);
        List<Integer> index = new ArrayList<Integer>();
        List<Double> far = new ArrayList<Double>();
        int due = 0;
        for (int i = 0; i < kept.size(); i++) {
            double[] next = moved(kept.get(i), t, at[0], at[1], at[2]);
            if (next != null) {
                at = next;
                index.add(i);
                far.add(away(t, at));
                due += i < old ? 1 : 0;
            }
        }
        double[] later = new double[far.size()];
        for (int i = 0; i < later.length; i++) {
            later[i] = far.get(i);
        }
        int in = BestImage.letIn(shown, later, due, REACH);
        boolean all = in == later.length && (in > 0 || shown <= REACH);
        this.withheld = in < later.length;
        int count = this.hold.whole(all ? kept.size() : Math.max(old, in == 0 ? 0 : index.get(in - 1) + 1));
        if (count > 0) {
            this.hold.letGo(count);
        }
    }

    private static double away(Entity t, double[] at) {
        double half = t.width / 2.0 + t.getCollisionBorderSize();
        double eye = mc.thePlayer.posY + mc.thePlayer.getEyeHeight();
        double dx = Math.max(0.0, Math.abs(at[0] - mc.thePlayer.posX) - half);
        double dz = Math.max(0.0, Math.abs(at[2] - mc.thePlayer.posZ) - half);
        double dy = Math.max(0.0, Math.max(at[1] - eye, eye - at[1] - t.height));
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private void end() {
        if (PacketQueue.insideTaskRun()) {
            this.letAllGo();
        } else {
            synchronized (this.lock) {
                this.letAllGo();
            }
        }
    }

    private void letAllGo() {
        this.hold.end();
        this.target = null;
        this.ended = System.currentTimeMillis();
    }

    @EventTarget
    public void onRender(Render3DEvent event) {
        Entity t = this.target;
        if (t == null || !this.showReal.getValue() || this.hold.size() == 0) {
            return;
        }
        IAccessorRenderManager at = (IAccessorRenderManager) mc.getRenderManager();
        double half = t.width / 2.0;
        AxisAlignedBB box = new AxisAlignedBB(this.x - half, this.y, this.z - half, this.x + half, this.y + t.height, this.z + half)
                .offset(-at.getRenderPosX(), -at.getRenderPosY(), -at.getRenderPosZ());
        RenderUtil.enableRenderState();
        RenderUtil.drawBoundingBox(box, 255, 90, 90, 220, 1.5F);
        RenderUtil.disableRenderState();
    }

    @EventTarget(whenDisabled = true)
    public void onLoadWorld(LoadWorldEvent event) {
        this.target = null;
        this.hold.forget();
    }

    @Override
    public void onDisabled() {
        this.end();
    }

    @Override
    public String[] getSuffix() {
        return this.target == null ? new String[]{""} : new String[]{String.format("&c%.1fs %.1fm %.0fhp", this.hold.age() / 1000.0, this.realDistance(), this.health)};
    }
}
