package atlas.management;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class KnockbackMemoryTest {
    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();

    private static final double[][] PIKA = {{-3, -3, 0.72, 0.32}, {-2, -1, 0.72, 0.32}, {-8, -6, 0.72, 0.32}, {1, 2, 0.87, 0.39},
            {-3, -3, 0.72, 0.32}, {-17, -15, 0.87, 0.39}, {-3, -3, 0.72, 0.32}, {-46, -46, 0.73, 0.32}, {4, 3, 0.72, 0.32},
            {-7, -7, 0.72, 0.32}, {102, 102, 0.87, 0.39}, {71, 71, 0.72, 0.32}, {170, 172, 0.87, 0.39}, {83, 84, 0.87, 0.39},
            {-91, -91, 0.72, 0.32}, {56, 56, 0.72, 0.32}, {-180, -175, 0.72, 0.32}, {2, 2, 0.72, 0.32}, {8, 9, 0.72, 0.32},
            {-7, -6, 0.72, 0.32}, {-2, -2, 0.72, 0.32}};

    private static KnockbackModel pika() {
        KnockbackModel model = new KnockbackModel();
        for (double[] hit : PIKA) {
            model.taken(hit[0], hit[1], hit[2], hit[3]);
        }
        return model;
    }

    @Test
    public void theNextGameStartsWithWhatWasLearnt() throws Exception {
        File file = new File(this.folder.getRoot(), "new/knockback.txt");
        assertEquals(KnockbackModel.Source.LOOK, pika().source());
        KnockbackMemory first = new KnockbackMemory(file);
        first.load();
        first.put("play.pika-network.net", pika().hits());
        first.put("other.example", new KnockbackModel().hits());
        first.save();
        assertFalse("nothing half written stays", new File(file.getParentFile(), "knockback.txt.tmp").exists());

        KnockbackMemory next = new KnockbackMemory(file);
        next.load();
        assertNull("nothing known, nothing kept", next.get("other.example"));
        assertNotNull(next.get("play.pika-network.net"));
        KnockbackModel model = new KnockbackModel();
        model.restore(next.get("play.pika-network.net"));
        assertEquals(KnockbackModel.Source.LOOK, model.source());
        assertArrayEquals(pika().slope(), model.slope(), 0.01);
        assertArrayEquals(pika().strength(false), model.strength(false), 0.001);
        assertArrayEquals(pika().strength(true), model.strength(true), 0.001);
    }

    @Test
    public void aFullOneComesBackInOrder() {
        KnockbackModel model = new KnockbackModel();
        for (int i = 0; i < 100; i++) {
            model.taken(10 + i % 70, i, 0.7, 0.3 + i / 1000.0);
        }
        KnockbackMemory.Hits hits = model.hits();
        assertEquals(40, hits.looks.length);
        assertEquals("the oldest kept", 60.0, hits.looks[0][1], 0.0);
        assertEquals("the last", 99.0, hits.looks[39][1], 0.0);
        KnockbackModel again = new KnockbackModel();
        again.restore(hits);
        assertArrayEquals(hits.looks, again.hits().looks);
        assertArrayEquals(hits.forces, again.hits().forces);
    }

    @Test
    public void aBrokenFileIsReadAsFarAsItGoes() throws Exception {
        File file = this.folder.newFile("knockback.txt");
        Files.write(file.toPath(), ("# x y z w\r\na.b look 20 20\r\na.b look NaN 3\na.b look 20\na.b look 900 3\na.b force 0.7 0.3\n"
                + "a.b force 99 0.3\na.b what 1 2\n\n   \na.b look one two").getBytes(StandardCharsets.UTF_8));
        KnockbackMemory memory = new KnockbackMemory(file);
        memory.load();
        assertEquals(1, memory.get("a.b").looks.length);
        assertEquals(1, memory.get("a.b").forces.length);
        KnockbackModel model = new KnockbackModel();
        model.restore(memory.get("a.b"));
        assertEquals(KnockbackModel.Source.UNKNOWN, model.source());

        KnockbackMemory none = new KnockbackMemory(new File(this.folder.getRoot(), "not there.txt"));
        none.load();
        assertNull(none.get("a.b"));
    }

    @Test
    public void oneServerHoweverItWasTyped() {
        assertEquals("play.pika-network.net", KnockbackMemory.name(" Play.Pika-Network.net:25565 "));
        assertEquals("play.pika-network.net", KnockbackMemory.name("play.pika-network.net."));
        assertEquals("a.b:2000", KnockbackMemory.name("a.b:2000"));
        assertEquals("", KnockbackMemory.name(null));
        KnockbackMemory memory = new KnockbackMemory(new File(this.folder.getRoot(), "k.txt"));
        memory.put("", pika().hits());
        assertNull("singleplayer is not a server", memory.get(""));
    }

    @Test
    public void theServersPlayedLastAreKept() {
        KnockbackMemory memory = new KnockbackMemory(new File(this.folder.getRoot(), "k.txt"));
        memory.put("home", pika().hits());
        for (int i = 0; i < 80; i++) {
            memory.put("s" + i, pika().hits());
            memory.put("home", pika().hits());
        }
        assertNotNull(memory.get("home"));
        assertNotNull(memory.get("s79"));
        assertNull(memory.get("s0"));
        assertTrue(memory.text().length() < 200000);
    }
}
