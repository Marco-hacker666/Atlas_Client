package atlas.management;

import com.sun.net.httpserver.HttpServer;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.MessageDigest;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

public class BuildSignatureTest {
    private static final byte[] RELEASE = "release-key-for-tests-0001".getBytes(StandardCharsets.UTF_8);
    private static final byte[] NEXT = "release-key-for-tests-0002".getBytes(StandardCharsets.UTF_8);
    private static final String SECRET = "relay-only-secret";

    private HttpServer server;
    private File dir;
    private final AtomicInteger registrations = new AtomicInteger();
    private volatile boolean refuse;
    private volatile String lastSignedBy;

    @Before
    public void setUp() throws Exception {
        this.dir = Files.createTempDirectory("atlas-sign").toFile();
        BuildSignature.installFile = new File(this.dir, "relay-install.json");
        BuildSignature.forget();
        this.server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        this.server.createContext("/usage/register", exchange -> {
            byte[] body = readAll(exchange.getRequestBody());
            String time = exchange.getRequestHeaders().getFirst("X-Atlas-Time");
            String sig = exchange.getRequestHeaders().getFirst("X-Atlas-Sig");
            String answer;
            int status;
            try {
                String message = "/usage/register\n" + time + "\n" + sha256(body);
                boolean good = !this.refuse && time != null
                        && (hmac(RELEASE, message).equals(sig) || hmac(NEXT, message).equals(sig));
                this.lastSignedBy = good ? "release" : "none";
                if (good) {
                    String id = String.format("%032x", this.registrations.incrementAndGet());
                    answer = "{\"id\":\"" + id + "\",\"key\":\""
                            + hmac(SECRET.getBytes(StandardCharsets.UTF_8), "atlas-install\n" + id) + "\"}";
                    status = 200;
                } else {
                    answer = "{\"error\":\"not signed\"}";
                    status = 403;
                }
            } catch (Exception e) {
                answer = "{}";
                status = 500;
            }
            byte[] out = answer.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, out.length);
            try (OutputStream o = exchange.getResponseBody()) {
                o.write(out);
            }
        });
        this.server.start();
    }

    @After
    public void tearDown() {
        this.server.stop(0);
        BuildSignature.forget();
        File[] files = this.dir.listFiles();
        if (files != null) {
            for (File f : files) {
                f.delete();
            }
        }
        this.dir.delete();
    }

    private String base() {
        return "http://127.0.0.1:" + this.server.getAddress().getPort();
    }

    @Test
    public void registersOnceWithTheReleaseKeyAndKeepsTheInstallKey() throws Exception {
        BuildSignature.Install first = BuildSignature.install(RELEASE, base());
        assertNotNull(first);
        assertEquals("release", this.lastSignedBy);
        assertEquals(hmac(SECRET.getBytes(StandardCharsets.UTF_8), "atlas-install\n" + first.id), first.key);
        assertSame(first, BuildSignature.install(RELEASE, base()));
        assertEquals(1, this.registrations.get());
        String saved = new String(Files.readAllBytes(BuildSignature.installFile.toPath()), StandardCharsets.UTF_8);
        assertTrue(saved.contains(first.id));
        assertFalse("the release key is not saved", saved.contains(new String(RELEASE, StandardCharsets.UTF_8)));
        assertOwnerOnly(BuildSignature.installFile);

        BuildSignature.forget();
        BuildSignature.Install again = BuildSignature.install(RELEASE, base());
        assertEquals(first.id, again.id);
        assertEquals(1, this.registrations.get());
    }

    @Test
    public void aNewReleaseKeyRegistersAgain() throws Exception {
        BuildSignature.Install first = BuildSignature.install(RELEASE, base());
        byte[] next = NEXT;
        this.refuse = true;
        assertNull("the old install is not used with a different release key", BuildSignature.install(next, base()));
        this.refuse = false;
        BuildSignature.forget();
        BuildSignature.Install second = BuildSignature.install(next, base());
        assertNotNull(second);
        assertFalse(first.id.equals(second.id));
        assertOwnerOnly(BuildSignature.installFile);
        assertFalse(new File(BuildSignature.installFile.getPath() + ".tmp").exists());
    }

    @Test
    public void aRefusedRegistrationWaitsBeforeTryingAgain() {
        this.refuse = true;
        assertNull(BuildSignature.install(RELEASE, base()));
        this.refuse = false;
        assertNull(BuildSignature.install(RELEASE, base()));
        assertEquals(0, this.registrations.get());
        assertFalse(BuildSignature.installFile.exists());
    }

    @Test
    public void signaturesUseTheInstallKeyNotTheReleaseKey() throws Exception {
        BuildSignature.Install mine = BuildSignature.install(RELEASE, base());
        byte[] body = "{\"event\":\"beat\"}".getBytes(StandardCharsets.UTF_8);
        HttpURLConnection c = new HttpURLConnection(new URL("http://127.0.0.1/usage")) {
            @Override
            public void connect() {
            }

            @Override
            public void disconnect() {
            }

            @Override
            public boolean usingProxy() {
                return false;
            }
        };
        BuildSignature.signWith(c, mine, "/usage", body);
        assertEquals(mine.id, c.getRequestProperty("X-Atlas-Install"));
        String time = c.getRequestProperty("X-Atlas-Time");
        String sig = c.getRequestProperty("X-Atlas-Sig");
        assertNotNull(time);
        assertEquals(hmac(mine.key.getBytes(StandardCharsets.UTF_8), "/usage\n" + time + "\n" + sha256(body)), sig);
        assertFalse(sig.equals(hmac(RELEASE, "/usage\n" + time + "\n" + sha256(body))));
    }

    @Test
    public void badAnswersAndFilesAreIgnored() throws Exception {
        String key = BuildSignature.keyId(RELEASE);
        assertNull(BuildSignature.parse("not json", key));
        assertNull(BuildSignature.parse("{\"id\":\"xyz\",\"key\":\"" + repeat('a', 64) + "\"}", key));
        assertNull(BuildSignature.parse("{\"id\":\"" + repeat('a', 32) + "\",\"key\":\"short\"}", key));
        assertNull(BuildSignature.parse("{\"id\":\"" + repeat('a', 32) + "\",\"key\":\"" + repeat('a', 64) + "\"}", null));
        assertNotNull(BuildSignature.parse("{\"id\":\"" + repeat('a', 32) + "\",\"key\":\"" + repeat('a', 64) + "\"}", key));
        Files.write(BuildSignature.installFile.toPath(), "garbage".getBytes(StandardCharsets.UTF_8));
        assertNotNull(BuildSignature.install(RELEASE, base()));
        assertEquals(1, this.registrations.get());
    }

    private static void assertOwnerOnly(File file) throws Exception {
        if (Files.getFileAttributeView(file.toPath(), PosixFileAttributeView.class) != null) {
            assertEquals("rw-------", PosixFilePermissions.toString(Files.getPosixFilePermissions(file.toPath())));
        } else {
            assertTrue(file.canRead());
        }
    }

    private static String repeat(char c, int n) {
        StringBuilder sb = new StringBuilder(n);
        for (int i = 0; i < n; i++) {
            sb.append(c);
        }
        return sb.toString();
    }

    private static byte[] readAll(InputStream in) throws java.io.IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] b = new byte[512];
        int n;
        while ((n = in.read(b)) > 0) {
            out.write(b, 0, n);
        }
        return out.toByteArray();
    }

    private static String sha256(byte[] data) throws Exception {
        return hex(MessageDigest.getInstance("SHA-256").digest(data));
    }

    private static String hmac(byte[] key, String message) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return hex(mac.doFinal(message.getBytes(StandardCharsets.UTF_8)));
    }

    private static String hex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}
