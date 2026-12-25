package atlas.ui.look;

import atlas.ui.look.gfx.Contours;
import atlas.ui.look.gfx.Paths;
import org.junit.Test;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class LookAssetsTest {
    private static Set<String> icons(String set) throws Exception {
        Set<String> out = new HashSet<String>();
        try (InputStream in = LookAssetsTest.class.getResourceAsStream("/assets/atlas/look/" + set + "-icons.txt")) {
            assertNotNull(set, in);
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String line = r.readLine(); line != null; line = r.readLine()) {
                String[] q = line.split(" ", 3);
                assertEquals(line, 3, q.length);
                assertFalse(line, Paths.parse(q[2]).getPathIterator(null).isDone());
                out.add(q[0]);
            }
        }
        return out;
    }

    @Test
    public void everyIconParsesAndEveryCategoryHasOne() throws Exception {
        for (String set : new String[]{"chart", "glass"}) {
            Set<String> names = icons(set);
            for (atlas.module.Category c : atlas.module.Category.values()) {
                assertTrue(set + " has no icon for " + c, names.contains(c.name().toLowerCase()));
            }
            for (String s : new String[]{"mods", "folder", "single", "multi", "accounts", "settings", "setup", "quit", "video", "audio", "controls", "packs", "skin", "chat",
                    "language", "interface", "perf", "world", "eye", "play", "refresh", "misc", "check", "warn", "info", "star", "lock"}) {
                assertTrue(set + " has no icon " + s, names.contains(s));
            }
        }
    }

    @Test
    public void iconsNamedInTheSourceExist() throws Exception {
        Pattern p = Pattern.compile("\\.(?:icon|bold)\\(\"([a-z]+)\"");
        for (String set : new String[]{"chart", "glass"}) {
            Set<String> names = icons(set);
            File[] files = new File("src/main/java/atlas/ui/look/" + set).listFiles();
            assertNotNull(files);
            for (File f : files) {
                Matcher m = p.matcher(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
                while (m.find()) {
                    assertTrue(f.getName() + " draws " + m.group(1), names.contains(m.group(1)));
                }
            }
        }
    }

    @Test
    public void everySoundIsThere() {
        for (String set : new String[]{"chart", "glass"}) {
            for (String s : new String[]{"hover", "click", "tab", "on", "off", "tick", "back", "open", "close", "type", "notify", "error", "alert", "save", "connect"}) {
                assertNotNull(set + ' ' + s, LookAssetsTest.class.getResource("/assets/atlas/look/sound/" + set + '-' + s + "-0.ogg"));
            }
        }
    }

    @Test
    public void aHillHasOneClosedCoast() {
        int n = 20;
        float[] f = new float[n * n];
        for (int j = 0; j < n; j++) {
            for (int i = 0; i < n; i++) {
                f[j * n + i] = 6.0F - (float) Math.hypot(i - 10, j - 10);
            }
        }
        List<float[]> l = Contours.loops(f, n, n, 1.0F, 0.0F);
        assertEquals(1, l.size());
        for (int i = 0; i < l.get(0).length; i += 2) {
            assertEquals(6.0, Math.hypot(l.get(0)[i] - 10, l.get(0)[i + 1] - 10), 0.4);
        }

        java.util.Arrays.fill(f, 1.0F);
        assertEquals(1, Contours.loops(f, n, n, 1.0F, 0.0F).size());
    }
}
