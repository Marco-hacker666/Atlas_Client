package atlas.ui.look;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.LinkedHashSet;
import java.util.Properties;
import java.util.Set;

public final class LookSettings {
    public static final String PREVIOUS = "previous", CHART = "chart", GLASS = "glass";

    private static final File FILE = new File("./config/Atlas/interface.txt");
    private static LookSettings instance;

    public String style = PREVIOUS;

    public boolean hud = true;

    public boolean apart = true;

    public boolean rows = true;

    public boolean menu = true;
    public boolean sounds = true;
    public int volume = 70;

    public boolean moduleSounds = true;
    public boolean still;

    public int size = 100;

    public int tone;

    public boolean asked;
    public String lastServer = "";
    public final Set<String> favourites = new LinkedHashSet<String>();

    public static synchronized LookSettings get() {
        if (instance == null) {
            instance = new LookSettings();
            instance.load();
        }
        return instance;
    }

    public boolean night() {
        if (this.tone != 0) {
            return this.tone == 2;
        }
        long minute = System.currentTimeMillis() / 60000L;
        if (minute != this.minute) {
            int h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
            this.dark = h < 7 || h >= 18;
            this.minute = minute;
        }
        return this.dark;
    }

    private volatile long minute = -1L;
    private volatile boolean dark;

    private void load() {
        if (!FILE.isFile()) {
            return;
        }
        Properties p = new Properties();
        try (FileInputStream in = new FileInputStream(FILE)) {
            p.load(in);
        } catch (Exception e) {
            return;
        }
        String s = p.getProperty("style", PREVIOUS);
        this.style = s.equals(CHART) || s.equals(GLASS) ? s : PREVIOUS;
        this.hud = !"false".equals(p.getProperty("hud"));
        this.apart = !"false".equals(p.getProperty("hud-apart"));
        this.rows = !"false".equals(p.getProperty("list-capsules"));
        this.menu = !"false".equals(p.getProperty("module-menu"));
        this.sounds = !"false".equals(p.getProperty("sounds"));
        this.moduleSounds = !"false".equals(p.getProperty("module-sounds"));
        this.still = "true".equals(p.getProperty("reduce-motion"));
        this.asked = "true".equals(p.getProperty("asked"));
        this.volume = number(p, "volume", 70, 0, 100);
        this.size = number(p, "size", 100, 70, 130);
        this.tone = number(p, "glass-tone", 0, 0, 2);
        this.lastServer = p.getProperty("last-server", "");
        for (String f : p.getProperty("favourites", "").split(";")) {
            if (!f.isEmpty()) {
                this.favourites.add(f);
            }
        }
    }

    private static int number(Properties p, String key, int fallback, int min, int max) {
        try {
            return Math.max(min, Math.min(max, Integer.parseInt(p.getProperty(key, "").trim())));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static final java.util.concurrent.ScheduledExecutorService WRITER = java.util.concurrent.Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "Atlas interface settings");
        t.setDaemon(true);
        return t;
    });

    private final java.util.concurrent.atomic.AtomicReference<Properties> waiting = new java.util.concurrent.atomic.AtomicReference<Properties>();

    static {
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            LookSettings s = instance;
            if (s != null) {
                write(s.waiting.getAndSet(null));
            }
        }, "Atlas interface settings, last"));
    }

    public void save() {
        if (this.waiting.getAndSet(this.collect()) == null) {
            WRITER.schedule(() -> write(this.waiting.getAndSet(null)), 400L, java.util.concurrent.TimeUnit.MILLISECONDS);
        }
    }

    private Properties collect() {
        Properties p = new Properties();
        p.setProperty("style", this.style);
        p.setProperty("hud", String.valueOf(this.hud));
        p.setProperty("hud-apart", String.valueOf(this.apart));
        p.setProperty("list-capsules", String.valueOf(this.rows));
        p.setProperty("module-menu", String.valueOf(this.menu));
        p.setProperty("sounds", String.valueOf(this.sounds));
        p.setProperty("module-sounds", String.valueOf(this.moduleSounds));
        p.setProperty("reduce-motion", String.valueOf(this.still));
        p.setProperty("asked", String.valueOf(this.asked));
        p.setProperty("volume", String.valueOf(this.volume));
        p.setProperty("size", String.valueOf(this.size));
        p.setProperty("glass-tone", String.valueOf(this.tone));
        p.setProperty("last-server", this.lastServer);
        StringBuilder f = new StringBuilder();
        for (String s : this.favourites) {
            f.append(s).append(';');
        }
        p.setProperty("favourites", f.toString());
        return p;
    }

    private static synchronized void write(Properties p) {
        if (p == null) {
            return;
        }
        FILE.getParentFile().mkdirs();
        try (FileOutputStream out = new FileOutputStream(FILE)) {
            p.store(out, "Atlas interface: style = previous, chart or glass");
        } catch (Exception e) {
            System.err.println("[Atlas] interface.txt: " + e);
        }
    }
}
