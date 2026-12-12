package atlas.config;

import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import static org.junit.Assert.*;

public class ConfigFilesTest {
    private File dir;

    @Before
    public void setUp() throws Exception {
        dir = Files.createTempDirectory("atlas-config-test").toFile();
    }

    @After
    public void tearDown() {
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                f.delete();
            }
        }
        dir.delete();
    }

    @Test
    public void keyOfReadsNumbersAndNumericStrings() {
        assertEquals(Integer.valueOf(19), ConfigFiles.keyOf(new JsonPrimitive(19)));
        assertEquals(Integer.valueOf(-100), ConfigFiles.keyOf(new JsonPrimitive(-100)));
        assertEquals(Integer.valueOf(42), ConfigFiles.keyOf(new JsonPrimitive("42")));
        assertEquals(Integer.valueOf(7), ConfigFiles.keyOf(new JsonPrimitive(7.0)));
    }

    @Test
    public void keyOfRejectsWhatWouldHaveStoppedTheLoad() {
        assertNull(ConfigFiles.keyOf(new JsonPrimitive("R")));
        assertNull(ConfigFiles.keyOf(new JsonPrimitive("")));
        assertNull(ConfigFiles.keyOf(new JsonPrimitive(true)));
        assertNull(ConfigFiles.keyOf(new JsonPrimitive(1.5)));
        assertNull(ConfigFiles.keyOf(JsonNull.INSTANCE));
        assertNull(ConfigFiles.keyOf(new JsonObject()));
        assertNull(ConfigFiles.keyOf(null));
    }

    @Test
    public void keepCorruptCopiesTheDamagedFile() throws Exception {
        File broken = new File(dir, "pvp.json");
        Files.write(broken.toPath(), "{ not json".getBytes(StandardCharsets.UTF_8));
        File kept = ConfigFiles.keepCorrupt(broken);
        assertNotNull(kept);
        assertEquals("pvp.json.corrupt", kept.getName());
        assertEquals("{ not json", new String(Files.readAllBytes(kept.toPath()), StandardCharsets.UTF_8));
        assertTrue(broken.isFile());
        assertNull(ConfigFiles.keepCorrupt(new File(dir, "missing.json")));
    }

    @Test
    public void theLastProfileIsUsedAtStartupWhenItsFileExists() throws Exception {
        assertEquals("default", ConfigFiles.startupProfile(dir));
        ConfigFiles.writeLast(dir, "pvp");
        assertEquals("pvp", ConfigFiles.readLast(dir));
        assertEquals("default", ConfigFiles.startupProfile(dir));
        Files.write(new File(dir, "pvp.json").toPath(), "{}".getBytes(StandardCharsets.UTF_8));
        assertEquals("pvp", ConfigFiles.startupProfile(dir));
    }

    @Test
    public void aLeadingSpaceInTheLastProfileIsKept() throws Exception {
        ConfigFiles.writeLast(dir, " pvp");
        assertEquals(" pvp", ConfigFiles.readLast(dir));
        Files.write(new File(dir, ConfigFiles.LAST_PROFILE).toPath(), "pvp\r\n".getBytes(StandardCharsets.UTF_8));
        assertEquals("pvp", ConfigFiles.readLast(dir));
    }

    @Test
    public void anInvalidLastProfileIsIgnored() throws Exception {
        Files.write(new File(dir, ConfigFiles.LAST_PROFILE).toPath(), "../evil".getBytes(StandardCharsets.UTF_8));
        assertNull(ConfigFiles.readLast(dir));
        assertEquals("default", ConfigFiles.startupProfile(dir));
        ConfigFiles.writeLast(dir, "a/b");
        assertNull(ConfigFiles.readLast(dir));
    }

    @Test
    public void validNameMatchesTheOldRules() {
        assertTrue(ConfigFiles.validName("pvp"));
        assertTrue(ConfigFiles.validName("my config-2"));
        assertFalse(ConfigFiles.validName(".hidden"));
        assertFalse(ConfigFiles.validName("con"));
        assertFalse(ConfigFiles.validName("a:b"));
        assertFalse(ConfigFiles.validName(""));
        assertFalse(ConfigFiles.validName(null));
    }
}
