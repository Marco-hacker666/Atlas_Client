package atlas.util;

import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;

/**
 * The far-to-near order that TeamUtil.getLoadedEntitiesSorted has always used: farther from the camera
 * first, ties broken by the UUID string. The old comparator asked the render manager for both distances
 * and built both UUID strings on every comparison. Here each entity's distance is read once and its UUID
 * string is built once, the first time a tie needs it. The comparisons give the same answers in the same
 * order, and Arrays.sort is the same stable sort that Stream.sorted uses, so the list comes out the same.
 */
public final class EntitySort {
    private EntitySort() {
    }

    public static List<Entity> farFirst(List<Entity> entities, RenderManager renderManager) {
        return farFirst(entities,
                entity -> renderManager.getDistanceToCamera(entity.posX, entity.posY, entity.posZ),
                entity -> entity.getUniqueID().toString());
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
