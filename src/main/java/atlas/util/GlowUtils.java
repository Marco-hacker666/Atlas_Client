package atlas.util;

import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.util.LinkedHashMap;
import java.util.Map;

public class GlowUtils {
    private static final int MAX_CACHE = 40;

    private static final Map<String, Integer> cache = new LinkedHashMap<String, Integer>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Integer> eldest) {
            if (size() > MAX_CACHE) {
                GL11.glDeleteTextures(eldest.getValue());
                return true;
            }
            return false;
        }
    };

    private static BufferedImage blur(BufferedImage image, int radius) {
        return GlowBlur.blur(image, radius);
    }

    public static void drawGlow(float x, float y, float w, float h, int radius, Color color) {
        String key = w + "_" + h + "_" + radius + "_" + color.getRGB();

        Integer texture = cache.get(key);

        if (texture == null) {
            int imgW = (int) w + radius * 2;
            int imgH = (int) h + radius * 2;

            BufferedImage image = new BufferedImage(imgW, imgH, BufferedImage.TYPE_INT_ARGB);

            Graphics2D g = image.createGraphics();
            g.setColor(color);
            g.fillRoundRect(radius, radius, (int) w, (int) h, radius, radius);
            g.dispose();

            BufferedImage blurred = blur(image, radius);

            texture = GL11.glGenTextures();
            cache.put(key, texture);

            GlStateManager.bindTexture(texture);

            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_CLAMP);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_CLAMP);

            int[] pixels = new int[blurred.getWidth() * blurred.getHeight()];
            blurred.getRGB(0, 0, blurred.getWidth(), blurred.getHeight(), pixels, 0, blurred.getWidth());

            ByteBuffer buffer = BufferUtils.createByteBuffer(pixels.length * 4);

            for (int pixel : pixels) {
                buffer.put((byte)((pixel >> 16) & 255));
                buffer.put((byte)((pixel >> 8) & 255));
                buffer.put((byte)(pixel & 255));
                buffer.put((byte)((pixel >> 24) & 255));
            }

            buffer.flip();

            GL11.glTexImage2D(
                    GL11.GL_TEXTURE_2D,
                    0,
                    GL11.GL_RGBA,
                    blurred.getWidth(),
                    blurred.getHeight(),
                    0,
                    GL11.GL_RGBA,
                    GL11.GL_UNSIGNED_BYTE,
                    buffer
            );
        }

        GlStateManager.enableBlend();
        GlStateManager.disableAlpha();
        GlStateManager.enableTexture2D();

        GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GlStateManager.color(1f, 1f, 1f, 1f);

        GlStateManager.bindTexture(texture);

        GL11.glBegin(GL11.GL_QUADS);

        GL11.glTexCoord2f(0,0);
        GL11.glVertex2f(x - radius, y - radius);

        GL11.glTexCoord2f(1,0);
        GL11.glVertex2f(x + w + radius, y - radius);

        GL11.glTexCoord2f(1,1);
        GL11.glVertex2f(x + w + radius, y + h + radius);

        GL11.glTexCoord2f(0,1);
        GL11.glVertex2f(x - radius, y + h + radius);

        GL11.glEnd();

        GlStateManager.bindTexture(0);

        GlStateManager.enableAlpha();
        GlStateManager.disableBlend();
        GlStateManager.color(1f,1f,1f,1f);
    }
}
