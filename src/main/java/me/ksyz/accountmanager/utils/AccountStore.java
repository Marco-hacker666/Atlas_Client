package me.ksyz.accountmanager.utils;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import me.ksyz.accountmanager.auth.Account;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

public final class AccountStore {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final int REFRESH = 0;
    private static final int ACCESS = 2;
    private static final long BROKEN_KEPT_MS = 30L * 86400000L;

    private final File file;

    private final Map<Account, String[]> stored = new WeakHashMap<Account, String[]>();

    private final Set<String> known = new HashSet<String>();
    private boolean read;
    private boolean mended;
    private long stamp;
    private long size;

    public AccountStore(File file) {
        this.file = file;
    }

    private static final class Content {
        final List<Account> accounts = new ArrayList<Account>();
        final List<String[]> stored = new ArrayList<String[]>();
        boolean plain;
    }

    private File beside(String ending) {
        return new File(this.file.getPath() + ending);
    }

    private static String id(Account account) {
        String name = plain(account.getUsername());
        return account.getType() + "\n" + (name.isEmpty() ? plain(account.getRefreshToken()) : name.toLowerCase(Locale.ROOT));
    }

    private static String plain(String s) {
        return s == null ? "" : s;
    }

    private boolean asLastSeen() {
        return this.read && this.file.lastModified() == this.stamp && this.file.length() == this.size;
    }

    public synchronized void load(List<Account> into) {
        if (asLastSeen()) {
            return;
        }
        try {
            Content content = onDisk(into.isEmpty());
            boolean mend = this.mended;
            if (content != null) {
                merge(content, into, true);
            }
            remember(content == null ? Collections.<Account>emptyList() : content.accounts);
            if (mend || content != null && content.plain) {
                write(into);
            }
            File broken = beside(".broken");
            if (broken.lastModified() > 0L && System.currentTimeMillis() - broken.lastModified() > BROKEN_KEPT_MS) {
                Files.deleteIfExists(broken.toPath());
            }
        } catch (IOException e) {
            System.err.println("[Atlas] The account list cannot be read now: " + e);
        }
    }

    public synchronized boolean save(List<Account> accounts) {
        try {
            if (!asLastSeen()) {
                Content content = onDisk(accounts.isEmpty());
                if (content != null) {
                    merge(content, accounts, false);
                }
            }
            return write(accounts);
        } catch (IOException e) {
            System.err.println("[Atlas] Could not save the account list: " + e);
            return false;
        }
    }

    private Content onDisk(boolean noneHere) throws IOException {
        this.mended = false;
        if (!this.file.exists()) {
            return null;
        }
        Content content = this.file.length() > 0L ? parse(this.file) : null;
        if (content == null) {
            if (this.file.length() > 0L) {
                keepBroken();
            }
            this.mended = true;
            if ((!this.read || noneHere) && beside(".bak").length() > 0L) {
                content = parse(beside(".bak"));
            }
        }
        return content;
    }

    private void keepBroken() throws IOException {
        System.err.println("[Atlas] " + this.file.getName() + " cannot be read; it is kept as .broken");
        File broken = beside(".broken");
        Files.copy(this.file.toPath(), broken.toPath(), StandardCopyOption.REPLACE_EXISTING);
        broken.setLastModified(System.currentTimeMillis());
    }

    private void merge(Content content, List<Account> ours, boolean reading) {
        List<Account> mine = new ArrayList<Account>(ours);
        List<Account> out = new ArrayList<Account>();
        boolean[] met = new boolean[content.accounts.size()];
        for (Account account : mine) {
            int at = -1;
            for (int i = 0; i < met.length && at < 0; i++) {
                at = !met[i] && id(content.accounts.get(i)).equals(id(account)) ? i : -1;
            }
            String[] before = this.stored.get(account);
            boolean same = before != null && before[REFRESH].equals(plain(account.getRefreshToken())) && before[ACCESS].equals(plain(account.getAccessToken()));
            if (at < 0) {
                if (!same || !this.known.contains(id(account))) {
                    out.add(account);
                }
                continue;
            }
            met[at] = true;
            out.add(account);
            if (same) {
                Account theirs = content.accounts.get(at);
                account.setRefreshToken(theirs.getRefreshToken());
                account.setAccessToken(theirs.getAccessToken());
                account.setClientId(theirs.getClientId());
                account.setScope(theirs.getScope());
                if (reading) {
                    account.setUnban(theirs.getUnban());
                }
            }
            this.stored.put(account, content.stored.get(at));
        }
        for (int i = 0; i < met.length; i++) {
            if (!met[i] && !this.known.contains(id(content.accounts.get(i)))) {
                out.add(content.accounts.get(i));
                this.stored.put(content.accounts.get(i), content.stored.get(i));
            }
        }
        if (!out.equals(mine)) {
            ours.clear();
            ours.addAll(out);
        }
    }

