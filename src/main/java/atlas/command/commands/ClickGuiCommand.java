package atlas.command.commands;

import atlas.Atlas;
import atlas.command.Command;
import atlas.module.modules.ClickGUIModule;
import atlas.util.ChatUtil;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Locale;

public class ClickGuiCommand extends Command {
    public ClickGuiCommand() {
        super(new ArrayList<>(Arrays.asList("clickgui", "gui")));
    }

    @Override
    public void runCommand(ArrayList<String> args) {
        ClickGUIModule guiModule = (ClickGUIModule) Atlas.moduleManager.getModule("ClickGUI");

        if (guiModule == null) {
            ChatUtil.sendFormatted(String.format("%sClickGUI module not found!", Atlas.clientName));
            return;
        }

        if (args.size() < 2) {
            ChatUtil.sendFormatted(
                    String.format("%sUsage: .%s <&oopen&r/&osave&r/&oscale&r/&ocorner&r>&r", Atlas.clientName, args.get(0).toLowerCase(Locale.ROOT))
            );
            return;
        }

        String subCommand = args.get(1).toLowerCase(Locale.ROOT);
        switch (subCommand) {
            case "open":
                guiModule.toggle();
                ChatUtil.sendFormatted(String.format("%sClickGUI %s&r", Atlas.clientName, guiModule.isEnabled() ? "&aopened" : "&cclosed"));
                break;
            case "save":
                boolean save = args.size() >= 3 ? !args.get(2).equalsIgnoreCase("off") && !args.get(2).equalsIgnoreCase("false")
                        : !guiModule.saveGuiState.getValue();
                guiModule.saveGuiState.setValue(save);
                ChatUtil.sendFormatted(String.format("%sClickGUI state saving %s&r", Atlas.clientName, guiModule.saveGuiState.getValue() ? "&aenabled" : "&cdisabled"));
                break;
            case "scale":
                if (args.size() < 3) {
                    ChatUtil.sendFormatted(String.format("%sUsage: .%s scale <&oscale_factor&r>&r", Atlas.clientName, args.get(0).toLowerCase(Locale.ROOT)));
                    return;
                }
                try {
                    float scale = Float.parseFloat(args.get(2));
                    if (Float.isNaN(scale) || Float.isInfinite(scale)) {
                        throw new NumberFormatException();
                    }
                    float clamped = Math.max(0.5f, Math.min(2.0f, scale));
                    guiModule.windowWidth.setValue(Math.round(600 * clamped));
                    guiModule.windowHeight.setValue(Math.round(400 * clamped));
                    ChatUtil.sendFormatted(String.format("%sClickGUI scale set to &o%s&r%s", Atlas.clientName, clamped,
                            clamped != scale ? " (allowed 0.5 to 2)" : ""));
                } catch (NumberFormatException e) {
                    ChatUtil.sendFormatted(String.format("%sInvalid scale value (&o%s&r)&r", Atlas.clientName, args.get(2)));
                }
                break;
            case "corner":
                if (args.size() < 3) {
                    ChatUtil.sendFormatted(String.format("%sUsage: .%s corner <&oradius&r>&r", Atlas.clientName, args.get(0).toLowerCase(Locale.ROOT)));
                    return;
                }
                try {
                    float radius = Float.parseFloat(args.get(2));
                    if (Float.isNaN(radius) || Float.isInfinite(radius)) {
                        throw new NumberFormatException();
                    }
                    float clamped = Math.max(0.0f, Math.min(20.0f, radius));
                    guiModule.cornerRadius.setValue(clamped);
                    ChatUtil.sendFormatted(String.format("%sClickGUI corner radius set to &o%s&r%s", Atlas.clientName, clamped,
                            clamped != radius ? " (allowed 0 to 20)" : ""));
                } catch (NumberFormatException e) {
                    ChatUtil.sendFormatted(String.format("%sInvalid corner radius value (&o%s&r)&r", Atlas.clientName, args.get(2)));
                }
                break;
            default:
                ChatUtil.sendFormatted(String.format("%sInvalid argument (&o%s&r)&r", Atlas.clientName, args.get(1)));
                break;
        }
    }
}
