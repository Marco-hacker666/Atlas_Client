package me.ksyz.accountmanager.utils;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.SecureRandom;
import java.util.Base64;

public final class TokenVault {
    private static final String PREFIX = "enc:v1:";
    private static final String SHORT = "enc:v2:";
    private static final int NONCE = 12;
    private static final int TAG_BITS = 128;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static byte[] key;

    private TokenVault() {
    }

    public static boolean isEncrypted(String value) {
        return value != null && (value.startsWith(PREFIX) || value.startsWith(SHORT));
    }

    public static String encrypt(String plain) {
        boolean full;
        try {
            full = Cipher.getMaxAllowedKeyLength("AES") >= 256;
        } catch (Exception e) {
            full = false;
        }
        return encrypt(plain, full);
    }

    static String encrypt(String plain, boolean full) {
        if (plain == null || plain.isEmpty() || isEncrypted(plain)) {
            return plain == null ? "" : plain;
        }
        return seal(plain, full);
    }

    static String seal(String plain, boolean full) {
        try {
            byte[] nonce = new byte[NONCE];
            RANDOM.nextBytes(nonce);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(full ? key() : shortKey(), "AES"), new GCMParameterSpec(TAG_BITS, nonce));
            byte[] sealed = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            byte[] out = new byte[NONCE + sealed.length];
            System.arraycopy(nonce, 0, out, 0, NONCE);
            System.arraycopy(sealed, 0, out, NONCE, sealed.length);
            return (full ? PREFIX : SHORT) + Base64.getEncoder().encodeToString(out);
        } catch (Exception e) {
            System.err.println("[Atlas] Could not encrypt an account token: " + e);
            return null;
        }
    }

    public static String decrypt(String stored) {
        String out = stored == null ? "" : stored;

        for (int i = 0; i < 4 && isEncrypted(out); i++) {
            out = open(out);
        }
        return isEncrypted(out) ? "" : out;
    }

    private static String open(String stored) {
        try {
            byte[] in = Base64.getDecoder().decode(stored.substring(PREFIX.length()));
            if (in.length <= NONCE) {
                return "";
            }
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(stored.startsWith(SHORT) ? shortKey() : key(), "AES"),
                    new GCMParameterSpec(TAG_BITS, in, 0, NONCE));
            return new String(cipher.doFinal(in, NONCE, in.length - NONCE), StandardCharsets.UTF_8);
        } catch (Exception e) {
            System.err.println("[Atlas] Could not decrypt an account token (log that account in again): " + e);
            return "";
        }
    }

    private static byte[] shortKey() throws Exception {
        java.security.MessageDigest sha = java.security.MessageDigest.getInstance("SHA-256");
        sha.update("atlas-account-128\n".getBytes(StandardCharsets.UTF_8));
        return java.util.Arrays.copyOf(sha.digest(key()), 16);
    }

    private static synchronized byte[] key() throws Exception {
        if (key != null) {
            return key;
        }
        File dir = new File(System.getProperty("user.home"), ".atlas");
        File file = new File(dir, "account.key");
        if (file.isFile()) {
            byte[] stored = Files.readAllBytes(file.toPath());
            if (stored.length == 32) {
                key = stored;
                return key;
            }
        }
        if (!dir.isDirectory() && !dir.mkdirs()) {
            throw new IllegalStateException("cannot create " + dir);
        }
        byte[] fresh = new byte[32];
        RANDOM.nextBytes(fresh);
        File temp = new File(dir, "account.key.tmp");
        Files.write(temp.toPath(), fresh);
        temp.setReadable(false, false);
        temp.setReadable(true, true);
        temp.setWritable(false, false);
        temp.setWritable(true, true);
        if (!temp.renameTo(file)) {
            Files.copy(temp.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            temp.delete();
        }
        key = fresh;
        return key;
    }
}
