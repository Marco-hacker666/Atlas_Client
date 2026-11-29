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

    private static void mapped(JsonObject all, String mixin, String... names) {
        JsonObject entries = all.getAsJsonObject("atlas/mixin/" + mixin);
        assertNotNull(mixin + " has no refmap entries", entries);
        for (String name : names) {
            assertTrue(mixin + " has no entry for " + name + ": " + keys(entries), entries.has(name));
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
        mapped(all, "MixinAntiStrikeBook", "drawScreen", "bookImageWidth", "bookImageHeight");
        mapped(all, "MixinAntiStrikeFont", "renderString", "getStringWidth");
        mapped(all, "MixinAntiStrikeGuiChest", "drawGuiContainerForegroundLayer");
        mapped(all, "MixinAntiStrikeGuiScreen", "renderToolTip");
        mapped(all, "MixinAntiStrikeLivingName", "renderName(Lnet/minecraft/entity/EntityLivingBase;DDD)V");
        mapped(all, "MixinAntiStrikeMap", "render");
        mapped(all, "MixinAntiStrikeRender", "renderLivingLabel");
        mapped(all, "MixinAntiStrikeTabList", "renderPlayerlist");
        mapped(all, "MixinTimerHook", "updateTimer");
        mapped(all, "MixinGuiNewChat", "drawChat", "getChatComponent",
                "Lnet/minecraft/client/gui/GuiNewChat;scrollPos:I");
    }
}
