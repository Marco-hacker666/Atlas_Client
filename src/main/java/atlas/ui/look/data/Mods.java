package atlas.ui.look.data;

import net.minecraft.client.gui.GuiScreen;
import net.minecraftforge.fml.client.FMLClientHandler;
import net.minecraftforge.fml.client.IModGuiFactory;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;
import net.minecraftforge.fml.common.ModMetadata;

import java.util.ArrayList;
import java.util.List;

public final class Mods {
    public static final class Entry {
        public final String name, version, text, by;
        private final ModContainer mod;
        private Class<? extends GuiScreen> screen;

        Entry(ModContainer m) {
            this.mod = m;
            ModMetadata d = m.getMetadata();
            this.name = Servers.clean(m.getName());
            this.version = m.getDisplayVersion() == null ? "" : m.getDisplayVersion();
            String s = d == null || d.description == null ? "" : Servers.clean(d.description).replace('\n', ' ').replaceAll(" {2,}", " ").trim();
            this.text = s.isEmpty() ? m.getModId() : s;
            this.by = d == null || d.authorList == null || d.authorList.isEmpty() ? "" : Servers.clean(d.getAuthorList());
            try {
                IModGuiFactory f = FMLClientHandler.instance().getGuiFactoryFor(m);
                this.screen = f == null ? null : f.mainConfigGuiClass();
            } catch (Throwable t) {
                this.screen = null;
            }
        }

        public boolean settings() {
            return this.screen != null;
        }

        public GuiScreen open(GuiScreen back) {
            try {
                return this.screen.getConstructor(GuiScreen.class).newInstance(back);
            } catch (Throwable t) {
                return null;
            }
        }
    }

    private static List<Entry> list;

    private Mods() {
    }

    public static List<Entry> list() {
        if (list == null) {
            list = new ArrayList<Entry>();
            for (ModContainer m : Loader.instance().getActiveModList()) {
                if (m.getMetadata() != null) {
                    list.add(new Entry(m));
                }
            }
        }
        return list;
    }
}
