package atlas.util;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;

public class EntitySortTest {

    private static final class Thing {
        final double distance;
        final UUID id;

        Thing(double distance, UUID id) {
            this.distance = distance;
            this.id = id;
        }
    }

    /** TeamUtil.getLoadedEntitiesSorted as it was, with the distance and UUID read on every comparison. */
    private static List<Thing> oldOrder(List<Thing> things) {
        return things.stream().sorted((entity1, entity2) -> {
            double dist1 = entity1.distance;
            double dist2 = entity2.distance;
            if (dist1 < dist2) {
                return 1;
            }
            if (dist1 > dist2) {
                return -1;
            }
            return entity1.id.toString().compareTo(entity2.id.toString());
        }).collect(Collectors.toList());
    }

    private static List<Thing> newOrder(List<Thing> things) {
        return EntitySort.farFirst(things, thing -> thing.distance, thing -> thing.id.toString());
    }

    private static void assertSameOrder(List<Thing> expected, List<Thing> actual) {
        assertEquals(expected.size(), actual.size());
        for (int i = 0; i < expected.size(); i++) {
            assertSame("index " + i, expected.get(i), actual.get(i));
        }
    }

    @Test
    public void sameOrderAsTheOldStreamSort() {
        Random random = new Random(7);
        for (int round = 0; round < 300; round++) {
            int size = random.nextInt(200);
            List<Thing> things = new ArrayList<>();
            UUID shared = new UUID(random.nextLong(), random.nextLong());
            for (int i = 0; i < size; i++) {
                // Few distinct distances so ties, and some shared UUIDs so full ties, both come up often.
                double distance = random.nextInt(12) * 1.5;
                UUID id = random.nextInt(8) == 0 ? shared : new UUID(random.nextLong(), random.nextLong());
                things.add(new Thing(distance, id));
            }
            if (size > 3) {
                things.add(things.get(1));
            }
            assertSameOrder(oldOrder(things), newOrder(things));
        }
    }

    @Test
    public void emptyAndSingleLists() {
        assertEquals(0, newOrder(new ArrayList<>()).size());
        List<Thing> one = new ArrayList<>();
        one.add(new Thing(3.0, UUID.randomUUID()));
        assertSameOrder(oldOrder(one), newOrder(one));
    }

    @Test
    public void readsEachDistanceOnce() {
        List<Thing> things = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            things.add(new Thing(i % 5, UUID.randomUUID()));
        }
        int[] reads = {0};
        EntitySort.farFirst(things, thing -> {
            reads[0]++;
            return thing.distance;
        }, thing -> thing.id.toString());
        assertEquals(50, reads[0]);
    }
}
