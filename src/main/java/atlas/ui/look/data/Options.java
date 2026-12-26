package atlas.ui.look.data;

import atlas.ui.look.HudRoom;
import atlas.ui.look.LookSettings;
import atlas.ui.look.Looks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.SoundCategory;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.resources.Language;
import net.minecraft.client.resources.ResourcePackRepository;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.player.EnumPlayerModelParts;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class Options {
    public static final class Group {
        public final String id, name;
        public final List<Row> rows = new ArrayList<Row>();

        Group(String id, String name) {
            this.id = id;
            this.name = name;
        }

        Group add(Row r) {
            if (r != null) {
                this.rows.add(r);
            }
            return this;
        }
    }

    private static final Map<String, GameSettings.Options> KNOWN = new HashMap<String, GameSettings.Options>();

    private static final java.util.Set<String> SWITCHES = new java.util.HashSet<String>(Arrays.asList(
            "INVERT_MOUSE", "VIEW_BOBBING", "FBO_ENABLE", "CHAT_COLOR", "CHAT_LINKS", "CHAT_LINKS_PROMPT", "SNOOPER_ENABLED",
            "USE_FULLSCREEN", "ENABLE_VSYNC", "USE_VBO", "TOUCHSCREEN", "BLOCK_ALTERNATIVES", "REDUCED_DEBUG_INFO", "ENTITY_SHADOWS", "ANAGLYPH",
            "FAST_RENDER", "SMOOTH_FPS", "SMOOTH_WORLD", "FAST_MATH", "LAZY_CHUNK_LOADING", "RENDER_REGIONS", "SMART_ANIMATIONS", "CHUNK_UPDATES_DYNAMIC",
            "SKY", "STARS", "SUN_MOON", "SHOW_CAPES", "HELD_ITEM_TOOLTIPS", "SWAMP_COLORS", "SMOOTH_BIOMES", "DYNAMIC_FOV", "ALTERNATE_BLOCKS",
            "BETTER_SNOW", "CLEAR_WATER", "NATURAL_TEXTURES", "RANDOM_ENTITIES", "CUSTOM_COLORS", "CUSTOM_ENTITY_MODELS", "CUSTOM_FONTS", "CUSTOM_GUIS",
            "CUSTOM_ITEMS", "CUSTOM_SKY", "EMISSIVE_TEXTURES",
            "ANIMATED_FIRE", "ANIMATED_PORTAL", "ANIMATED_REDSTONE", "ANIMATED_EXPLOSION", "ANIMATED_FLAME", "ANIMATED_SMOKE", "ANIMATED_TERRAIN",
            "ANIMATED_TEXTURES", "RAIN_SPLASH", "WATER_PARTICLES", "PORTAL_PARTICLES", "VOID_PARTICLES", "POTION_PARTICLES", "FIREWORK_PARTICLES",
            "DRIPPING_WATER_LAVA", "LAGOMETER", "PROFILER", "SHOW_FPS", "SHOW_GL_ERRORS", "WEATHER", "ADVANCED_TOOLTIPS"));

    private static GameSettings settings() {
        return Minecraft.getMinecraft().gameSettings;
    }

    static GameSettings.Options find(String name) {
        if (KNOWN.isEmpty()) {
            for (GameSettings.Options o : GameSettings.Options.values()) {
                KNOWN.put(o.name(), o);
            }
        }
        return KNOWN.get(name);
    }

    private static final java.util.Set<String> SLOW = new java.util.HashSet<String>(Arrays.asList("RENDER_DISTANCE", "AO_LEVEL", "MIPMAP_LEVELS", "MIPMAP_TYPE", "AF_LEVEL", "AA_LEVEL"));

    private static final java.util.Set<String> RELOADS = new java.util.HashSet<String>(Arrays.asList("MIPMAP_LEVELS", "MIPMAP_TYPE", "AF_LEVEL", "ALTERNATE_BLOCKS", "BLOCK_ALTERNATIVES",
            "CUSTOM_ENTITY_MODELS", "EMISSIVE_TEXTURES", "CUSTOM_ITEMS", "CLEAR_WATER", "CONNECTED_TEXTURES"));

    static final class Opt extends Row {
        private final GameSettings.Options option;
        private String shown = "";
        private long at;

        private Opt(Kind kind, GameSettings.Options o, String label) {
            super(kind, label);
            this.option = o;
            this.typed = false;
            this.slow = SLOW.contains(o.name());
            this.busy = RELOADS.contains(o.name()) ? "Loading the textures again" : "";
        }

        @Override
        protected boolean same(float v) {
            return this.option.denormalizeValue(v) == settings().getOptionFloatValue(this.option);
        }

        private String at(float v) {
            String off = I18n.format("options.off");
            switch (this.option.name()) {
                case "RENDER_DISTANCE":
                    return I18n.format("options.chunks", (int) v);
                case "AO_LEVEL":
                    return v <= 0.0F ? off : Math.round(v * 100.0F) + "%";
                case "MIPMAP_LEVELS":
                    return v < 1.0F ? off : v >= 4.0F ? I18n.format("of.general.max") : String.valueOf((int) v);
                case "MIPMAP_TYPE":
                    return I18n.format("of.options.mipmap." + new String[]{"nearest", "linear", "bilinear", "trilinear"}[Math.max(0, Math.min(3, (int) v))]);
                default:
                    return v <= 1.0F && this.option.name().equals("AF_LEVEL") || v <= 0.0F ? off : String.valueOf((int) v);
            }
        }

        static Row of(String name) {
            GameSettings.Options o = find(name);
            if (o == null) {
                return null;
            }
            String s = settings().getKeyBinding(o);
            int cut = s.indexOf(": ");
            String label = cut > 0 ? s.substring(0, cut) : I18n.format(o.getEnumString());
            return new Opt(o.getEnumFloat() ? Kind.NUMBER : SWITCHES.contains(name) ? Kind.SWITCH : Kind.CHOICE, o, Servers.clean(label));
        }

        @Override
        public String shown() {
            if (!Float.isNaN(this.held)) {
                return Servers.clean(this.at(this.option.denormalizeValue(this.held)));
            }
            long now = System.currentTimeMillis();
            if (now - this.at > 120L) {
                this.at = now;
                String s = settings().getKeyBinding(this.option);
                int cut = s.indexOf(": ");
                this.shown = Servers.clean(cut > 0 ? s.substring(cut + 2) : s);
            }
            return this.shown;
        }

        @Override
        public boolean on() {
            if (this.option.getEnumBoolean()) {
                return settings().getOptionOrdinalValue(this.option);
            }
            return this.shown().equalsIgnoreCase(Servers.clean(I18n.format("options.on")));
        }

        @Override
        public void set(boolean v) {
            if (v != this.on()) {
                settings().setOptionValue(this.option, 1);
                this.at = 0L;
            }
        }

        @Override
        public float number() {
            return this.option.normalizeValue(settings().getOptionFloatValue(this.option));
        }

        @Override
        public void set(float v) {
            settings().setOptionFloatValue(this.option, this.option.denormalizeValue(v));
            this.at = 0L;
        }

        @Override
        public void step(int d) {
            settings().setOptionValue(this.option, 1);
            this.at = 0L;
        }
    }

    private static Row game(String name) {
        return Opt.of(name);
    }

    private static void all(Group g, String... names) {
        for (String n : names) {
            g.add(game(n));
        }
    }

    public interface Opener {
        void open(java.util.function.Function<GuiScreen, GuiScreen> screen);
    }

    public final List<Group> groups = new ArrayList<Group>();
    public final Packs packs;
    private Group packGroup;
    private final Runnable restyled;

    public Options(final Opener opener, Runnable restyled, Packs chosen) {
        this.restyled = restyled;
        this.packs = chosen == null ? new Packs() : chosen;
        final GameSettings g = settings();
        Group look = new Group("interface", "Interface");
        final LookSettings l = LookSettings.get();
        look.add(Row.head("Look"));
        look.add(Row.choice("Interface", "The whole interface changes at once, without a restart. Previous is the one from before.",
                () -> Looks.NAMES, () -> Looks.index(l.style), i -> Looks.choose(Looks.IDS[i])));
        look.add(Row.choice("Light or dark", "Light by day and dark by night, or always one of them. The small sun and moon in every menu do the same.",
                () -> new String[]{"By the clock", "Light", "Dark"}, () -> l.tone, i -> {
                    l.tone = i;
                    l.save();
                }));
        look.add(Row.toggle("HUD follows the look", "Module list, target, keys, scoreboard, hotbar and notices in this look. Off, they stay as their modules draw them.",
                () -> l.hud, v -> {
                    l.hud = v;
                    l.save();
                }));
        look.add(Row.toggle("Keep HUD parts apart", "A part that would cover another moves to the nearest free place. Where you put it is kept, and it goes back when there is room.",
                () -> l.apart, v -> {
                    l.apart = v;
                    l.save();
                    HudRoom.again();
                }));
        look.add(Row.toggle("Capsules in the module list", "Liquid Glass: a capsule of its own for every name. Off, only the words.",
                () -> l.rows, v -> {
                    l.rows = v;
                    l.save();
                }));
        look.add(Row.toggle("Module menu follows the look", "Off, the menu key opens the menu chosen in the ClickGUI module.",
                () -> l.menu, v -> {
                    l.menu = v;
                    l.save();
                }));
        Row size = Row.number("Menu size", "How large the menus are, of what fits the window.", 70, 130, true, "%", () -> (float) l.size, v -> {
            l.size = Math.round(v);
            l.save();
        });

        size.slow = true;
        look.add(size);
        look.add(Row.toggle("Reduce motion", "Things appear in place instead of sliding and growing.", () -> l.still, v -> {
            l.still = v;
            l.save();
        }));
        look.add(Row.head("Sound"));
        look.add(Row.toggle("Interface sounds", "Buttons, switches, sliders and notices.", () -> l.sounds, v -> {
            l.sounds = v;
            l.save();
        }));
        look.add(Row.number("Interface volume", "Of the game's master volume.", 0, 100, true, "%", () -> (float) l.volume, v -> {
            l.volume = Math.round(v);
            l.save();
        }));
        look.add(Row.toggle("Module sounds", "Switching a module by its key makes this look's sound instead of the game's click.", () -> l.moduleSounds, v -> {
            l.moduleSounds = v;
            l.save();
        }));
        this.groups.add(look);

        Group video = new Group("video", "Video");
        all(video, "FOV", "RENDER_DISTANCE", "FRAMERATE_LIMIT", "GUI_SCALE", "GAMMA", "GRAPHICS", "AMBIENT_OCCLUSION", "AO_LEVEL", "PARTICLES", "DYNAMIC_LIGHTS",
                "DYNAMIC_FOV", "VIEW_BOBBING", "ENTITY_SHADOWS", "USE_FULLSCREEN", "FULLSCREEN_MODE", "ENABLE_VSYNC", "ANAGLYPH");
        final GuiFactory shaders = GuiFactory.find("net.optifine.shaders.gui.GuiShaders");
        if (shaders != null) {
            video.add(Row.action("Shader packs", "Open", "OptiFine's own list.", () -> opener.open(shaders::make)));
        }
        this.groups.add(video);

        Group quality = new Group("quality", "Quality");
        all(quality, "MIPMAP_LEVELS", "MIPMAP_TYPE", "AF_LEVEL", "AA_LEVEL", "CONNECTED_TEXTURES", "BETTER_GRASS", "BETTER_SNOW", "CLEAR_WATER", "NATURAL_TEXTURES",
                "RANDOM_ENTITIES", "CUSTOM_COLORS", "CUSTOM_ENTITY_MODELS", "CUSTOM_FONTS", "CUSTOM_GUIS", "CUSTOM_ITEMS", "CUSTOM_SKY", "EMISSIVE_TEXTURES",
                "CLOUDS", "CLOUD_HEIGHT", "TREES", "RAIN", "FOG_FANCY", "FOG_START", "SKY", "STARS", "SUN_MOON", "VIGNETTE", "TRANSLUCENT_BLOCKS", "DROPPED_ITEMS",
                "SHOW_CAPES", "HELD_ITEM_TOOLTIPS", "SWAMP_COLORS", "SMOOTH_BIOMES", find("ALTERNATE_BLOCKS") != null ? "ALTERNATE_BLOCKS" : "BLOCK_ALTERNATIVES");
        this.groups.add(quality);

        Group perf = new Group("perf", "Performance");
        all(perf, "FAST_RENDER", "FAST_MATH", "SMOOTH_FPS", "SMOOTH_WORLD", "RENDER_REGIONS", "SMART_ANIMATIONS", "LAZY_CHUNK_LOADING", "CHUNK_UPDATES", "CHUNK_UPDATES_DYNAMIC",
                "USE_VBO", "FBO_ENABLE", "SHOW_FPS", "LAGOMETER", "PROFILER");
        this.groups.add(perf);

        Group anim = new Group("animations", "Animations");
        all(anim, "ANIMATED_WATER", "ANIMATED_LAVA", "ANIMATED_FIRE", "ANIMATED_PORTAL", "ANIMATED_REDSTONE", "ANIMATED_EXPLOSION", "ANIMATED_FLAME", "ANIMATED_SMOKE",
                "ANIMATED_TERRAIN", "ANIMATED_TEXTURES", "VOID_PARTICLES", "WATER_PARTICLES", "PORTAL_PARTICLES", "POTION_PARTICLES", "FIREWORK_PARTICLES", "RAIN_SPLASH",
                "DRIPPING_WATER_LAVA");
        if (!anim.rows.isEmpty()) {
            this.groups.add(anim);
        }

        Group audio = new Group("audio", "Sound");
        for (final SoundCategory c : SoundCategory.values()) {
            audio.add(Row.number(I18n.format("soundCategory." + c.getCategoryName()), "", 0, 100, true, "%", () -> g.getSoundLevel(c) * 100.0F, v -> {
                g.setSoundLevel(c, v / 100.0F);
            }));
        }
        this.groups.add(audio);

        Group controls = new Group("controls", "Controls");
        all(controls, "SENSITIVITY", "INVERT_MOUSE", "TOUCHSCREEN");
        Map<String, List<KeyBinding>> byGroup = new LinkedHashMap<String, List<KeyBinding>>();
        KeyBinding[] keys = g.keyBindings.clone();
        Arrays.sort(keys);
        for (KeyBinding k : keys) {
            byGroup.computeIfAbsent(k.getKeyCategory(), c -> new ArrayList<KeyBinding>()).add(k);
        }
        for (Map.Entry<String, List<KeyBinding>> e : byGroup.entrySet()) {
            controls.add(Row.head(I18n.format(e.getKey())));
            for (final KeyBinding k : e.getValue()) {
                controls.add(new Key(k));
            }
        }
        this.groups.add(controls);

        this.packGroup = new Group("packs", "Resource packs");
        this.groups.add(this.packGroup);
        this.packRows();

        Group skin = new Group("skin", "Skin");
        for (final EnumPlayerModelParts p : EnumPlayerModelParts.values()) {
            skin.add(Row.toggle(Servers.clean(p.func_179326_d().getUnformattedText()), "", () -> g.getModelParts().contains(p), v -> g.setModelPartEnabled(p, v)));
        }
        this.groups.add(skin);

        Group chat = new Group("chat", "Chat");
        all(chat, "CHAT_VISIBILITY", "CHAT_COLOR", "CHAT_LINKS", "CHAT_LINKS_PROMPT", "CHAT_OPACITY", "CHAT_SCALE", "CHAT_WIDTH", "CHAT_HEIGHT_FOCUSED", "CHAT_HEIGHT_UNFOCUSED");
        this.groups.add(chat);

        Group language = new Group("language", "Language");
        final List<Language> known = new ArrayList<Language>(Minecraft.getMinecraft().getLanguageManager().getLanguages());
        final String[] names = new String[known.size()];
        for (int i = 0; i < names.length; i++) {
            names[i] = Servers.clean(known.get(i).toString());
        }
        Row speech = Row.choice("Game language", "Every text of the game's. Choosing one reloads the textures.", () -> names,
                () -> Math.max(0, known.indexOf(Minecraft.getMinecraft().getLanguageManager().getCurrentLanguage())), i -> this.speak(known.get(i)));
        speech.busy = "Loading the language";
        language.add(speech);
        all(language, "FORCE_UNICODE_FONT");
        this.groups.add(language);

        final Minecraft mc = Minecraft.getMinecraft();
        if (mc.isSingleplayer() && mc.theWorld != null) {
            Group world = new Group("world", "World");
            final net.minecraft.world.EnumDifficulty[] all = net.minecraft.world.EnumDifficulty.values();
            final String[] levels = new String[all.length];
            for (int i = 0; i < all.length; i++) {
                levels[i] = I18n.format(all[i].getDifficultyResourceKey());
            }
            if (mc.theWorld.getWorldInfo().isHardcoreModeEnabled() || mc.theWorld.getWorldInfo().isDifficultyLocked()) {
                world.add(Row.action("Difficulty: " + levels[mc.theWorld.getDifficulty().ordinal()] + ", locked", "", "", () -> {
                }));
            } else {
                world.add(Row.choice("Difficulty", "", () -> levels, () -> mc.theWorld.getDifficulty().ordinal(), i -> mc.theWorld.getWorldInfo().setDifficulty(all[i])));
                world.add(Row.action("Lock the difficulty", "Lock", "It cannot be changed in this world after that.", () -> atlas.ui.look.Looks.app().ask("Lock the difficulty?",
                        "It stays at " + levels[mc.theWorld.getDifficulty().ordinal()] + " in this world for good.", "Lock", () -> {
                            mc.theWorld.getWorldInfo().setDifficultyLocked(true);
                            if (this.restyled != null) {
                                this.restyled.run();
                            }
                        })));
            }
            this.groups.add(world);
        }

        Group other = new Group("other", "Other");
        all(other, "ADVANCED_TOOLTIPS", "WEATHER", "TIME", "AUTOSAVE_TICKS", "SCREENSHOT_SIZE", "SHOW_GL_ERRORS", "REDUCED_DEBUG_INFO", "SNOOPER_ENABLED");
        other.add(Row.action("The game's own option screens", "Open", "Broadcast settings and whatever other mods add there.",
                () -> opener.open(back -> new net.minecraft.client.gui.GuiOptions(back, g))));
        this.groups.add(other);
    }

    public static final class Key extends Row {
        public final KeyBinding key;

        Key(KeyBinding key) {
            super(Kind.KEY, I18n.format(key.getKeyDescription()));
            this.key = key;
        }

        @Override
        public int key() {
            return this.key.getKeyCode();
        }

        @Override
        public String shown() {
            return GameSettings.getKeyDisplayString(this.key.getKeyCode());
        }

        @Override
        public void bind(int code) {
            settings().setOptionKeyBinding(this.key, code);
            KeyBinding.resetKeyBindingArrayAndHash();
        }

        @Override
        public boolean changed() {
            return this.key.getKeyCode() != this.key.getKeyCodeDefault();
        }

        @Override
        public void reset() {
            this.bind(this.key.getKeyCodeDefault());
        }

        public boolean clashes() {
            if (this.key.getKeyCode() == 0) {
                return false;
            }
            for (KeyBinding k : settings().keyBindings) {
                if (k != this.key && k.getKeyCode() == this.key.getKeyCode()) {
                    return true;
                }
            }
            return false;
        }
    }

    private void packRows() {
        List<Row> rows = this.packGroup.rows;
        rows.clear();
        rows.add(Row.head("In use, the top one over the others"));
        if (this.packs.used.isEmpty()) {
            rows.add(Row.action("Only the game's own textures", "", "", () -> {
            }));
        }
        for (final ResourcePackRepository.Entry e : this.packs.used) {
            Row r = Row.toggle(Packs.name(e), Servers.clean(e.getTexturePackDescription()), () -> true, v -> this.flip(e));
            if (this.packs.used.indexOf(e) > 0) {
                r.up = () -> {
                    this.packs.lift(e);
                    this.packRows();
                };
            }
            rows.add(r);
        }
        rows.add(Row.head("Available"));
        for (final ResourcePackRepository.Entry e : this.packs.rest) {
            rows.add(Row.toggle(Packs.name(e), Servers.clean(e.getTexturePackDescription()), () -> false, v -> this.flip(e)));
        }
        rows.add(Row.head("Folder"));
        rows.add(new Row(Row.Kind.ACTION, "Apply the changes") {
            @Override
            public boolean visible() {
                return Options.this.packs.changed();
            }

            @Override
            public String text() {
                return "Apply";
            }

            @Override
            public void act() {
                Options.this.packs.apply();
            }
        });
        rows.get(rows.size() - 1).busy = "Loading the resource packs";
        rows.add(Row.action("Resource pack folder", "Open", "", () -> {
            java.io.File dir = Minecraft.getMinecraft().getResourcePackRepository().getDirResourcepacks();
            open(dir);
        }));
        rows.add(Row.action("Read the folder again", "Read", "", () -> {
            this.packs.read();
            this.packRows();
        }));
    }

    static void open(java.io.File dir) {
        try {
            java.awt.Desktop.getDesktop().open(dir.getCanonicalFile());
        } catch (Throwable t) {
            org.lwjgl.Sys.openURL("file://" + dir.getAbsolutePath());
        }
    }

    private void flip(ResourcePackRepository.Entry e) {
        this.packs.toggle(e);
        this.packRows();
    }

    private void speak(Language language) {
        Minecraft mc = Minecraft.getMinecraft();
        mc.getLanguageManager().setCurrentLanguage(language);
        mc.gameSettings.language = language.getLanguageCode();
        mc.refreshResources();
        mc.fontRendererObj.setUnicodeFlag(mc.getLanguageManager().isCurrentLocaleUnicode() || mc.gameSettings.forceUnicodeFont);
        mc.fontRendererObj.setBidiFlag(mc.getLanguageManager().isCurrentLanguageBidirectional());
        mc.gameSettings.saveOptions();
        if (this.restyled != null) {
            this.restyled.run();
        }
    }

    public void leave() {
        for (Group g : this.groups) {
            for (Row r : g.rows) {
                r.settle();
            }
        }
        settings().saveOptions();
        this.packs.apply();
    }

    private static final class GuiFactory {
        private final java.lang.reflect.Constructor<?> make;

        private GuiFactory(java.lang.reflect.Constructor<?> make) {
            this.make = make;
        }

        static GuiFactory find(String name) {
            try {
                return new GuiFactory(Class.forName(name).getConstructor(GuiScreen.class, GameSettings.class));
            } catch (Throwable t) {
                return null;
            }
        }

        GuiScreen make(GuiScreen back) {
            try {
                return (GuiScreen) this.make.newInstance(back, settings());
            } catch (Throwable t) {
                return back;
            }
        }
    }
}
