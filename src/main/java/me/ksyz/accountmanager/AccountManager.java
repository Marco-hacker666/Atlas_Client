package me.ksyz.accountmanager;

import me.ksyz.accountmanager.auth.Account;
import me.ksyz.accountmanager.utils.AccountStore;
import me.ksyz.accountmanager.utils.Nan0EventRegister;
import me.ksyz.accountmanager.utils.SSLUtils;
import net.minecraft.client.Minecraft;
import net.minecraftforge.common.MinecraftForge;

import javax.net.ssl.SSLContext;
import java.io.*;
import java.util.ArrayList;

// Originally licensed under the GNU LGPL.

public class AccountManager {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final File file = new File(mc.mcDataDir, "atlas.accounts.json");
    private static final AccountStore store = new AccountStore(file);

    public static final ArrayList<Account> accounts = new ArrayList<>();

    public static void init() {
        SSLContext ignored = SSLUtils.getSSLContext();
        Nan0EventRegister.register(MinecraftForge.EVENT_BUS,new Events());

        if (!file.exists()) {
            try {
                if (file.getParentFile().exists() || file.getParentFile().mkdirs()) {
                    java.nio.file.Files.write(file.toPath(), "[]".getBytes(java.nio.charset.StandardCharsets.UTF_8));
                    System.out.print("Successfully created atlas.accounts.json!");
                }
            } catch (IOException e) {
                System.err.print("Couldn't create atlas.accounts.json!");
            }
        }
    }

    public static void load() {
        store.load(accounts);
    }

    public static boolean save() {
        return store.save(accounts);
    }
}
