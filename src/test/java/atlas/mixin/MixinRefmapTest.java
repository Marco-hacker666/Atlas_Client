package atlas.mixin;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * The AntiStrike, chat and timer hooks use require = 0, so a target the annotation processor could not map would
 * be skipped in the game without a word. Each one must have its refmap entry (remap = false hooks need none).
 */
public class MixinRefmapTest {
    private static JsonObject mappings() throws Exception {
        InputStream in = MixinRefmapTest.class.getClassLoader().getResourceAsStream("mixins.atlas.refmap.json");
        assertNotNull("refmap on the test classpath", in);
        try (InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return new JsonParser().parse(reader).getAsJsonObject().getAsJsonObject("mappings");
        }
    }

    private static void mapped(JsonObject all, StringBuilder missing, String mixin, String... names) {
        JsonObject entries = all.getAsJsonObject("atlas/mixin/" + mixin);
        if (entries == null) {
            missing.append(mixin).append(" has no refmap entries\n");
            return;
        }
        for (String name : names) {
            if (!entries.has(name)) {
                missing.append(mixin).append(" has no entry for ").append(name).append(": ").append(keys(entries)).append('\n');
            }
        }
    }

    private static String keys(JsonObject entries) {
        StringBuilder out = new StringBuilder();
        for (java.util.Map.Entry<String, com.google.gson.JsonElement> e : entries.entrySet()) {
            out.append(e.getKey()).append(' ');
        }
        return out.toString();
    }

    @Test
    public void everyQuietHookIsMapped() throws Exception {
        JsonObject all = mappings();
        StringBuilder missing = new StringBuilder();
        // (@Shadow fields are renamed in the class itself at reobf, so they have no refmap entry)
        mapped(all, missing, "MixinAntiStrikeBook", "drawScreen");
        mapped(all, missing, "MixinAntiStrikeFont", "renderString", "getStringWidth");
        mapped(all, missing, "MixinAntiStrikeGuiChest", "drawGuiContainerForegroundLayer");
        mapped(all, missing, "MixinAntiStrikeGuiScreen", "renderToolTip");
        mapped(all, missing, "MixinAntiStrikeLivingName", "renderName(Lnet/minecraft/entity/EntityLivingBase;DDD)V");
        mapped(all, missing, "MixinAntiStrikeMap", "render");
        mapped(all, missing, "MixinAntiStrikeRender", "renderLivingLabel");
        mapped(all, missing, "MixinAntiStrikeTabList", "renderPlayerlist");
        mapped(all, missing, "MixinTimerHook", "updateTimer");
        mapped(all, missing, "MixinGuiNewChat", "drawChat", "getChatComponent", "setChatLine",
                "Lnet/minecraft/client/gui/GuiNewChat;scrollPos:I");
        assertTrue(missing.toString(), missing.length() == 0);
    }

    /** Accessors the packet holders need: an unmapped one would fail when the game starts, not here. */
    @Test
    public void thePacketHolderAccessorsAreMapped() throws Exception {
        JsonObject all = mappings();
        StringBuilder missing = new StringBuilder();
        mapped(all, missing, "IAccessorMinecraft", "scheduledTasks");
        mapped(all, missing, "IAccessorS14PacketEntity", "entityId");
        assertTrue(missing.toString(), missing.length() == 0);
    }
}