    private boolean write(List<Account> accounts) throws IOException {
        List<Account> list = new ArrayList<Account>(accounts);

        List<String[]> sealed = new ArrayList<String[]>();
        JsonArray array = new JsonArray();
        for (Account account : list) {
            String[] before = this.stored.get(account);
            String[] now = new String[4];
            if (!seal(now, REFRESH, account.getRefreshToken(), before) || !seal(now, ACCESS, account.getAccessToken(), before)) {
                System.err.println("[Atlas] The account list was not saved: a token could not be encrypted");
                return false;
            }
            sealed.add(now);
            JsonObject o = new JsonObject();
            o.addProperty("refreshToken", now[REFRESH + 1]);
            o.addProperty("accessToken", now[ACCESS + 1]);
            o.addProperty("username", account.getUsername());
            o.addProperty("unban", account.getUnban());
            o.addProperty("clientId", account.getClientId());
            o.addProperty("scope", account.getScope());
            o.addProperty("type", account.getType());
            array.add(o);
        }
        byte[] text = (GSON.toJson(array) + System.lineSeparator()).getBytes(StandardCharsets.UTF_8);
        if (this.file.length() == text.length && Arrays.equals(Files.readAllBytes(this.file.toPath()), text)) {
            keep(list, sealed);
            return true;
        }
        Set<String> gone = new HashSet<String>(this.known);
        for (Account account : list) {
            gone.remove(id(account));
        }
        File temp = beside(".tmp"), backup = beside(".bak");
        Files.write(temp.toPath(), text);
        Content old = this.file.length() > 0L ? parse(this.file) : null;
        if (old != null && !old.plain) {
            Files.copy(this.file.toPath(), backup.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } else if (old != null) {
            Files.deleteIfExists(backup.toPath());
        }
        try {
            Files.move(temp.toPath(), this.file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp.toPath(), this.file.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
        keep(list, sealed);
        if (!gone.isEmpty()) {
            try {
                Files.copy(this.file.toPath(), backup.toPath(), StandardCopyOption.REPLACE_EXISTING);
                Files.deleteIfExists(beside(".broken").toPath());
            } catch (IOException e) {
                System.err.println("[Atlas] The copy of the account list was not renewed: " + e);
            }
        }
        return true;
    }

    private void keep(List<Account> list, List<String[]> sealed) {
        for (int i = 0; i < sealed.size(); i++) {
            this.stored.put(list.get(i), sealed.get(i));
        }
        remember(list);
    }

    private void remember(List<Account> inFile) {
        this.known.clear();
        for (Account account : inFile) {
            this.known.add(id(account));
        }
        this.read = true;
        this.stamp = this.file.lastModified();
        this.size = this.file.length();
    }

    private static boolean seal(String[] into, int at, String token, String[] before) {
        into[at] = token == null ? "" : token;
        if (before != null && into[at].equals(before[at]) && (TokenVault.isEncrypted(before[at + 1]) || into[at].isEmpty())) {
            into[at + 1] = before[at + 1];
            return true;
        }
        into[at + 1] = TokenVault.encrypt(into[at]);
        return into[at + 1] != null;
    }

    private static Content parse(File from) throws IOException {
        String all = new String(Files.readAllBytes(from.toPath()), StandardCharsets.UTF_8);
        try {
            JsonElement json = new JsonParser().parse(all);
            if (!json.isJsonArray()) {
                return null;
            }
            Content out = new Content();
            for (JsonElement element : json.getAsJsonArray()) {
                JsonObject o = element.getAsJsonObject();
                String refresh = text(o, "refreshToken"), access = text(o, "accessToken");
                out.plain |= !refresh.isEmpty() && !TokenVault.isEncrypted(refresh) || !access.isEmpty() && !TokenVault.isEncrypted(access);
                String[] kept = {TokenVault.decrypt(refresh), refresh, TokenVault.decrypt(access), access};
                JsonElement unban = o.get("unban");
                String type = text(o, "type");
                out.accounts.add(new Account(kept[REFRESH], kept[ACCESS], text(o, "username"), unban == null || unban.isJsonNull() ? 0L : unban.getAsLong(),
                        text(o, "clientId"), text(o, "scope"), type.isEmpty() ? Account.TYPE_MICROSOFT : type));
                out.stored.add(kept);
            }
            return out;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String text(JsonObject o, String name) {
        JsonElement e = o.get(name);
        return e == null || e.isJsonNull() ? "" : e.getAsString();
    }
}
