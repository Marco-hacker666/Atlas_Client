package atlas.property;

import atlas.property.properties.BooleanProperty;
import com.google.gson.JsonObject;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AlwaysOnTest {
    @Test
    public void onWhateverTheConfigSaysAndNotShown() {
        BooleanProperty p = new BooleanProperty("flag", true).alwaysOn();
        JsonObject saved = new JsonObject();
        saved.addProperty("flag", false);
        assertTrue(p.read(saved));
        assertTrue(p.getValue());
        assertFalse(p.isVisible());
    }

    @Test
    public void theConfigKeepsItsOwnValue() {
        BooleanProperty p = new BooleanProperty("flag", true).alwaysOn();
        JsonObject saved = new JsonObject();
        saved.addProperty("flag", false);
        p.read(saved);
        JsonObject written = new JsonObject();
        p.write(written);
        assertFalse("so it is back when the setting is shown again", written.get("flag").getAsBoolean());
    }

    @Test
    public void anOrdinarySwitchIsAsBefore() {
        BooleanProperty p = new BooleanProperty("flag", true);
        p.setValue(false);
        assertFalse(p.getValue());
        assertTrue(p.isVisible());
        JsonObject written = new JsonObject();
        p.write(written);
        assertEquals(false, written.get("flag").getAsBoolean());
    }
}
