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
import atlas.module.Module;
import atlas.module.extra.HeldArrivals;
import atlas.module.extra.PacketQueue;
import atlas.property.properties.BooleanProperty;
import atlas.property.properties.FloatProperty;
import atlas.property.properties.IntProperty;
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
import net.minecraft.util.AxisAlignedBB;

/**
 * Stops the world as the opponent stands now and goes on hitting that image. An anticheat that works out from the
 * confirmations what the player sees takes it for a slow connection; the server itself only asks for six blocks to
 * where the opponent really is, which is read out of what is held back.
 */
public class LongBackTrack extends Module {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final String NAME = "LongBackTrack";
    private static final double START = 2.9;

    public final IntProperty maxFreeze = new IntProperty("max-freeze", 2000, 100, 20000);
    public final FloatProperty maxReal = new FloatProperty("max-real-distance", 5.5F, 3.0F, 5.7F);
    /** A real place that is this much nearer than the image makes the better image. */
    public final BooleanProperty swapImage = new BooleanProperty("swap-image", true);
    public final BooleanProperty showReal = new BooleanProperty("show-real-position", true);
    public final IntProperty pause = new IntProperty("pause", 250, 0, 2000);

    private final HeldArrivals hold = new HeldArrivals(NAME, NAME, 20000L, "the opponent as he stood");
    private final Object lock = new Object();
    private volatile Entity target;
    private volatile double x;
    private volatile double y;
    private volatile double z;
    private volatile boolean letGo;
    private volatile float health = 20.0F;
    private volatile long since;
    private volatile long ended;

    public LongBackTrack() {
        super(NAME, false, false, "Freezes the opponent where he stands and lets you go on hitting him there.");
    }

    private static boolean held(Class<? extends Module> other) {
        Module module = Atlas.moduleManager.modules.get(other);
        return module != null && module.isEnabled();
    }

    @EventTarget(Priority.LOWEST)
    public void onAttack(AttackEvent event) {
        if (!this.isEnabled() || event.isCancelled() || this.target != null || !(event.getTarget() instanceof EntityPlayer) || mc.isSingleplayer()
                || System.currentTimeMillis() - this.ended < this.pause.getValue() || mc.thePlayer.getDistanceToEntity(event.getTarget()) > START
                || TeamUtil.isFriend((EntityPlayer) event.getTarget()) || TeamUtil.isBot((EntityPlayer) event.getTarget())
                || held(BackTrack.class) || held(Scaffold.class) || Atlas.blinkManager.isBlinking() || PacketHub.holdingIncoming() != null) {
            return;
        }
        synchronized (this.lock) {
            Entity t = event.getTarget();
            this.x = t.serverPosX / 32.0;
            this.y = t.serverPosY / 32.0;
            this.z = t.serverPosZ / 32.0;
            this.health = mc.thePlayer.getHealth();
            this.letGo = false;
            this.since = System.currentTimeMillis();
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
            if (!this.hold.offer(event)) {
                return;
            }
            if (packet instanceof S14PacketEntity) {
                S14PacketEntity move = (S14PacketEntity) packet;
                // by its number: the world belongs to the other thread
                if (((IAccessorS14PacketEntity) move).getEntityId() == t.getEntityId()) {
                    this.x += move.func_149062_c() / 32.0;
                    this.y += move.func_149061_d() / 32.0;
                    this.z += move.func_149064_e() / 32.0;
                }
            } else if (packet instanceof S18PacketEntityTeleport) {
                S18PacketEntityTeleport move = (S18PacketEntityTeleport) packet;
                if (move.getEntityId() == t.getEntityId()) {
                    this.x = move.getX() / 32.0;
                    this.y = move.getY() / 32.0;
                    this.z = move.getZ() / 32.0;
                }
            } else if (packet instanceof S13PacketDestroyEntities) {
                for (int id : ((S13PacketDestroyEntities) packet).getEntityIDs()) {
                    this.letGo |= id == t.getEntityId();
                }
            } else if (packet instanceof S06PacketUpdateHealth) {
                this.health = ((S06PacketUpdateHealth) packet).getHealth();
                this.letGo |= this.health <= 0.0F;
            } else if (packet instanceof S08PacketPlayerPosLook) {
                this.letGo = true;
            }
        }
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
        if (mc.thePlayer == null || this.letGo || t.isDead || !this.hold.isOn() || othersHold() || System.currentTimeMillis() - this.since >= this.maxFreeze.getValue() || Atlas.blinkManager.isBlinking()
                || this.realDistance() > this.maxReal.getValue() || this.swapImage.getValue() && this.realDistance() < mc.thePlayer.getDistanceToEntity(t) - 0.8) {
            this.end();
        }
    }

    /** Somebody else holds what comes in: then his moves no longer pass here and the place would be wrong. */
    private static boolean othersHold() {
        String holder = PacketHub.holdingIncoming();
        return holder != null && !NAME.equals(holder);
    }

    private void end() {
        // inside a task the game holds the lock of its tasks, which the network thread asks for second
        if (PacketQueue.insideTaskRun()) {
            this.letAllGo();
        } else {
            synchronized (this.lock) {
                this.letAllGo();
            }
        }
    }

    /** The older packets are through before a new one can pass. */
    private void letAllGo() {
        this.hold.end();
        this.target = null;
        this.ended = System.currentTimeMillis();
    }

    @EventTarget
    public void onRender(Render3DEvent event) {
        Entity t = this.target;
        if (t == null || !this.showReal.getValue()) {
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
        return this.target == null ? new String[]{""} : new String[]{String.format("&c%.1fs %.1fm %.0fhp", (System.currentTimeMillis() - this.since) / 1000.0, this.realDistance(), this.health)};
    }
}
