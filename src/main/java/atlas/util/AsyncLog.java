package atlas.util;

import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.LinkedBlockingQueue;

public final class AsyncLog {
    private static final class Entry {
        final File file;
        final List<String> lines;

        Entry(File file, List<String> lines) {
            this.file = file;
            this.lines = lines;
        }
    }

    static final int CAPACITY = 20000;
    private static final LinkedBlockingQueue<Entry> QUEUE = new LinkedBlockingQueue<Entry>(CAPACITY);
    private static final int BATCH = 256;
    private static final Object WRITE_LOCK = new Object();
    private static volatile Thread worker;
    private static boolean exitRegistered;
    private static final java.util.concurrent.atomic.AtomicLong DROPPED = new java.util.concurrent.atomic.AtomicLong();
    private static final java.util.concurrent.atomic.AtomicLong FAILED = new java.util.concurrent.atomic.AtomicLong();

    private AsyncLog() {
    }

    public static long dropped() {
        return DROPPED.get();
    }

    public static long failed() {
        return FAILED.get();
    }

    public static int queued() {
        return QUEUE.size();
    }

    public static void append(File file, String line) {
        append(file, Collections.singletonList(line));
    }

    public static void append(File file, List<String> lines) {
        if (file == null || lines.isEmpty()) {
            return;
        }

        if (!atlas.module.modules.Logs.allows(file)) {
            return;
        }
        start();
        if (!QUEUE.offer(new Entry(file, new ArrayList<String>(lines)))) {
            DROPPED.incrementAndGet();
        }
    }

    private static void start() {
        Thread running = worker;
        if (running != null && running.isAlive()) {
            return;
        }
        startSlow();
    }

    private static synchronized void startSlow() {
        if (worker != null && worker.isAlive()) {
            return;
        }
        worker = new Thread(new Runnable() {
            @Override
            public void run() {
                List<Entry> batch = new ArrayList<Entry>();
                while (true) {
                    Entry entry;
                    try {
                        entry = QUEUE.take();
                    } catch (InterruptedException e) {
                        return;
                    }
                    // Take the rest of the batch while holding WRITE_LOCK, so drain() waits for
                    // these entries instead of seeing an empty queue while they are unwritten.
                    synchronized (WRITE_LOCK) {
                        batch.clear();
                        batch.add(entry);
                        QUEUE.drainTo(batch, BATCH - 1);
                        writeRuns(batch);
                    }
                }
            }
        }, "Atlas-AsyncLog");
        worker.setDaemon(true);
        worker.start();
        if (!exitRegistered) {
            exitRegistered = true;

            atlas.management.Shutdown.register(atlas.management.Shutdown.Stage.FLUSH_LOGS, "AsyncLog",
                    AsyncLog::drain);
        }
    }

    static void drain() {
        Thread running;
        synchronized (AsyncLog.class) {
            running = worker;
            worker = null;
        }
        if (running != null) {
            running.interrupt();
            try {
                running.join(2000L);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
        List<Entry> batch = new ArrayList<Entry>();
        synchronized (WRITE_LOCK) {
            while (QUEUE.drainTo(batch, BATCH) > 0) {
                writeRuns(batch);
                batch.clear();
            }
        }
    }

    private static void writeRuns(List<Entry> batch) {
        int i = 0;
        while (i < batch.size()) {
            File file = batch.get(i).file;
            int end = i + 1;
            while (end < batch.size() && batch.get(end).file.equals(file)) {
                end++;
            }
            List<Entry> run = batch.subList(i, end);
            try {
                write(file, run);
            } catch (Throwable t) {
                FAILED.addAndGet(run.size());
            }
            i = end;
        }
    }

    private static void write(File file, List<Entry> run) {
        PrintWriter writer = null;
        try {
            File dir = file.getParentFile();
            if (dir != null && !dir.exists() && !dir.mkdirs()) {
                return;
            }
            writer = new PrintWriter(new FileWriter(file, true));
            for (Entry entry : run) {
                for (String line : entry.lines) {
                    writer.println(line);
                }
            }
            writer.flush();
        } catch (Exception ignored) {
            FAILED.addAndGet(run.size());
        } finally {
            if (writer != null) {
                writer.close();
            }
        }
    }
}
