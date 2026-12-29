package atlas.util;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** What the server said while something was tried, and when: each thing in its own line, only the many confirmations are counted together. */
public final class ReplyLog {
    private static final int MOST = 40;
    /** Said to every click on a block anyway: anything else tells more. */
    public static final String BLOCK = "block at ";

    private final List<String> lines = new ArrayList<String>();
    private long start;
    private long asked = -1L;
    private String first;
    private long firstAt;
    private int more;

    private int confirmed;
    private int refused;
    private int firstId;
    private int lastId;
    private int step;
    private boolean even;
    private long firstConfirm;
    private long lastConfirm;
    private int alive;

    public synchronized void begin(long now) {
        this.lines.clear();
        this.start = now;
        this.asked = -1L;
        this.first = null;
        this.more = this.confirmed = this.refused = this.alive = 0;
        this.step = 0;
        this.even = true;
    }

    private void add(long now, String sign, String what) {
        if (this.lines.size() >= MOST) {
            this.more++;
        } else {
            this.lines.add(String.format(Locale.ROOT, "%+6d ms %s %s", now - this.start, sign, what));
        }
    }

    /** The odd thing itself. */
    public synchronized void sent(String what, long now) {
        if (this.first == null) {
            // what is answered is the last thing before the answer
            this.asked = now;
        }
        this.add(now, ">", what);
    }

    public synchronized void got(String what, long now) {
        if (this.asked >= 0L && (this.first == null || this.first.startsWith(BLOCK) && !what.startsWith(BLOCK))) {
            this.first = what;
            this.firstAt = now;
        }
        this.add(now, "<", what);
    }

    public synchronized void confirmation(int id, boolean accepted, long now) {
        if (this.confirmed == 0) {
            this.firstId = id;
            this.firstConfirm = now;
        } else if (this.confirmed == 1) {
            this.step = id - this.lastId;
        } else if (id - this.lastId != this.step) {
            this.even = false;
        }
        this.lastId = id;
        this.lastConfirm = now;
        this.confirmed++;
        this.refused += accepted ? 0 : 1;
    }

    public synchronized void keepAlive() {
        this.alive++;
    }

    public synchronized int confirmations() {
        return this.confirmed;
    }

    /** How the confirmations came, or null if there were none. */
    public synchronized String rhythm() {
        if (this.confirmed == 0) {
            return null;
        }
        double seconds = (this.lastConfirm - this.firstConfirm) / 1000.0;
        String often = this.confirmed > 1 && seconds > 0.0 ? String.format(Locale.ROOT, ", %.0f a second", (this.confirmed - 1) / seconds) : "";
        String ids = this.confirmed == 1 ? "id " + this.firstId : "ids " + this.firstId + " to " + this.lastId
                + (this.even ? ", each " + (this.step > 0 ? "+" : "") + this.step : ", not in even steps");
        return this.confirmed + " confirmations" + often + ", " + ids + (this.refused > 0 && this.refused < this.confirmed ? ", " + this.refused + " say no" : "");
    }

    /** The first answer to it in a few words. */
    public synchronized String brief() {
        if (this.first == null) {
            return "";
        }
        return this.first + " after " + (this.firstAt - this.asked) + " ms";
    }

    public synchronized List<String> lines() {
        List<String> all = new ArrayList<String>(this.lines);
        if (this.more > 0) {
            all.add("       and " + this.more + " more");
        }
        String rhythm = this.rhythm();
        if (rhythm != null) {
            all.add("       " + rhythm);
        }
        if (this.alive > 0) {
            all.add("       " + this.alive + " keep-alives");
        }
        return all;
    }
}
