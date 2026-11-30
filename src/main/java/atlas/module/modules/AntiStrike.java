package atlas.module.modules;

import atlas.Atlas;
import atlas.event.EventTarget;
import atlas.event.types.EventType;
import atlas.events.PacketEvent;
import atlas.events.TickEvent;
import atlas.module.Module;
import atlas.property.properties.BooleanProperty;
import atlas.property.properties.TextProperty;
import atlas.util.ChatUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ChatLine;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S02PacketChat;
import net.minecraft.network.play.server.S33PacketUpdateSign;
import net.minecraft.network.play.server.S45PacketTitle;
import net.minecraft.scoreboard.Score;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.scoreboard.Scoreboard;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class AntiStrike extends Module {
    private static final Minecraft mc = Minecraft.getMinecraft();

    public static final Pattern DOMAIN_PATTERN = Pattern.compile(
            "(?:\\b[a-zA-Z0-9\\p{L}_-]+(?:\\.[a-zA-Z0-9\\p{L}_-]+)*\\.[a-zA-Z\\p{L}]{2,}\\b)", Pattern.UNICODE_CASE);
    public static final Pattern COLOR_CODE_PATTERN = Pattern.compile(
            "(?:§(?:[0-9]|a|b|c|d|e|f|k|l|m|n|o|r|)|)*", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final char[] REGEX_SPECIAL = {'\\', '^', '$', '.', '|', '?', '*', '+', '(', ')', '[', ']', '{', '}'};
    private static final String LOOSE_GAP = "(?:§(?:[0-9]|a|b|c|d|e|f|k|l|m|n|o|r|)|-)*";

    public final BooleanProperty hideChat = new BooleanProperty("hide-chat", true);
    public final BooleanProperty hideTabList = new BooleanProperty("hide-tab-list", true);
    public final BooleanProperty hideScoreboard = new BooleanProperty("hide-scoreboard", true);
    public final BooleanProperty hideItemNames = new BooleanProperty("hide-item-names", true);
    public final BooleanProperty hidePlayerNameTags = new BooleanProperty("hide-player-name-tags", true);
    public final BooleanProperty hideOtherNameTags = new BooleanProperty("hide-other-name-tags", true);
    public final BooleanProperty hideToolTips = new BooleanProperty("hide-tool-tips", true);
    public final BooleanProperty hideSigns = new BooleanProperty("hide-signs", true);
    public final BooleanProperty hideTitle = new BooleanProperty("hide-title", true);
    public final BooleanProperty hideBooks = new BooleanProperty("hide-books", true);
    public final BooleanProperty hideChestNames = new BooleanProperty("hide-chest-names", true);
    public final BooleanProperty hideMaps = new BooleanProperty("hide-maps", true);
    public final BooleanProperty replaceServerName = new BooleanProperty("replace-server-name", true);
    public final TextProperty addressReplacement = new TextProperty("address-replacement", "atlas.client",
            this.replaceServerName::getValue);
    public final TextProperty nameReplacement = new TextProperty("name-replacement", "Atlas",
            this.replaceServerName::getValue);
    public final BooleanProperty removeColorCodes = new BooleanProperty("remove-color-codes", false);
    public final BooleanProperty advancedFilter = new BooleanProperty("advanced-filter", false,
            this.replaceServerName::getValue);

    private volatile String titleServerIp = "";
    private volatile String lineServerIp = "";
    private volatile String titleServerName = "";
    private volatile String lineServerName = "";
    /** Sidebar lines and title holding a domain, as drawn (written on the client tick, read when drawing). */
    private volatile java.util.Set<String> shownLines = java.util.Collections.emptySet();

    private final PatternCache serverIpCache = new PatternCache();
    private final PatternCache titleIpCache = new PatternCache();
    private final PatternCache lineIpCache = new PatternCache();
    private final PatternCache titleNameCache = new PatternCache();
    private final PatternCache lineNameCache = new PatternCache();

    public AntiStrike() {
        super("AntiStrike", false);
    }

    public static AntiStrike get() {
        if (Atlas.moduleManager == null) {
            return null;
        }
        return (AntiStrike) Atlas.moduleManager.modules.get(AntiStrike.class);
    }

    private static boolean on(BooleanProperty option) {
        AntiStrike module = get();
        return module != null && module.isEnabled() && option.getValue();
    }

    public static boolean hidesChat() {
        AntiStrike m = get();
        return m != null && on(m.hideChat);
    }

    public static boolean hidesTabList() {
        AntiStrike m = get();
        return m != null && on(m.hideTabList);
    }

    public static boolean hidesScoreboard() {
        AntiStrike m = get();
        return m != null && on(m.hideScoreboard);
    }

    public static boolean hidesItemNames() {
        AntiStrike m = get();
        return m != null && on(m.hideItemNames);
    }

    public static boolean hidesPlayerNameTags() {
        AntiStrike m = get();
        return m != null && on(m.hidePlayerNameTags);
    }

    public static boolean hidesOtherNameTags() {
        AntiStrike m = get();
        return m != null && on(m.hideOtherNameTags);
    }

    public static boolean hidesToolTips() {
        AntiStrike m = get();
        return m != null && on(m.hideToolTips);
    }

    public static boolean hidesBooks() {
        AntiStrike m = get();
        return m != null && on(m.hideBooks);
    }

    public static boolean hidesChestNames() {
        AntiStrike m = get();
        return m != null && on(m.hideChestNames);
    }

    public static boolean hidesMaps() {
        AntiStrike m = get();
        return m != null && on(m.hideMaps);
    }

    @Override
    public void onEnabled() {
        if (mc.thePlayer != null) {
            ChatUtil.sendFormatted(Atlas.clientName + "Rejoin the server for full protection.");
        }
    }

    @EventTarget
    public void onPacket(PacketEvent event) {
        if (event.getType() != EventType.RECEIVE) {
            return;
        }
        Packet<?> packet = event.getPacket();
        if (packet instanceof S45PacketTitle && this.hideTitle.getValue()) {
            event.setCancelled(true);
        }
        if (packet instanceof S02PacketChat && this.hideChat.getValue()) {
            event.setCancelled(true);
        }
        if (packet instanceof S33PacketUpdateSign && this.hideSigns.getValue()) {
            event.setCancelled(true);
        }
    }

    @EventTarget(whenDisabled = true)
    public void onTick(TickEvent event) {
        if (event.getType() != EventType.PRE || mc.theWorld == null) {
            return;
        }
        Scoreboard scoreboard = mc.theWorld.getScoreboard();
        ScoreObjective objective = scoreboard == null ? null : sidebar(scoreboard);
        if (objective == null) {
            this.shownLines = java.util.Collections.emptySet();
            return;
        }
        this.updateLineServer("");
        java.util.Set<String> lines = new java.util.HashSet<String>();
        Collection<Score> scores = scoreboard.getSortedScores(objective);
        List<Score> shown = new ArrayList<Score>();
        for (Score score : scores) {
            if (score.getPlayerName() != null && !score.getPlayerName().startsWith("#")) {
                shown.add(score);
            }
        }
        if (shown.size() > 15) {
            shown = shown.subList(shown.size() - 15, shown.size());
        }
        for (Score score : shown) {
            String line = ScorePlayerTeam.formatPlayerName(scoreboard.getPlayersTeam(score.getPlayerName()),
                    score.getPlayerName());
            // the domain is looked for without the colour codes ("play.§aexample.§bcom"); the set keeps the
            // line as drawn, which is what the font hook looks up
            if (DOMAIN_PATTERN.matcher(stripCodes(line)).find()) {
                this.updateLineServer(line);
                lines.add(line);
            }
        }
        String title = objective.getDisplayName();
        if (title != null && DOMAIN_PATTERN.matcher(stripCodes(title)).find()) {
            this.updateTitleServer(title);
            lines.add(title);
        } else {
            this.updateTitleServer("");
        }
        this.shownLines = lines;
    }

    /** The objective the sidebar shows: the player's team colour slot first, as the game draws it. */
    private static ScoreObjective sidebar(Scoreboard scoreboard) {
        if (mc.thePlayer != null) {
            ScorePlayerTeam team = scoreboard.getPlayersTeam(mc.thePlayer.getName());
            if (team != null) {
                int slot = team.getChatFormat().getColorIndex();
                if (slot >= 0) {
                    ScoreObjective objective = scoreboard.getObjectiveInDisplaySlot(3 + slot);
                    if (objective != null) {
                        return objective;
                    }
                }
            }
        }
        return scoreboard.getObjectiveInDisplaySlot(1);
    }

    /**
     * A sidebar line or title that holds a domain is drawn as its leading formatting codes plus the address
     * replacement, the whole line at once, so colour codes inside the domain do not let it through.
     */
    private String sidebarLine(String text) {
        if (!this.shownLines.contains(text)) {
            return null;
        }
        return leadingCodes(text.split("\\.")[0]) + this.addressReplacement.getValue();
    }

    /** Every formatting code in the text, in order (what the line's first part was drawn with). */
    static String leadingCodes(String text) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i + 1 < text.length(); i++) {
            if (text.charAt(i) == '\u00a7') {
                out.append(text, i, i + 2);
                i++;
            }
        }
        return out.toString();
    }

    private void updateTitleServer(String text) {
        String[] parsed = parseServer(text);
        if (parsed == null) {
            return;
        }
        if (parsed[1] != null) {
            this.titleServerName = parsed[1];
        }
        this.titleServerIp = parsed[0];
    }

    private void updateLineServer(String text) {
        String[] parsed = parseServer(text);
        if (parsed == null) {
            return;
        }
        if (parsed[1] != null) {
            this.lineServerName = parsed[1];
        }
        this.lineServerIp = parsed[0];
    }

    private static String[] parseServer(String text) {
        if (text == null) {
            return null;
        }
        text = COLOR_CODE_PATTERN.matcher(text).replaceAll("");
        String name = null;
        Matcher matcher = DOMAIN_PATTERN.matcher(text);
        if (matcher.find()) {
            String[] parts = matcher.group().split("\\.");
            name = parts.length > 1 ? longest(parts) : "";
        }
        String[] words = text.split(" ");
        if (words.length > 1) {
            text = words[0];
        }
        return new String[]{stripCodes(text), name};
    }

    private static String longest(String[] parts) {
        String best = "";
        for (String part : parts) {
            if (part.length() > best.length()) {
                best = part;
            }
        }
        return best;
    }

    private static String stripCodes(String text) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '§') {
                i++;
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    public static String filter(String text, boolean drawing) {
        AntiStrike module = get();
        if (text == null || module == null || !module.isEnabled()) {
            return text;
        }
        return module.apply(text, drawing);
    }

    private String apply(String text, boolean drawing) {
        if (this.replaceServerName.getValue()) {
            String line = this.sidebarLine(text);
            if (line != null) {
                text = line;
            }
            boolean loose = this.advancedFilter.getValue();
            String address = this.addressReplacement.getValue();
            String name = this.nameReplacement.getValue();
            if (mc.getCurrentServerData() != null && mc.getCurrentServerData().serverIP != null
                    && !mc.getCurrentServerData().serverIP.isEmpty()) {
                text = this.serverIpCache.replace(text, mc.getCurrentServerData().serverIP, address, loose);
            }
            String value = this.titleServerIp;
            if (!value.isEmpty()) {
                text = this.titleIpCache.replace(text, value, address, loose);
            }
            value = this.lineServerIp;
            if (!value.isEmpty()) {
                text = this.lineIpCache.replace(text, value, address, loose);
            }
            value = this.titleServerName;
            if (!value.isEmpty()) {
                text = this.titleNameCache.replace(text, value, name, loose);
            }
            value = this.lineServerName;
            if (!value.isEmpty()) {
                text = this.lineNameCache.replace(text, value, name, loose);
            }
        }
        if (drawing && this.removeColorCodes.getValue() && mc.thePlayer != null) {
            text = stripCodes(text);
        }
        return text;
    }

    /** The client's own messages carry colour codes in their text ("\u00a77[\u00a7bAtlas\u00a77]\u00a7r ..."). */
    public static boolean isClientMessage(String text) {
        String plain = net.minecraft.util.EnumChatFormatting.getTextWithoutFormattingCodes(text);
        return plain != null && plain.startsWith("[Atlas]");
    }

    /**
     * The drawn rows of the client's own messages. The game wraps a long message into several rows before it
     * stores them, and only the first row starts with the prefix: {@code clientRows} holds every row of a message
     * that was classified whole when it was added (the chat mixin marks them).
     */
    public static List<ChatLine> clientLines(List<ChatLine> lines, java.util.Set<ChatLine> clientRows) {
        List<ChatLine> kept = new ArrayList<ChatLine>();
        for (ChatLine line : lines) {
            if (line == null) {
                continue;
            }
            if (clientRows != null && clientRows.contains(line)
                    || line.getChatComponent() != null && isClientMessage(line.getChatComponent().getUnformattedText())) {
                kept.add(line);
            }
        }
        return kept;
    }

    private static final class PatternCache {
        private Pattern pattern;
        private String source;
        private boolean loose;

        synchronized String replace(String text, String search, String replacement, boolean loose) {
            if (this.pattern == null || !search.equals(this.source) || loose != this.loose) {
                this.pattern = compile(search, loose);
                this.source = search;
                this.loose = loose;
            }
            return this.pattern.matcher(text).replaceAll(Matcher.quoteReplacement(replacement));
        }

        private static Pattern compile(String search, boolean loose) {
            if (!loose) {
                return Pattern.compile(search, Pattern.LITERAL | Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
            }
            StringBuilder regex = new StringBuilder(search.length() * (LOOSE_GAP.length() + 1));
            for (int i = 0; i < search.length(); i++) {
                char c = search.charAt(i);
                for (char special : REGEX_SPECIAL) {
                    if (special == c) {
                        regex.append('\\');
                        break;
                    }
                }
                regex.append(c);
                if (c == '-') {
                    regex.append('?');
                }
                regex.append(LOOSE_GAP);
            }
            String body = regex.substring(0, regex.length() - LOOSE_GAP.length());
            return Pattern.compile(body, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
        }
    }
}
