package atlas.util;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PushStoreTest {
    private static PushStore<String> two() {
        PushStore<String> store = new PushStore<String>();
        store.velocity("a", 0.0, 0.36, 0.4, 1000L);
        store.behind("a1", 1001L);
        store.behind("a2", 1050L);
        store.velocity("b", 0.0, 0.36, 0.4, 2000L);
        store.behind("b1", 2001L);
        return store;
    }

    @Test
    public void onePushAtATimeWithWhatWaitedBehindIt() {
        PushStore<String> store = two();
        assertEquals(2, store.pushes());
        assertEquals(1000L, store.oldest());
        assertEquals(Arrays.asList("a", "a1", "a2"), store.next());
        assertEquals(1, store.pushes());
        assertEquals(2000L, store.oldest());
        assertEquals(Arrays.asList("b", "b1"), store.next());
        assertTrue(store.isEmpty());
        assertEquals(Collections.<String>emptyList(), store.next());
        assertEquals(0L, store.oldest());
    }

    @Test
    public void theTransactionAheadOfAPushStaysWithIt() {
        PushStore<String> store = new PushStore<String>();
        store.behind("lead a", 999L);
        store.velocity("a", 0.0, 0.36, 0.4, 1000L);
        store.behind("after a", 1000L);
        store.behind("tick", 1050L);
        store.behind("lead b", 1599L);
        store.velocity("b", 0.0, 0.36, 0.4, 1600L);
        store.behind("after b", 1601L);
        assertEquals(Arrays.asList("lead a", "a", "after a", "tick"), store.next());
        assertEquals(Arrays.asList("lead b", "b", "after b"), store.next());
        assertTrue(store.isEmpty());
    }

    @Test
    public void allOfItKeepsTheOrder() {
        PushStore<String> store = two();
        assertEquals(Arrays.asList("a", "a1", "a2", "b", "b1"), store.all());
        assertEquals(0, store.pushes());
        assertTrue(store.isEmpty());
    }

    @Test
    public void aBlastIsOnePushThoughItIsToldTwice() {
        PushStore<String> store = new PushStore<String>();
        store.blast("s27", 0.0, 0.75, 0.46, 1000L);
        store.behind("t", 1001L);
        assertEquals(PushStore.Kind.PUSH, store.velocity("s12", 0.0, 0.67, 0.46, 1020L));
        store.velocity("hit", 0.0, 0.36, 0.4, 1040L);
        assertEquals(2, store.pushes());
        assertEquals(Arrays.asList("s27", "t", "s12"), store.next());
        assertEquals(Collections.singletonList("hit"), store.next());
    }

    @Test
    public void aBurnIsNoPushAndNeverEndsTheFlightByItself() {
        PushStore<String> store = new PushStore<String>();
        store.velocity("a", 0.0, 0.36, 0.4, 1000L);
        assertEquals(PushStore.Kind.EMPTY, store.velocity("burn", 0.0, -0.0784, 0.0, 1500L));
        store.behind("t", 1501L);
        store.velocity("b", 0.0, 0.36, 0.4, 2000L);
        assertEquals(2, store.pushes());
        assertEquals("the burn stays behind", Collections.singletonList("a"), store.next());
        assertEquals("and goes with the push that overwrites it", Arrays.asList("burn", "t", "b"), store.next());
        assertTrue(store.isEmpty());
    }

    @Test
    public void aBurnLeftOverIsStillThereToBeAnswered() {
        PushStore<String> store = new PushStore<String>();
        store.velocity("a", 0.0, 0.36, 0.4, 1000L);
        store.velocity("burn", 0.0, -0.0784, 0.0, 1500L);
        store.next();
        assertEquals(0, store.pushes());
        assertFalse(store.isEmpty());
        assertEquals(Collections.singletonList("burn"), store.all());
    }

    @Test
    public void aPushTheAnticheatSpoiledIsTold() {
        PushStore<String> store = new PushStore<String>();
        assertEquals("alone it is a weak push", PushStore.Kind.PUSH, store.kindOf(0.0, 0.0, 0.2));
        store.velocity("a", 0.0, 0.361, 0.4, 1000L);
        store.velocity("b", 0.0, 0.361, 0.4, 1600L);
        assertEquals(PushStore.Kind.SPOILED, store.velocity("c", 0.0, 0.0, 0.2, 2200L));
        assertEquals(2, store.pushes());
        assertEquals("the server counts it too", 3, store.velocities());
        store.next();
        assertEquals(1, store.pushes());
        assertEquals(2, store.velocities());

        PushStore<String> flat = new PushStore<String>();
        flat.velocity("a", 0.4, 0.0, 0.0, 1000L);
        assertEquals(PushStore.Kind.PUSH, flat.velocity("b", 0.4, 0.0, 0.0, 1600L));
    }

    @Test
    public void dueWhenTheNextStepWouldLoseHeight() {
        assertFalse("rising", PushStore.due(60.0, 0.1, 60.5));
        assertFalse("falling, still above", PushStore.due(60.6, -0.3, 60.0));
        assertTrue(PushStore.due(60.2, -0.3, 60.0));
        assertTrue("already below", PushStore.due(58.0, -0.1, 60.0));
    }

    @Test
    public void behindTheLastPushOnlyItsOwnConfirmationGoes() {
        PushStore<String> store = two();
        assertEquals("not the last one: everything up to the next", Arrays.asList("a", "a1", "a2"), store.next(item -> true));
        store.behind("c near", 2050L);
        store.behind("move", 2080L);
        store.behind("c1", 2100L);
        store.behind("c2", 2150L);
        assertEquals(Arrays.asList("b", "b1", "c near", "move", "c1"), store.next(item -> item.startsWith("c")));
        assertEquals(0, store.pushes());
        assertFalse("the rest waits", store.isEmpty());
        assertEquals(Collections.singletonList("c2"), store.all());
    }

    @Test
    public void aBlastAndTheVelocityBehindItStayTogether() {
        PushStore<String> store = new PushStore<String>();
        store.blast("blast", 0.0, 0.0, 0.0, 1000L);
        store.behind("c1", 1001L);
        store.velocity("velocity", 0.0, 1.0, 1.0, 1040L);
        store.behind("c2", 1041L);
        store.behind("c3", 1090L);
        store.behind("c4", 1140L);
        assertEquals(Arrays.asList("blast", "c1", "velocity", "c2", "c3"), store.next(item -> item.startsWith("c")));
    }

    @Test
    public void aPairChangesOnlyItsOwnBlast() {
        PushStore<String> store = new PushStore<String>();
        store.velocity("older", 0.0, 1.005, 0.0, 1000L);
        store.blast("blast", 0.0, 0.0, 0.0, 1000L);
        store.velocity("its velocity", 0.0, 0.2, 0.5, 1000L);
        assertEquals(2, store.pushes());
        assertEquals(1.005, store.list().get(0)[2], 0.0);
        assertEquals(0.2, store.list().get(1)[2], 0.0);
        assertEquals(0.5, store.list().get(1)[3], 0.0);
    }
}
