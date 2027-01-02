package atlas.module.modules;

import atlas.Atlas;
import atlas.event.EventTarget;
import atlas.events.Render2DEvent;
import atlas.events.Render3DEvent;
import atlas.module.Module;
import atlas.property.properties.BooleanProperty;
import atlas.property.properties.IntProperty;
import atlas.property.properties.ModeProperty;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.init.Blocks;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MovingObjectPosition;
import org.lwjgl.opengl.GL11;

import java.awt.Color;

public class BlockOverlay extends Module {
    private static final Minecraft mc = Minecraft.getMinecraft();

    public final ModeProperty mode = new ModeProperty("mode", 0, new String[]{"Box", "OtherBox", "Outline"});
    public final ModeProperty colorMode = new ModeProperty("color", 0, new String[]{"HUD", "Custom"});
    public final BooleanProperty depth = new BooleanProperty("depth", false);
    public final BooleanProperty info = new BooleanProperty("info", false);
    public final IntProperty thickness = new IntProperty("thickness", 2, 1, 5);
    public final IntProperty red = new IntProperty("red", 68, 0, 255, () -> this.colorMode.getValue() == 1);
    public final IntProperty green = new IntProperty("green", 117, 0, 255, () -> this.colorMode.getValue() == 1);
    public final IntProperty blue = new IntProperty("blue", 255, 0, 255, () -> this.colorMode.getValue() == 1);
    public final IntProperty alpha = new IntProperty("alpha", 100, 0, 255);

    public BlockOverlay() {
        super("BlockOverlay", false);
    }

    @EventTarget
    public void onRender3D(Render3DEvent event) {
        if (!this.isEnabled() || mc.theWorld == null || mc.thePlayer == null) return;
        BlockPos pos = getCurrentBlock();
        if (pos == null) return;

        Block block = mc.theWorld.getBlockState(pos).getBlock();
        block.setBlockBoundsBasedOnState(mc.theWorld, pos);

        double renderX = mc.getRenderManager().viewerPosX;
        double renderY = mc.getRenderManager().viewerPosY;
        double renderZ = mc.getRenderManager().viewerPosZ;
        AxisAlignedBB bb = block.getSelectedBoundingBox(mc.theWorld, pos)
                .expand(0.002D, 0.002D, 0.002D)
                .offset(-renderX, -renderY, -renderZ);

        Color color = getOverlayColor();
        GlStateManager.pushMatrix();
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glEnable(GL11.GL_LINE_SMOOTH);
        GL11.glHint(GL11.GL_LINE_SMOOTH_HINT, GL11.GL_NICEST);
        ThemeStyle style = ThemeStyle.active(BlockColors.class);
        GL11.glLineWidth(style == null ? this.thickness.getValue() : style.width());
        GlStateManager.disableTexture2D();
        if (!this.depth.getValue()) GlStateManager.disableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.color(color.getRed() / 255.0F, color.getGreen() / 255.0F, color.getBlue() / 255.0F, color.getAlpha() / 255.0F);

        String mode = this.mode.getModeString().toLowerCase();
        if (mode.equals("box") || mode.equals("otherbox")) {
            drawFilledBox(bb);
        }
        if (mode.equals("box") || mode.equals("outline")) {
            if (style != null) {
                Color line = style.line(this.ownOverlayColor(), null, -1);
                GlStateManager.color(line.getRed() / 255.0F, line.getGreen() / 255.0F, line.getBlue() / 255.0F, line.getAlpha() / 255.0F);
            }
            RenderGlobal.drawSelectionBoundingBox(bb);
        }

        GlStateManager.depthMask(true);
        if (!this.depth.getValue()) GlStateManager.enableDepth();
        GlStateManager.enableTexture2D();
        GlStateManager.disableBlend();
        GL11.glDisable(GL11.GL_LINE_SMOOTH);
        GlStateManager.resetColor();
        GlStateManager.popMatrix();
    }

