package atlas.ui.look.data;

import atlas.property.Property;
import atlas.property.properties.BooleanProperty;
import atlas.property.properties.ColorProperty;
import atlas.property.properties.FloatProperty;
import atlas.property.properties.IntProperty;
import atlas.property.properties.KeyProperty;
import atlas.property.properties.LongProperty;
import atlas.property.properties.ModeProperty;
import atlas.property.properties.PercentProperty;
import atlas.ui.impl.clickgui.atlas.SettingFacts;
import atlas.util.KeyBindUtil;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

public abstract class Row {
    public enum Kind {
        HEAD, SWITCH, NUMBER, CHOICE, COLOUR, TEXT, KEY, ACTION
    }

    public final Kind kind;
    public final String label;
    public String help = "";

    public float min, max = 1.0F;
    public boolean whole;
    public String unit = "";

    public Runnable up;

    public boolean typed = true;

    public boolean slow;

    public String busy = "";

    protected float held = Float.NaN;

    private float[] hsb;
    private int hsbOf;

    protected Row(Kind kind, String label) {
        this.kind = kind;
        this.label = label;
    }

    public boolean visible() {
        return true;
    }

    public boolean on() {
        return false;
    }

    public float number() {
        return 0.0F;
    }

    public String[] choices() {
        return new String[0];
    }

    public int choice() {
        return 0;
    }

    public int colour() {
        return 0xFFFFFFFF;
    }

    public String text() {
        return "";
    }

    public int key() {
        return 0;
    }

    public void set(boolean v) {
    }

    public void set(float v) {
    }

    public void choose(int i) {
    }

    public void step(int d) {
        int n = this.choices().length;
        if (n > 0) {
            this.choose((this.choice() + d + n) % n);
        }
    }

    public void paint(int rgb) {
    }

    public void write(String s) {
    }

    public void bind(int key) {
    }

    public void act() {
    }

    public boolean changed() {
        return false;
    }

    public void reset() {
    }

    public String heldBy() {
        return "";
    }

    public final float part() {
        return this.max <= this.min ? 0.0F : Math.max(0.0F, Math.min(1.0F, (this.now() - this.min) / (this.max - this.min)));
    }

    public final float now() {
        return Float.isNaN(this.held) ? this.number() : this.held;
    }

    protected boolean same(float v) {
        return v == this.number();
    }

    public final boolean settle() {
        float v = this.held;
        this.held = Float.NaN;
        if (Float.isNaN(v) || this.same(v)) {
            return false;
        }
        this.set(v);
        return true;
    }

    public final boolean slide(float v) {
        v = Math.max(this.min, Math.min(this.max, v));
        v = this.whole ? Math.round(v) : Math.round(v * 100.0F) / 100.0F;
        if (this.slow) {
            boolean moved = v != this.now();
            this.held = v;
            return moved;
        }
        if (this.same(v)) {
            return false;
        }
        this.set(v);
        return true;
    }

    public String shown() {
        switch (this.kind) {
            case SWITCH:
                return this.on() ? "On" : "Off";
            case NUMBER:
                return plain(this.now(), this.whole) + this.unit;
            case CHOICE: {
                String[] c = this.choices();
                int i = this.choice();
                return i >= 0 && i < c.length ? c[i] : "?";
            }
            case COLOUR:
                return String.format("#%06X", this.colour() & 0xFFFFFF);
            case KEY:
                return this.key() == 0 ? "None" : KeyBindUtil.getKeyName(this.key());
            default:
                return this.text();
        }
    }

    public static String plain(float v, boolean whole) {
        if (whole) {
            return String.valueOf(Math.round(v));
        }
        String s = Math.abs(v) >= 100.0F ? String.valueOf(Math.round(v)) : String.format(java.util.Locale.ROOT, "%.2f", v);
        return s.indexOf('.') > 0 && s.endsWith("0") ? s.substring(0, s.length() - 1) : s;
    }

    public final float[] hsb() {
        int c = this.colour() & 0xFFFFFF;
        if (this.hsb == null || this.hsbOf != c) {
            this.hsb = atlas.ui.look.gfx.Col.toHsb(c);
            this.hsbOf = c;
        }
        return this.hsb;
    }

    public final void mix(int part, float v) {
        float[] q = this.hsb();
        q[part] = Math.max(0.0F, Math.min(part == 0 ? 0.999F : 1.0F, v));
        int c = atlas.ui.look.gfx.Col.hsb(q[0], q[1], q[2]) & 0xFFFFFF;
        this.hsbOf = c;
        this.paint(c);

        this.hsbOf = this.colour() & 0xFFFFFF;
    }

    public static Row head(String label) {
        return new Row(Kind.HEAD, label) {
        };
    }

    public static Row toggle(String label, String help, BooleanSupplier get, Consumer<Boolean> set) {
        Row r = new Row(Kind.SWITCH, label) {
            @Override
            public boolean on() {
                return get.getAsBoolean();
            }

            @Override
            public void set(boolean v) {
                set.accept(v);
            }
        };
        r.help = help;
        return r;
    }

