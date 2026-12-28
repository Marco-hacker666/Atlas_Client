package atlas.util;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class LadderArcTest {
    @Test
    public void asFlownInTheGame() {
        LadderArc arc = new LadderArc(7.0);
        assertEquals(151.0, arc.height, 2.0);
        assertEquals(129.0, arc.ticks, 3.0);
        assertEquals(33.5, arc.blocks, 1.5);
    }

    @Test
    public void anOrdinaryJump() {
        LadderArc arc = new LadderArc(0.42);
        assertEquals(1.25, arc.height, 0.01);
        assertEquals(0, arc.damage());
    }

    @Test
    public void higherIsFartherAndHurtsMore() {
        LadderArc before = new LadderArc(1.0);
        for (double up = 1.5; up <= 7.5; up += 0.5) {
            LadderArc arc = new LadderArc(up);
            assertTrue(arc.blocks > before.blocks && arc.height > before.height && arc.damage() > before.damage());
            before = arc;
        }
    }

    @Test
    public void stepsAddUpToTheHeight() {
        double y = 0.0;
        for (LadderArc.Step step = new LadderArc.Step(4.0); step.speed > 0.0; step.next()) {
            y += step.speed;
        }
        assertEquals(new LadderArc(4.0).height, y, 1.0E-9);
    }
}
