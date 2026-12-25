package atlas.util;

import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.client.C07PacketPlayerDigging;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.client.C0APacketAnimation;
import net.minecraft.network.play.client.C0BPacketEntityAction;
import net.minecraft.network.play.client.C13PacketPlayerAbilities;

import java.util.ArrayDeque;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

public final class ActionLedger {
    private static final long RETENTION_MS = 15000L;
    private static final int CAP = 512;

    private static final ArrayDeque<Record> ENTRIES = new ArrayDeque<Record>();
    private static final Object LOCK = new Object();

    private static final java.util.Map<String, Integer> DONE = new java.util.HashMap<String, Integer>();
    private static final ArrayDeque<Record> COUNTED = new ArrayDeque<Record>();

    private ActionLedger() {
    }

    public static final class Record {
        public final long at;
        public final String module;
        public final String kind;
        public final int count;

        Record(String module, String kind, int count) {
            this.at = System.currentTimeMillis();
            this.module = module;
            this.kind = kind;
            this.count = count;
        }
    }

    public static void note(String module, String kind) {
        note(module, kind, 1);
    }

    public static void note(String module, String kind, int count) {
        if (module == null || count <= 0) {
            return;
        }
        synchronized (LOCK) {
            keep(ENTRIES, new Record(module, kind, count));
        }
    }

    private static void keep(ArrayDeque<Record> entries, Record record) {
        entries.addLast(record);
        DONE.merge(record.module + " " + record.kind, record.count, Integer::sum);
        long cutoff = System.currentTimeMillis() - RETENTION_MS;
        while (entries.size() > CAP || entries.peekFirst().at < cutoff) {
            entries.removeFirst();
        }
    }

    public static void count(String module, String what) {
        synchronized (LOCK) {
            keep(COUNTED, new Record(module, what, 1));
        }
    }

    public static java.util.Map<String, Integer> done(long at) {
        synchronized (LOCK) {
            java.util.Map<String, Integer> done = new java.util.HashMap<String, Integer>(DONE);
            takeBack(done, ENTRIES, at);
            takeBack(done, COUNTED, at);
            return done;
        }
    }

    private static void takeBack(java.util.Map<String, Integer> done, ArrayDeque<Record> entries, long at) {
        for (java.util.Iterator<Record> it = entries.descendingIterator(); it.hasNext(); ) {
            Record record = it.next();
            if (record.at <= at) {
                return;
            }
            done.merge(record.module + " " + record.kind, -record.count, Integer::sum);
        }
    }

    public static String callerModule() {
        return callerModuleExcept(null);
    }

    public static String callerModuleExcept(String self) {
        Throwable here = new Throwable();
        if (FRAME_DEPTH != null) {
            String found = walkFrames(here, self);
            if (found != NOT_WALKED) {
                return found;
            }
        }
        StackTraceElement[] stack = here.getStackTrace();
        for (StackTraceElement frame : stack) {
            String module = moduleOf(frame.getClassName(), self);
            if (module != null) {
                return module;
            }
        }
        return null;
    }

    static String moduleOf(String name, String self) {
        if (!name.startsWith("atlas.module.modules.")) {
            return null;
        }
        String simple = name.substring("atlas.module.modules.".length());

        int inner = simple.indexOf('$');
        String module = inner < 0 ? simple : simple.substring(0, inner);
        if (module.equals(self)) {
            return null;
        }
        return module;
    }

    private static final String NOT_WALKED = new String("not walked");
    private static final java.lang.invoke.MethodHandle FRAME_DEPTH;
    private static final java.lang.invoke.MethodHandle FRAME_AT;

    static {
        java.lang.invoke.MethodHandle depth = null;
        java.lang.invoke.MethodHandle at = null;
        if ("1.8".equals(System.getProperty("java.specification.version"))) {
            try {
                Object access = Class.forName("sun.misc.SharedSecrets").getMethod("getJavaLangAccess").invoke(null);
                Class<?> type = Class.forName("sun.misc.JavaLangAccess");
                java.lang.invoke.MethodHandles.Lookup lookup = java.lang.invoke.MethodHandles.publicLookup();
                depth = lookup.unreflect(type.getMethod("getStackTraceDepth", Throwable.class)).bindTo(access)
                        .asType(java.lang.invoke.MethodType.methodType(int.class, Throwable.class));
                at = lookup.unreflect(type.getMethod("getStackTraceElement", Throwable.class, int.class)).bindTo(access)
                        .asType(java.lang.invoke.MethodType.methodType(StackTraceElement.class, Throwable.class, int.class));
            } catch (Throwable t) {
                depth = null;
                at = null;
            }
        }
        FRAME_DEPTH = at == null ? null : depth;
        FRAME_AT = at;
    }

    static String walkFrames(Throwable here, String self) {
        try {
            int depth = (int) FRAME_DEPTH.invokeExact(here);
            for (int i = 0; i < depth; i++) {
                StackTraceElement frame = (StackTraceElement) FRAME_AT.invokeExact(here, i);
                String module = moduleOf(frame.getClassName(), self);
                if (module != null) {
                    return module;
                }
            }
            return null;
        } catch (Throwable t) {
            return NOT_WALKED;
        }
    }

