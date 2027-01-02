package atlas.module.modules;

import atlas.Atlas;
import atlas.module.ModuleManager;
import atlas.property.Property;
import net.minecraft.util.BlockPos;
import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

/** A slider in the Theme window is there only when something draws with it. */
public class ThemeSlidersTest {
    private static final Pattern USER = Pattern.compile("(\\w+) = ThemeStyle\\.active\\((\\w+Colors)\\.class\\)");

    private static ThemeStyle[] groups() {
        return new ThemeStyle[]{new PlayerColors(), new TracerColors(), new TargetColors(), new BacktrackColors(),
                new BedColors(), new ChestColors(), new ItemColors(), new BlockColors(), new ProjectileColors(),
                new InterfaceColors(), new ChamsColors(), new NameTagColors(), new WidgetColors(), new EffectColors()};
    }

    /** Which of fill, line and width the modules really read, out of their source. */
    private static Map<String, Set<String>> read() throws Exception {
        Map<String, Set<String>> out = new LinkedHashMap<String, Set<String>>();
        File[] files = new File("src/main/java/atlas/module/modules").listFiles((d, n) -> n.endsWith(".java"));
        for (File file : files) {
            String source = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
            Matcher user = USER.matcher(source);
            while (user.find()) {
                // Up to the next use, or the end of what can belong to this one.
                int end = Math.min(source.length(), user.end() + 2600);
                Matcher next = USER.matcher(source);
                if (next.find(user.end())) {
                    end = Math.min(end, next.start());
                }
                String after = source.substring(user.end(), end);
                Set<String> uses = out.computeIfAbsent(user.group(2), k -> new LinkedHashSet<String>());
                String name = "\\b" + user.group(1) + "\\.";
                if (Pattern.compile(name + "(fill\\(|fillAlpha)").matcher(after).find()) {
                    uses.add("fill-alpha");
                }
                if (Pattern.compile(name + "(line\\(|lineAlpha)").matcher(after).find()) {
                    uses.add("line-alpha");
                }
                if (Pattern.compile(name + "width\\(").matcher(after).find()) {
                    uses.add("line-width");
                }
            }
        }
        return out;
    }

    @Test
    public void groupsShowTheSlidersTheirModulesRead() throws Exception {
        Map<String, Set<String>> read = read();
        for (ThemeStyle group : groups()) {
            Set<String> uses = read.get(group.getName());
            for (Property<?> slider : Arrays.<Property<?>>asList(group.fillAlpha, group.lineAlpha, group.lineWidth)) {
                assertEquals(group.getName() + " " + slider.getName(),
                        uses != null && uses.contains(slider.getName()), slider.isVisible());
            }
        }
    }

    @Test
    public void theMasterHasNoOpacityOfItsOwn() {
        Theme theme = new Theme();
        assertFalse(theme.fillAlpha.isVisible());
        assertFalse(theme.lineAlpha.isVisible());
        assertFalse(theme.lineWidth.isVisible());
        assertTrue(theme.alphaScale.isVisible());
    }

    @Test
    public void spreadTellsNeighboursApart() {
        ChestColors chests = new ChestColors();
        chests.mode.parseString("GRADIENT");
        assertTrue(chests.spread.isVisible());
        int here = ThemeStyle.placeIndex(new BlockPos(10, 60, -400));
        int there = ThemeStyle.placeIndex(new BlockPos(13, 60, -400));
        assertTrue(here >= 0 && there >= 0);
        assertNotEquals(here, there);

        chests.mode.parseString("HUD");
        assertFalse(chests.spread.isVisible());
        chests.breathe.setValue(true);
        assertTrue("breathing takes its phase from spread", chests.spread.isVisible());

        BlockColors block = new BlockColors();
        block.mode.parseString("GRADIENT");
        assertFalse("one block at a time has no neighbour", block.spread.isVisible());
    }

    @Test
    public void targetSlidersShowWhileTargetEspDraws() {
        ModuleManager before = Atlas.moduleManager;
        try {
            Atlas.moduleManager = new ModuleManager();
            TargetColors colors = new TargetColors();
            assertFalse("nothing draws with them", colors.fillAlpha.isVisible() || colors.lineAlpha.isVisible());
            TargetESP esp = new TargetESP();
            Atlas.moduleManager.modules.put(TargetESP.class, esp);
            esp.setEnabled(true);
            assertTrue(colors.fillAlpha.isVisible() && colors.lineAlpha.isVisible() && colors.lineWidth.isVisible());
        } finally {
            Atlas.moduleManager = before;
        }
    }
}
