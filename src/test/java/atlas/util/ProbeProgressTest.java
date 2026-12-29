package atlas.util;

import atlas.util.ProbeBook.Group;
import atlas.util.ProbeBook.Probe;
import atlas.util.ProbeBook.Result;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class ProbeProgressTest {
    private static ProbeProgress from(String server, List<String> file) {
        ProbeProgress progress = new ProbeProgress(server);
        for (String line : file) {
            progress.read(line);
        }
        return progress;
    }

    @Test
    public void goesOnWhereItStopped() {
        List<String> file = new ArrayList<String>();
        ProbeProgress first = new ProbeProgress("a");
        file.add(first.report("probe-1.txt"));
        file.add(first.note(Probe.JUMP, Result.PASSED));
        file.add(first.note(Probe.PUT_BACK, Result.BACK));
        ProbeProgress later = from("a", file);
        List<Probe> plan = ProbeBook.plan(Group.MOVES, 0);
        List<Probe> left = later.left(plan);
        assertEquals(plan.size() - 2, left.size());
        assertEquals(Probe.SLOW_FALL, left.get(0));
        assertEquals(Result.BACK, later.results().get(Probe.PUT_BACK));
        assertEquals("probe-1.txt", later.report());
    }

    @Test
    public void whatWasLeftOutIsTriedAgain() {
        ProbeProgress progress = new ProbeProgress("a");
        assertNull(progress.note(Probe.WATER, Result.SKIPPED));
        assertTrue(progress.left(ProbeBook.plan(Group.MOVES, 0)).contains(Probe.WATER));
    }

    @Test
    public void everyServerHasItsOwn() {
        List<String> file = new ArrayList<String>();
        file.add(new ProbeProgress("a").note(Probe.JUMP, Result.PASSED));
        assertTrue(from("b", file).results().isEmpty());
        assertEquals(ProbeProgress.key("Play.Example.net "), ProbeProgress.key("play.example.net"));
        assertFalse(ProbeProgress.key("play.example.net").contains("example"));
        assertEquals("local", ProbeProgress.key(null));
    }

    @Test
    public void fromTheStartAgain() {
        List<String> file = new ArrayList<String>();
        ProbeProgress progress = new ProbeProgress("a");
        file.add(progress.note(Probe.JUMP, Result.PASSED));
        file.add(progress.note(Probe.PLACE, Result.PASSED));
        file.addAll(progress.again(ProbeBook.plan(Group.MOVES, 0), true));
        assertEquals(3, file.size());
        ProbeProgress later = from("a", file);
        assertNull(later.results().get(Probe.JUMP));
        assertEquals("another set stays", Result.PASSED, later.results().get(Probe.PLACE));
        file.add(later.note(Probe.JUMP, Result.BACK));
        assertEquals(Result.BACK, from("a", file).results().get(Probe.JUMP));
    }

    @Test
    public void anotherWorldOnceCanBeChance() {
        ProbeProgress progress = new ProbeProgress("a");
        assertFalse(progress.movedBefore(Probe.QUIET_8));
        List<String> file = Arrays.asList(progress.moved(Probe.QUIET_8));
        assertTrue(from("a", file).movedBefore(Probe.QUIET_8));
        assertTrue(from("a", file).left(ProbeBook.plan(Group.CLOCK, 0)).contains(Probe.QUIET_8));
    }

    /** Who tries one of them alone again and again has to find out as well that it is what takes him away. */
    @Test
    public void oneAloneKeepsWhatIsKnownOfAnUnfinishedOne() {
        List<Probe> one = ProbeBook.plan(Group.CLOCK, 11);
        ProbeProgress progress = new ProbeProgress("a");
        progress.moved(one.get(0));
        assertTrue(progress.again(one, false).isEmpty());
        assertTrue(progress.movedBefore(one.get(0)));
        progress.note(one.get(0), Result.KICKED);
        assertEquals(1, progress.again(one, false).size());
        assertNull(progress.results().get(one.get(0)));
        progress.moved(one.get(0));
        assertEquals(1, progress.again(one, true).size());
        assertFalse(progress.movedBefore(one.get(0)));
    }

    @Test
    public void linesNobodyKnowsAreNoTrouble() {
        assertTrue(from("a", Arrays.asList("", "a", "a JUMP", "a NOTHING PASSED", "a JUMP WHAT", "a JUMP PASSED more", "# text")).results().isEmpty());
    }
}
