package atlas.module.modules;

import com.google.common.collect.Iterables;
import com.google.common.collect.Lists;
import atlas.Atlas;
import atlas.event.EventTarget;
import atlas.events.Render2DEvent;
import atlas.module.Module;
import atlas.property.properties.BooleanProperty;
import atlas.property.properties.IntProperty;
import atlas.property.properties.ModeProperty;
import atlas.ui.hud.HudLayout;
import atlas.util.RenderUtil;
import atlas.util.shader.BlurUtils;
import atlas.util.shader.RoundedUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ChatLine;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.GuiNewChat;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.scoreboard.Score;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.MathHelper;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

public class RenderFixes extends Module {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final int DRAG_LIMIT = 5000;
    private static final int OPEN_CHAT_ROOM_BELOW = 8;
    private static final int MOST_SCORES = 15;

    public final BooleanProperty shader = new BooleanProperty("shader", true);
    public final ModeProperty effects = new ModeProperty("effects", atlas.util.render.Effects.AUTO,
            atlas.util.render.Effects.MODES);
    public final BooleanProperty fastBlur = new BooleanProperty("fast-blur", true,
            () -> this.effects.getValue() != atlas.util.render.Effects.LITE);
    public final BooleanProperty gpuTiming = new BooleanProperty("gpu-timing", true);
    public final BooleanProperty chat = new BooleanProperty("chat", true);
    public final BooleanProperty scoreboard = new BooleanProperty("scoreboard", true);
    public final IntProperty chatX = new IntProperty("chat-x", 0, -DRAG_LIMIT, DRAG_LIMIT);
    public final IntProperty chatY = new IntProperty("chat-y", 0, -DRAG_LIMIT, DRAG_LIMIT);
    public final IntProperty scoreboardX = new IntProperty("scoreboard-x", 0, -DRAG_LIMIT, DRAG_LIMIT);
    public final IntProperty scoreboardY = new IntProperty("scoreboard-y", 0, -DRAG_LIMIT, DRAG_LIMIT);

    private enum DragTarget {
        NONE,
        SCOREBOARD
    }

    private DragTarget dragging = DragTarget.NONE;
    private boolean wasMouseDown;
    private float dragOffsetX;
    private float dragOffsetY;
    private static Bounds lastScoreboardBounds;
    private static long lastScoreboardRender;

    public RenderFixes() {
        super("RenderFixes", true, false, "Modern rounded chat and scoreboard rendering");
        atlas.util.render.GpuTimer.setSwitch(() -> this.gpuTiming.getValue());
    }

    @EventTarget(whenDisabled = true)
    public void onRender2D(Render2DEvent event) {
        atlas.util.render.Effects.setMode(this.effects.getValue());
        atlas.util.render.Effects.setFastBlur(this.fastBlur.getValue());
        updateDragging();
        reportMissingScoreboard();
    }

    public static RenderFixes get() {
        if (Atlas.moduleManager == null) {
            return null;
        }
        Module module = Atlas.moduleManager.getModule(RenderFixes.class);
        return module instanceof RenderFixes ? (RenderFixes) module : null;
    }

    public static boolean isActive() {
        RenderFixes module = get();
        return module != null && module.isEnabled();
    }

    public static boolean shouldUseShaders() {
        RenderFixes module = get();
        return module == null || !module.isEnabled() || module.shader.getValue();
    }

    public static boolean isChatActive() {
        RenderFixes module = get();
        return module != null && module.isEnabled() && module.chat.getValue();
    }

    public static boolean isChatScreenOpen() {
        return mc.currentScreen instanceof GuiChat;
    }

    public static boolean shouldReplaceChatBackground() {
        return isChatActive() && isChatScreenOpen();
    }

    public static boolean isScoreboardActive() {
        RenderFixes module = get();
        return module != null && module.isEnabled() && module.scoreboard.getValue();
    }

