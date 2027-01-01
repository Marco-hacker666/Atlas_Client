package atlas.util;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;

public class LateArrivalsTest {
    private long now;
    private final LateArrivals<String> line = new LateArrivals<String>(() -> this.now);

    private void in(long at, String item) {
        this.now = at;
        this.line.add(item, item.startsWith("T"));
    }

    private List<String> out(long at, long delay) {
        this.now = at;
        this.line.round();
        List<String> out = new ArrayList<String>();
        String next;
        while ((next = this.line.next(delay)) != null) {
            out.add(next);
        }
        return out;
    }

    @Test
    public void whatCameBehindAConfirmationGoesWithIt() {
        this.in(0, "a");
        this.in(10, "T1");
        this.in(30, "b");
        this.in(40, "c");
        this.in(45, "T2");
        this.in(46, "d");
        assertEquals("not yet", new ArrayList<String>(), this.out(99, 100));
        assertEquals(Arrays.asList("a", "T1", "b", "c"), this.out(110, 100));
        assertEquals(Arrays.asList("T2", "d"), this.out(150, 100));
    }

    @Test
    public void laterOnesWait() {
        this.in(0, "T1");
        assertEquals(Arrays.asList("T1"), this.out(100, 100));
        this.in(101, "b");
        assertEquals(new ArrayList<String>(), this.out(102, 100));
        assertEquals(Arrays.asList("b"), this.out(201, 100));
        this.in(210, "c");
        this.in(211, "T2");
        assertEquals("all at once in the end", Arrays.asList("c", "T2"), this.out(212, 0));
        assertEquals(0, this.line.size());
    }

    @Test
    public void takenOneByOneWhateverTheTime() {
        LateArrivals<String> line = new LateArrivals<String>(() -> 0L);
        line.add("a", true);
        line.add("b", false);
        org.junit.Assert.assertEquals(java.util.Arrays.asList("a", "b"), line.all());
        org.junit.Assert.assertEquals("a", line.take());
        org.junit.Assert.assertEquals("b", line.take());
        org.junit.Assert.assertNull(line.take());
        org.junit.Assert.assertEquals(0, line.size());
    }

    @Test
    public void howManyHaveWaitedThatLong() {
        this.in(0, "a");
        this.in(10, "b");
        this.in(300, "c");
        this.now = 400;
        assertEquals(1, this.line.olderThan(400));
        this.now = 410;
        assertEquals(2, this.line.olderThan(400));
        this.now = 700;
        assertEquals(3, this.line.olderThan(400));
        this.line.clear();
        assertEquals(0, this.line.olderThan(0));
    }

    @Test
    public void whatCameAtOnceIsNotTakenApart() {
        this.in(0, "T1");
        this.in(1, "speed");
        this.in(50, "move");
        this.in(57, "T2");
        this.in(100, "T3");
        assertEquals("nothing is asked for", 0, this.line.whole(0, 10));
        assertEquals(2, this.line.whole(1, 10));
        assertEquals("the confirmation behind the move comes along", 4, this.line.whole(3, 10));
        assertEquals(5, this.line.whole(5, 10));
    }

    @Test
    public void theRestOfWhatWasTakenFollows() {
        this.in(0, "T1");
        assertEquals("T1", this.line.take());
        this.in(2, "speed");
        this.in(50, "move");
        assertEquals(1, this.line.whole(0, 10));
    }
}
