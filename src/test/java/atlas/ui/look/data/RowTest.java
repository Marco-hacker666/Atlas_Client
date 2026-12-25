package atlas.ui.look.data;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class RowTest {
    private final int[] sets = {0};
    private final float[] value = {2};

    private Row row(boolean slow) {
        Row r = Row.number("Levels", "", 0, 4, true, "", () -> this.value[0], v -> {
            this.value[0] = v;
            this.sets[0]++;
        });
        r.slow = slow;
        return r;
    }

    @Test
    public void aSlowNumberChangesOnceWhenItIsLetGo() {
        Row r = this.row(true);
        for (float v = 0; v <= 4; v += 0.1F) {
            r.slide(v);
        }
        assertEquals("nothing is set while it is held", 0, this.sets[0]);
        assertEquals("but the slider shows where it is", 4, r.now(), 0);
        assertEquals("4", r.shown());
        assertTrue(r.settle());
        assertEquals(1, this.sets[0]);
        assertEquals(4, this.value[0], 0);
    }

    @Test
    public void aSlowNumberBroughtBackChangesNothing() {
        Row r = this.row(true);
        r.slide(4);
        r.slide(2);
        assertFalse(r.settle());
        assertFalse("and there is nothing left to set", r.settle());
        assertEquals(0, this.sets[0]);
    }

    @Test
    public void anOrdinaryNumberChangesAsItGoesButNotTwiceForOneStep() {
        Row r = this.row(false);
        r.slide(3);
        r.slide(3.1F);
        r.slide(3.2F);
        assertEquals(1, this.sets[0]);
    }
}
