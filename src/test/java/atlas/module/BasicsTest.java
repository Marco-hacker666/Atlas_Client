package atlas.module;

import atlas.property.Property;
import atlas.property.properties.BooleanProperty;
import atlas.property.properties.IntProperty;
import org.junit.Test;

import java.util.Arrays;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class BasicsTest {
    private final BooleanProperty all = new BooleanProperty("all-settings", false);
    private final IntProperty often = new IntProperty("MinCPS", 10, 1, 20);
    private final IntProperty seldom = new IntProperty("AngleStep", 5, 0, 9);
    private final BooleanProperty hidden = new BooleanProperty("AimDrift", false, () -> false);

    private void limit() {
        Basics.switchedBy(this.all, "KillAura");
        Basics.limit("KillAura", Arrays.<Property<?>>asList(this.all, this.often, this.seldom, this.hidden));
    }

    @Test
    public void theSwitchBringsOutTheRest() {
        this.limit();
        assertTrue(this.all.isVisible());
        assertTrue(this.often.isVisible());
        assertFalse(this.seldom.isVisible());
        this.all.setValue(true);
        assertTrue(this.seldom.isVisible());
        assertFalse("its own condition still counts", this.hidden.isVisible());
    }

    @Test
    public void whatSomebodyHasChangedIsShownAndStays() {
        this.limit();
        this.seldom.setValue(7);
        assertTrue(this.seldom.isVisible());
        this.seldom.setValue(5);
        assertTrue(this.seldom.isVisible());
    }

    @Test
    public void whatSomebodyLooksForComesOut() {
        this.limit();
        Basics.reveal(this.seldom);
        assertTrue(this.seldom.isVisible());
        Basics.reveal(this.often);
    }

    @Test
    public void namesMayBeWrittenInAnyWay() {
        assertTrue(Basics.matches(new String[]{"CPS Mode"}, "cps-mode"));
        assertTrue(Basics.matches(new String[]{"HorizontalTurnSpeed*"}, "HorizontalTurnSpeed-Min"));
        assertFalse(Basics.matches(new String[]{"MinCPS"}, "MinCPSDrift"));
    }
}
