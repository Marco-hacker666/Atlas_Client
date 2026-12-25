package atlas.hand;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

public final class MyHand {
    private static final File RECORDINGS = new File("./config/Atlas/recordings/");
    private static final File KEPT = new File("./config/Atlas/hand.txt");

    private static final int MOST_TICKS = 40000;
    private static final String FROM = "# from ";

    private static volatile Hand hand;
    private static volatile boolean working;
    private static volatile boolean looked;

    private MyHand() {
    }

    public static Hand get() {
        return hand;
    }

    public static boolean working() {
        return working;
    }

    public static void refresh(long wait, Consumer<String> say) {
        synchronized (MyHand.class) {
            if (working) {
                return;
            }
            working = true;
        }
        Thread thread = new Thread(() -> {
            String said;
            try {
                Thread.sleep(wait);
                said = work(RECORDINGS, KEPT);
            } catch (Exception e) {
                said = "Your recordings could not be read: " + e;
            } finally {
                looked = true;
                working = false;
            }
            if (say != null && said != null) {
                say.accept(said);
            }
        }, "Atlas-Hand");
        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY);
        thread.start();
    }

    public static void load() {
        if (!looked) {
            refresh(0L, null);
        }
    }

    static String work(File recordings, File kept) throws Exception {
        List<File> files = files(recordings);
        String from = signature(files);
        if (kept.isFile()) {
            List<String> lines = Files.readAllLines(kept.toPath(), StandardCharsets.UTF_8);
            Hand read = Hand.read(lines);

            if (read != null && (files.isEmpty() || lines.contains(FROM + from))) {
                hand = read;
                return null;
            }
        }
        if (files.isEmpty()) {
            return null;
        }
        List<HandTrack> tracks = new ArrayList<HandTrack>();
        int ticks = 0;
        for (File file : files) {
            List<HandTrack> read = HandTrack.read(Files.readAllLines(file.toPath(), StandardCharsets.UTF_8));
            for (HandTrack track : read) {
                ticks += track.length();
            }
            tracks.addAll(read);
            if (ticks >= MOST_TICKS) {
                break;
            }
        }
        HandStats measured = HandFit.measure(tracks);
        String have = String.format(Locale.ROOT, "%.1f minutes of fighting and %d turns", measured.ticks() / 1200.0, measured.turns());
        if (!HandFit.enough(measured)) {
            return String.format(Locale.ROOT, "Your recordings hold %s. At least %.0f minutes and %d turns are needed, %.0f minutes are good.",
                    have, HandFit.LEAST_TICKS / 1200.0, HandFit.LEAST_TURNS, HandFit.GOOD_TICKS / 1200.0);
        }
        HandFit.Result fitted = HandFit.fit(tracks);
        if (fitted == null) {
            return "Your recordings could not be made into a hand.";
        }
        write(kept, fitted, from, have);
        hand = fitted.hand;
        return String.format(Locale.ROOT, "Your hand was learnt from %s (unlike the recording by %.2f, under 1 is close).%s", have,
                fitted.model.unlike(fitted.recorded),
                measured.ticks() < HandFit.GOOD_TICKS ? " More recordings make it better." : "");
    }

    private static List<File> files(File dir) {
        File[] all = dir.listFiles((where, name) -> name.startsWith("hand-") && name.endsWith(".csv"));
        List<File> out = all == null ? new ArrayList<File>() : new ArrayList<File>(Arrays.asList(all));

        Collections.sort(out, Collections.reverseOrder());
        return out;
    }

    private static String signature(List<File> files) {
        StringBuilder out = new StringBuilder();
        for (File file : files) {
            out.append(file.getName()).append(':').append(file.length()).append(' ');
        }
        return out.toString().trim();
    }

    private static void write(File kept, HandFit.Result fitted, String from, String have) throws Exception {
        List<String> lines = new ArrayList<String>();
        lines.add("# Your hand, learnt from " + have + ". Delete this file to learn it anew.");
        lines.add(FROM + from);
        lines.addAll(fitted.hand.lines());
        lines.add("#");
        lines.add("# measure: recorded | the model in the same fights");
        for (HandStats.Measure measure : HandStats.Measure.values()) {
            lines.add("# " + fitted.recorded.line(measure) + " | " + fitted.model.line(measure).substring(14));
        }
        File parent = kept.getAbsoluteFile().getParentFile();
        parent.mkdirs();
        File half = new File(parent, kept.getName() + ".new");
        Files.write(half.toPath(), lines, StandardCharsets.UTF_8);
        Files.move(half.toPath(), kept.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }
}
