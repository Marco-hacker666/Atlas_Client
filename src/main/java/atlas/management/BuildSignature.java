package atlas.management;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.MessageDigest;
import java.util.Set;
import java.util.regex.Pattern;

public final class BuildSignature {
    private static final byte[] MASK = "atlas-fx-mask-v1".getBytes(StandardCharsets.UTF_8);
    private static final Pattern ID = Pattern.compile("[a-f0-9]{32}");
    private static final Pattern HEX64 = Pattern.compile("[a-f0-9]{64}");
    private static final Pattern KEY_ID = Pattern.compile("[a-f0-9]{16}");
    private static final long RETRY_MILLIS = 10L * 60L * 1000L;
    private static final byte[] KEY = load();
    static File installFile = new File("./config/Atlas/relay/install.json");
    private static volatile long offsetSeconds;
    private static long lastTime;
    private static final Object installLock = new Object();
    private static Install install;
    private static boolean installRead;
    private static long nextTry;

    private BuildSignature() {
    }

    static final class Install {
        final String id;
        final String key;
        final String keyId;

        Install(String id, String key, String keyId) {
            this.id = id;
            this.key = key;
            this.keyId = keyId;
        }
    }

    public static boolean official() {
        return KEY != null;
    }

    public static void serverTime(long relaySeconds) {
        offsetSeconds = relaySeconds - System.currentTimeMillis() / 1000L;
    }

    public static void sign(HttpURLConnection c, String path, byte[] body) {
        if (KEY == null) {
            return;
        }
        Install mine = install(KEY, atlas.util.BugReport.relayBase());
        if (mine != null) {
            signWith(c, mine, path, body);
        }
    }

    static void signWith(HttpURLConnection c, Install mine, String path, byte[] body) {
        try {
            long t = nextTime();
            String sig = signature(mine.key.getBytes(StandardCharsets.UTF_8), path, t, body);
            c.setRequestProperty("X-Atlas-Install", mine.id);
            c.setRequestProperty("X-Atlas-Time", Long.toString(t));
            c.setRequestProperty("X-Atlas-Sig", sig);
        } catch (Exception swallowed) {
            atlas.util.Swallowed.note("BuildSignature.signWith", swallowed);
        }
    }

    static Install install(byte[] release, String base) {
        String keyId;
        try {
            keyId = keyId(release);
        } catch (Exception e) {
            return null;
        }
        synchronized (installLock) {
            if (!installRead) {
                installRead = true;
                install = read(installFile);
            }
            if (install != null && install.keyId.equals(keyId)) {
                return install;
            }
            long now = System.currentTimeMillis();
            if (base == null || base.isEmpty() || now < nextTry) {
                return null;
            }
            nextTry = now + RETRY_MILLIS;
            Install fresh = register(base + "/usage/register", release, keyId, player(), version());
            if (fresh != null) {
                install = fresh;
                nextTry = 0L;
                write(installFile, fresh);
            }
            return fresh;
        }
    }

    static Install register(String url, byte[] release, String keyId, String player, String version) {
        HttpURLConnection c = null;
        try {
            JsonObject ask = new JsonObject();
            ask.addProperty("player", player == null || player.isEmpty() ? "-" : player);
            if (version != null) {
                ask.addProperty("version", version);
            }
            byte[] body = ask.toString().getBytes(StandardCharsets.UTF_8);
            long t = nextTime();
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setRequestMethod("POST");
            c.setConnectTimeout(5000);
            c.setReadTimeout(8000);
            c.setDoOutput(true);
            c.setRequestProperty("X-Atlas-Report", "1");
            c.setRequestProperty("User-Agent", "Atlas");
            c.setRequestProperty("Content-Type", "application/json");
            c.setRequestProperty("X-Atlas-Time", Long.toString(t));
            c.setRequestProperty("X-Atlas-Sig", signature(release, "/usage/register", t, body));
            try (OutputStream out = c.getOutputStream()) {
                out.write(body);
            }
            if (c.getResponseCode() != 200) {
                return null;
            }
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            try (InputStream in = c.getInputStream()) {
                byte[] b = new byte[512];
                int n;
                while ((n = in.read(b)) > 0) {
                    if (buf.size() + n > 4096) {
                        return null;
                    }
                    buf.write(b, 0, n);
                }
            }
            return parse(new String(buf.toByteArray(), StandardCharsets.UTF_8), keyId);
        } catch (Exception e) {
            return null;
        } finally {
            if (c != null) {
                c.disconnect();
            }
        }
    }

