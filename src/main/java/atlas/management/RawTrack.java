package atlas.management;

import atlas.mixin.IAccessorS14PacketEntity;
import atlas.util.DiagNotes;
import atlas.util.Ping;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.server.S0CPacketSpawnPlayer;
import net.minecraft.network.play.server.S12PacketEntityVelocity;
import net.minecraft.network.play.server.S13PacketDestroyEntities;
import net.minecraft.network.play.server.S14PacketEntity;
import net.minecraft.network.play.server.S18PacketEntityTeleport;

import java.util.ArrayDeque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class RawTrack {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final Map<Integer, int[]> PLACES = new ConcurrentHashMap<Integer, int[]>();
    private static final int KEEP = 200;
    private static volatile int watched = Integer.MIN_VALUE;
    private static final ArrayDeque<double[]> PATH = new ArrayDeque<double[]>();

    public static final KnockbackModel KNOCKBACK = new KnockbackModel();

    private static String server;
    private static KnockbackMemory memory;
    private static final long SAVE_EVERY_MS = 30000L;
    private static long savedAt;

    private static final ArrayDeque<double[]> STEPS = new ArrayDeque<double[]>();

    private static final double ATTACKER = 5.0;

    private RawTrack() {
    }

    public static void clear() {
        PLACES.clear();
        synchronized (STEPS) {
            STEPS.clear();
        }
        stop();
    }

    public static void sent(Packet<?> packet) {
        if (packet instanceof C03PacketPlayer && ((C03PacketPlayer) packet).isMoving()) {
            C03PacketPlayer step = (C03PacketPlayer) packet;
            synchronized (STEPS) {
                STEPS.addLast(new double[]{System.currentTimeMillis(), step.getPositionX(), step.getPositionZ()});
                if (STEPS.size() > 60) {
                    STEPS.removeFirst();
                }
            }
        }
    }

    private static void taken(S12PacketEntityVelocity push) {
        double x = push.getMotionX() / 8000.0;
        double z = push.getMotionZ() / 8000.0;
        double across = Math.hypot(x, z);
        here();
        int ping = Ping.known();
        if (across < 0.5 || across > 1.4 || ping < 0) {
            return;
        }

        long then = System.currentTimeMillis() - ping - 25L;
        double[] at = null;
        synchronized (STEPS) {
            for (double[] step : STEPS) {
                if (step[0] <= then) {
                    at = step;
                }
            }
        }
        if (at == null) {
            return;
        }
        int[] attacker = null;
        double nearest = Double.MAX_VALUE;
        double second = Double.MAX_VALUE;
        for (int[] place : PLACES.values()) {
            double far = Math.hypot(place[0] / 32.0 - at[1], place[2] / 32.0 - at[2]);
            if (far < nearest) {
                second = nearest;
                nearest = far;
                attacker = place;
            } else {
                second = Math.min(second, far);
            }
        }
        if (attacker == null || nearest > ATTACKER || nearest < 0.4 || second < nearest + 1.5) {
            return;
        }
        double line = yaw(at[1] - attacker[0] / 32.0, at[2] - attacker[2] / 32.0);
        double lookOff = wrap(attacker[3] * 360.0 / 256.0 - line);
        double pushOff = wrap(yaw(x, z) - line);
        KNOCKBACK.taken(lookOff, pushOff, across, push.getMotionY() / 8000.0);
        double[] slope = KNOCKBACK.slope();
        DiagNotes.note("Knockback", String.format("taken %.2f up %.2f from %.1fm: pushed %.0f off the line, attacker looked %.0f off"
                + " | slope %.2f +-%.2f of %.0f hits: %s", across, push.getMotionY() / 8000.0, nearest, pushOff, lookOff,
                slope[0], slope[1], slope[2], KNOCKBACK.source()));
        remember();
    }

    public static synchronized String here() {
        net.minecraft.client.multiplayer.ServerData data = mc.getCurrentServerData();
        String now = KnockbackMemory.name(data == null ? null : data.serverIP);
        if (now.equals(server)) {
            return now;
        }
        if (memory == null) {
            memory = new KnockbackMemory(new java.io.File("./config/Atlas/knockback.txt"));
            memory.load();
            Shutdown.register(Shutdown.Stage.SAVE_STATE, "Knockback", RawTrack::saveNow);
        } else if (server != null) {
            memory.put(server, KNOCKBACK.hits());
        }
        server = now;
        KnockbackMemory.Hits known = memory.get(now);
        if (known == null) {
            KNOCKBACK.clear();
        } else {
            KNOCKBACK.restore(known);
            DiagNotes.note("Knockback", String.format("remembered for %s: %d telling hits, follows %s", now, known.looks.length,
                    KNOCKBACK.source()));
        }
        return now;
    }

    private static synchronized void remember() {
        long now = System.currentTimeMillis();
        if (memory == null || server.isEmpty() || now - savedAt < SAVE_EVERY_MS) {
            return;
        }
        savedAt = now;
        Thread saving = new Thread(RawTrack::saveNow, "Atlas-Knockback");
        saving.setDaemon(true);
        saving.start();
    }

    private static void saveNow() {
        KnockbackMemory to;
        synchronized (RawTrack.class) {
            to = memory;
            if (to == null || server == null) {
                return;
            }
            to.put(server, KNOCKBACK.hits());
        }
        to.save();
    }

    private static double yaw(double dx, double dz) {
        return Math.toDegrees(Math.atan2(dz, dx)) - 90.0;
    }

    private static double wrap(double degrees) {
        double d = degrees % 360.0;
        return d >= 180.0 ? d - 360.0 : d < -180.0 ? d + 360.0 : d;
    }

    public static void watch(int id) {
        synchronized (PATH) {
            PATH.clear();
            watched = id;
        }
    }

    public static void stop() {
        synchronized (PATH) {
            PATH.clear();
            watched = Integer.MIN_VALUE;
        }
    }

    public static double[][] path() {
        synchronized (PATH) {
            return PATH.toArray(new double[0][]);
        }
    }

    public static double[] place(int id) {
        int[] at = PLACES.get(id);
        return at == null ? null : new double[]{at[0] / 32.0, at[1] / 32.0, at[2] / 32.0};
    }

    public static void received(Packet<?> packet) {
        try {
            if (packet instanceof S14PacketEntity) {
                S14PacketEntity move = (S14PacketEntity) packet;
                int id = ((IAccessorS14PacketEntity) move).getEntityId();
                int[] at = PLACES.get(id);
                if (at == null) {
                    Entity entity = mc.theWorld == null ? null : mc.theWorld.getEntityByID(id);
                    if (!(entity instanceof EntityPlayer)) {
                        return;
                    }
                    at = new int[]{entity.serverPosX, entity.serverPosY, entity.serverPosZ, (int) (entity.rotationYaw * 256.0F / 360.0F)};
                }
                moved(id, at[0] + move.func_149062_c(), at[1] + move.func_149061_d(), at[2] + move.func_149064_e(),
                        move.func_149060_h() ? move.func_149066_f() : at[3]);
            } else if (packet instanceof S18PacketEntityTeleport) {
                S18PacketEntityTeleport to = (S18PacketEntityTeleport) packet;
                if (PLACES.containsKey(to.getEntityId()) || to.getEntityId() == watched) {
                    moved(to.getEntityId(), to.getX(), to.getY(), to.getZ(), to.getYaw());
                }
            } else if (packet instanceof S0CPacketSpawnPlayer) {
                S0CPacketSpawnPlayer spawn = (S0CPacketSpawnPlayer) packet;
                moved(spawn.getEntityID(), spawn.getX(), spawn.getY(), spawn.getZ(), spawn.getYaw());
            } else if (packet instanceof S13PacketDestroyEntities) {
                for (int gone : ((S13PacketDestroyEntities) packet).getEntityIDs()) {
                    PLACES.remove(gone);
                }
            } else if (packet instanceof S12PacketEntityVelocity && mc.thePlayer != null
                    && ((S12PacketEntityVelocity) packet).getEntityID() == mc.thePlayer.getEntityId()) {
                taken((S12PacketEntityVelocity) packet);
            }
        } catch (RuntimeException swallowed) {
            atlas.util.Swallowed.note("RawTrack.received", swallowed);
        }
    }

    private static void moved(int id, int x, int y, int z, int yaw) {
        PLACES.put(id, new int[]{x, y, z, yaw});
        if (id == watched) {
            synchronized (PATH) {
                PATH.addLast(new double[]{System.currentTimeMillis(), x / 32.0, y / 32.0, z / 32.0});
                if (PATH.size() > KEEP) {
                    PATH.removeFirst();
                }
            }
        }
    }
}
