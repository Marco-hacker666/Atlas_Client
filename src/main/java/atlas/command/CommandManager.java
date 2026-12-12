package atlas.command;

import atlas.Atlas;
import atlas.event.EventTarget;
import atlas.event.types.EventType;
import atlas.event.types.Priority;
import atlas.events.PacketEvent;
import atlas.util.ChatUtil;
import net.minecraft.network.play.client.C01PacketChatMessage;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class CommandManager {
    public ArrayList<Command> commands;

    public CommandManager() {
        this.commands = new ArrayList<>();
    }

    public void handleCommand(String string) {
        List<String> params = Arrays.asList(string.substring(1).trim().split("\\s+"));
        ArrayList<String> arrayList = new ArrayList<>(params);
        if (params.get(0).isEmpty()) {
            ChatUtil.sendFormatted(String.format("%sUnknown command&r", Atlas.clientName).replace("&", "§"));
        } else {
            String first = params.get(0);
            Command chosen = null;
            Command moduleCommand = null;
            for (Command command : Atlas.commandManager.commands) {
                if (!named(command, first)) {
                    continue;
                }
                if (command instanceof atlas.command.commands.ModuleCommand) {
                    if (moduleCommand == null) {
                        moduleCommand = command;
                    }
                    continue;
                }
                if (chosen == null) {
                    chosen = command;
                }
            }
            if (chosen != null && moduleCommand != null && arrayList.size() >= 2
                    && atlas.command.commands.ModuleCommand.hasProperty(first, arrayList.get(1))) {
                chosen = moduleCommand;
            }
            if (chosen == null) {
                chosen = moduleCommand;
            }
            if (chosen == null) {
                ChatUtil.sendFormatted(String.format("%sUnknown command (&o%s&r)&r", Atlas.clientName, first).replace("&", "§"));
                return;
            }
            try {
                chosen.runCommand(arrayList);
            } catch (Exception e) {
                System.err.println("[Atlas] command ." + first + " threw:");
                e.printStackTrace();
                ChatUtil.sendFormatted(String.format("%s&cCommand failed (&o%s&c): %s&r", Atlas.clientName, first,
                        e.getClass().getSimpleName() + (e.getMessage() == null ? "" : " " + e.getMessage())).replace("&", "§"));
            }
        }
    }

    private static boolean named(Command command, String wanted) {
        for (String name : command.names) {
            if (wanted.equalsIgnoreCase(name)) {
                return true;
            }
        }
        return false;
    }

    private static final java.util.ArrayDeque<net.minecraft.event.ClickEvent> OWN_CLICKS =
            new java.util.ArrayDeque<net.minecraft.event.ClickEvent>();
    private static final int OWN_CLICKS_KEPT = 512;

    public static net.minecraft.event.ClickEvent ownClick(String command) {
        net.minecraft.event.ClickEvent click =
                new net.minecraft.event.ClickEvent(net.minecraft.event.ClickEvent.Action.RUN_COMMAND, command);
        synchronized (OWN_CLICKS) {
            OWN_CLICKS.addLast(click);
            while (OWN_CLICKS.size() > OWN_CLICKS_KEPT) {
                OWN_CLICKS.removeFirst();
            }
        }
        return click;
    }

    public static boolean isOwnClick(net.minecraft.event.ClickEvent click) {
        synchronized (OWN_CLICKS) {
            for (net.minecraft.event.ClickEvent own : OWN_CLICKS) {
                if (own == click) {
                    return true;
                }
            }
        }
        return false;
    }

    public boolean isTypingCommand(String string) {
        if (string == null || string.length() < 2) {
            return false;
        } else {
            return string.charAt(0) == '.' && Character.isLetterOrDigit(string.charAt(1));
        }
    }

    @EventTarget(Priority.HIGHEST)
    public void onPacket(PacketEvent event) {
        if (event.getType() == EventType.SEND && event.getPacket() instanceof C01PacketChatMessage) {
            String msg = ((C01PacketChatMessage) event.getPacket()).getMessage();
            if (this.isTypingCommand(msg)) {
                event.setCancelled(true);
                this.handleCommand(msg);
            }
        }
    }
}