    public static int getChatOffsetX() {
        RenderFixes module = get();
        return module == null ? 0 : module.chatX.getValue();
    }

    public static int getChatOffsetY() {
        RenderFixes module = get();
        return module == null ? 0 : module.chatY.getValue();
    }

    public static int getChatPlaceX() {
        return isChatActive() ? getChatOffsetX() : 0;
    }

    public static int getChatPlaceY() {
        return isChatActive() ? getChatOffsetY() : 0;
    }

    public static int getChatRenderOffsetX() {
        return isChatScreenOpen() ? openChatOffset()[0] : getChatOffsetX();
    }

    public static int getChatRenderOffsetY() {
        return isChatScreenOpen() ? openChatOffset()[1] : getChatOffsetY();
    }

    private static int[] openChatOffset() {
        int x = getChatOffsetX();
        int y = getChatOffsetY();
        if (x == 0 && y == 0 || mc.ingameGUI == null) {
            return new int[]{x, y};
        }
        GuiNewChat chatGui = mc.ingameGUI.getChatGUI();
        ScaledResolution sr = new ScaledResolution(mc);
        float[] box = chatBox(chatGui, chatGui.getLineCount(), sr.getScaledHeight());
        return openChatOffset(x, y, box[0] + box[2], box[1], sr.getScaledWidth());
    }

    static int[] openChatOffset(int x, int y, float right, float top, int screenWidth) {
        int roomRight = Math.max(0, (int) Math.floor(screenWidth - right));
        int roomUp = Math.max(0, (int) Math.floor(top));
        return new int[]{Math.max(0, Math.min(roomRight, x)), Math.max(-roomUp, Math.min(OPEN_CHAT_ROOM_BELOW, y))};
    }

    static float[] chatBox(GuiNewChat chatGui, int rows, int screenHeight) {
        float scale = Math.max(0.1F, chatGui.getChatScale());
        float width = ((float) Math.ceil(chatGui.getChatWidth() / scale) + 4.0F) * scale + 6.0F;
        float height = rows * 9.0F * scale + 8.0F;
        return new float[]{-1.0F, screenHeight - 24.0F - height, width, height};
    }

    private static void reportChat(GuiNewChat chatGui, boolean empty) {
        RenderFixes module = get();
        ScaledResolution sr = new ScaledResolution(mc);
        int rows = GuiNewChat.calculateChatboxHeight(mc.gameSettings.chatHeightUnfocused) / 9;
        float[] box = chatBox(chatGui, rows, sr.getScaledHeight());
        HudLayout.reportGame("Chat", empty ? "Chat (no messages)" : "Chat", box[0] + 1.0F + getChatOffsetX(),
                box[1] + getChatOffsetY(), box[2] - 1.0F, box[3], 0.0F, 0.0F,
                HudLayout.ints(module.chatX, 1, module.chatY, 1));
    }

    public static void translateChat() {
        GlStateManager.translate((float) getChatOffsetX(), (float) getChatOffsetY(), 0.0F);
    }

    public static int adjustChatMouseX(int mouseX) {
        if (!isChatActive() || !isChatScreenOpen()) {
            return mouseX;
        }
        ScaledResolution sr = new ScaledResolution(mc);
        return mouseX - getChatRenderOffsetX() * sr.getScaleFactor();
    }

    public static int adjustChatMouseY(int mouseY) {
        if (!isChatActive() || !isChatScreenOpen()) {
            return mouseY;
        }
        ScaledResolution sr = new ScaledResolution(mc);
        return mouseY + getChatRenderOffsetY() * sr.getScaleFactor();
    }