    static Install parse(String text, String keyId) {
        try {
            JsonElement root = new JsonParser().parse(text);
            if (root == null || !root.isJsonObject()) {
                return null;
            }
            JsonObject o = root.getAsJsonObject();
            String id = string(o, "id");
            String k = string(o, "key");
            String forKey = keyId != null ? keyId : string(o, "keyId");
            if (id == null || k == null || forKey == null || !ID.matcher(id).matches() || !HEX64.matcher(k).matches()
                    || !KEY_ID.matcher(forKey).matches()) {
                return null;
            }
            return new Install(id, k, forKey);
        } catch (Exception e) {
            return null;
        }
    }

    private static Install read(File file) {
        try {
            if (!file.isFile() || file.length() > 4096) {
                return null;
            }
            return parse(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8), null);
        } catch (Exception e) {
            return null;
        }
    }

    private static void write(File file, Install value) {
        try {
            File dir = file.getAbsoluteFile().getParentFile();
            if (dir != null) {
                dir.mkdirs();
            }
            JsonObject o = new JsonObject();
            o.addProperty("id", value.id);
            o.addProperty("key", value.key);
            o.addProperty("keyId", value.keyId);
            Path temp = new File(file.getPath() + ".tmp").toPath();
            Files.deleteIfExists(temp);
            createOwnerOnly(temp);
            Files.write(temp, o.toString().getBytes(StandardCharsets.UTF_8), StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING);
            try {
                Files.move(temp, file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, file.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            ownerOnly(file.toPath());
        } catch (Exception swallowed) {
            atlas.util.Swallowed.note("BuildSignature.write", swallowed);
        }
    }

    private static final Set<PosixFilePermission> OWNER_ONLY = PosixFilePermissions.fromString("rw-------");

    private static void createOwnerOnly(Path p) throws java.io.IOException {
        try {
            Files.createFile(p, PosixFilePermissions.asFileAttribute(OWNER_ONLY));
        } catch (UnsupportedOperationException e) {
            Files.createFile(p);
            ownerOnly(p);
        }
    }

    private static void ownerOnly(Path p) {
        try {
            Files.setPosixFilePermissions(p, OWNER_ONLY);
            return;
        } catch (Exception ignored) {
        }
        File f = p.toFile();
        f.setReadable(false, false);
        f.setReadable(true, true);
        f.setWritable(false, false);
        f.setWritable(true, true);
        f.setExecutable(false, false);
    }

    static void forget() {
        synchronized (installLock) {
            install = null;
            installRead = false;
            nextTry = 0L;
        }
    }

    private static String string(JsonObject o, String name) {
        JsonElement e = o.get(name);
        return e != null && e.isJsonPrimitive() ? e.getAsString() : null;
    }

    private static long nextTime() {
        synchronized (BuildSignature.class) {
            long t = Math.max(lastTime + 1L, System.currentTimeMillis() / 1000L + offsetSeconds);
            lastTime = t;
            return t;
        }
    }

    static String signature(byte[] secret, String path, long t, byte[] body) throws Exception {
        String message = path + "\n" + t + "\n" + hex(MessageDigest.getInstance("SHA-256").digest(body));
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret, "HmacSHA256"));
        return hex(mac.doFinal(message.getBytes(StandardCharsets.UTF_8)));
    }

    static String keyId(byte[] release) throws Exception {
        return hex(MessageDigest.getInstance("SHA-256").digest(release)).substring(0, 16);
    }

    private static String player() {
        try {
            return UsageReporter.currentPlayer();
        } catch (Throwable t) {
            return "-";
        }
    }

    private static String version() {
        try {
            return atlas.Atlas.version;
        } catch (Throwable t) {
            return null;
        }
    }

    private static byte[] load() {
        try (InputStream in = BuildSignature.class.getResourceAsStream("/atlas/data/fx.bin")) {
            if (in == null) {
                return null;
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[256];
            int n;
            while ((n = in.read(buffer)) > 0 && out.size() < 4096) {
                out.write(buffer, 0, n);
            }
            byte[] key = out.toByteArray();
            for (int i = 0; i < key.length; i++) {
                key[i] = (byte) (key[i] ^ MASK[i % MASK.length]);
            }
            return key.length >= 16 ? key : null;
        } catch (Exception e) {
            return null;
        }
    }

    private static String hex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(Character.forDigit((b >> 4) & 15, 16)).append(Character.forDigit(b & 15, 16));
        }
        return sb.toString();
    }
}
