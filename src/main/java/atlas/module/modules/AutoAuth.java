package atlas.module.modules;

import java.util.Locale;
import atlas.event.EventTarget;
import atlas.events.LoadWorldEvent;
import atlas.events.PacketEvent;
import atlas.events.TickEvent;
import atlas.event.types.EventType;
import atlas.module.Module;
import atlas.property.properties.IntProperty;
import atlas.property.properties.TextProperty;
import net.minecraft.client.Minecraft;
import net.minecraft.network.play.server.S02PacketChat;

public class AutoAuth extends Module {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final java.util.regex.Pattern PASSWORD_SLOT = java.util.regex.Pattern.compile("pass(?:word)?");

    public final TextProperty password = new TextProperty("password", "");
    public final IntProperty delay = new IntProperty("delay", 1000, 100, 5000);

    public final TextProperty servers = new TextProperty("servers", "");

    private static final long ASKED_WITHIN_MS = 60_000L;
    private static final int MOST_ANSWERS = 3;
    private volatile long joinedAt;
    private volatile int answers;

    private String queuedCommand;
    private boolean warnedEmpty;
    private long queuedAt;

    public AutoAuth() {
        super("AutoAuth", false);
    }

    @Override
    public void onEnabled() {
        this.joinedAt = System.currentTimeMillis();
        this.answers = 0;
        clearQueue();
    }

    @Override
    public void onDisabled() {
        clearQueue();
    }

    @EventTarget
    public void onPacket(PacketEvent event) {
        if (!this.isEnabled()
                || event.getType() != EventType.RECEIVE
                || !(event.getPacket() instanceof S02PacketChat)) {
            return;
        }

        final String message = net.minecraft.util.EnumChatFormatting.getTextWithoutFormattingCodes(
                ((S02PacketChat) event.getPacket()).getChatComponent().getUnformattedText());
        if (message != null && AuthPrompt.from(message) != null) {
            mc.addScheduledTask(() -> this.asked(message));
        }
    }

    private void asked(String message) {
        AuthPrompt prompt = AuthPrompt.from(message);
        if (prompt == null || !this.isEnabled()) {
            return;
        }
        if (this.answers >= MOST_ANSWERS || System.currentTimeMillis() - this.joinedAt > ASKED_WITHIN_MS
                || !listed(this.servers.getValue(), address()) || writtenByAPlayer(prompt.before(message), names(), ownName())) {
            return;
        }

        if (this.password.getValue() == null || this.password.getValue().isEmpty()) {
            if (!this.warnedEmpty) {
                this.warnedEmpty = true;
                atlas.util.ChatUtil.sendFormatted(atlas.Atlas.clientName + "AutoAuth: &cno password set&r (AutoAuth > password).");
            }
            return;
        }
        int repeat = Math.max(1, countPasswordSlots(message));
        queue(prompt.buildCommand(this.password.getValue(), repeat));
    }

    @EventTarget
    public void onTick(TickEvent event) {
        if (!this.isEnabled() || event.getType() != EventType.PRE || this.queuedCommand == null) {
            return;
        }

        if (System.currentTimeMillis() - this.queuedAt >= this.delay.getValue()) {
            if (mc.thePlayer != null) {
                mc.thePlayer.sendChatMessage(this.queuedCommand);
                this.answers++;
            }
            clearQueue();
        }
    }

    @EventTarget(whenDisabled = true)
    public void onWorld(LoadWorldEvent event) {
        this.joinedAt = System.currentTimeMillis();
        this.answers = 0;
        clearQueue();
    }

    private static String address() {
        net.minecraft.client.multiplayer.ServerData data = mc.getCurrentServerData();
        return data == null || data.serverIP == null ? "" : data.serverIP;
    }

    private static String ownName() {
        return mc.getSession() == null ? "" : mc.getSession().getUsername();
    }

    private static java.util.List<String> names() {
        java.util.List<String> out = new java.util.ArrayList<String>();
        if (mc.getNetHandler() != null) {
            for (net.minecraft.client.network.NetworkPlayerInfo info : mc.getNetHandler().getPlayerInfoMap()) {
                if (info.getGameProfile() != null && info.getGameProfile().getName() != null) {
                    out.add(info.getGameProfile().getName());
                }
            }
        }
        return out;
    }

    static boolean listed(String servers, String address) {
        boolean any = false;
        String at = address.toLowerCase(Locale.ROOT);
        for (String s : (servers == null ? "" : servers).toLowerCase(Locale.ROOT).split("[,;\\s]+")) {
            if (s.isEmpty()) {
                continue;
            }
            any = true;
            String host = at.contains(":") && !s.contains(":") ? at.substring(0, at.lastIndexOf(':')) : at;
            if (host.equals(s) || host.endsWith("." + s)) {
                return true;
            }
        }
        return !any;
    }

    static boolean writtenByAPlayer(String before, java.util.Collection<String> players, String own) {
        if (before.matches("(?s)\\s*(?:\\[[^\\]]{1,30}\\]\\s*)*<[^<>]{1,40}>\\s.*")) {
            return true;
        }
        for (String name : players) {
            if (name.length() >= 3 && !name.equalsIgnoreCase(own) && java.util.regex.Pattern.compile("(?<![A-Za-z0-9_])" + java.util.regex.Pattern.quote(name)
                    + "(?![A-Za-z0-9_])", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(before).find()) {
                return true;
            }
        }
        return !own.isEmpty() && java.util.regex.Pattern.compile("(?<![A-Za-z0-9_])" + java.util.regex.Pattern.quote(own) + "\\s*[:>\u00bb\u2192\u279c]",
                java.util.regex.Pattern.CASE_INSENSITIVE).matcher(before).find();
    }

    private void queue(String command) {
        this.queuedCommand = command;
        this.queuedAt = System.currentTimeMillis();
    }

    private void clearQueue() {
        this.queuedCommand = null;
        this.queuedAt = 0L;
    }

    private int countPasswordSlots(String message) {
        String normalized = message.toLowerCase(Locale.ROOT);

        java.util.regex.Matcher matcher = PASSWORD_SLOT.matcher(normalized);
        int count = 0;
        while (matcher.find()) {
            count++;
        }
        return count;
    }

    private enum AuthPrompt {
        REGISTER("/register "),
        SHORT_REGISTER("/reg "),
        LOGIN("/login ");

        private final String trigger;

        AuthPrompt(String trigger) {
            this.trigger = trigger;
        }

        private static AuthPrompt from(String message) {
            String normalized = message.toLowerCase(Locale.ROOT);
            for (AuthPrompt prompt : values()) {
                if (normalized.contains(prompt.trigger)) {
                    return prompt == SHORT_REGISTER ? REGISTER : prompt;
                }
            }
            return null;
        }

        private String before(String message) {
            int at = message.toLowerCase(Locale.ROOT).indexOf(this.trigger);
            if (at < 0) {
                at = message.toLowerCase(Locale.ROOT).indexOf(SHORT_REGISTER.trigger);
            }
            return at < 0 ? message : message.substring(0, at);
        }

        private String buildCommand(String password, int repeat) {
            StringBuilder builder = new StringBuilder(this == LOGIN ? "/login" : "/register");
            for (int i = 0; i < repeat; i++) {
                builder.append(' ').append(password);
            }
            return builder.toString();
        }
    }
}