    private static void renderChatHistoryBackground(GuiNewChat chatGui, int rows, float fade) {
        if (!isChatActive()) {
            return;
        }

        Bounds bounds = getChatHistoryBounds(chatGui, rows);
        if (bounds == null) {
            return;
        }

        ScaledResolution sr = new ScaledResolution(mc);
        GlStateManager.pushMatrix();
        GlStateManager.translate(0.0F, -(sr.getScaledHeight() - 48.0F), 0.0F);
        drawGlassPanel("Chat", bounds.x, bounds.y, bounds.width, bounds.height, 7.0F, 92, fade);
        GlStateManager.popMatrix();
    }

    static int chatLineAlpha(int age, boolean open) {
        if (open) {
            return 255;
        }
        if (age >= 200) {
            return 0;
        }
        double d0 = (double) age / 200.0D;
        d0 = 1.0D - d0;
        d0 = d0 * 10.0D;
        d0 = MathHelper.clamp_double(d0, 0.0D, 1.0D);
        d0 = d0 * d0;
        return (int) (255.0D * d0);
    }

    static int shownRows(List<ChatLine> lines, int scrollPos, int lineCount, int updateCounter, boolean open) {
        if (open) {
            return lineCount;
        }
        int rows = 0;
        for (int i = 0; i + scrollPos < lines.size() && i < lineCount; ++i) {
            ChatLine line = lines.get(i + scrollPos);
            if (line != null && chatLineAlpha(updateCounter - line.getUpdatedCounter(), false) > 3) {
                rows = i + 1;
            }
        }
        return rows;
    }

    public static boolean renderChat(GuiNewChat chatGui, int updateCounter, List<ChatLine> drawnChatLines, int scrollPos, boolean isScrolled) {
        if (!isChatActive() || chatGui == null || mc.gameSettings == null || mc.fontRendererObj == null) {
            return false;
        }
        if (mc.gameSettings.chatVisibility == EntityPlayer.EnumChatVisibility.HIDDEN) {
            return false;
        }

        int lineCount = chatGui.getLineCount();
        int totalLines = drawnChatLines.size();
        reportChat(chatGui, totalLines <= 0);
        if (totalLines <= 0) {
            return true;
        }

        float scale = Math.max(0.1F, chatGui.getChatScale());
        int chatWidth = MathHelper.ceiling_float_int((float) chatGui.getChatWidth() / scale);

        boolean open = isChatScreenOpen();
        boolean full = open || HudLayout.isEditing();
        int strongest = 0;
        for (int i = 0; i + scrollPos < totalLines && i < lineCount; ++i) {
            ChatLine chatLine = drawnChatLines.get(i + scrollPos);
            if (chatLine != null) {
                strongest = Math.max(strongest, chatLineAlpha(updateCounter - chatLine.getUpdatedCounter(), full));
            }
        }
        if (strongest <= 3) {
            return true;
        }
        int rows = shownRows(drawnChatLines, scrollPos, lineCount, updateCounter, full);
        renderChatHistoryBackground(chatGui, rows, strongest / 255.0F);

        GlStateManager.pushMatrix();
        GlStateManager.translate((float) getChatRenderOffsetX(), (float) getChatRenderOffsetY(), 0.0F);
        GlStateManager.translate(2.0F, 20.0F, 0.0F);
        GlStateManager.scale(scale, scale, 1.0F);

        int renderedLines = 0;
        for (int i = 0; i + scrollPos < totalLines && i < lineCount; ++i) {
            ChatLine chatLine = drawnChatLines.get(i + scrollPos);
            if (chatLine != null) {
                ++renderedLines;
                int alpha = chatLineAlpha(updateCounter - chatLine.getUpdatedCounter(), full);

                if (alpha <= 3) {
                    continue;
                }
                int y = -i * 9;
                String text = chatLine.getChatComponent().getFormattedText();
                GlStateManager.enableBlend();
                mc.fontRendererObj.drawStringWithShadow(text, 0.0F, (float) (y - 8), 16777215 + (alpha << 24));
                GlStateManager.disableAlpha();
                GlStateManager.disableBlend();
            }
        }

        if (open) {
            int fontHeight = mc.fontRendererObj.FONT_HEIGHT;
            int totalHeight = totalLines * fontHeight + totalLines;
            int visibleHeight = renderedLines * fontHeight + renderedLines;
            int scrollBarY = scrollPos * visibleHeight / totalLines;
            int scrollBarHeight = visibleHeight * visibleHeight / totalHeight;

            if (totalHeight != visibleHeight) {
                int trackAlpha = scrollBarY > 0 ? 170 : 96;
                int railColor = isScrolled ? 13382451 : 3355562;
                Gui.drawRect(0, -scrollBarY, 2, -scrollBarY - scrollBarHeight, railColor + (trackAlpha << 24));
                Gui.drawRect(2, -scrollBarY, 1, -scrollBarY - scrollBarHeight, 13421772 + (trackAlpha << 24));
            }
        }

        GlStateManager.popMatrix();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        return true;
    }

