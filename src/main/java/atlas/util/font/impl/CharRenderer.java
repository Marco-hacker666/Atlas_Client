package atlas.util.font.impl;

import net.minecraft.client.renderer.texture.DynamicTexture;
import org.jetbrains.annotations.NotNull;
import org.lwjgl.opengl.GL11;

import java.awt.*;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;

public class CharRenderer {
    final float imgSize;
    final CharData[] charData = new CharData[256];
    final int charOffset = 0;
    Font font;
    boolean antiAlias, fractionalMetrics;
    int fontHeight = -1;
    GlyphSheet tex;
    private int ascent;
    private atlas.font.SharpGlyphs sharp;

    private BufferedImage pending;
    private boolean measured;

    public static final class GlyphSheet {
        private int id = -1;

        GlyphSheet(BufferedImage image) {
            this.id = net.minecraft.client.renderer.texture.TextureUtil.glGenTextures();
            net.minecraft.client.renderer.texture.TextureUtil.uploadTextureImageAllocate(this.id, image, false, false);
        }

        public int getGlTextureId() {
            return this.id;
        }

        public void deleteGlTexture() {
            if (this.id != -1) {
                net.minecraft.client.renderer.texture.TextureUtil.deleteTexture(this.id);
                this.id = -1;
            }
        }
    }

    public CharRenderer(Font font, boolean antiAlias, boolean fractionalMetrics) {
        this.font = font;
        this.antiAlias = antiAlias;
        this.fractionalMetrics = fractionalMetrics;
        this.imgSize = imageSize(font.getSize());
    }

    /** Room for all the letters that can be typed, however large the interface scale makes them. */
    static int imageSize(int fontSize) {
        return fontSize >= 180 ? 4096 : fontSize >= 88 ? 2048 : fontSize >= 48 ? 1024 : 512;
    }

    /** Letters made larger for text that covers {@code needed} times its own pixels, or null to draw the usual ones. */
    protected final atlas.font.SharpGlyphs.Sheet sharp(float needed) {
        if (needed <= 1.02F) {
            return null;
        }
        if (this.sharp == null) {
            this.ensureMetrics();
            int[] widths = new int[this.charData.length];
            int[] heights = new int[this.charData.length];
            for (int i = 0; i < widths.length; i++) {
                widths[i] = this.charData[i].width;
                heights[i] = this.charData[i].height;
            }
            this.sharp = new atlas.font.SharpGlyphs(this.font, this.antiAlias, widths, heights, this.ascent);
        }
        return this.sharp.at(needed);
    }

    private void dropSharp() {
        if (this.sharp != null) {
            this.sharp.free();
            this.sharp = null;
        }
    }

    protected final synchronized void ensureMetrics() {
        if (!this.measured) {
            this.pending = this.generateFontImage(this.font, this.antiAlias, this.fractionalMetrics, this.charData);
            this.measured = true;
        }
    }

    protected final synchronized void ensureTexture() {
        this.ensureMetrics();
        if (this.tex == null && this.pending != null) {
            this.tex = new GlyphSheet(this.pending);
            this.pending = null;
        }
    }

    private synchronized void rebuild() {
        this.dropSharp();
        boolean uploaded = this.tex != null;
        if (this.tex != null) {
            this.tex.deleteGlTexture();
            this.tex = null;
        }
        this.measured = false;
        this.pending = null;
        if (uploaded) {
            this.ensureTexture();
        }
    }

    public synchronized void destroy() {
        this.dropSharp();
        if (this.tex != null) {
            this.tex.deleteGlTexture();
            this.tex = null;
        }
        this.pending = null;
        this.measured = false;
    }

    protected DynamicTexture setupTexture(Font font, boolean antiAlias, boolean fractionalMetrics, CharData[] chars) {
        BufferedImage img = this.generateFontImage(font, antiAlias, fractionalMetrics, chars);
        return new DynamicTexture(img);
    }

