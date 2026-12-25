package atlas.ui.look.data;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.ResourcePackRepository;
import net.minecraft.client.settings.GameSettings;

import java.util.ArrayList;
import java.util.List;

public final class Packs {
    private final ResourcePackRepository store = Minecraft.getMinecraft().getResourcePackRepository();

    public final List<ResourcePackRepository.Entry> used = new ArrayList<ResourcePackRepository.Entry>();
    public final List<ResourcePackRepository.Entry> rest = new ArrayList<ResourcePackRepository.Entry>();

    public Packs() {
        this.read();
    }

    public void read() {
        this.store.updateRepositoryEntriesAll();
        this.used.clear();
        this.rest.clear();
        this.rest.addAll(this.store.getRepositoryEntriesAll());
        for (ResourcePackRepository.Entry e : this.store.getRepositoryEntries()) {
            this.used.add(0, e);
        }
        this.rest.removeAll(this.used);
    }

    public static String name(ResourcePackRepository.Entry e) {
        String s = Servers.clean(e.getResourcePackName()).trim();
        return s.toLowerCase().endsWith(".zip") ? s.substring(0, s.length() - 4) : s;
    }

    public void toggle(ResourcePackRepository.Entry e) {
        if (this.used.remove(e)) {
            this.rest.add(0, e);
        } else {
            this.rest.remove(e);
            this.used.add(0, e);
        }
    }

    void use(String fileName) {
        for (ResourcePackRepository.Entry e : new ArrayList<ResourcePackRepository.Entry>(this.rest)) {
            if (e.getResourcePackName().equals(fileName)) {
                this.toggle(e);
            }
        }
    }

    public void lift(ResourcePackRepository.Entry e) {
        int i = this.used.indexOf(e);
        if (i > 0) {
            java.util.Collections.swap(this.used, i, i - 1);
        }
    }

    private List<ResourcePackRepository.Entry> ordered() {
        List<ResourcePackRepository.Entry> out = new ArrayList<ResourcePackRepository.Entry>(this.used);
        java.util.Collections.reverse(out);
        return out;
    }

    public boolean changed() {
        return !this.ordered().equals(this.store.getRepositoryEntries());
    }

    public void apply() {
        if (!this.changed()) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        GameSettings g = mc.gameSettings;
        List<ResourcePackRepository.Entry> now = this.ordered();
        this.store.setRepositories(now);
        g.resourcePacks.clear();
        g.incompatibleResourcePacks.clear();
        for (ResourcePackRepository.Entry e : now) {
            g.resourcePacks.add(e.getResourcePackName());
            if (e.func_183027_f() != 1) {
                g.incompatibleResourcePacks.add(e.getResourcePackName());
            }
        }
        g.saveOptions();
        mc.refreshResources();
    }
}