    public static void renderChatInputBackground(int width, int height) {
        if (!isChatActive()) {
            return;
        }

        float x = 2.0F;
        float y = height - 14.0F;
        float boxWidth = width - 4.0F;
        drawGlassPanel("Chat input", x, y, boxWidth, 12.0F, 5.0F, 96);
    }

    private static final int SCOREBOARD_TEXT = new Color(238, 241, 245, 238).getRGB();
    private static final int SCOREBOARD_SCORE = new Color(255, 106, 106, 238).getRGB();

    public static boolean renderScoreboard(ScoreObjective objective, ScaledResolution scaledRes) {
        if (!isScoreboardActive() && !atlas.ui.look.LookHud.on() || objective == null || mc.fontRendererObj == null) {
            return false;
        }

        if (atlas.ui.look.LookHud.on()) {
            RenderFixes own = get();
            float[] box = atlas.ui.look.LookHud.board(objective, scaledRes, own == null ? 0 : own.scoreboardX.getValue(),
                    own == null ? 0 : own.scoreboardY.getValue(), scoreboardMover());
            lastScoreboardBounds = box == null ? null : new Bounds(box[0], box[1], box[2], box[3], box[4], box[5]);
            lastScoreboardRender = System.currentTimeMillis();
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            return true;
        }

        Scoreboard board = objective.getScoreboard();
        Collection<Score> sortedScores = board.getSortedScores(objective);
        List<Score> visibleScores = new ArrayList<Score>();

        for (Score score : sortedScores) {
            if (score.getPlayerName() != null && !score.getPlayerName().startsWith("#")) {
                visibleScores.add(score);
            }
        }

        Collection<Score> scores;
        if (visibleScores.size() > 15) {
            scores = Lists.newArrayList(Iterables.skip(visibleScores, visibleScores.size() - 15));
        } else {
            scores = visibleScores;
        }

        if (scores.isEmpty()) {
            lastScoreboardBounds = null;
            return true;
        }

        int textWidth = mc.fontRendererObj.getStringWidth(objective.getDisplayName());
        for (Score score : scores) {
            ScorePlayerTeam team = board.getPlayersTeam(score.getPlayerName());
            String line = ScorePlayerTeam.formatPlayerName(team, score.getPlayerName()) + ": " + EnumChatFormatting.RED + score.getScorePoints();
            textWidth = Math.max(textWidth, mc.fontRendererObj.getStringWidth(line));
        }

        int fontHeight = mc.fontRendererObj.FONT_HEIGHT;
        float width = textWidth + 10.0F;
        float height = (scores.size() + 1) * fontHeight + 9.0F;
        float defaultX = scaledRes.getScaledWidth() - width - 3.0F;
        float defaultY = scoreboardTop(scores.size(), fontHeight, scaledRes.getScaledHeight());
        RenderFixes module = get();
        HudLayout.reportGame("Scoreboard", "Scoreboard", defaultX + (module == null ? 0 : module.scoreboardX.getValue()),
                defaultY + (module == null ? 0 : module.scoreboardY.getValue()), width, height, 0.0F, 0.0F,
                scoreboardMover());
        float x = defaultX + (module == null ? 0 : module.scoreboardX.getValue());
        float y = defaultY + (module == null ? 0 : module.scoreboardY.getValue());
        if (!HudLayout.isEditing()) {
            x = HudLayout.inside(x, width, scaledRes.getScaledWidth());
            y = HudLayout.inside(y, height, scaledRes.getScaledHeight());
        }

        lastScoreboardBounds = new Bounds(x, y, width, height, defaultX, defaultY);
        lastScoreboardRender = System.currentTimeMillis();

        drawGlassPanel("Scoreboard", x, y, width, height, 7.0F, 98);

        int textColor = SCOREBOARD_TEXT;
        int scoreColor = SCOREBOARD_SCORE;
        String title = objective.getDisplayName();
        float titleX = x + width / 2.0F - mc.fontRendererObj.getStringWidth(title) / 2.0F;
        mc.fontRendererObj.drawStringWithShadow(title, titleX, y + 4.0F, textColor);

        List<Score> displayScores = new ArrayList<Score>(scores);
        float lineY = y + fontHeight + 7.0F;
        for (int i = displayScores.size() - 1; i >= 0; i--) {
            Score score = displayScores.get(i);
            ScorePlayerTeam team = board.getPlayersTeam(score.getPlayerName());
            String name = ScorePlayerTeam.formatPlayerName(team, score.getPlayerName());
            String value = String.valueOf(score.getScorePoints());
            mc.fontRendererObj.drawStringWithShadow(name, x + 5.0F, lineY, textColor);
            mc.fontRendererObj.drawStringWithShadow(value, x + width - 5.0F - mc.fontRendererObj.getStringWidth(value), lineY, scoreColor);
            lineY += fontHeight;
        }

        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        return true;
    }

