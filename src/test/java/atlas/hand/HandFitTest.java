package atlas.hand;

import atlas.lb.aiming.AngleSmooth;
import atlas.lb.aiming.Rotation;
import atlas.lb.aiming.SmoothContext;
import org.junit.Assume;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

public class HandFitTest {
    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private static Hand somebody() {
        Hand hand = Hand.average();
        hand.delay = 4.4;
        hand.foresight = 0.55;
        hand.moveBase = 2.6;
        hand.height = 0.55;
        hand.wanderYaw = 0.35;
        hand.shake = 0.18;
        return hand;
    }

    private static List<String> file(List<HandTrack> tracks) {
        List<String> out = new ArrayList<String>();
        out.add(HandTrack.title(0.5));
        out.add(HandTrack.HEADER);
        int tick = 0;
        int id = 0;
        for (HandTrack t : tracks) {
            id++;
            for (int i = 0; i < t.length(); i++) {
                out.add(HandTrack.row(++tick, id, t.yaw[i], t.pitch[i], t.eyeX[i], t.eyeY[i], t.eyeZ[i], t.body[i], 0, 0, 0, 0));
            }
        }
        return out;
    }

    @Test
    public void aRecordedHandIsFoundAgain() {
        List<HandTrack> recorded = HandTrack.read(file(Fights.of(somebody(), 12000, 31)));
        HandFit.Result fitted = HandFit.fit(recorded);
        assertNotNull(fitted);
        double unlike = fitted.model.unlike(fitted.recorded);
        assertTrue("unlike " + unlike + "\n" + fitted.recorded + "\n" + fitted.model, unlike < 0.7);
        assertEquals(4.4, fitted.hand.delay, 0.8);
        assertEquals(2.6, fitted.hand.moveBase, 0.8);
        assertEquals(0.55, fitted.hand.height, 0.06);

        List<HandTrack.Span> spans = HandFit.spans(recorded);
        for (Hand guess : new Hand[]{Hand.average(), Hand.quick()}) {
            double other = HandStats.of(HandFit.replay(guess, spans, 7L)).unlike(fitted.recorded);
            assertTrue("a made up hand is as close: " + other, other > 2.0 * unlike);
        }
    }

    @Test
    public void theFoundHandFightsOtherFightsAsThePersonWould() {
        HandFit.Result fitted = HandFit.fit(Fights.of(somebody(), 12000, 57));
        HandStats person = HandFit.measure(Fights.of(somebody(), 12000, 977));
        HandStats found = HandFit.measure(Fights.of(fitted.hand, 12000, 978));
        assertTrue("unlike " + found.unlike(person) + "\n" + person + "\n" + found, found.unlike(person) < 1.0);
    }

    @Test
    public void whatAnswersAtOnceIsToldFromAHand() {
        List<HandTrack.Span> spans = HandFit.spans(Fights.of(Hand.quick(), 8000, 5));
        HandStats hand = HandStats.of(spans);
        AngleSmooth.Tracking turner = new AngleSmooth.Tracking();
        List<HandTrack.Span> turned = new ArrayList<HandTrack.Span>();
        for (HandTrack.Span span : spans) {
            HandTrack t = span.track;
            float[] yaw = t.yaw.clone();
            float[] pitch = t.pitch.clone();
            Rotation look = new Rotation(yaw[span.from], pitch[span.from]);
            Rotation goalBefore = null;
            for (int i = span.from; i < span.to; i++) {
                Sight sight = t.sight(i, 0.65);
                Rotation goal = new Rotation((float) sight.yaw, (float) sight.pitch);
                look = turner.process(new SmoothContext(true, look, goalBefore, 3.0, false), look, goal).normalize(look, t.count);
                goalBefore = goal;
                yaw[i] = look.yaw;
                pitch[i] = look.pitch;
            }
            turned.add(new HandTrack.Span(t.withLook(yaw, pitch), span.from, span.there, span.to));
        }
        HandStats other = HandStats.of(turned);
        assertTrue(other.toString(), other.get(HandStats.Measure.LAG) < 1.0);
        assertTrue(hand.toString(), hand.get(HandStats.Measure.LAG) > 2.5);
        assertTrue("unlike " + other.unlike(hand), other.unlike(hand) > 2.5);
    }

