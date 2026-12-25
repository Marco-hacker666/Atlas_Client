package atlas.ui.look.data;

import atlas.setup.SetupCatalog;
import atlas.setup.SetupDownloader;
import atlas.setup.SetupEntry;
import atlas.setup.SetupScanner;
import atlas.setup.SetupState;
import net.minecraft.client.Minecraft;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public final class Setup {
    public static final int MISSING = 0, WORKING = 1, INSTALLED = 2, FAILED = 3;

    public static final class Item {
        public final SetupEntry entry;
        public int state;
        public boolean pick;
        public String error = "";
        private SetupDownloader.Download job;
        private long done, total, from, fromAt, speed;

        Item(SetupEntry entry) {
            this.entry = entry;
        }

        public boolean link() {
            return SetupDownloader.hasLink(this.entry);
        }

        public float part() {
            return this.total > 0L ? Math.min(1.0F, this.done / (float) this.total) : 0.0F;
        }

        public String status() {
            switch (this.state) {
                case INSTALLED:
                    return "Installed";
                case FAILED:
                    return "Failed";
                case WORKING: {
                    if (this.done == 0L) {
                        return "Starting";
                    }
                    String s = this.total > 0L ? Math.round(this.part() * 100.0F) + "%" : SetupEntry.formatBytes(this.done);
                    return this.speed > 0L ? s + ", " + SetupEntry.formatBytes(this.speed) + "/s" : s;
                }
                default:
                    return this.link() ? "Not installed" : "No link yet";
            }
        }
    }

    public final List<Item> list = new ArrayList<Item>();
    public String note = "";

    public boolean restart;
    private boolean background;

    public void open() {
        if (this.busy()) {
            return;
        }
        List<Item> now = new ArrayList<Item>();
        for (SetupEntry e : SetupCatalog.all()) {
            if (e.auto) {
                continue;
            }
            Item i = new Item(e);
            i.state = SetupScanner.isInstalled(e) ? INSTALLED : MISSING;
            i.pick = i.state == MISSING && i.link();
            now.add(i);
        }
        this.list.clear();
        this.list.addAll(now);
        if (!this.background) {
            this.background = true;
            for (SetupEntry e : SetupCatalog.autoEntries()) {
                if (!SetupScanner.isInstalled(e) && SetupDownloader.hasLink(e)) {
                    this.start(new Item(e), true);
                }
            }
        }
    }

    public void started() {
        this.background = true;
    }

    public boolean busy() {
        for (Item i : this.list) {
            if (i.state == WORKING) {
                return true;
            }
        }
        return false;
    }

    public int picked() {
        int n = 0;
        for (Item i : this.list) {
            n += i.pick && (i.state == MISSING || i.state == FAILED) ? 1 : 0;
        }
        return n;
    }

    public void toggle(Item i) {
        if (i.state == INSTALLED || i.state == WORKING) {
            return;
        }
        if (!i.link()) {
            this.note = "No link yet for " + i.entry.displayName();
            return;
        }
        i.pick = !i.pick;
    }

    public void download() {
        for (Item i : this.list) {
            if (i.pick && (i.state == MISSING || i.state == FAILED)) {
                i.pick = false;
                this.start(i, false);
            }
        }
    }

    public void cancel() {
        for (Item i : this.list) {
            if (i.state == WORKING && i.job != null) {
                i.job.cancel();
                i.state = MISSING;
                i.pick = true;
            }
        }
        this.note = "Cancelled";
    }

    private void start(final Item i, final boolean silent) {
        final Minecraft mc = Minecraft.getMinecraft();
        i.state = WORKING;
        i.done = i.total = i.speed = i.from = 0L;
        i.fromAt = System.currentTimeMillis();
        i.job = SetupDownloader.downloadAsync(i.entry, new SetupDownloader.ProgressListener() {
            @Override
            public void onProgress(final long done, final long total) {
                mc.addScheduledTask(() -> {
                    long now = System.currentTimeMillis();
                    if (now - i.fromAt >= 400L) {
                        i.speed = (done - i.from) * 1000L / (now - i.fromAt);
                        i.from = done;
                        i.fromAt = now;
                    }
                    i.done = done;
                    i.total = total;
                });
            }

            @Override
            public void onDone(File file) {
                mc.addScheduledTask(() -> {
                    i.state = INSTALLED;
                    if (silent) {
                        return;
                    }
                    if (i.entry.section == SetupEntry.Section.PACKS) {
                        usePack(i.entry.fileName);
                        Setup.this.note = i.entry.displayName() + " is on";
                    } else {
                        Setup.this.restart = true;
                        Setup.this.note = i.entry.displayName() + " installed, restart to load it";
                    }
                    if (!Setup.this.busy() && Setup.this.picked() == 0) {
                        SetupState.markDone();
                    }
                });
            }

            @Override
            public void onError(final String message) {
                mc.addScheduledTask(() -> {
                    if (i.state != WORKING) {
                        return;
                    }
                    i.state = FAILED;
                    i.error = message;
                    i.pick = true;
                    if (!silent) {
                        Setup.this.note = i.entry.displayName() + " failed: " + message;
                    }
                });
            }
        });
    }

    private static void usePack(String fileName) {
        File file = new File(SetupScanner.packsDir(), fileName);
        if (!file.isFile() || file.length() < 4096L) {
            return;
        }
        Packs packs = new Packs();
        packs.use(fileName);
        packs.apply();
    }

    public void leave() {
        SetupState.markDone();
    }
}