    @EventTarget
    public void onRender2D(Render2DEvent event) {
        if (!this.isEnabled() || !this.info.getValue() || mc.theWorld == null) return;
        BlockPos pos = getCurrentBlock();
        if (pos == null) return;
        Block block = mc.theWorld.getBlockState(pos).getBlock();
        String text = block.getLocalizedName() + " \u00A77ID: " + Block.getIdFromBlock(block);
        ScaledResolution sr = new ScaledResolution(mc);
        int x = sr.getScaledWidth() / 2;
        int y = sr.getScaledHeight() / 2 + 7;
        int width = mc.fontRendererObj.getStringWidth(text);
        Gui.drawRect(x - 3, y - 3, x + width + 3, y + 9, 0xAA000000);
        mc.fontRendererObj.drawStringWithShadow(text, x, y, 0xFFFFFFFF);
    }

    private BlockPos getCurrentBlock() {
        if (mc.objectMouseOver == null || mc.objectMouseOver.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) return null;
        BlockPos pos = mc.objectMouseOver.getBlockPos();
        if (pos == null || !mc.theWorld.getWorldBorder().contains(pos)) return null;
        Block block = mc.theWorld.getBlockState(pos).getBlock();
        return block != Blocks.air && block != Blocks.water && block != Blocks.lava ? pos : null;
    }

    private Color getOverlayColor() {
        Color own = this.ownOverlayColor();
        ThemeStyle style = ThemeStyle.active(BlockColors.class);
        return style == null ? own : style.fill(own, null, -1);
    }

    private Color ownOverlayColor() {
        if (this.colorMode.getValue() == 0) {
            HUD hud = (HUD) Atlas.moduleManager.modules.get(HUD.class);
            Color hudColor = hud != null ? hud.getColor(System.currentTimeMillis()) : Color.WHITE;
            return new Color(hudColor.getRed(), hudColor.getGreen(), hudColor.getBlue(), this.alpha.getValue());
        }
        return new Color(this.red.getValue(), this.green.getValue(), this.blue.getValue(), this.alpha.getValue());
    }

    private void drawFilledBox(AxisAlignedBB bb) {
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glVertex3d(bb.minX, bb.minY, bb.minZ); GL11.glVertex3d(bb.maxX, bb.minY, bb.minZ); GL11.glVertex3d(bb.maxX, bb.minY, bb.maxZ); GL11.glVertex3d(bb.minX, bb.minY, bb.maxZ);
        GL11.glVertex3d(bb.minX, bb.maxY, bb.minZ); GL11.glVertex3d(bb.minX, bb.maxY, bb.maxZ); GL11.glVertex3d(bb.maxX, bb.maxY, bb.maxZ); GL11.glVertex3d(bb.maxX, bb.maxY, bb.minZ);
        GL11.glVertex3d(bb.minX, bb.minY, bb.minZ); GL11.glVertex3d(bb.minX, bb.maxY, bb.minZ); GL11.glVertex3d(bb.maxX, bb.maxY, bb.minZ); GL11.glVertex3d(bb.maxX, bb.minY, bb.minZ);
        GL11.glVertex3d(bb.minX, bb.minY, bb.maxZ); GL11.glVertex3d(bb.maxX, bb.minY, bb.maxZ); GL11.glVertex3d(bb.maxX, bb.maxY, bb.maxZ); GL11.glVertex3d(bb.minX, bb.maxY, bb.maxZ);
        GL11.glVertex3d(bb.minX, bb.minY, bb.minZ); GL11.glVertex3d(bb.minX, bb.minY, bb.maxZ); GL11.glVertex3d(bb.minX, bb.maxY, bb.maxZ); GL11.glVertex3d(bb.minX, bb.maxY, bb.minZ);
        GL11.glVertex3d(bb.maxX, bb.minY, bb.minZ); GL11.glVertex3d(bb.maxX, bb.maxY, bb.minZ); GL11.glVertex3d(bb.maxX, bb.maxY, bb.maxZ); GL11.glVertex3d(bb.maxX, bb.minY, bb.maxZ);
        GL11.glEnd();
    }
}
