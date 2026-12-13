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

    private static final class Moving {
        double distance;
        UUID id;

        Moving(double distance, UUID id) {
            this.distance = distance;
            this.id = id;
        }
    }

    private static List<Moving> oldMovingOrder(List<Moving> things) {
        return things.stream().sorted((entity1, entity2) -> {
            if (entity1.distance < entity2.distance) {
                return 1;
            }
            if (entity1.distance > entity2.distance) {
                return -1;
            }
            return entity1.id.toString().compareTo(entity2.id.toString());
        }).collect(Collectors.toList());
    }

    private static void assertSameMoving(List<Moving> expected, List<Moving> actual) {
        assertEquals(expected.size(), actual.size());
        for (int i = 0; i < expected.size(); i++) {
            assertSame("index " + i, expected.get(i), actual.get(i));
        }
    }

    @Test
    public void rememberedOrderAlwaysMatchesAFreshSort() {
        Random random = new Random(11);
        EntitySort.Memo<Moving> memo = new EntitySort.Memo<>();
        List<Moving> things = new ArrayList<>();
        UUID shared = new UUID(1, 2);
        for (int step = 0; step < 3000; step++) {
            switch (random.nextInt(8)) {
                case 0:
                    things.add(new Moving(random.nextInt(10), random.nextInt(6) == 0 ? shared : UUID.randomUUID()));
                    break;
                case 1:
                    if (!things.isEmpty()) {
                        things.remove(random.nextInt(things.size()));
                    }
                    break;
                case 2:
                    if (!things.isEmpty()) {
                        things.get(random.nextInt(things.size())).distance = random.nextInt(10);
                    }
                    break;
                case 3:
                    if (!things.isEmpty()) {
                        things.get(random.nextInt(things.size())).id = random.nextBoolean() ? shared : UUID.randomUUID();
                    }
                    break;
                case 4:
                    if (things.size() > 1) {
                        java.util.Collections.swap(things, random.nextInt(things.size()), random.nextInt(things.size()));
                    }
                    break;
                case 5:
                    if (!things.isEmpty()) {
                        things.set(random.nextInt(things.size()), new Moving(random.nextInt(10), UUID.randomUUID()));
                    }
                    break;
                case 6:
                    memo.forget();
                    break;
                default:
                    // Nothing changed, as between two render passes of one frame.
                    break;
            }
            List<Moving> remembered = memo.farFirst(things, thing -> thing.distance, thing -> thing.id);
            assertSameMoving(oldMovingOrder(things), remembered);
            // Callers get their own list, so changing it must not change what the next call returns.
            remembered.clear();
        }
    }

    @Test
    public void secondCallWithNothingChangedSkipsTheSort() {
        int[] uuidStrings = {0};
        final class CountingId {
            final String text;

            CountingId(String text) {
                this.text = text;
            }

            @Override
            public String toString() {
                uuidStrings[0]++;
                return this.text;
            }
        }
        EntitySort.Memo<Object[]> memo = new EntitySort.Memo<>();
        List<Object[]> things = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            // All at one distance, so every comparison falls through to the UUID string.
            things.add(new Object[]{new CountingId(String.format("%02d", 39 - i))});
        }
        List<Object[]> first = memo.farFirst(things, thing -> 1.0, thing -> thing[0]);
        int afterFirst = uuidStrings[0];
        assertEquals(40, afterFirst);
        List<Object[]> second = memo.farFirst(things, thing -> 1.0, thing -> thing[0]);
        assertEquals("no comparisons on the second call", afterFirst, uuidStrings[0]);
        for (int i = 0; i < 40; i++) {
            assertSame(things.get(39 - i), first.get(i));
            assertSame(first.get(i), second.get(i));
        }
    }

    @Test
    public void aChangedDistanceIsNoticedEvenWhenItFlipsTheOrder() {
        EntitySort.Memo<Moving> memo = new EntitySort.Memo<>();
        List<Moving> things = new ArrayList<>();
        Moving a = new Moving(0.0, new UUID(0, 1));
        Moving b = new Moving(1.0, new UUID(0, 5));
        things.add(a);
        things.add(b);
        List<Moving> first = memo.farFirst(things, thing -> thing.distance, thing -> thing.id);
        assertSame(b, first.get(0));
        // NaN compares as neither nearer nor farther, so the UUID decides and a comes first.
        a.distance = Double.NaN;
        List<Moving> second = memo.farFirst(things, thing -> thing.distance, thing -> thing.id);
        assertSame(a, second.get(0));
        a.distance = -0.0;
        List<Moving> third = memo.farFirst(things, thing -> thing.distance, thing -> thing.id);
        assertSame(b, third.get(0));
        for (List<Moving> result : java.util.Arrays.asList(first, second, third)) {
            assertEquals(2, result.size());
        }
        assertSameMoving(oldMovingOrder(things), third);
    }
}
