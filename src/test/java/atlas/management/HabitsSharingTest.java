package atlas.management;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class HabitsSharingTest {
    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();

    private boolean saved(String text) throws Exception {
        File f = this.folder.newFile();
        Files.write(f.toPath(), text.getBytes(StandardCharsets.UTF_8));
        return HabitsCloud.saved(f);
    }

    @Test
    public void theFileDecides() throws Exception {
        assertFalse(this.saved("{\"share-dodge-data\": false}"));
        assertTrue(this.saved("{\"share-dodge-data\": true}"));
        assertTrue("never chosen: the default", this.saved("{}"));
        assertTrue(HabitsCloud.saved(new File(this.folder.getRoot(), "none.json")));
        assertFalse("unreadable is no yes", this.saved("{\"share-dodge"));
    }
}