    public static Row number(String label, String help, float min, float max, boolean whole, String unit, Supplier<Float> get, Consumer<Float> set) {
        Row r = new Row(Kind.NUMBER, label) {
            @Override
            public float number() {
                return get.get();
            }

            @Override
            public void set(float v) {
                set.accept(v);
            }
        };
        r.help = help;
        r.min = min;
        r.max = max;
        r.whole = whole;
        r.unit = unit;
        return r;
    }

    public static Row choice(String label, String help, Supplier<String[]> choices, Supplier<Integer> get, Consumer<Integer> set) {
        Row r = new Row(Kind.CHOICE, label) {
            @Override
            public String[] choices() {
                return choices.get();
            }

            @Override
            public int choice() {
                return get.get();
            }

            @Override
            public void choose(int i) {
                set.accept(i);
            }
        };
        r.help = help;
        return r;
    }

    public static Row key(String label, Supplier<Integer> get, Consumer<Integer> set, Supplier<Integer> fallback) {
        return new Row(Kind.KEY, label) {
            @Override
            public int key() {
                return get.get();
            }

            @Override
            public void bind(int key) {
                set.accept(key);
            }

            @Override
            public boolean changed() {
                return !get.get().equals(fallback.get());
            }

            @Override
            public void reset() {
                set.accept(fallback.get());
            }
        };
    }

    public static Row action(String label, String text, String help, Runnable act) {
        Row r = new Row(Kind.ACTION, label) {
            @Override
            public String text() {
                return text;
            }

            @Override
            public void act() {
                act.run();
            }
        };
        r.help = help;
        return r;
    }

    public static Row of(Property<?> p) {
        if (p instanceof BooleanProperty) {
            return new Of(Kind.SWITCH, p);
        }
        if (p instanceof PercentProperty) {
            Of r = new Of(Kind.NUMBER, p);
            r.min = ((PercentProperty) p).getMinimum();
            r.max = ((PercentProperty) p).getMaximum();
            r.whole = true;
            r.unit = "%";
            return r;
        }
        if (p instanceof IntProperty) {
            Of r = new Of(Kind.NUMBER, p);
            r.min = ((IntProperty) p).getMinimum();
            r.max = ((IntProperty) p).getMaximum();
            r.whole = true;
            return r;
        }
        if (p instanceof LongProperty) {
            Of r = new Of(Kind.NUMBER, p);
            r.min = ((LongProperty) p).getMinimum();
            r.max = ((LongProperty) p).getMaximum();
            r.whole = true;
            return r;
        }
        if (p instanceof FloatProperty) {
            Of r = new Of(Kind.NUMBER, p);
            r.min = ((FloatProperty) p).getMinimum();
            r.max = ((FloatProperty) p).getMaximum();
            return r;
        }
        if (p instanceof ModeProperty) {
            return new Of(Kind.CHOICE, p);
        }
        if (p instanceof ColorProperty) {
            return new Of(Kind.COLOUR, p);
        }
        if (p instanceof KeyProperty) {
            return new Of(Kind.KEY, p);
        }
        return p.getValue() instanceof String ? new Of(Kind.TEXT, p) : null;
    }

    public static final class Of extends Row {
        public final Property<?> property;

        Of(Kind kind, Property<?> p) {
            super(kind, p.getLabel());
            this.property = p;
            this.help = p.getHelp() == null ? "" : p.getHelp();
        }

        private void put(Object v) {
            this.property.setValue(v);
        }

        @Override
        public boolean visible() {
            return this.property.isVisible();
        }

        @Override
        public boolean on() {
            return Boolean.TRUE.equals(this.property.getValue());
        }

        @Override
        public float number() {
            return ((Number) this.property.getValue()).floatValue();
        }

        @Override
        public String[] choices() {
            return ((ModeProperty) this.property).visibleModes();
        }

        @Override
        public int choice() {
            int now = (Integer) this.property.getValue();
            int[] shown = ((ModeProperty) this.property).visibleIndices();
            for (int i = 0; i < shown.length; i++) {
                if (shown[i] == now) {
                    return i;
                }
            }
            return 0;
        }

        @Override
        public int colour() {
            return 0xFF000000 | (Integer) this.property.getValue();
        }

        @Override
        public String text() {
            return String.valueOf(this.property.getValue());
        }

        @Override
        public int key() {
            return (Integer) this.property.getValue();
        }

        @Override
        public void set(boolean v) {
            this.put(v);
        }

        @Override
        public void set(float v) {
            if (this.property instanceof FloatProperty) {
                this.put(v);
            } else if (this.property instanceof LongProperty) {
                this.put((long) Math.round(v));
            } else {
                this.put(Math.round(v));
            }
        }

        @Override
        public void choose(int i) {
            int[] shown = ((ModeProperty) this.property).visibleIndices();
            if (i >= 0 && i < shown.length) {
                this.put(shown[i]);
            }
        }

        @Override
        public void paint(int rgb) {
            this.put(rgb & 0xFFFFFF);
        }

        @Override
        public void write(String s) {
            this.put(s);
        }

        @Override
        public void bind(int key) {
            this.put(key);
        }

        @Override
        public boolean changed() {
            return SettingFacts.changed(this.property);
        }

        @Override
        public void reset() {
            SettingFacts.reset(this.property);
        }

        @Override
        public String heldBy() {
            String who = this.property.getSourceOwner();
            return who == null ? "" : who;
        }
    }
}