    private static HudLayout.Mover scoreboardMover() {
        RenderFixes module = get();
        return module == null ? null : HudLayout.ints(module.scoreboardX, 1, module.scoreboardY, 1);
    }

    static float scoreboardTop(int rows, int fontHeight, int screenHeight) {
        return screenHeight / 2.0F + rows * fontHeight / 3.0F - rows * fontHeight - fontHeight - 4.0F;
    }

    private void reportMissingScoreboard() {
        if (!HudLayout.isEditing() || mc.fontRendererObj == null || getLiveScoreboardBounds() != null
                || !isScoreboardActive() && !atlas.ui.look.LookHud.on() || AntiStrike.hidesScoreboard()) {
            return;
        }
        ScaledResolution sr = new ScaledResolution(mc);
        float[] box = atlas.ui.look.LookHud.emptyBoard(MOST_SCORES, sr);
        if (box == null) {
            int fontHeight = mc.fontRendererObj.FONT_HEIGHT;
            box = new float[]{sr.getScaledWidth() - 123.0F, scoreboardTop(MOST_SCORES, fontHeight, sr.getScaledHeight()),
                    120.0F, (MOST_SCORES + 1) * fontHeight + 9.0F};
        }
        HudLayout.reportGame("Scoreboard", "Scoreboard (empty)", box[0] + this.scoreboardX.getValue(),
                box[1] + this.scoreboardY.getValue(), box[2], box[3], 0.0F, 0.0F, scoreboardMover());
    }

