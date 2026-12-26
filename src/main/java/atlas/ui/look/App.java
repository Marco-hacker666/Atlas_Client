package atlas.ui.look;

import atlas.Atlas;
import atlas.config.Config;
import atlas.module.Category;
import atlas.module.Module;
import atlas.module.ModuleCategories;
import atlas.module.modules.ServerProfiles;
import atlas.property.Property;
import atlas.script.ScriptHost;
import atlas.script.ScriptManager;
import atlas.ui.impl.clickgui.atlas.AtlasProfiles;
import atlas.ui.impl.clickgui.atlas.SettingFacts;
import atlas.ui.look.data.Accounts;
import atlas.ui.look.data.Options;
import atlas.ui.look.data.Row;
import atlas.ui.look.data.Servers;
import atlas.ui.look.data.Setup;
import atlas.ui.look.data.Worlds;
import atlas.ui.look.gfx.Ui;
import me.ksyz.accountmanager.auth.Account;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMultiplayer;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiSelectWorld;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.world.WorldSettings;
import net.minecraftforge.fml.client.FMLClientHandler;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class App {
    public static final String MENU = "menu", SERVERS = "servers", WORLDS = "worlds", ACCOUNTS = "accounts", MODS = "mods", SETTINGS = "settings",
            SETUP = "setup", PAUSE = "pause", MODULES = "modules", CONFIGS = "configs", PICK = "pick", CONNECT = "connect", LOST = "lost", STATS = "stats", AWARDS = "awards";

    public static final Minecraft MC = Minecraft.getMinecraft();

    public Ui u = new Ui(false);
    public Look look;

    public String screen = MENU, from = MENU;

    public double changed;

    public GuiScreen under;

    public final Servers servers = new Servers();
    public final Worlds worlds = new Worlds();
    public final Accounts accounts = new Accounts();
    public final Setup setup = new Setup();
    private Options options;
    public int server, world, account, config, group;
    private double clickedAt;
    private String clicked = "";

    public Dialog dialog;

    public static final class Pop {
        public final Row row;
        public final String id;
        public final float x, y, w;
        public final String key;

        Pop(Row row, String id, float x, float y, float w, String key) {
            this.row = row;
            this.id = id;
            this.x = x;
            this.y = y;
            this.w = w;
            this.key = key;
        }
    }

    public Pop pop;
    private int pops;

    public Row expand;

    public String listening;
    private java.util.function.IntConsumer heard;

    public String tip = "";

    public String editing, edited = "";

    public boolean retyped;

    public float out;

    public App() {
        this.u.sound = this::play;
    }

    public void play(String name) {
        if (this.look != null) {
            LookSounds.play(this.look.sounds, name);
        }
    }

    public float age() {
        return (float) ((this.u.now - this.changed) / 1000.0);
    }

    public boolean inGame() {
        return MC.theWorld != null && MC.thePlayer != null;
    }

    public void go(String id) {
        MC.displayGuiScreen(new LookScreen(id));
    }

    void entered(String id) {
        String was = this.screen;
        this.screen = id;
        this.changed = this.u.now;
        this.dialog = null;
        this.pop = null;
        this.expand = null;
        this.listening = null;
        this.keptPacks = null;
        this.editing = null;
        this.tip = "";
        this.u.loose();
        this.u.tidy();
        if (id.equals(SERVERS)) {
            this.servers.open();
            this.server = clamp(this.server, this.servers.list.size());
        } else if (id.equals(WORLDS)) {
            this.worlds.open();
            this.world = 0;
            this.worldsSeen = this.worlds.list;
        } else if (id.equals(ACCOUNTS)) {
            this.accounts.open();
            this.account = clamp(this.account, this.accounts.list().size());
        } else if (id.equals(SETUP)) {
            this.setup.open();
        } else if (id.equals(SETTINGS)) {
            this.options = null;
            this.group = clamp(this.group, this.options().groups.size());
        } else if (id.equals(PAUSE)) {
            this.volumeWas = MC.gameSettings.getSoundLevel(net.minecraft.client.audio.SoundCategory.MASTER);
            this.fovWas = MC.gameSettings.fovSetting;
        } else if (id.equals(MODULES)) {
            this.openModules();
        } else if (id.equals(CONFIGS)) {
            this.readConfigs();
        } else if (id.equals(STATS) || id.equals(AWARDS)) {
            atlas.ui.look.data.Records.ask();
        } else if (id.equals(MENU)) {
            this.servers.read();
            this.worlds.open();
        }
        this.look.enter(this, id, was);
    }

    private float volumeWas, fovWas;

    void left(String id) {
        this.sliding = null;
        if (this.work != null) {
            Runnable r = this.work;
            this.work = null;
            r.run();
        }
        if (id.equals(SERVERS)) {
            this.servers.close();
        } else if (id.equals(SETTINGS) && this.options != null) {
            Options o = this.options;
            this.options = null;
            o.leave();
        } else if (id.equals(SETUP)) {
            this.setup.leave();
        } else if (id.equals(PAUSE) && (this.volumeWas != MC.gameSettings.getSoundLevel(net.minecraft.client.audio.SoundCategory.MASTER)
                || this.fovWas != MC.gameSettings.fovSetting)) {
            MC.gameSettings.saveOptions();
        }
        if (this.u.focus != null) {
            this.u.blur();
        }
    }

    public Options options() {
        if (this.options == null) {
            this.options = new Options(screen -> Looks.show(screen.apply(new LookScreen(SETTINGS))), () -> {
                this.keptPacks = this.options == null ? null : this.options.packs;
                this.options = null;
            }, this.keptPacks);
            this.keptPacks = null;
        }
        return this.options;
    }

    private static int clamp(int i, int n) {
        return Math.max(0, Math.min(i, n - 1));
    }

    private atlas.ui.look.data.Packs keptPacks;

    public void back() {
        if (this.pop != null) {
            this.pop = null;
            this.play("back");
            return;
        }
        if (this.dialog != null) {
            Dialog d = this.dialog;
            this.dialog = null;
            this.play("back");
            if (d.refuse != null) {
                d.refuse.run();
            }
            return;
        }
        if (this.look.back(this)) {
            this.play("back");
            return;
        }
        switch (this.screen) {
            case MENU:
                return;
            case MODULES:
                if (!this.search.isEmpty()) {
                    this.search = "";
                    this.play("back");
                    return;
                }
                this.play("close");
                this.leave();
                return;
            case PAUSE:
                this.play("close");
                this.leave();
                return;
            case CONFIGS:
                this.play("back");
                this.go(MODULES);
                return;
            case PICK:

                this.play("back");
                if (Looks.active()) {
                    this.go(this.cameFrom());
                    return;
                }
                Looks.choose(LookSettings.get().style);
                return;
            default:
                this.play("back");
                if (this.inGame()) {
                    this.go(PAUSE);
                } else {
                    this.go(MENU);
                }
        }
    }

    public void leave() {
        GuiScreen to = this.under;
        this.under = null;
        MC.displayGuiScreen(to);
        if (MC.currentScreen == null) {
            MC.setIngameFocus();
        }
    }

    public boolean twice(String id) {
        boolean again = id.equals(this.clicked) && this.u.now - this.clickedAt < 400.0;
        this.clicked = again ? "" : id;
        this.clickedAt = this.u.now;
        return again;
    }

    public void menu(String id) {
        this.play("click");
        if (id.equals("quit")) {
            this.ask("Quit the game?", "The profile in use is saved first.", "Quit", MC::shutdown);
        } else {
            this.play("tab");
            this.pickedFrom = id.equals(PICK) ? this.screen : null;
            this.go(id);
        }
    }

    private String pickedFrom;

    String cameFrom() {
        String s = this.pickedFrom;
        this.pickedFrom = null;
        return s != null ? s : MC.theWorld == null ? MENU : PAUSE;
    }

    public void tone(int to) {
        LookSettings l = LookSettings.get();
        if (l.tone != to) {
            l.tone = to;
            l.save();
            this.play(to == 2 ? "off" : "on");
            if (l.style.equals(LookSettings.PREVIOUS)) {
                atlas.ui.impl.clickgui.atlas.AtlasClickGui.appearance(!l.night());
            }
        }
    }

    public void pause(String id) {
        this.play("click");
        switch (id) {
            case "resume":
                this.play("close");
                this.leave();
                break;
            case "lan":
                this.lan();
                break;
            case "leave":
                this.disconnect();
                break;
            default:
                this.play("tab");
                this.go(id);
        }
    }

    public boolean canLan() {
        return MC.isSingleplayer() && !MC.getIntegratedServer().getPublic();
    }

    private void lan() {
        if (!this.canLan()) {
            this.note(MC.isSingleplayer() ? "This world is already open" : "Only a world of your own can be opened", WARN);
            return;
        }
        final int[] v = {0, 0};
        final String[] modes = {"Survival", "Creative", "Adventure", "Spectator"}, ids = {"survival", "creative", "adventure", "spectator"};
        this.show(new Dialog("Open to LAN", "Open", d -> {
            String port = MC.getIntegratedServer().shareToLAN(WorldSettings.GameType.getByName(ids[v[0]]), v[1] == 1);
            if (port == null) {
                this.note("The world could not be opened", WARN);
            } else {
                this.note("Open on port " + port, GOOD);
                MC.ingameGUI.getChatGUI().printChatMessage(new net.minecraft.util.ChatComponentTranslation("commands.publish.started", port));
            }
        }).text("Players on this network can join.").row(Row.choice("Game mode of others", "", () -> modes, () -> v[0], i -> v[0] = i))
                .row(Row.toggle("Allow cheats", "", () -> v[1] == 1, on -> v[1] = on ? 1 : 0)));
    }

    public void disconnect() {
        boolean local = MC.isIntegratedServerRunning();
        MC.theWorld.sendQuittingDisconnectingPacket();
        MC.loadWorld(null);
        this.go(local ? WORLDS : SERVERS);
    }

    public void show(Dialog d) {
        this.dialog = d;
        this.pop = null;
        this.play("open");
    }

    public void ask(String title, String text, String ok, Runnable act) {
        this.show(new Dialog(title, ok, d -> act.run()).text(text));
    }

    public void answer() {
        Dialog d = this.dialog;
        if (d == null) {
            return;
        }
        for (Dialog.Field f : d.fields) {
            if (f.need && f.value.trim().isEmpty()) {
                d.wrong = true;
                this.play("error");
                return;
            }
        }
        this.u.focus = null;
        this.dialog = null;
        this.pop = null;
        d.act.accept(d);
    }

    public static final int ON = 0, OFF = 1, GOOD = 2, WARN = 3, INFO = 4;

    public static final class Note {
        public final String text, key;
        public int kind;
        public long at;

        public long life = 2700L;

        Note(String text, int kind) {
            this(text, kind, System.currentTimeMillis());
        }

        Note(String text, int kind, long at) {
            this.text = text;
            this.kind = kind;
            this.at = at;
            this.key = "n" + count++;
        }

        private static int count;

        public long age() {
            return System.currentTimeMillis() - this.at;
        }
    }

    public final List<Note> notes = new ArrayList<Note>();

    public void note(String text, int kind) {
        this.quietNote(text, kind);
        this.play(kind == WARN ? "alert" : "notify");
    }

    public void quietNote(String text, int kind) {
        for (int i = this.notes.size() - 1; i >= 0; i--) {
            if (this.notes.get(i).text.equals(text)) {
                this.notes.remove(i);
            }
        }
        this.notes.add(new Note(text, kind));
        if (this.notes.size() > 5) {
            this.notes.remove(0);
        }
    }

    public Servers.Entry server() {
        List<Servers.Entry> l = this.servers.list;
        return this.server >= 0 && this.server < l.size() ? l.get(this.server) : null;
    }

    private static final String[] PACK_MODES = {"Enabled", "Disabled", "Ask"};

    public void addServer() {
        this.play("click");
        final int[] mode = {2};
        this.show(new Dialog("Add server", "Save", d -> {
            this.servers.add(d.value(0), d.value(1), ServerData.ServerResourceMode.values()[mode[0]]);
            int n = 0;
            for (Servers.Entry e : this.servers.list) {
                n += e.lan ? 0 : 1;
            }
            this.server = n - 1;
            this.play("save");
        }).field("Name", "Minecraft Server", true).field("Address", "", true)
                .row(Row.choice("Server resource packs", "", () -> PACK_MODES, () -> mode[0], i -> mode[0] = i)));
    }

    public void editServer() {
        this.play("click");
        final Servers.Entry e = this.server();
        if (e == null || e.lan) {
            this.note(e == null ? "No server is chosen" : "A game on the local network is not in the list", WARN);
            return;
        }
        final int[] mode = {e.data.getResourceMode().ordinal()};
        this.show(new Dialog("Edit server", "Save", d -> {
            this.servers.edit(e, d.value(0), d.value(1), ServerData.ServerResourceMode.values()[mode[0]]);
            this.play("save");
        }).field("Name", e.data.serverName, true).field("Address", e.address(), true)
                .row(Row.choice("Server resource packs", "", () -> PACK_MODES, () -> mode[0], i -> mode[0] = i)));
    }

    public void removeServer() {
        this.play("click");
        final Servers.Entry e = this.server();
        if (e == null || e.lan) {
            return;
        }
        this.show(new Dialog("Delete \u201c" + e.name() + "\u201d?", "Delete", d -> {
            this.servers.remove(this.servers.list.indexOf(e));
            this.server = clamp(this.server, this.servers.list.size());
            this.play("off");
        }).text("It is removed from the list for good.").danger());
    }

    public void moveServer(int d) {
        int to = this.servers.move(this.server, d);
        if (to != this.server) {
            this.server = to;
            this.play("tab");
        }
    }

    public void refresh() {
        this.play("tab");
        this.servers.refresh();
    }

    public void direct() {
        this.play("click");
        this.show(new Dialog("Direct connection", "Join", d -> {
            MC.gameSettings.lastServer = d.value(0);
            MC.gameSettings.saveOptions();
            this.join(new ServerData("Minecraft Server", d.value(0), false));
        }).field("Address", MC.gameSettings.lastServer, true));
    }

    public void join() {
        Servers.Entry e = this.server();
        if (e != null) {
            this.join(e.data);
        }
    }

    public void join(ServerData data) {
        this.play("click");
        LookSettings l = LookSettings.get();
        String key = Servers.clean(data.serverName) + "\n" + data.serverIP;
        if (!key.equals(l.lastServer)) {
            l.lastServer = key;
            l.save();
        }
        Servers.network();
        FMLClientHandler.instance().setupServerList();
        FMLClientHandler.instance().connectToServer(new GuiMultiplayer(null), data);
    }

    public Servers.Entry lastServer() {
        String key = LookSettings.get().lastServer;
        int cut = key.indexOf('\n');
        if (cut < 0) {
            return this.servers.list.isEmpty() ? null : this.servers.list.get(0);
        }
        for (Servers.Entry e : this.servers.list) {
            if (e.address().equals(key.substring(cut + 1))) {
                return e;
            }
        }
        return this.servers.list.isEmpty() ? null : this.servers.list.get(0);
    }

    public boolean favourite(Servers.Entry e) {
        return LookSettings.get().favourites.contains(e.address());
    }

    public void favour(Servers.Entry e) {
        LookSettings l = LookSettings.get();
        boolean on = !l.favourites.remove(e.address());
        if (on) {
            l.favourites.add(e.address());
        }
        l.save();
        this.play(on ? "on" : "off");
    }

    private Row version;

    public Row version() {
        if (this.version == null) {
            final List<com.viaversion.viaversion.api.protocol.version.ProtocolVersion> all =
                    new ArrayList<com.viaversion.viaversion.api.protocol.version.ProtocolVersion>(de.florianmichael.vialoadingbase.ViaLoadingBase.PROTOCOLS);
            final String[] names = new String[all.size()];
            for (int i = 0; i < names.length; i++) {
                names[i] = all.get(i).getName();
            }
            this.version = Row.choice("Version", "The game version told to the server.", () -> names,
                    () -> Math.max(0, all.indexOf(de.florianmichael.vialoadingbase.ViaLoadingBase.getInstance().getTargetVersion())),
                    i -> de.florianmichael.vialoadingbase.ViaLoadingBase.getInstance().reload(all.get(i)));
        }
        return this.version;
    }

    private List<Worlds.Entry> worldsSeen;

    public Worlds.Entry world() {
        List<Worlds.Entry> l = this.worlds.list;
        if (l != this.worldsSeen) {
            List<Worlds.Entry> before = this.worldsSeen;
            this.worldsSeen = l;
            if (before != null && this.world >= 0 && this.world < before.size()) {
                for (int i = 0; i < l.size(); i++) {
                    if (l.get(i).dir.equals(before.get(this.world).dir)) {
                        this.world = i;
                        break;
                    }
                }
            }
        }
        return this.world >= 0 && this.world < l.size() ? l.get(this.world) : null;
    }

    public void playWorld() {
        Worlds.Entry w = this.world();
        if (w == null) {
            return;
        }
        this.play("click");
        FMLClientHandler.instance().tryLoadExistingWorld(new GuiSelectWorld(null), w.dir, w.name);
    }

    public void addWorld() {
        this.play("click");
        final Worlds.Plan p = new Worlds.Plan();
        this.show(new Dialog("Create world", "Create", d -> {
            p.name = d.value(0);
            p.seed = d.value(1);
            Worlds.create(p);
        }).field("Name", p.name, true).field("Seed, or empty for any", "", false)
                .row(Row.choice("Game mode", "", () -> Worlds.Plan.MODES, () -> p.mode, i -> p.mode = i))
                .row(Row.choice("World type", "", Worlds.Plan::typeNames, () -> p.type, i -> p.type = i))
                .row(Row.toggle("Villages, dungeons and other structures", "", () -> p.structures, v -> p.structures = v))
                .row(Row.toggle("Cheats", "", () -> p.cheats, v -> p.cheats = v))
                .row(Row.toggle("Bonus chest", "", () -> p.bonus, v -> p.bonus = v))
                .row(Row.action("Superflat and customized worlds", "Open", "", () -> Looks.show(new net.minecraft.client.gui.GuiCreateWorld(new LookScreen(WORLDS))))));
    }

    public void renameWorld() {
        this.play("click");
        final Worlds.Entry w = this.world();
        if (w != null) {
            this.show(new Dialog("Rename world", "Save", d -> {
                this.worlds.rename(w, d.value(0));
                this.play("save");
            }).field("Name", w.name, true));
        }
    }

    public void copyWorld() {
        Worlds.Entry w = this.world();
        if (w != null) {
            this.note("Copying " + w.name, INFO);
            this.worlds.copy(w, error -> {
                if (error == null) {
                    this.quietNote("Copied " + w.name, GOOD);
                    this.play("save");
                } else {
                    this.note("The copy failed: " + error, WARN);
                }
            });
        }
    }

    public void removeWorld() {
        this.play("click");
        final Worlds.Entry w = this.world();
        if (w != null) {
            this.show(new Dialog("Delete \u201c" + w.name + "\u201d?", "Delete", d -> {
                this.worlds.remove(w);
                this.world = clamp(this.world, this.worlds.list.size());
                this.play("off");
            }).text("The world folder is deleted. This cannot be undone.").danger());
        }
    }

    public Account account() {
        List<Account> l = this.accounts.list();
        return this.account >= 0 && this.account < l.size() ? l.get(this.account) : null;
    }

    public static final String[][] SIGN_IN = {{"Microsoft", "Sign in through your browser"}, {"Token", "Paste a refresh token"},
            {"Session", "Use a session id"}, {"Offline", "A name, for offline servers"}, {"Cookie", "Read a cookie file"}};

    public void login() {
        Account a = this.account();
        if (a == null || this.accounts.busy()) {
            return;
        }
        this.play("click");
        this.accounts.login(a);
        this.noteLogin = true;
    }

    private boolean noteLogin;

    public void addAccount(int kind) {
        this.play("click");
        GuiScreen back = new me.ksyz.accountmanager.gui.GuiAccountManager(null);
        switch (kind) {
            case 0:
                Looks.show(new me.ksyz.accountmanager.gui.GuiMicrosoftAuth(null));
                break;
            case 1:
                Looks.show(new me.ksyz.accountmanager.gui.GuiAddToken(back));
                break;
            case 2:
                Looks.show(new me.ksyz.accountmanager.gui.GuiSessionLogin(back));
                break;
            case 3:
                this.show(new Dialog("Add an offline account", "Add", d -> {
                    this.accounts.addOffline(d.value(0));
                    this.account = this.accounts.list().size() - 1;
                    this.play("save");
                }).text("For servers in offline mode. No sign-in happens.").field("Name", "", true));
                break;
            default:
                Looks.show(new me.ksyz.accountmanager.gui.GuiCookieLogin(back));
        }
    }

    public void removeAccount() {
        this.play("click");
        final Account a = this.account();
        if (a != null) {
            this.show(new Dialog("Remove \u201c" + Accounts.name(a) + "\u201d?", "Remove", d -> {
                this.accounts.remove(a);
                this.account = clamp(this.account, this.accounts.list().size());
                this.play("off");
            }).text("Only the entry on this computer is removed.").danger());
        }
    }

    public static final class Cat {
        public final String id, name, icon;
        public List<Module> modules = new ArrayList<Module>();

        Cat(String id, String name, String icon) {
            this.id = id;
            this.name = name;
            this.icon = icon;
        }

        public int on() {
            int n = 0;
            for (Module m : this.modules) {
                n += m.isEnabled() ? 1 : 0;
            }
            return n;
        }
    }

    public final List<Cat> cats = new ArrayList<Cat>();
    public int cat;
    public Module module;
    public String search = "";
    private final Map<Module, List<Row>> rows = new IdentityHashMap<Module, List<Row>>();
    private final Map<Module, Cat> home = new IdentityHashMap<Module, Cat>();

    public boolean dirty;
    private long dirtyAt;

    private void openModules() {
        atlas.module.ModuleDocs.setEnglish(true);
        this.cats.clear();
        this.home.clear();
        this.found = null;
        for (Category c : Category.values()) {
            Cat q = new Cat(c.name(), c.displayName(), c.name().toLowerCase());
            for (Module m : ModuleCategories.modulesIn(c, Atlas.moduleManager.modules)) {
                if (!(m instanceof ScriptHost)) {
                    q.modules.add(m);
                }
            }
            if (c != Category.THEME) {
                Collections.sort(q.modules, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
            }
            this.cats.add(q);
        }
        Cat scripts = new Cat("SCRIPTS", "Scripts", "mods");
        for (Module m : Atlas.moduleManager.modules.values()) {
            if (m instanceof ScriptHost) {
                scripts.modules.add(m);
            }
        }
        this.cats.add(scripts);
        for (Cat c : this.cats) {
            for (Module m : c.modules) {
                this.home.put(m, c);
            }
        }
        this.cat = clamp(this.cat, this.cats.size());
        if (this.module == null || !this.home.containsKey(this.module)) {
            this.module = this.cats.get(this.cat).modules.isEmpty() ? null : this.cats.get(this.cat).modules.get(0);
        }
        this.dirtyAt = 0L;
    }

    public Cat cat() {
        return this.cats.get(this.cat);
    }

    public Cat home(Module m) {
        return this.home.get(m);
    }

    public List<Row> rows(Module m) {
        List<Row> all = this.rows.get(m);
        List<Property<?>> properties = Atlas.propertyManager.properties.get(m.getClass());
        if (all == null || m instanceof ScriptHost) {
            all = new ArrayList<Row>();
            String group = "";
            if (properties != null) {
                for (Property<?> p : properties) {
                    Row r = Row.of(p);
                    if (r == null) {
                        continue;
                    }
                    String g = p.getGroup() == null ? "" : atlas.module.ModuleDocs.heading(p.getGroup());
                    if (!g.equals(group)) {
                        group = g;
                        if (!g.isEmpty()) {
                            all.add(Row.head(g));
                        }
                    }
                    all.add(r);
                }
            }
            if (m instanceof atlas.module.modules.Theme) {
                all.add(0, Row.choice("Saved theme", "The themes saved with .theme save NAME.", () -> {
                    List<String> l = atlas.ui.impl.clickgui.atlas.ThemeSwitch.names();
                    l = new ArrayList<String>(l);
                    l.add(0, "None");
                    return l.toArray(new String[0]);
                }, () -> atlas.ui.impl.clickgui.atlas.ThemeSwitch.names().indexOf(atlas.ui.impl.clickgui.atlas.ThemeSwitch.current()) + 1, i -> {
                    if (i > 0) {
                        atlas.ui.impl.clickgui.atlas.ThemeSwitch.load(atlas.ui.impl.clickgui.atlas.ThemeSwitch.names().get(i - 1));
                    }
                }));
            }
            if (!(m instanceof ScriptHost)) {
                this.rows.put(m, all);
            }
        }
        List<Row> out = new ArrayList<Row>();
        for (Row r : all) {
            if (r.kind == Row.Kind.HEAD) {
                if (!out.isEmpty() && out.get(out.size() - 1).kind == Row.Kind.HEAD) {
                    out.remove(out.size() - 1);
                }
                out.add(r);
            } else if (r.visible()) {
                out.add(r);
            }
        }
        if (!out.isEmpty() && out.get(out.size() - 1).kind == Row.Kind.HEAD) {
            out.remove(out.size() - 1);
        }
        return out;
    }

    public void open(Module m) {
        this.module = m;
        this.expand = null;
        this.pop = null;

        this.listening = null;
        Cat c = this.home.get(m);
        if (c != null) {
            this.cat = this.cats.indexOf(c);
        }
    }

    public void toggle(Module m) {
        boolean was = m.isEnabled();
        LookSounds.muteClick();
        m.toggle();
        this.touched();
        if (m.isEnabled() != was) {
            this.play(m.isEnabled() ? "on" : "off");
            this.quietNote(m.getName(), m.isEnabled() ? ON : OFF);
        }
    }

    public void resetModule(Module m) {
        int n = 0;
        for (Row r : this.rows(m)) {
            n += r.kind != Row.Kind.HEAD && r.changed() ? 1 : 0;
        }
        if (n == 0) {
            this.play("back");
            return;
        }
        this.ask("Reset " + m.getName() + "?", n == 1 ? "One setting goes back to what it was made with." : n + " settings go back to what they were made with.", "Reset", () -> {
            for (Row r : this.rows(m)) {
                if (r.kind != Row.Kind.HEAD && r.changed()) {
                    r.reset();
                }
            }
            this.touched();
            this.play("back");
        });
    }

    public static final class Found {
        public final Module module;
        public final String setting;

        Found(Module module, String setting) {
            this.module = module;
            this.setting = setting;
        }
    }

    private List<Found> found;
    private String foundFor = "";

    public List<Found> found() {
        String q = this.search.trim().toLowerCase();
        if (q.isEmpty()) {
            return null;
        }
        if (this.found != null && q.equals(this.foundFor)) {
            return this.found;
        }
        List<Found> first = new ArrayList<Found>(), names = new ArrayList<Found>(), settings = new ArrayList<Found>();
        for (Cat c : this.cats) {
            for (Module m : c.modules) {
                String n = m.getName().toLowerCase();
                if (n.startsWith(q)) {
                    first.add(new Found(m, null));
                } else if (n.contains(q) || n.replace(" ", "").contains(q.replace(" ", ""))) {
                    names.add(new Found(m, null));
                } else {
                    List<Property<?>> l = Atlas.propertyManager.properties.get(m.getClass());
                    if (l != null) {
                        for (Property<?> p : l) {
                            if (p.getLabel().toLowerCase().contains(q)) {
                                settings.add(new Found(m, p.getLabel()));
                                break;
                            }
                        }
                    }
                }
            }
        }
        first.addAll(names);
        first.addAll(settings);
        this.foundFor = q;
        return this.found = first;
    }

    public void scripts(String what) {
        this.play("click");
        if (what.equals("reload")) {
            ScriptManager.get().reloadAll();
            this.note("Reading the scripts again", INFO);
        } else {
            ScriptManager.get().openFolder(atlas.script.ScriptKind.ATLAS);
        }
    }

    public List<AtlasProfiles.Info> configs = new ArrayList<AtlasProfiles.Info>();

    public void readConfigs() {
        AtlasProfiles.Info chosen = this.config();
        this.configs = AtlasProfiles.list();
        this.config = clamp(this.config, this.configs.size());
        if (chosen != null) {
            this.select(chosen.name);
        }
        if (this.cats.isEmpty()) {
            this.openModules();
        }
        this.dirtyAt = 0L;
    }

    public AtlasProfiles.Info config() {
        return this.config >= 0 && this.config < this.configs.size() ? this.configs.get(this.config) : null;
    }

    public String inUse() {
        return AtlasProfiles.current();
    }

    public boolean used(AtlasProfiles.Info c) {
        return c.name.equalsIgnoreCase(this.inUse());
    }

    public int[] counts(AtlasProfiles.Info c) {
        int[] out = new int[this.cats.size()];
        if (this.used(c)) {
            for (int i = 0; i < out.length; i++) {
                out[i] = this.cats.get(i).on();
            }
            return out;
        }
        for (String name : c.enabled) {
            Module m = Atlas.moduleManager.getModule(name);
            Cat q = m == null ? null : this.home.get(m);
            if (q != null) {
                out[this.cats.indexOf(q)]++;
            }
        }
        return out;
    }

    public String serversOf(String profile) {
        ServerProfiles p = (ServerProfiles) Atlas.moduleManager.modules.get(ServerProfiles.class);
        StringBuilder out = new StringBuilder();
        if (p != null) {
            for (String[] rule : ServerProfiles.parse(p.rules.getValue())) {
                if (rule[1].equalsIgnoreCase(profile)) {
                    out.append(out.length() > 0 ? " " : "").append(rule[0]);
                }
            }
        }
        return out.toString();
    }

    public void setServersOf(String profile, String servers) {
        ServerProfiles p = (ServerProfiles) Atlas.moduleManager.modules.get(ServerProfiles.class);
        if (p == null) {
            return;
        }
        List<String[]> rules = ServerProfiles.parse(p.rules.getValue()), out = new ArrayList<String[]>();
        for (String[] r : rules) {
            if (!r[1].equalsIgnoreCase(profile)) {
                out.add(r);
            }
        }
        for (String s : servers.split("[,\\s]+")) {
            if (!s.isEmpty()) {
                out.add(0, new String[]{s.toLowerCase(), profile});
            }
        }
        p.rules.setValue(ServerProfiles.format(out));
        this.touched();
    }

    public void loadConfig() {
        final AtlasProfiles.Info c = this.config();
        if (c == null) {
            return;
        }
        final boolean save = this.dirty && !this.used(c);
        final String now = this.inUse();
        Runnable go = () -> {
            if (save) {
                AtlasProfiles.save(now);
            }
            AtlasProfiles.load(c.name);
            this.dirty = false;
            this.readConfigs();
            this.note("Profile " + c.name + " loaded", GOOD);
        };
        if (this.used(c) && (this.dirty || Config.differsFromFile(now))) {
            this.ask("Load \u201c" + c.name + "\u201d again?", "Changes that are not saved are lost.", "Load again", go);
        } else if (save) {
            this.ask("Load \u201c" + c.name + "\u201d?", "Changes to \u201c" + now + "\u201d are not saved yet. They are saved first.", "Save and load", go);
        } else {
            go.run();
        }
    }

    public void saveConfig() {
        AtlasProfiles.save(this.inUse());
        this.dirty = false;
        this.dirtyAt = System.currentTimeMillis();
        this.play("save");
        this.quietNote("Saved to " + this.inUse(), GOOD);
        this.readConfigs();
    }

    public void newConfig() {
        this.play("click");
        this.show(new Dialog("New profile", "Create", d -> {
            String n = AtlasProfiles.clean(d.value(0));
            if (n.isEmpty()) {
                this.note("That name cannot be used", WARN);
                return;
            }
            for (AtlasProfiles.Info c : this.configs) {
                if (c.name.equalsIgnoreCase(n)) {
                    this.note("There is a profile with that name", WARN);
                    return;
                }
            }
            AtlasProfiles.save(n);
            this.readConfigs();
            this.select(n);
            this.play("save");
        }).text("Starts as a copy of what is on now.").field("Name", "", true));
    }

    private void select(String name) {
        for (int i = 0; i < this.configs.size(); i++) {
            if (this.configs.get(i).name.equalsIgnoreCase(name)) {
                this.config = i;
            }
        }
    }

    public void copyConfig() {
        AtlasProfiles.Info c = this.config();
        if (c == null) {
            return;
        }
        String to = null;
        for (int i = 2; to == null; i++) {
            to = c.name + "-" + i;
            for (AtlasProfiles.Info q : this.configs) {
                if (q.name.equalsIgnoreCase(to)) {
                    to = null;
                    break;
                }
            }
        }
        try {
            java.nio.file.Files.copy(new java.io.File(AtlasProfiles.DIR, c.name + ".json").toPath(), new java.io.File(AtlasProfiles.DIR, to + ".json").toPath());
            this.readConfigs();
            this.select(to);
            this.play("save");
        } catch (Exception e) {
            this.note("The copy failed: " + e.getMessage(), WARN);
        }
    }

    public void removeConfig() {
        this.play("click");
        final AtlasProfiles.Info c = this.config();
        if (c == null) {
            return;
        }
        if (this.used(c) || c.name.equalsIgnoreCase("default")) {
            this.note(this.used(c) ? "This profile is in use" : "The default profile stays", WARN);
            return;
        }
        this.show(new Dialog("Delete \u201c" + c.name + "\u201d?", "Delete", d -> {
            AtlasProfiles.delete(c.name);
            this.readConfigs();
            this.play("off");
        }).text("The profile file is deleted. This cannot be undone.").danger());
    }

    public void touched() {
        this.dirty = true;

        this.dirtyAt = System.currentTimeMillis() - 1000L;
    }

    private Row sliding;

    private Runnable work;
    private String working = "";
    private boolean said;

    private void run(String busy, Runnable r) {
        if (busy.isEmpty()) {
            r.run();
        } else if (this.work == null) {
            this.working = busy;
            this.work = r;
            this.said = false;
        }
    }

    private void letGo() {
        final Row r = this.sliding;
        this.sliding = null;
        if (r != null) {
            this.run(r.busy, () -> {
                r.settle();
                this.touched();
            });
        }
    }

    public void slide(Row r, float v) {
        int was = (int) Math.floor(r.part() * 24.0F);
        if (r.slow) {
            this.sliding = r;
        }
        if (r.slide(v)) {
            this.touched();
            float k = r.part();
            if ((int) Math.floor(k * 24.0F) != was) {
                LookSounds.play(this.look.sounds, "tick", 0.8F + 0.5F * k);
            }
        }
    }

    public void flip(final Row r) {
        this.play(r.on() ? "off" : "on");
        this.run(r.busy, () -> {
            r.set(!r.on());
            this.touched();
        });
    }

    public void step(final Row r, final int d) {
        this.play("tab");
        this.run(r.busy, () -> {
            r.step(d);
            this.touched();
        });
    }

    public void choose(final Row r, final int i) {
        this.play("tab");
        this.run(r.busy, () -> {
            r.choose(i);
            this.touched();
        });
    }

    public void typedAway(Row r, String id) {
        if (!id.equals(this.editing)) {
            return;
        }
        this.typed(r, this.edited);
    }

    public void typed(Row r, String text) {
        this.editing = null;
        if (!this.retyped) {
            return;
        }
        try {
            float v = Float.parseFloat(text);
            if (Math.abs(v - r.number()) > 1.0E-4F) {
                this.slide(r, v);
            }
        } catch (NumberFormatException e) {
            this.play("error");
        }
    }

    public void act(final Row r) {
        this.play("click");
        this.run(r.busy, r::act);
    }

    public void reset(Row r) {
        if (r.changed()) {
            r.reset();
            this.touched();
            this.play("back");
        }
    }

    public void list(Row r, String id, float x, float y, float w) {
        float[] b = this.u.box(x, y, w, 1.0F);
        this.pop = this.pop != null && this.pop.id.equals(id) ? null : new Pop(r, id, b[0], b[1], b[2], "pop" + this.pops++);
        this.play("click");
    }

    public void listen(String id, java.util.function.IntConsumer set) {
        if (id.equals(this.listening)) {
            this.listening = null;
            this.play("back");
            return;
        }
        this.listening = id;
        this.heard = set;
        this.play("click");
    }

    boolean hearsClicks() {
        return this.listening != null && this.listening.startsWith("st");
    }

    void heard(int key) {
        if (this.listening != null && this.listening.startsWith("mk") && (this.module == null || !this.listening.equals("mk" + this.module.getName()))) {
            this.listening = null;
            return;
        }
        this.listening = null;
        this.heard.accept(key);
        this.touched();
        this.play(key == 0 ? "off" : "on");
    }

    void point() {
        this.u.move(org.lwjgl.input.Mouse.getX() / this.u.s, (MC.displayHeight - org.lwjgl.input.Mouse.getY() - 1) / this.u.s);
    }

    void mouse() {
        int button = org.lwjgl.input.Mouse.getEventButton(), wheel = org.lwjgl.input.Mouse.getEventDWheel();
        if (button < 0 && wheel == 0) {
            return;
        }

        this.u.move(org.lwjgl.input.Mouse.getEventX() / this.u.s, (MC.displayHeight - org.lwjgl.input.Mouse.getEventY() - 1) / this.u.s);
        if (button >= 0) {
            if (org.lwjgl.input.Mouse.getEventButtonState()) {
                if (this.listening != null && (button > 1 || this.hearsClicks())) {
                    this.heard(button - 100);
                    this.u.loose();
                } else {
                    this.u.press(button);
                }
            } else {
                this.u.release(button);
            }
        }
        if (wheel != 0) {
            this.u.wheel(-wheel / 120.0F * 52.0F);
        }
        this.point();
    }

    private boolean alone;

    private void shut() {
        this.search = "";
        this.pop = null;
        this.play("close");
        this.leave();
    }

    void keyUp(int code) {
        if (this.alone && code == menuKey() && this.screen.equals(MODULES) && this.dialog == null) {
            this.alone = false;
            this.shut();
        }
    }

    void key(char typed, int code) {
        if (this.listening == null && this.u.focus != null && code == menuKey() && typed < ' ') {
            this.alone = true;
            return;
        }
        this.alone = false;
        if (this.listening != null) {
            this.heard(code == org.lwjgl.input.Keyboard.KEY_ESCAPE ? 0 : code);
            return;
        }
        if (this.dialog != null && code == org.lwjgl.input.Keyboard.KEY_ESCAPE) {
            this.u.blur();
            this.back();
            return;
        }
        if (this.dialog != null && code == org.lwjgl.input.Keyboard.KEY_TAB && !this.dialog.fields.isEmpty()) {
            int n = this.dialog.fields.size(), at = this.u.focus != null && this.u.focus.id.matches("dlg\\d+") ? Integer.parseInt(this.u.focus.id.substring(3)) : -1;
            this.dialog.want = GuiScreen.isShiftKeyDown() ? (Math.max(at, 0) + n - 1) % n : (at + 1) % n;
            this.play("tab");
            return;
        }
        if (code == org.lwjgl.input.Keyboard.KEY_ESCAPE && this.u.focus != null && this.u.focus.id.equals("search") && this.dialog == null) {
            this.u.blur();
            this.search = "";
            this.play("back");
            return;
        }

        boolean ctrl = GuiScreen.isCtrlKeyDown() && !GuiScreen.isAltKeyDown();
        if (code == org.lwjgl.input.Keyboard.KEY_ESCAPE) {
            this.editing = null;
        }
        if (this.u.key(typed, code, ctrl)) {
            return;
        }
        if (code == org.lwjgl.input.Keyboard.KEY_ESCAPE) {
            this.back();
            return;
        }
        boolean enter = code == org.lwjgl.input.Keyboard.KEY_RETURN || code == org.lwjgl.input.Keyboard.KEY_NUMPADENTER;
        if (this.dialog != null) {
            if (enter) {
                this.play("click");
                this.answer();
            }
            return;
        }
        int d = code == org.lwjgl.input.Keyboard.KEY_UP ? -1 : code == org.lwjgl.input.Keyboard.KEY_DOWN ? 1 : 0;
        boolean delete = code == org.lwjgl.input.Keyboard.KEY_DELETE, shift = GuiScreen.isShiftKeyDown();
        switch (this.screen) {
            case SERVERS:
                if (d != 0 && shift) {
                    this.moveServer(d);
                } else if (d != 0) {
                    this.server = this.walk(this.server, d, this.servers.list.size());
                } else if (enter) {
                    this.join();
                } else if (delete) {
                    this.removeServer();
                } else if (code == org.lwjgl.input.Keyboard.KEY_F5) {
                    this.refresh();
                }
                break;
            case WORLDS:
                if (d != 0) {
                    this.world = this.walk(this.world, d, this.worlds.list.size());
                } else if (enter) {
                    this.playWorld();
                } else if (delete) {
                    this.removeWorld();
                }
                break;
            case ACCOUNTS:
                if (d != 0 && shift) {
                    this.account = this.accounts.move(this.account, d);
                } else if (d != 0) {
                    this.account = this.walk(this.account, d, this.accounts.list().size());
                } else if (enter) {
                    this.login();
                } else if (delete) {
                    this.removeAccount();
                }
                break;
            case CONFIGS:
                if (code == menuKey()) {
                    this.shut();
                } else if (d != 0) {
                    this.config = this.walk(this.config, d, this.configs.size());
                } else if (enter) {
                    this.loadConfig();
                }
                break;
            case MODULES:
                if (code == menuKey()) {
                    this.shut();
                } else if (ctrl && code == org.lwjgl.input.Keyboard.KEY_S) {
                    this.saveConfig();
                } else if (!ctrl && typed > ' ' && net.minecraft.util.ChatAllowedCharacters.isAllowedCharacter(typed)) {
                    this.search += typed;
                    this.u.focus("search", this.search, 40, false, v -> this.search = v, null, null);
                    this.play("type");
                }
                break;
            default:
        }
    }

    static int menuKey() {
        Module m = Atlas.moduleManager == null ? null : Atlas.moduleManager.modules.get(atlas.module.modules.ClickGUIModule.class);
        return m == null || m.getKey() == 0 ? -1 : m.getKey();
    }

    private int walk(int i, int d, int n) {
        int to = clamp(i + d, n);
        if (to != i) {
            this.play("hover");
        }
        return to;
    }

    public static float scale(int w, int h) {
        float k = Math.min(w / 880.0F, h / 496.0F) * 0.92F;
        k = Math.max(0.8F, Math.min(3.5F, k)) * LookSettings.get().size / 100.0F;
        if (atlas.util.render.DeviceProfile.isMobile()) {
            return Math.max(0.7F, Math.min(k * 1.45F, Math.min(w / 700.0F, h / 372.0F)));
        }

        return Math.max(0.7F, Math.min(k, Math.min(w / 700.0F, h / 400.0F)));
    }

    private String ready = "";

    void warm() {
        int w = MC.displayWidth, h = MC.displayHeight;
        String now = this.look.id + w + "x" + h + LookSettings.get().size + LookSettings.get().night();
        if (!this.inGame() || now.equals(this.ready)) {
            return;
        }
        this.ready = now;
        Ui seen = this.u, blind = seen.sibling();
        String was = this.screen;
        blind.blank = true;
        blind.dead = true;
        this.u = blind;
        try {
            this.openModules();
            for (String s : new String[]{MODULES, PAUSE}) {
                this.screen = s;
                blind.begin(w, h, scale(w, h), System.nanoTime());
                try {
                    this.look.draw(this, s);
                } finally {
                    blind.end();
                }
            }
        } finally {
            this.u = seen;
            this.screen = was;
        }
    }

    void frame(java.util.function.Consumer<App> what) {
        int w = MC.displayWidth, h = MC.displayHeight;
        if (this.sliding != null && !org.lwjgl.input.Mouse.isButtonDown(0)) {
            this.letGo();
        }
        if (this.work != null && this.said) {
            Runnable r = this.work;
            this.work = null;
            r.run();
        }
        this.u.still = LookSettings.get().still;
        this.u.touch = atlas.util.render.DeviceProfile.isMobile();
        this.u.begin(w, h, scale(w, h), System.nanoTime());
        try {
            if (this.out == 0.0F) {
                this.point();
            }
            this.tick();
            what.accept(this);
            if (this.work != null) {
                this.look.busy(this.u, this.working);
                this.said = true;
            }
        } finally {
            this.u.end();
        }
    }

    private int scriptsRead = -1;

    void tick() {
        this.world();
        int scripts = ScriptManager.get().version();
        if (scripts != this.scriptsRead) {
            boolean first = this.scriptsRead < 0;
            this.scriptsRead = scripts;
            if (!first && (this.screen.equals(MODULES) || this.screen.equals(CONFIGS))) {
                String open = this.module instanceof ScriptHost ? this.module.getName() : null;
                if (open != null && ("mk" + open).equals(this.listening)) {
                    this.listening = null;
                }
                this.openModules();
                this.look.listChanged();
                if (open != null) {
                    for (Module m : this.home.keySet()) {
                        if (m instanceof ScriptHost && m.getName().equals(open)) {
                            this.module = m;
                        }
                    }
                }
            }
        }
        for (int i = this.notes.size() - 1; i >= 0; i--) {
            if (this.notes.get(i).age() > this.notes.get(i).life + 700L) {
                this.notes.remove(i);
            }
        }
        if (this.screen.equals(SERVERS) || this.screen.equals(MENU)) {
            this.servers.tick();
        }
        if (this.noteLogin && !this.accounts.busy()) {
            this.noteLogin = false;
            this.note(this.accounts.state, this.accounts.failed ? WARN : GOOD);
        }
        long now = System.currentTimeMillis();

        if ((this.screen.equals(MODULES) || this.screen.equals(CONFIGS)) && now - this.dirtyAt > 1500L) {
            this.dirtyAt = now;
            this.dirty = Config.differsFromFile(this.inUse());
        }
    }
}