    @Test
    public void theMadeUpHandsArePeople() {
        for (Hand hand : new Hand[]{Hand.average(), Hand.quick()}) {
            HandStats stats = HandFit.measure(Fights.of(hand, 12000, 12));
            double lag = stats.get(HandStats.Measure.LAG);
            assertTrue("answers after " + lag * 50.0 + " ms", lag >= 2.5 && lag <= 5.5);
            double on = stats.get(HandStats.Measure.ON);
            assertTrue("on the target " + on, on > 0.45 && on < 0.9);
            assertTrue(stats.toString(), stats.get(HandStats.Measure.PEAK_LONG) < 0.6);
            assertTrue(stats.toString(), stats.get(HandStats.Measure.COVER_SPREAD) > 0.05);
        }

        HandStats fast = HandFit.measure(Fights.of(Hand.fast(), 12000, 12));
        assertTrue(fast.toString(), fast.get(HandStats.Measure.LAG) >= 1.8);
        assertTrue(fast.toString(), fast.get(HandStats.Measure.ON) < 0.95);
        assertTrue(fast.toString(), fast.get(HandStats.Measure.COVER_SPREAD) > 0.05);
    }

    @Test
    public void onlyTheOwnHandInOneFightIsRead() {
        List<String> lines = file(Fights.of(Hand.average(), 200, 3));
        List<HandTrack> whole = HandTrack.read(lines);
        assertEquals(1, whole.size());
        assertEquals(lines.size() - 2, whole.get(0).length());
        assertEquals(HandTrack.count(0.5), whole.get(0).count, 1.0E-9);

        List<String> marked = new ArrayList<String>(lines);
        marked.set(62, marked.get(62).replaceAll(",0$", ",8"));
        marked.remove(122);
        List<HandTrack> parts = HandTrack.read(marked);
        assertEquals(3, parts.size());
        assertEquals(60, parts.get(0).length());
        assertEquals(59, parts.get(1).length());
        assertTrue(HandTrack.read(new ArrayList<String>()).isEmpty());
    }

    @Test
    public void theHandIsKeptAndLearntAnewWithNewRecordings() throws Exception {
        File recordings = this.folder.newFolder("recordings");
        File kept = new File(this.folder.getRoot(), "hand.txt");
        assertNull("nothing recorded, nothing said", MyHand.work(recordings, kept));

        Files.write(new File(recordings, "hand-20261225-200000.csv").toPath(), file(Fights.of(somebody(), 1200, 1)), StandardCharsets.UTF_8);
        String said = MyHand.work(recordings, kept);
        assertTrue(said, said.contains("needed"));
        assertFalse(kept.exists());

        Files.write(new File(recordings, "hand-20261225-210000.csv").toPath(), file(Fights.of(somebody(), 6000, 2)), StandardCharsets.UTF_8);
        said = MyHand.work(recordings, kept);
        assertTrue(said, said.contains("learnt"));
        Hand first = MyHand.get();
        Hand read = Hand.read(Files.readAllLines(kept.toPath(), StandardCharsets.UTF_8));
        assertEquals(first.toString(), read.toString());
        assertNull("the same recordings are not gone through again", MyHand.work(recordings, kept));

        assertNull(Hand.read(java.util.Arrays.asList("delay NaN")));
        assertNull(Hand.read(java.util.Arrays.asList("delay 3.0")));
    }

    @Test
    public void theModelTurnsAsTheRecordedHand() throws Exception {
        File[] files = new File("../config/Atlas/recordings").listFiles((dir, name) -> name.startsWith("hand-") && name.endsWith(".csv"));
        List<HandTrack> tracks = new ArrayList<HandTrack>();
        if (files != null) {
            for (File file : files) {
                tracks.addAll(HandTrack.read(Files.readAllLines(file.toPath(), StandardCharsets.UTF_8)));
            }
        }
        Assume.assumeTrue("no recordings of a hand yet", HandFit.enough(HandFit.measure(tracks)));
        HandFit.Result fitted = HandFit.fit(tracks);
        assertTrue(fitted.recorded + "\n" + fitted.model, fitted.model.unlike(fitted.recorded) < 1.0);
    }
}
