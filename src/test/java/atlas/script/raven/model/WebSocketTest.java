package atlas.script.raven.model;

import org.junit.After;
import org.junit.Test;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class WebSocketTest {
    private ServerSocket server;
    private final List<Socket> accepted = new ArrayList<Socket>();

    @After
    public void tearDown() throws Exception {
        WebSocket.beforeFailedAttemptCleanup = null;
        for (Socket socket : this.accepted) {
            socket.close();
        }
        if (this.server != null) {
            this.server.close();
        }
    }

    @Test
    public void anOldAttemptThatFailsLateLeavesTheNewConnectionOpen() throws Exception {
        this.server = new ServerSocket(0);
        final AtomicBoolean answer = new AtomicBoolean(false);
        final CountDownLatch firstRequest = new CountDownLatch(1);
        Thread acceptor = new Thread(() -> {
            try {
                while (!this.server.isClosed()) {
                    Socket socket = this.server.accept();
                    synchronized (this.accepted) {
                        this.accepted.add(socket);
                    }
                    if (answer.get()) {
                        handshake(socket);
                    } else {
                        readRequestKey(socket);
                        firstRequest.countDown();
                    }
                }
            } catch (Exception ignored) {
            }
        });
        acceptor.setDaemon(true);
        acceptor.start();

        final AtomicInteger closes = new AtomicInteger();
        final AtomicInteger errors = new AtomicInteger();
        final WebSocket ws = new WebSocket("ws://127.0.0.1:" + this.server.getLocalPort() + "/") {
            @Override
            public void onClose(int code, String reason, boolean remote) {
                closes.incrementAndGet();
            }

            @Override
            public void onError(Exception ex) {
                errors.incrementAndGet();
            }
        };

        final CountDownLatch newOpen = new CountDownLatch(1);
        final CountDownLatch oldCleanedUp = new CountDownLatch(1);
        final AtomicBoolean first = new AtomicBoolean(true);
        WebSocket.beforeFailedAttemptCleanup = () -> {
            if (first.getAndSet(false)) {
                try {
                    newOpen.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException ignored) {
                }
            }
        };

        assertTrue(ws.connect(false));
        assertTrue("the first connection sent its handshake", firstRequest.await(5, TimeUnit.SECONDS));
        ws.close(false);
        answer.set(true);
        assertTrue("the second connection opens", ws.connect(true));
        newOpen.countDown();
        Thread.sleep(300L);

        assertTrue("the old attempt must not close the new connection", ws.isOpen());
        assertEquals(0, closes.get());
        assertEquals(0, errors.get());
        ws.close(true);
    }

    private static String readRequestKey(Socket socket) throws Exception {
        BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        String key = null;
        String line;
        while ((line = in.readLine()) != null && !line.isEmpty()) {
            if (line.toLowerCase().startsWith("sec-websocket-key:")) {
                key = line.substring(line.indexOf(':') + 1).trim();
            }
        }
        return key;
    }

    private static void handshake(Socket socket) throws Exception {
        String key = readRequestKey(socket);
        String accept = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1")
                .digest((key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").getBytes(StandardCharsets.UTF_8)));
        OutputStream out = socket.getOutputStream();
        out.write(("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n"
                + "Sec-WebSocket-Accept: " + accept + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        out.flush();
    }
}