    private void updateDragging() {
        if (!this.isEnabled() || !(mc.currentScreen instanceof GuiChat)) {
            dragging = DragTarget.NONE;
            wasMouseDown = false;
            return;
        }

        ScaledResolution sr = new ScaledResolution(mc);
        float mouseX = Mouse.getX() * sr.getScaledWidth() / (float) mc.displayWidth;
        float mouseY = sr.getScaledHeight() - Mouse.getY() * sr.getScaledHeight() / (float) mc.displayHeight - 1.0F;
        boolean mouseDown = Mouse.isButtonDown(0);

        if (mouseDown && !wasMouseDown) {
            Bounds scoreboardBounds = this.scoreboard.getValue() ? getLiveScoreboardBounds() : null;

            if (scoreboardBounds != null && scoreboardBounds.contains(mouseX, mouseY)) {
                dragging = DragTarget.SCOREBOARD;
                dragOffsetX = mouseX - scoreboardBounds.x;
                dragOffsetY = mouseY - scoreboardBounds.y;
            }
        }

        if (!mouseDown) {
            dragging = DragTarget.NONE;
        } else if (dragging == DragTarget.SCOREBOARD && this.scoreboard.getValue()) {
            Bounds scoreboardBounds = getLiveScoreboardBounds();
            if (scoreboardBounds != null) {
                setClamped(scoreboardX, Math.round(mouseX - dragOffsetX - scoreboardBounds.defaultX));
                setClamped(scoreboardY, Math.round(mouseY - dragOffsetY - scoreboardBounds.defaultY));
            }
        }

        wasMouseDown = mouseDown;
    }

    private static Bounds getChatHistoryBounds(GuiNewChat chatGui, int rows) {
        if (chatGui == null || mc.gameSettings == null || mc.gameSettings.chatVisibility == EntityPlayer.EnumChatVisibility.HIDDEN) {
            return null;
        }

        float[] box = chatBox(chatGui, rows, new ScaledResolution(mc).getScaledHeight());
        return new Bounds(box[0] + getChatRenderOffsetX(), box[1] + getChatRenderOffsetY(), box[2], box[3], box[0], box[1]);
    }

    private static Bounds getLiveScoreboardBounds() {
        if (lastScoreboardBounds == null || System.currentTimeMillis() - lastScoreboardRender > 250L) {
            return null;
        }
        return lastScoreboardBounds;
    }

    private static void setClamped(IntProperty property, int value) {
        int clamped = Math.max(property.getMinimum(), Math.min(property.getMaximum(), value));
        property.setValue(clamped);
    }

    private static void drawGlassPanel(String name, float x, float y, float width, float height, float radius, int alpha) {
        drawGlassPanel(name, x, y, width, height, radius, alpha, 1.0F);
    }

    private static void drawGlassPanel(String name, float x, float y, float width, float height, float radius, int alpha,
                                       float fade) {
        if (width <= 0.0F || height <= 0.0F) {
            return;
        }

        RenderUtil.resetColor();
        if (shouldUseShaders()) {
            BlurUtils.prepareBlur();
            BlurUtils.region(name, x, y, x + width, y + height);

            RenderUtil.drawRoundedRect(x, y, width, height, radius, faded(255, fade) << 24 | 0xFFFFFF,
                    true, true, true, true);
            BlurUtils.blurEnd(2, 4.0F);
        }

        int background = faded(alpha, fade) << 24 | 0x0F0F0F;
        int outline = faded(shouldUseShaders() ? 40 : 18, fade) << 24 | 0xFFFFFF;

        RenderUtil.drawRoundedRect(x, y, width, height, radius, background, true, true, true, true);
        RenderUtil.drawRoundedRectOutline(x, y, width, height, radius, 1.5F,
                outline, true, true, true, true);

        GlStateManager.enableTexture2D();
        GlStateManager.enableAlpha();
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
    }

    private static int faded(int alpha, float fade) {
        return fade >= 1.0F ? alpha : Math.max(0, Math.min(alpha, Math.round(alpha * fade)));
    }

    private static final class Bounds {
        private final float x;
        private final float y;
        private final float width;
        private final float height;
        private final float defaultX;
        private final float defaultY;

        private Bounds(float x, float y, float width, float height, float defaultX, float defaultY) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.defaultX = defaultX;
            this.defaultY = defaultY;
        }

        private boolean contains(float mouseX, float mouseY) {
            return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height;
        }
    }
}
