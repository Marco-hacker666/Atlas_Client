package atlas.nickresolver;

import com.mojang.authlib.GameProfile;
import net.minecraft.util.ChatComponentText;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.util.UUID;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class NpcFilterTest {
    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private IdentityCache cache;
    private IdentityResolver resolver;

    @Before
    public void setUp() throws Exception {
        File root = this.tmp.newFolder();
        NickSettings settings = bareSettings();
        settings.useMojang = false;
        settings.cloudEnabled = false;
        this.cache = new IdentityCache(new File(root, "cache.json"));
        this.resolver = new IdentityResolver(this.cache, new MojangApiClient(() -> 0), settings, new CloudClient(settings));
    }

    private static NickSettings bareSettings() throws Exception {
        java.lang.reflect.Field f = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
        f.setAccessible(true);
        Object unsafe = f.get(null);
        return (NickSettings) unsafe.getClass().getMethod("allocateInstance", Class.class).invoke(unsafe, NickSettings.class);
    }

    @Test
    public void npcLabelIsRecognised() {
        assertTrue(IdentityResolver.isNpcLabel("[NPC] ogqx5o1p"));
        assertTrue(IdentityResolver.isNpcLabel("  [npc] Sonic"));
        assertFalse(IdentityResolver.isNpcLabel("Latest *Leif GrimAC"));
        assertFalse(IdentityResolver.isNpcLabel("NPCKiller"));
        assertFalse(IdentityResolver.isNpcLabel(null));
    }

    @Test
    public void labelledNpcIsNeverKept() {
        UUID uuid = UUID.fromString("03dfe69b-73ea-42f7-982e-d66f479c9631");
        this.resolver.onTabAdd(new GameProfile(uuid, "ogqx5o1p"), new ChatComponentText("[NPC] ogqx5o1p"));
        assertNull(this.cache.get(uuid));
        assertTrue(this.resolver.online().isEmpty());
    }

    @Test
    public void unconfirmedEntryLeavingTheTabAtOnceIsAnNpc() {
        UUID uuid = UUID.fromString("82d8e37f-08f7-4fdc-ac1c-061300fd5cf9");
        GameProfile npc = new GameProfile(uuid, "MattLancer");
        this.resolver.onTabAdd(npc, new ChatComponentText("MattLancer"));
        assertNotNull(this.cache.get(uuid));
        this.resolver.onTabRemove(uuid);
        assertNull(this.cache.get(uuid));
        this.resolver.onTabAdd(npc, new ChatComponentText("MattLancer"));
        assertNull("re-added NPC stays ignored this connection", this.cache.get(uuid));
        this.resolver.onDisconnect();
        this.resolver.onTabAdd(npc, new ChatComponentText("MattLancer"));
        assertNotNull("a new connection starts over", this.cache.get(uuid));
    }

    @Test
    public void confirmedPlayerLeavingQuicklyIsKept() {
        UUID uuid = IdentityResolver.offlineUuid("Justifermc");
        this.resolver.onTabAdd(new GameProfile(uuid, "Justifermc"), null);
        ResolvedIdentity identity = this.cache.get(uuid);
        assertNotNull(identity);
        assertEquals(ResolvedIdentity.Source.NOT_NICKED, identity.source);
        this.resolver.onTabRemove(uuid);
        assertNotNull(this.cache.get(uuid));
    }
}
