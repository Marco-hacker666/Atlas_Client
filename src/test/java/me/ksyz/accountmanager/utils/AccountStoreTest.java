package me.ksyz.accountmanager.utils;

import me.ksyz.accountmanager.auth.Account;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

public class AccountStoreTest {
    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();

    private File file() throws Exception {
        return new File(this.folder.getRoot(), "atlas.accounts.json");
    }

    private static String read(File f) throws Exception {
        return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
    }

    private static void write(File f, String text) throws Exception {
        Files.write(f.toPath(), text.getBytes(StandardCharsets.UTF_8));

        assertTrue(f.setLastModified(System.currentTimeMillis() - 100000L));
    }

    private static Account account(String name, String refresh, String access) {
        return new Account(refresh, access, name, 0L, "client", "scope", Account.TYPE_MICROSOFT);
    }

    private static List<Account> load(File f) {
        List<Account> out = new ArrayList<Account>();
        new AccountStore(f).load(out);
        return out;
    }

    @Test
    public void whatIsSavedComesBack() throws Exception {
        List<Account> list = new ArrayList<Account>();
        list.add(account("One", "refresh-1", "access-1"));
        list.add(Account.cracked("Two"));
        assertTrue(new AccountStore(file()).save(list));
        assertFalse("never in the clear", read(file()).contains("refresh-1"));
        List<Account> back = load(file());
        assertEquals(2, back.size());
        assertEquals("refresh-1", back.get(0).getRefreshToken());
        assertEquals("access-1", back.get(0).getAccessToken());
        assertTrue(back.get(1).isCracked());
    }

    @Test
    public void aCutOffFileIsMendedFromTheCopy() throws Exception {
        AccountStore store = new AccountStore(file());
        List<Account> list = new ArrayList<Account>();
        list.add(account("One", "refresh-1", "access-1"));
        assertTrue(store.save(list));
        list.add(account("Two", "refresh-2", "access-2"));
        assertTrue(store.save(list));
        write(file(), read(file()).substring(0, 60));
        List<Account> back = load(file());
        assertEquals("the list before", 1, back.size());
        assertEquals("refresh-1", back.get(0).getRefreshToken());
        assertTrue("the broken one is kept", new File(file().getPath() + ".broken").isFile());
        assertEquals("and the file is whole again", 1, load(file()).size());
    }

    @Test
    public void anEmptiedFileIsMendedToo() throws Exception {
        AccountStore store = new AccountStore(file());
        List<Account> list = new ArrayList<Account>();
        list.add(account("One", "refresh-1", "access-1"));
        store.save(list);
        list.get(0).setUnban(5L);
        store.save(list);
        write(file(), "");
        assertEquals(1, load(file()).size());
    }

    @Test
    public void aTokenThatCannotBeReadIsNotWrittenOver() throws Exception {
        String foreign = "enc:v1:AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA";
        write(file(), "[{\"refreshToken\": \"" + foreign + "\", \"accessToken\": \"\", \"username\": \"One\"}]");
        AccountStore store = new AccountStore(file());
        List<Account> list = new ArrayList<Account>();
        store.load(list);
        assertEquals("has to sign in again", "", list.get(0).getRefreshToken());
        list.get(0).setUnban(-1L);
        assertTrue(store.save(list));
        assertTrue("but it is still there for the key it belongs to", read(file()).contains(foreign));
        list.get(0).setRefreshToken("new");
        store.save(list);
        assertFalse(read(file()).contains(foreign));
        assertEquals("new", load(file()).get(0).getRefreshToken());
    }

    @Test
    public void anOldPlainListIsEncryptedAndLeavesNoPlainCopy() throws Exception {
        write(file(), "[{\"refreshToken\": \"plain-refresh\", \"accessToken\": \"plain-access\", \"username\": \"One\"}]");
        assertEquals("plain-refresh", load(file()).get(0).getRefreshToken());
        for (File f : this.folder.getRoot().listFiles()) {
            assertFalse(f.getName(), read(f).contains("plain-"));
        }
        assertEquals("plain-access", load(file()).get(0).getAccessToken());
    }

    @Test
    public void readAgainTheAccountsStayTheSameObjectsUntilTheFileIsAnother() throws Exception {
        AccountStore store = new AccountStore(file());
        List<Account> list = new ArrayList<Account>();
        list.add(account("One", "refresh-1", "access-1"));
        store.save(list);
        Account signingIn = list.get(0);
        store.load(list);
        assertSame(signingIn, list.get(0));
        write(file(), "[]");
        store.load(list);
        assertTrue(list.isEmpty());
    }

    @Test
    public void nothingIsWrittenWhenNothingChanged() throws Exception {
        AccountStore store = new AccountStore(file());
        List<Account> list = new ArrayList<Account>();
        list.add(account("One", "refresh-1", "access-1"));
        store.save(list);
        assertTrue(file().setLastModified(1000000000000L));
        store.load(list);
        assertTrue(store.save(list));
        assertEquals(1000000000000L, file().lastModified());
    }

    private static List<String> names(List<Account> list) {
        List<String> out = new ArrayList<String>();
        for (Account a : list) {
            out.add(a.getUsername());
        }
        return out;
    }

