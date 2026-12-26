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
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

public final class AccountStore {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final int REFRESH = 0;
    private static final int ACCESS = 2;

    private final File file;

    private final Map<Account, String[]> stored = new WeakHashMap<Account, String[]>();
    private boolean read;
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

    public synchronized void load(List<Account> into) {
        if (this.read && this.file.lastModified() == this.stamp && this.file.length() == this.size) {
            return;
        }
        Content content = null;
        boolean mend = false;
        if (this.file.length() > 0L) {
            content = parse(this.file);
            if (content == null) {
                System.err.println("[Atlas] " + this.file.getName() + " cannot be read; it is kept as .broken");
                try {
                    Files.copy(this.file.toPath(), beside(".broken").toPath(), StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException e) {
                    return;
                }
                mend = true;
            }
        }
        if (content == null && beside(".bak").length() > 0L) {
            content = parse(beside(".bak"));
            mend |= content != null;
        }
        if (content == null) {
            if (this.read && mend) {
                save(into);
                return;
            }
            content = new Content();
        }
        into.clear();
        this.stored.clear();
        for (int i = 0; i < content.accounts.size(); i++) {
            into.add(content.accounts.get(i));
            this.stored.put(content.accounts.get(i), content.stored.get(i));
        }
        remember();
        if (content.plain || mend) {
            save(into);
        }
    }

    public synchronized boolean save(List<Account> accounts) {
        JsonArray array = new JsonArray();
        for (Account account : new ArrayList<Account>(accounts)) {
            String[] before = this.stored.get(account);
            String[] now = new String[4];
            if (!seal(now, REFRESH, account.getRefreshToken(), before) || !seal(now, ACCESS, account.getAccessToken(), before)) {
                System.err.println("[Atlas] The account list was not saved: a token could not be encrypted");
                return false;
            }
            this.stored.put(account, now);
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
        try {
            byte[] text = (GSON.toJson(array) + System.lineSeparator()).getBytes(StandardCharsets.UTF_8);
            if (this.file.length() == text.length && java.util.Arrays.equals(Files.readAllBytes(this.file.toPath()), text)) {
                remember();
                return true;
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
            remember();
            return true;
        } catch (IOException e) {
            System.err.println("[Atlas] Could not save the account list: " + e);
            return false;
        }
    }

    private void remember() {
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

    private static Content parse(File from) {
        try {
            JsonElement json = new JsonParser().parse(new String(Files.readAllBytes(from.toPath()), StandardCharsets.UTF_8));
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
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private static String text(JsonObject o, String name) {
        JsonElement e = o.get(name);
        return e == null || e.isJsonNull() ? "" : e.getAsString();
    }
}
