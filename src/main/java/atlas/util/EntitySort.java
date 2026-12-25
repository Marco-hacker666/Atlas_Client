package atlas.util;

import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;

public final class EntitySort {
    private EntitySort() {
    }

    private static final Memo<Entity> LAST = new Memo<>();

    public static List<Entity> farFirst(List<Entity> entities, RenderManager renderManager) {
        return LAST.farFirst(entities,
                entity -> renderManager.getDistanceToCamera(entity.posX, entity.posY, entity.posZ),
                Entity::getUniqueID);
    }

    public static void forget() {
        LAST.forget();
    }

    static final class Memo<T> {
        private Object[] entities;
        private long[] distanceBits;
        private Object[] ids;
        private Object[] sorted;

        synchronized List<T> farFirst(List<T> list, ToDoubleFunction<T> distance, Function<T, Object> idOf) {
            Object[] snapshot = list.toArray();
            int size = snapshot.length;
            long[] bits = new long[size];
            Object[] idsNow = new Object[size];
            Object[] lastEntities = this.entities;
            boolean same = lastEntities != null && lastEntities.length == size;
            for (int i = 0; i < size; i++) {
                @SuppressWarnings("unchecked")
                T entity = (T) snapshot[i];
                bits[i] = Double.doubleToRawLongBits(distance.applyAsDouble(entity));
                idsNow[i] = idOf.apply(entity);
                if (same && (lastEntities[i] != entity || this.distanceBits[i] != bits[i] || this.ids[i] != idsNow[i])) {
                    same = false;
                }
            }
            if (!same) {
                @SuppressWarnings("unchecked")
                Key<T>[] keys = new Key[size];
                for (int i = 0; i < size; i++) {
                    @SuppressWarnings("unchecked")
                    T entity = (T) snapshot[i];
                    Object id = idsNow[i];
                    keys[i] = new Key<>(entity, Double.longBitsToDouble(bits[i]), ignored -> id.toString());
                }
                if (keys.length > 1) {
                    Arrays.sort(keys, Key.FAR_FIRST);
                }
                Object[] order = new Object[size];
                for (int i = 0; i < size; i++) {
                    order[i] = keys[i].entity;
                }
                this.entities = snapshot;
                this.distanceBits = bits;
                this.ids = idsNow;
                this.sorted = order;
            }
            Object[] order = this.sorted;
            List<T> result = new ArrayList<>(order.length);
            for (Object entity : order) {
                @SuppressWarnings("unchecked")
                T typed = (T) entity;
                result.add(typed);
            }
            return result;
        }

        synchronized void forget() {
            this.entities = null;
            this.distanceBits = null;
            this.ids = null;
            this.sorted = null;
        }
    }

    static <T> List<T> farFirst(List<T> entities, ToDoubleFunction<T> distance, Function<T, String> uuid) {
        Object[] snapshot = entities.toArray();
        @SuppressWarnings("unchecked")
        Key<T>[] keys = new Key[snapshot.length];
        for (int i = 0; i < snapshot.length; i++) {
            @SuppressWarnings("unchecked")
            T entity = (T) snapshot[i];
            keys[i] = new Key<>(entity, distance.applyAsDouble(entity), uuid);
        }
        if (keys.length > 1) {
            Arrays.sort(keys, Key.FAR_FIRST);
        }
        List<T> sorted = new ArrayList<>(keys.length);
        for (Key<T> key : keys) {
            sorted.add(key.entity);
        }
        return sorted;
    }

    private static final class Key<T> {
        static final Comparator<Key<?>> FAR_FIRST = (key1, key2) -> {
            double dist1 = key1.distance;
            double dist2 = key2.distance;
            if (dist1 < dist2) {
                return 1;
            }
            if (dist1 > dist2) {
                return -1;
            }
            return key1.uuid().compareTo(key2.uuid());
        };

        final T entity;
        final double distance;
        private final Function<T, String> uuidOf;
        private String uuid;

        Key(T entity, double distance, Function<T, String> uuidOf) {
            this.entity = entity;
            this.distance = distance;
            this.uuidOf = uuidOf;
        }

        String uuid() {
            String value = this.uuid;
            if (value == null) {
                value = this.uuidOf.apply(this.entity);
                this.uuid = value;
            }
            return value;
        }
    }
}
