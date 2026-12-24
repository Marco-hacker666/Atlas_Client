package atlas.management;

import java.util.ArrayList;
import java.util.List;

final class WeaponTrace {
    static final int NEW_FIGHT_TICKS = 60;

    private static final int BEFORE_TICKS = 20;
    private static final int NEVER = -1000000;

    private boolean open;
    private boolean decided;
    private int target;
    private String name = "";
    private int firstTick;
    private int lastTick;
    private String firstItem = "";
    private int wrong;

    private int changedTick = NEVER;
    private int waited;
    private float drew;

    int fights;
    int wrongFirst;
    int wrongAttacks;

    void clear() {
        this.open = false;
        this.changedTick = NEVER;
        this.fights = 0;
        this.wrongFirst = 0;
        this.wrongAttacks = 0;
    }

    void changed(int tick, int waitedTicks, float drawn) {
        this.changedTick = tick;
        this.waited = waitedTicks;
        this.drew = drawn;
    }

    List<String> attack(int targetId, String targetName, int tick, String item, boolean weapon) {
        List<String> lines = new ArrayList<String>();
        if (!this.open || targetId != this.target || tick - this.lastTick > NEW_FIGHT_TICKS) {
            this.end(lines);
            this.open = true;
            this.decided = false;
            this.target = targetId;
            this.name = targetName;
            this.firstTick = tick;
            this.firstItem = item;
            this.wrong = 0;
            this.fights++;
            if (!weapon) {
                this.wrongFirst++;
            }
        }
        this.lastTick = tick;
        if (this.decided) {
            return lines;
        }
        if (!weapon) {
            this.wrong++;
            this.wrongAttacks++;
            return lines;
        }
        this.decided = true;
        if (this.wrong == 0) {
            lines.add("vs " + this.name + " | first attack with " + this.firstItem + this.change());
        } else {
            lines.add("vs " + this.name + " | first attack with " + this.firstItem + " | " + item + " after " + this.wrong
                    + (this.wrong == 1 ? " attack, " : " attacks, ") + (tick - this.firstTick) + "t" + this.change());
        }
        return lines;
    }

    List<String> tick(int tick) {
        List<String> lines = new ArrayList<String>();
        if (this.open && tick - this.lastTick > NEW_FIGHT_TICKS) {
            this.end(lines);
        }
        return lines;
    }

    void end(List<String> lines) {
        if (this.open && !this.decided) {
            lines.add("vs " + this.name + " | " + this.wrong + (this.wrong == 1 ? " attack" : " attacks") + " with "
                    + this.firstItem + ", the weapon never came out" + this.change());
        }
        this.open = false;
    }

    private String change() {
        int after = this.changedTick - this.firstTick;
        if (this.changedTick == NEVER || after < -BEFORE_TICKS) {
            return " | AutoWeapon changed nothing";
        }
        String when = after == 0 ? "in the tick of the first attack"
                : Math.abs(after) + "t " + (after < 0 ? "before" : "after") + " the first attack";
        return String.format(" | AutoWeapon changed the slot %s (waited %dt, drew %.1f)", when, this.waited, this.drew);
    }
}
