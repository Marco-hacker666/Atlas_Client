package atlas.property;

import atlas.property.properties.BooleanProperty;
import atlas.property.properties.ModeProperty;
import com.google.gson.JsonObject;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class BorrowedSettingTest {
    private static String saved(Property<?> property) {
        JsonObject object = new JsonObject();
        property.write(object);
        return object.get(property.getName()).getAsString();
    }

    @Test
    public void aModeLaidOverIsNotSaved() {
        ModeProperty mode = new ModeProperty("rotations", 0, new String[]{"NONE", "DEFAULT", "GODBRIDGE"});
        mode.setValue(2);
        assertTrue(mode.override(Property.Source.TRIAL, "FlyGhost", 1));
        assertEquals(1, (int) mode.getValue());
        assertEquals("GODBRIDGE", saved(mode));
        mode.release("FlyGhost");
        assertEquals(2, (int) mode.getValue());
        assertEquals("GODBRIDGE", saved(mode));
    }

    @Test
    public void whatThePlayerPicksMeanwhileStays() {
        BooleanProperty safe = new BooleanProperty("safe-walk", false);
        assertTrue(safe.override(Property.Source.TRIAL, "FlyGhost", true));
        safe.setValue(false);
        assertTrue(safe.getValue());
        assertEquals("false", saved(safe));
        safe.release("FlyGhost");
        assertFalse(safe.getValue());
        assertFalse(new ModeProperty("m", 0, new String[]{"A"}).override(Property.Source.TRIAL, "FlyGhost", 5));
    }
}
