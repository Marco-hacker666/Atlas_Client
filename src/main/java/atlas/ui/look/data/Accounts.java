package atlas.ui.look.data;

import me.ksyz.accountmanager.AccountManager;
import me.ksyz.accountmanager.auth.Account;
import me.ksyz.accountmanager.auth.MicrosoftAuth;
import me.ksyz.accountmanager.auth.SessionManager;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Session;
import org.apache.commons.lang3.StringUtils;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class Accounts {
    public volatile String state = "";
    public volatile boolean failed;
    public volatile long stateAt;
    private volatile CompletableFuture<?> task;
    private ExecutorService executor;

    public List<Account> list() {
        return AccountManager.accounts;
    }

    public void open() {
        AccountManager.load();
    }

    public static String name(Account a) {
        return StringUtils.isBlank(a.getUsername()) ? "Not used yet" : a.getUsername();
    }

    public static String kind(Account a) {
        return a.isCracked() ? "Offline" : Account.TYPE_COOKIE.equals(a.getType()) ? "Cookie" : "Microsoft";
    }

    public static String current() {
        return SessionManager.get().getUsername();
    }

    public static boolean active(Account a) {
        Session s = SessionManager.get();
        return !a.isCracked() && StringUtils.isNotEmpty(a.getAccessToken()) && a.getAccessToken().equals(s.getToken())
                || a.getUsername() != null && a.getUsername().equals(s.getUsername());
    }

    public boolean busy() {
        CompletableFuture<?> t = this.task;
        return t != null && !t.isDone();
    }

    private void say(String text, boolean bad) {
        this.state = text;
        this.failed = bad;
        this.stateAt = System.currentTimeMillis();
    }

    private void in(Account a, Session session) {
        Minecraft.getMinecraft().addScheduledTask(() -> {
            a.setUsername(session.getUsername());
            AccountManager.save();
            SessionManager.set(session);
            this.say("Signed in as " + session.getUsername(), false);
        });
    }

    public void login(final Account a) {
        if (this.busy()) {
            return;
        }
        if (a.isCracked()) {
            SessionManager.set(SessionManager.offline(a.getUsername()));
            this.say("Signed in as " + a.getUsername() + " (offline)", false);
            return;
        }
        if (this.executor == null) {
            this.executor = Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "Atlas sign-in");
                t.setDaemon(true);
                return t;
            });
        }
        final ExecutorService ex = this.executor;
        this.say("Reading the profile", false);
        MicrosoftAuth.CLIENT_ID = a.getClientId();
        MicrosoftAuth.SCOPE = a.getScope();
        final String[] tokens = new String[2];
        CompletableFuture<Session> known = MicrosoftAuth.login(a.getAccessToken(), ex).handle((session, error) -> session);
        this.task = known.thenCompose(session -> {
            if (session != null) {
                return CompletableFuture.completedFuture(session);
            }
            this.say("Refreshing the Microsoft sign-in", false);
            return MicrosoftAuth.refreshMSAccessTokens(a.getRefreshToken(), ex).thenCompose(ms -> {
                this.say("Signing in to Xbox", false);
                tokens[0] = ms.get("refresh_token");
                return MicrosoftAuth.acquireXboxAccessToken(ms.get("access_token"), ex);
            }).thenCompose(xbox -> {
                this.say("Getting the Xbox token", false);
                return MicrosoftAuth.acquireXboxXstsToken(xbox, ex);
            }).thenCompose(xsts -> {
                this.say("Signing in to Minecraft", false);
                return MicrosoftAuth.acquireMCAccessToken(xsts.get("Token"), xsts.get("uhs"), ex);
            }).thenCompose(token -> {
                this.say("Reading the profile", false);
                tokens[1] = token;
                return MicrosoftAuth.login(token, ex);
            });
        }).handle((session, error) -> {
            if (session != null) {
                if (tokens[1] != null) {
                    a.setRefreshToken(tokens[0]);
                    a.setAccessToken(tokens[1]);
                }
                this.in(a, session);
            } else {
                Throwable t = error;
                while (t != null && t.getCause() != null && t instanceof java.util.concurrent.CompletionException) {
                    t = t.getCause();
                }
                this.say(t == null || t.getMessage() == null ? "The sign-in failed" : t.getMessage(), true);
            }
            return null;
        });
    }

    public void remove(Account a) {
        AccountManager.accounts.remove(a);
        AccountManager.save();
    }

    public void addOffline(String name) {
        AccountManager.accounts.add(Account.cracked(name));
        AccountManager.save();
    }

    public int move(int i, int d) {
        List<Account> l = AccountManager.accounts;
        int j = i + d;
        if (i < 0 || j < 0 || i >= l.size() || j >= l.size()) {
            return i;
        }
        java.util.Collections.swap(l, i, j);
        AccountManager.save();
        return j;
    }
}
