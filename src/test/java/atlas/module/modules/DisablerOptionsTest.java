package atlas.module.modules;

import atlas.property.Property;
import org.junit.Test;

import java.lang.reflect.Field;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class DisablerOptionsTest {
    private static Set<String> shown(Disabler disabler) throws IllegalAccessException {
        Set<String> names = new TreeSet<String>();
        for (Field field : Disabler.class.getFields()) {
            Object value = field.get(disabler);
            if (value instanceof Property && ((Property<?>) value).isVisible()) {
                names.add(((Property<?>) value).getName());
            }
        }
        return names;
    }

    @Test
    public void choosingAnAnticheatPutsTheOldOnesAway() throws IllegalAccessException {
        Disabler disabler = new Disabler();
        assertTrue(shown(disabler).contains("verus-combat"));
        disabler.against.setValue(CheckGaps.GRIM);
        Set<String> names = shown(disabler);
        assertTrue(names.contains("no-knockback"));
        assertFalse(names.contains("verus-combat"));
        assertFalse(names.contains("preset"));
        assertFalse(names.contains("custom-cancel-packets"));
        assertTrue(names.toString(), names.size() < 12);
    }

    @Test
    public void oneThatIsOnStaysInSight() throws IllegalAccessException {
        Disabler disabler = new Disabler();
        disabler.against.setValue(CheckGaps.INTAVE);
        disabler.basicDisabler.setValue(true);
        Set<String> names = shown(disabler);
        assertTrue(names.contains("basic-disabler"));
        assertTrue(names.contains("cancel-c0f"));
        disabler.basicDisabler.setValue(false);
        disabler.preset.setValue(2);
        names = shown(disabler);
        assertTrue(names.contains("preset"));
        assertTrue(names.contains("preset-intave-cloud"));
        disabler.preset.setValue(0);
        disabler.customCancelPackets.setValue("C0F");
        assertTrue(shown(disabler).contains("custom-cancel-packets"));
    }

    @Test
    public void whatHangsOnASwitchWaitsForIt() throws IllegalAccessException {
        Disabler disabler = new Disabler();
        assertFalse(shown(disabler).contains("cancel-c0f"));
        assertFalse(shown(disabler).contains("matrix-t"));
        disabler.matrixDisabler.setValue(true);
        assertTrue(shown(disabler).contains("matrix-t"));
    }
}
