package atlas.command.commands;

import atlas.command.Command;
import atlas.ui.look.App;
import atlas.ui.look.LookScreen;
import atlas.ui.look.Looks;
import atlas.util.ChatUtil;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.Arrays;

public class InterfaceCommand extends Command {
    public InterfaceCommand() {
        super(new ArrayList<String>(Arrays.asList("interface", "ui")));
    }

    @Override
    public void runCommand(ArrayList<String> args) {
        String name = args.size() > 1 ? args.get(1).toLowerCase(java.util.Locale.ROOT) : "";
        for (int i = 0; i < Looks.IDS.length; i++) {
            if (!name.isEmpty() && (Looks.IDS[i].startsWith(name) || Looks.NAMES[i].toLowerCase(java.util.Locale.ROOT).startsWith(name))) {
                Looks.choose(Looks.IDS[i]);
                ChatUtil.sendFormatted("&7[&bInterface&7] &f" + Looks.NAMES[i] + "&r");
                return;
            }
        }
        if (name.isEmpty()) {
            Minecraft mc = Minecraft.getMinecraft();
            mc.addScheduledTask(() -> mc.displayGuiScreen(new LookScreen(App.PICK)));
        } else {
            ChatUtil.sendFormatted("&7[&bInterface&7] &c.interface previous, chart or glass&r");
        }
    }
}