    static boolean framesWalkable() {
        return FRAME_DEPTH != null;
    }

    public static boolean isAttributable(Packet<?> packet) {
        return packet instanceof C02PacketUseEntity
                || packet instanceof C07PacketPlayerDigging
                || packet instanceof C08PacketPlayerBlockPlacement
                || packet instanceof C0APacketAnimation
                || packet instanceof C0BPacketEntityAction
                || packet instanceof C13PacketPlayerAbilities;
    }

    public static boolean cancelMatters(Packet<?> packet) {
        return CANCEL_MATTERS.get(packet.getClass());
    }

    private static final ClassValue<Boolean> CANCEL_MATTERS = new ClassValue<Boolean>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            return cancelMattersFor(type.getSimpleName());
        }
    };

    static boolean cancelMattersFor(String name) {
        for (String cosmetic : COSMETIC) {
            if (name.startsWith(cosmetic)) {
                return false;
            }
        }
        return true;
    }

    private static final String[] COSMETIC = {
            "S03PacketTimeUpdate", "S2BPacketChangeGameState", "S29PacketSoundEffect",
            "S02PacketChat", "S38PacketPlayerListItem", "S3APacketTabComplete",
            "S3BPacketScoreboardObjective", "S3CPacketUpdateScore", "S3DPacketDisplayScoreboard",
            "S3EPacketTeams", "S45PacketTitle", "S47PacketPlayerListHeaderFooter",
            "S2APacketParticles", "S28PacketEffect", "S24PacketBlockAction",
            "S25PacketBlockBreakAnim", "S1CPacketEntityMetadata", "S04PacketEntityEquipment"
    };

    public static String holdKind(Packet<?> packet, boolean send) {
        if (packet instanceof C0APacketAnimation) {
            return "held-swing";
        }
        if (packet instanceof C02PacketUseEntity) {
            return "held-attack";
        }
        if (send) {
            return "held-send";
        }
        if (packet instanceof net.minecraft.network.play.server.S08PacketPlayerPosLook
                || packet instanceof net.minecraft.network.play.server.S27PacketExplosion) {
            return "held-self";
        }
        if (packet instanceof net.minecraft.network.play.server.S12PacketEntityVelocity) {
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
            if (mc != null && mc.thePlayer != null
                    && ((net.minecraft.network.play.server.S12PacketEntityVelocity) packet).getEntityID()
                    == mc.thePlayer.getEntityId()) {
                return "held-self";
            }
        }
        return "held-recv";
    }

    public static java.util.List<Record> records(long millis) {
        long cutoff = System.currentTimeMillis() - millis;
        java.util.List<Record> out = new java.util.ArrayList<Record>();
        synchronized (LOCK) {
            for (Record record : ENTRIES) {
                if (record.at >= cutoff) {
                    out.add(record);
                }
            }
        }
        return out;
    }

    public static String kindOf(Packet<?> packet) {
        if (packet instanceof C02PacketUseEntity) {
            return "attack";
        }
        if (packet instanceof C07PacketPlayerDigging) {
            return "dig";
        }
        if (packet instanceof C08PacketPlayerBlockPlacement) {
            return "place";
        }
        if (packet instanceof C0APacketAnimation) {
            return "swing";
        }
        if (packet instanceof C0BPacketEntityAction) {
            return "action";
        }
        return "packet";
    }

    public static Map<String, Integer> within(long millis) {
        Map<String, Integer> counts = new LinkedHashMap<String, Integer>();
        long cutoff = System.currentTimeMillis() - millis;
        synchronized (LOCK) {
            for (Record entry : ENTRIES) {
                if (entry.at < cutoff) {
                    continue;
                }
                Integer seen = counts.get(entry.module);
                counts.put(entry.module, seen == null ? entry.count : seen + entry.count);
            }
        }
        return counts;
    }

    public static String summary(long millis, int max) {
        Map<String, Integer> counts = within(millis);
        if (counts.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        int printed = 0;
        while (printed < max && !counts.isEmpty()) {
            String best = null;
            int bestCount = 0;
            for (Map.Entry<String, Integer> entry : counts.entrySet()) {
                if (entry.getValue() > bestCount) {
                    best = entry.getKey();
                    bestCount = entry.getValue();
                }
            }
            if (best == null) {
                break;
            }
            counts.remove(best);
            if (printed > 0) {
                sb.append(' ');
            }
            sb.append(best).append('x').append(bestCount);
            printed++;
        }
        return sb.toString();
    }

    public static String kindsFor(String module, long millis) {
        StringBuilder sb = new StringBuilder();
        long cutoff = System.currentTimeMillis() - millis;
        synchronized (LOCK) {
            Iterator<Record> it = ENTRIES.iterator();
            while (it.hasNext()) {
                Record entry = it.next();
                if (entry.at < cutoff || !module.equals(entry.module)) {
                    continue;
                }
                if (sb.indexOf(entry.kind) < 0) {
                    if (sb.length() > 0) {
                        sb.append('/');
                    }
                    sb.append(entry.kind);
                }
            }
        }
        return sb.toString();
    }

    public static void clear() {
        synchronized (LOCK) {
            ENTRIES.clear();
        }
    }
}