    private void later() throws Exception {
        assertTrue(file().setLastModified(file().lastModified() + 5000L));
    }

    @Test
    public void twoGamesOnOneFileLoseNothing() throws Exception {
        AccountStore a = new AccountStore(file()), b = new AccountStore(file());
        List<Account> inA = new ArrayList<Account>(), inB = new ArrayList<Account>();
        inA.add(account("One", "refresh-1", "access-1"));
        inA.add(account("Two", "refresh-2", "access-2"));
        assertTrue(a.save(inA));
        b.load(inB);
        Account signingIn = inB.get(0);
        inB.add(account("FromB", "refresh-b", "access-b"));
        assertTrue(b.save(inB));
        later();
        inA.add(Account.cracked("FromA"));
        inA.get(1).setRefreshToken("refresh-2-new");
        assertTrue(a.save(inA));
        assertEquals(java.util.Arrays.asList("One", "Two", "FromA", "FromB"), names(inA));
        assertEquals("refresh-b", inA.get(3).getRefreshToken());
        later();
        b.load(inB);
        assertEquals(4, inB.size());
        assertSame("a sign-in that is on its way keeps its account", signingIn, inB.get(0));
        assertEquals("and a token the other one renewed is taken", "refresh-2-new", inB.get(1).getRefreshToken());
        inB.remove(0);
        assertTrue(b.save(inB));
        later();
        inA.get(2).setUnban(3L);
        assertTrue(a.save(inA));
        assertFalse("what the other one removed does not come back", names(inA).contains("One"));
        assertEquals(3, load(file()).size());
    }

    @Test
    public void whatChangedHereWinsOverTheFile() throws Exception {
        AccountStore a = new AccountStore(file()), b = new AccountStore(file());
        List<Account> inA = new ArrayList<Account>(), inB = new ArrayList<Account>();
        inA.add(account("One", "refresh-1", "access-1"));
        a.save(inA);
        b.load(inB);
        inB.get(0).setUnban(9L);
        b.save(inB);
        later();
        inA.get(0).setRefreshToken("signed-in-again");
        a.save(inA);
        assertEquals("signed-in-again", load(file()).get(0).getRefreshToken());
    }

    @Test
    public void aFileInUseIsNotABrokenOne() throws Exception {
        org.junit.Assume.assumeTrue(System.getProperty("os.name").startsWith("Windows"));
        List<Account> list = new ArrayList<Account>();
        list.add(account("One", "refresh-1", "access-1"));
        new AccountStore(file()).save(list);
        AccountStore store = new AccountStore(file());
        List<Account> late = new ArrayList<Account>();
        java.io.RandomAccessFile held = new java.io.RandomAccessFile(file(), "rw");
        held.getChannel().lock();
        store.load(late);
        assertTrue(late.isEmpty());
        late.add(Account.cracked("New"));
        assertFalse("not saved over a list nobody read", store.save(late));
        held.close();
        assertFalse(new File(file().getPath() + ".broken").exists());
        assertTrue(store.save(late));
        assertEquals(java.util.Arrays.asList("New", "One"), names(load(file())));
    }

    @Test
    public void aRemovedAccountIsNotKeptInTheCopies() throws Exception {
        AccountStore store = new AccountStore(file());
        List<Account> list = new ArrayList<Account>();
        list.add(account("One", "refresh-1", "access-1"));
        list.add(account("Two", "refresh-2", "access-2"));
        store.save(list);
        write(new File(file().getPath() + ".broken"), "refresh-1");
        list.remove(0);
        store.save(list);
        assertFalse(new File(file().getPath() + ".broken").exists());
        assertFalse(read(new File(file().getPath() + ".bak")).contains("One"));
        list.clear();
        store.save(list);
        write(file(), "");
        assertTrue("and does not come back from them", load(file()).isEmpty());
    }

    @Test
    public void aListThatWasDeletedStaysDeleted() throws Exception {
        AccountStore store = new AccountStore(file());
        List<Account> list = new ArrayList<Account>();
        list.add(account("One", "refresh-1", "access-1"));
        store.save(list);
        list.get(0).setUnban(5L);
        store.save(list);
        assertTrue(file().delete());
        assertTrue(load(file()).isEmpty());
        write(file(), "[]");
        assertTrue("what the game writes at its start", load(file()).isEmpty());
    }

    @Test
    public void aTokenAnOlderAtlasEncryptedAgainIsRead() {
        assertEquals("token", TokenVault.decrypt(wrapped(TokenVault.encrypt("token", false))));
    }

    private static String wrapped(String shortForm) {
        return TokenVault.seal(shortForm, true);
    }

    @Test
    public void theShortKeyWorksAndIsReadByEveryJava() {
        String sealed = TokenVault.encrypt("token", false);
        assertTrue(sealed, sealed.startsWith("enc:v2:"));
        assertTrue(TokenVault.isEncrypted(sealed));
        assertEquals("token", TokenVault.decrypt(sealed));
        assertEquals("another key than the long one's", "", TokenVault.decrypt("enc:v1:" + sealed.substring(7)));
    }
}
