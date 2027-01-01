package atlas.ui.look.data;

import atlas.Atlas;
import atlas.module.modules.ServerProfiles;
import com.google.common.util.concurrent.ThreadFactoryBuilder;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.base64.Base64;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.network.LanServerDetector;
import net.minecraft.client.network.OldServerPinger;
import net.minecraft.client.renderer.texture.DynamicTexture;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class Servers {
    private static final ExecutorService POOL = Executors.newFixedThreadPool(5,
            new ThreadFactoryBuilder().setNameFormat("Atlas server ping %d").setDaemon(true).build());

    public static final class Entry {
        public final ServerData data;

        public final boolean lan;
        public long pingedAt;
        private String iconText;
        private DynamicTexture icon;
        private volatile BufferedImage decoded;
        private String motd = "", motdOf;
        private String count = "", countOf;
        private int online = -1, most = -1;

        Entry(ServerData data, boolean lan) {
            this.data = data;
            this.lan = lan;
        }

        public String name() {
            return clean(this.data.serverName);
        }

        public String address() {
            return this.data.serverIP == null ? "" : this.data.serverIP;
        }

        public long ping() {
            return this.data.pingToServer;
        }

        public boolean asked() {
            return this.data.field_78841_f && this.data.pingToServer == -2L;
        }

        public boolean dead() {
            return this.data.field_78841_f && this.data.pingToServer == -1L;
        }

        public boolean answered() {
            return this.data.field_78841_f && this.data.pingToServer >= 0L;
        }

        public String motd() {
            String s = this.data.serverMOTD;
            if (s == null) {
                return "";
            }
            if (!s.equals(this.motdOf)) {
                this.motdOf = s;
                this.motd = clean(s).replace('\n', ' ').replaceAll(" {2,}", " ").trim();
            }
            return this.motd;
        }

        private void count() {
            String s = this.data.populationInfo;
            if (s == null) {
                s = "";
            }
            if (!s.equals(this.countOf)) {
                this.countOf = s;
                String[] parts = clean(s).split("/");
                this.online = this.most = -1;
                try {
                    if (parts.length == 2) {
                        this.online = Integer.parseInt(parts[0].replaceAll("\\D", ""));
                        this.most = Integer.parseInt(parts[1].replaceAll("\\D", ""));
                    }
                } catch (NumberFormatException e) {
                    this.online = -1;
                }
            }
        }

        public int online() {
            this.count();
            return this.online;
        }

        public int most() {
            this.count();
            return this.most;
        }

        public String version() {
            return this.data.gameVersion == null ? "" : clean(this.data.gameVersion);
        }

        public int icon() {
            String s = this.data.getBase64EncodedIconData();
            if (s == null) {
                return 0;
            }
            if (!s.equals(this.iconText)) {
                this.iconText = s;
                final String text = s;
                atlas.ui.look.gfx.Pics.later(() -> {
                    ByteBuf in = Unpooled.copiedBuffer(text, com.google.common.base.Charsets.UTF_8), out = Base64.decode(in);
                    try {
                        byte[] bytes = new byte[out.readableBytes()];
                        out.readBytes(bytes);
                        this.decoded = ImageIO.read(new ByteArrayInputStream(bytes));
                    } catch (Exception e) {
                        this.decoded = null;
                    } finally {
                        in.release();
                        out.release();
                    }
                });
            }
            BufferedImage image = this.decoded;
            if (image != null) {
                this.decoded = null;
                if (this.icon != null) {
                    this.icon.deleteGlTexture();
                }
                this.icon = new DynamicTexture(image);
            }
            return this.icon == null ? 0 : this.icon.getGlTextureId();
        }

        public String profile() {
            ServerProfiles p = profiles();
            return p == null ? null : ServerProfiles.match(ServerProfiles.parse(p.rules.getValue()), this.address().toLowerCase());
        }
    }

    public final List<Entry> list = new ArrayList<Entry>();
    private ServerList store;
    private final OldServerPinger pinger = new OldServerPinger();
    private LanServerDetector.LanServerList lan;
    private LanServerDetector.ThreadLanServerFind finder;
    private final Map<String, Entry> lanSeen = new HashMap<String, Entry>();
    public long refreshedAt;

    public static String clean(String s) {
        return s == null ? "" : s.indexOf('\u00a7') < 0 ? s : CODES.matcher(s).replaceAll("").replace("\u00a7", "");
    }

    private static final java.util.regex.Pattern CODES = java.util.regex.Pattern.compile("(?i)\u00a7[0-9a-fk-or]");

    static ServerProfiles profiles() {
        return Atlas.moduleManager == null ? null : (ServerProfiles) Atlas.moduleManager.modules.get(ServerProfiles.class);
    }

    public static boolean autoProfile() {
        ServerProfiles p = profiles();
        return p != null && p.isEnabled();
    }

    public static void autoProfile(boolean on) {
        ServerProfiles p = profiles();
        if (p != null) {
            p.setEnabled(on);
        }
    }

    public void open() {
        this.read();
        if (this.finder == null) {
            try {
                this.lan = new LanServerDetector.LanServerList();
                this.finder = new LanServerDetector.ThreadLanServerFind(this.lan);
                this.finder.start();
            } catch (Exception e) {
                this.finder = null;
            }
        }
    }

    public void read() {
        net.minecraftforge.fml.client.FMLClientHandler.instance().setupServerList();
        Map<String, Entry> old = new HashMap<String, Entry>();
        for (Entry e : this.list) {
            old.put(e.data.serverName + '\n' + e.data.serverIP, e);
        }
        this.store = new ServerList(Minecraft.getMinecraft());
        this.store.loadServerList();
        this.list.clear();
        for (int i = 0; i < this.store.countServers(); i++) {
            ServerData d = this.store.getServerData(i);
            Entry e = new Entry(d, false), was = old.get(d.serverName + '\n' + d.serverIP);
            if (was != null && was.data.field_78841_f && was.data.pingToServer != -2L && System.currentTimeMillis() - was.pingedAt < 60000L) {
                d.pingToServer = was.data.pingToServer;
                d.serverMOTD = was.data.serverMOTD;
                d.populationInfo = was.data.populationInfo;
                d.gameVersion = was.data.gameVersion;
                d.version = was.data.version;
                d.playerList = was.data.playerList;
                d.field_78841_f = true;
                e.pingedAt = was.pingedAt;
                e.icon = was.icon;
                e.iconText = was.iconText;
            }
            this.list.add(e);
        }
    }

    public void close() {
        if (this.finder != null) {
            this.finder.interrupt();
            this.finder = null;
        }
        this.lanSeen.clear();
        this.pinger.clearPendingNetworks();
    }

    public void tick() {
        this.pinger.pingPendingNetworks();
        if (this.lan != null && this.lan.getWasUpdated()) {
            this.lan.setWasNotUpdated();
            for (Object o : this.lan.getLanServers()) {
                LanServerDetector.LanServer s = (LanServerDetector.LanServer) o;
                if (!this.lanSeen.containsKey(s.getServerIpPort())) {
                    Entry e = new Entry(new ServerData(s.getServerMotd(), s.getServerIpPort(), true), true);
                    this.lanSeen.put(s.getServerIpPort(), e);
                    this.list.add(e);
                }
            }
        }
    }

    public static synchronized void network() {
        net.minecraft.network.NetworkManager.CLIENT_NIO_EVENTLOOP.getValue();
    }

    public void ask(final Entry e) {
        final ServerData d = e.data;
        if (d.field_78841_f) {
            return;
        }
        d.field_78841_f = true;
        d.pingToServer = -2L;
        d.serverMOTD = "";
        d.populationInfo = "";
        e.pingedAt = System.currentTimeMillis();
        POOL.submit(() -> {
            try {
                network();
                this.pinger.ping(d);
            } catch (UnknownHostException x) {
                d.pingToServer = -1L;
                d.serverMOTD = "Can't resolve hostname";
            } catch (Exception x) {
                d.pingToServer = -1L;
                d.serverMOTD = "Can't connect to server";
            }
        });
    }

    public void refresh() {
        this.refreshedAt = System.currentTimeMillis();
        for (Entry e : this.list) {
            e.data.field_78841_f = false;
        }
    }

    private int stored() {
        return this.store.countServers();
    }

    public void add(String name, String ip, ServerData.ServerResourceMode mode) {
        ServerData d = new ServerData(name, ip, false);
        d.setResourceMode(mode);
        this.store.addServerData(d);
        this.store.saveServerList();
        this.list.add(this.stored() - 1, new Entry(d, false));
    }

    public void edit(Entry e, String name, String ip, ServerData.ServerResourceMode mode) {
        boolean moved = !ip.equals(e.data.serverIP);
        e.data.serverName = name;
        e.data.serverIP = ip;
        e.data.setResourceMode(mode);
        if (moved) {
            e.data.field_78841_f = false;
            e.data.setBase64EncodedIconData(null);
        }
        this.store.saveServerList();
    }

    public void remove(int i) {
        if (i >= 0 && i < this.stored()) {
            this.store.removeServerData(i);
            this.store.saveServerList();
            this.list.remove(i);
        }
    }

    public int move(int i, int d) {
        int j = i + d;
        if (i < 0 || j < 0 || i >= this.stored() || j >= this.stored()) {
            return i;
        }
        this.store.swapServers(i, j);
        java.util.Collections.swap(this.list, i, j);
        return j;
    }
}
