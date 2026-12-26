package atlas.ui.look;

import atlas.ui.look.gfx.Fonts;
import atlas.ui.look.gfx.Ui;

public abstract class Look {
    public final String id, name, sounds;

    protected Look(String id, String name) {
        this.id = id;
        this.name = name;
        this.sounds = id;
    }

    public void enter(App app, String screen, String was) {
    }

    public boolean back(App app) {
        return false;
    }

    public abstract void draw(App app, String screen);

    public void listChanged() {
    }

    public abstract HudLook hud();

    public void busy(Ui u, String text) {
        Fonts.Face f = this.face(true);
        float z = 12 * this.grow(), w = Ui.width(f, text, z) + 44, h = 36;
        u.rect(0, 0, u.w, u.h, 0x59060A14);
        u.shadow(u.w / 2 - w / 2, u.h / 2 - h / 2, w, h, h / 2, 16, 0x66000000, 4);
        u.rr(u.w / 2 - w / 2, u.h / 2 - h / 2, w, h, h / 2, 0xF2121826);
        u.text(text, u.w / 2, u.h / 2, f, z, 0xFFFFFFFF, 0.5F);
    }

    public static final class Trip {
        public String name = "", address = "", step = "", reason = "";

        public float part = -1.0F;
        public boolean world, lost;
        public Runnable cancel, again;
    }

    public abstract void trip(App app, Trip trip);

    public abstract void splash(Ui u, float part, String step);

    public abstract void ground(Ui u, boolean world);

    public abstract void button(Ui u, String key, float x, float y, float w, float h, String text, boolean on, boolean over);

    public abstract void slider(Ui u, String key, float x, float y, float w, float h, String text, float k, boolean on, boolean over);

    public abstract void check(Ui u, String key, float x, float y, float z, String text, boolean ticked, boolean on, boolean over);

    public abstract void field(Ui u, float x, float y, float w, float h, boolean focused, boolean on);

    public abstract void list(Ui u, float x, float y, float w, float h);

    public abstract void chosen(Ui u, float x, float y, float w, float h);

    public abstract void bar(Ui u, float x, float y, float h, float from, float to);

    public abstract void tip(Ui u, float x, float y, float w, float h);

    public abstract int panel(boolean world);

    public float grow() {
        return 1.0F;
    }

    public abstract Fonts.Face face(boolean strong);

    public abstract int ink(int rgb, boolean world);
}
