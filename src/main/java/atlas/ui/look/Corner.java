package atlas.ui.look;

import atlas.module.modules.ClickGUIModule;
import atlas.ui.UiMode;
import atlas.ui.impl.clickgui.atlas.AtlasClickGui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiIngameMenu;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.lwjgl.input.Mouse;

public final class Corner {
    private static final int GAP = 6;

    private static boolean here(GuiScreen g) {
        return !Looks.active() && !atlas.mommy.Panic.active() && g != null
                && (g.getClass() == GuiIngameMenu.class || ClickGUIModule.isClickGui(g) && !(g instanceof LookScreen));
    }

    private static String tone() {
        return UiMode.isLight() ? "Dark" : "Light";
    }

    private static int[] place(GuiScreen g) {
        Minecraft mc = Minecraft.getMinecraft();
        int right = g.width - 8, tone = right - mc.fontRendererObj.getStringWidth(tone()) - GAP * 2, look = tone - 4 - mc.fontRendererObj.getStringWidth("Interface") - GAP * 2;
        return new int[]{look, tone, right, g.height - 24, g.height - 8};
    }

    private static int at(GuiScreen g, int x, int y) {
        int[] p = place(g);
        if (y < p[3] || y >= p[4] || x < p[0] || x >= p[2]) {
            return -1;
        }
        return x < p[1] - 4 ? 0 : x >= p[1] ? 1 : -1;
    }

    @SubscribeEvent
    public void draw(GuiScreenEvent.DrawScreenEvent.Post event) {
        GuiScreen g = event.gui;
        if (!here(g)) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        int[] p = place(g);
        int over = at(g, event.mouseX, event.mouseY);
        GlStateManager.disableDepth();
        GlStateManager.disableLighting();
        word(mc, "Interface", p[0], p[1] - 4, p, over == 0);
        word(mc, tone(), p[1], p[2], p, over == 1);
        GlStateManager.enableDepth();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static void word(Minecraft mc, String t, int left, int right, int[] p, boolean over) {
        Gui.drawRect(left, p[3], right, p[4], over ? 0xB0303848 : 0x80101318);
        mc.fontRendererObj.drawStringWithShadow(t, left + GAP, p[3] + 4, over ? 0xFFFFFFFF : 0xFFD5DAE2);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void mouse(GuiScreenEvent.MouseInputEvent.Pre event) {
        GuiScreen g = event.gui;
        if (!here(g) || Mouse.getEventButton() != 0 || !Mouse.getEventButtonState()) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        int what = at(g, Mouse.getEventX() * g.width / mc.displayWidth, g.height - Mouse.getEventY() * g.height / mc.displayHeight - 1);
        if (what < 0) {
            return;
        }
        event.setCanceled(true);
        mc.getSoundHandler().playSound(net.minecraft.client.audio.PositionedSoundRecord.create(new net.minecraft.util.ResourceLocation("gui.button.press"), 1.0F));
        if (what == 0) {
            mc.displayGuiScreen(new LookScreen(App.PICK));
        } else {
            AtlasClickGui.appearance(!UiMode.isLight());
        }
    }
}