    protected BufferedImage generateFontImage(Font font, boolean antiAlias, boolean fractionalMetrics, CharData @NotNull [] chars) {
        int imgSize = (int) this.imgSize;
        BufferedImage bufferedImage = new BufferedImage(imgSize, imgSize, 2);
        Graphics2D graphics = (Graphics2D) bufferedImage.getGraphics();
        graphics.setFont(font);
        graphics.setColor(new Color(255, 255, 255, 0));
        graphics.fillRect(0, 0, imgSize, imgSize);
        graphics.setColor(Color.WHITE);
        graphics.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, fractionalMetrics ? RenderingHints.VALUE_FRACTIONALMETRICS_ON : RenderingHints.VALUE_FRACTIONALMETRICS_OFF);
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, antiAlias ? RenderingHints.VALUE_TEXT_ANTIALIAS_ON : RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, antiAlias ? RenderingHints.VALUE_ANTIALIAS_ON : RenderingHints.VALUE_ANTIALIAS_OFF);

        FontMetrics fontMetrics = graphics.getFontMetrics();
        this.ascent = fontMetrics.getAscent();
        int charHeight = 0;
        int positionX = 0;
        int positionY = 1;
        int index = 0;

        while (index < chars.length) {
            char c = (char) index;
            CharData charData = new CharData();
            Rectangle2D dimensions = fontMetrics.getStringBounds(String.valueOf(c), graphics);
            charData.width = dimensions.getBounds().width + 8;
            charData.height = dimensions.getBounds().height;

            if (positionX + charData.width >= imgSize) {
                positionX = 0;
                positionY += charHeight;
                charHeight = 0;
            }

            if (charData.height > charHeight) {
                charHeight = charData.height;
            }

            charData.storedX = positionX;
            charData.storedY = positionY;

            if (charData.height > this.fontHeight) {
                this.fontHeight = charData.height;
            }

            chars[index] = charData;
            graphics.drawString(String.valueOf(c), positionX + 2, positionY + fontMetrics.getAscent());
            positionX += charData.width;
            ++index;
        }

        return bufferedImage;
    }

    public void drawChar(CharData[] chars, char c, double x, double y) throws ArrayIndexOutOfBoundsException {
        try {
            this.drawQuad(x, y, chars[c].width, chars[c].height, chars[c].storedX, chars[c].storedY, chars[c].width, chars[c].height);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    protected void drawQuad(double x2, double y2, double width, double height, double srcX, double srcY, double srcWidth, double srcHeight) {
        float renderSRCX = (float) (srcX / this.imgSize);
        float renderSRCY = (float) (srcY / this.imgSize);
        float renderSRCWidth = (float) (srcWidth / this.imgSize);
        float renderSRCHeight = (float) (srcHeight / this.imgSize);

        GL11.glTexCoord2f(renderSRCX + renderSRCWidth, renderSRCY);
        GL11.glVertex2d(x2 + width, y2);
        GL11.glTexCoord2f(renderSRCX, renderSRCY);
        GL11.glVertex2d(x2, y2);
        GL11.glTexCoord2f(renderSRCX, renderSRCY + renderSRCHeight);
        GL11.glVertex2d(x2, y2 + height);
        GL11.glTexCoord2f(renderSRCX, renderSRCY + renderSRCHeight);
        GL11.glVertex2d(x2, y2 + height);
        GL11.glTexCoord2f(renderSRCX + renderSRCWidth, renderSRCY + renderSRCHeight);
        GL11.glVertex2d(x2 + width, y2 + height);
        GL11.glTexCoord2f(renderSRCX + renderSRCWidth, renderSRCY);
        GL11.glVertex2d(x2 + width, y2);
    }

    public void setAntiAlias(boolean antiAlias) {
        if (this.antiAlias != antiAlias) {
            this.antiAlias = antiAlias;
            this.rebuild();
        }
    }

    public void setFractionalMetrics(boolean fractionalMetrics) {
        if (this.fractionalMetrics != fractionalMetrics) {
            this.fractionalMetrics = fractionalMetrics;
            this.rebuild();
        }
    }

    public void setFont(Font font) {
        this.font = font;
        this.rebuild();
    }

    public static class CharData {
        public int width, height, storedX, storedY;

        protected CharData() {
        }
    }
}
