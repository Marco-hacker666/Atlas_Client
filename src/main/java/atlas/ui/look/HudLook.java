package atlas.ui.look;

import atlas.ui.look.gfx.Ui;

import java.util.List;

public interface HudLook {
    final class Line {
        public String name, info;

        public float in, at, wide;
    }

    final class Facts {
        public String server = "", user = "";
        public int fps, ping;
        public boolean local;

        public float heading;
    }

    final class Target {
        public String name = "";
        public float health, most, distance, bearing;

        public int skin;

        public float in, hurt;
        public float own;
        public int armor;
    }

    final class Keys {
        public boolean w, a, s, d, jump, left, right, space, mouse, cps;
        public int leftCps, rightCps;
    }

    float rowHeight();

    float rowWidth(Line l);

    void list(Ui u, List<Line> lines, float w, float h, boolean right, boolean low);

    float[] islandSize(Facts f);

    void island(Ui u, Facts f, List<App.Note> notes);

    float[] markSize(Facts f);

    void mark(Ui u, Facts f);

    float[] targetSize();

    void target(Ui u, Target t);

    float[] keysSize(boolean space, boolean mouse);

    void keys(Ui u, Keys k);

    float[] boardSize(String title, List<String[]> lines);

    void board(Ui u, String title, List<String[]> lines, float w, float h);

    void hotbar(Ui u, int chosen, float w, float h, boolean panel);

    boolean notesOnTop();

    float[] notesSize(int count);

    void notes(Ui u, List<App.Note> notes);

    void panel(Ui u, float x, float y, float w, float h, float r);
}
