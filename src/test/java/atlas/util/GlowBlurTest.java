package atlas.util;

import org.junit.Test;

import java.awt.image.BufferedImage;
import java.util.Random;

import static org.junit.Assert.assertEquals;

public class GlowBlurTest {

    /** The blur as GlowUtils had it, pixel by pixel through getRGB/setRGB, kept to compare against. */
    private static BufferedImage oldBlur(BufferedImage image, int radius) {
        int width = image.getWidth();
        int height = image.getHeight();
        float[] kernel = GlowBlur.createKernel(radius);
        int r = radius;
        BufferedImage temp = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        BufferedImage output = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                float a = 0, red = 0, green = 0, blue = 0;
                for (int k = -r; k <= r; k++) {
                    int px = Math.max(0, Math.min(width - 1, x + k));
                    int rgb = image.getRGB(px, y);
                    float weight = kernel[k + r];
                    a += ((rgb >> 24) & 255) * weight;
                    red += ((rgb >> 16) & 255) * weight;
                    green += ((rgb >> 8) & 255) * weight;
                    blue += (rgb & 255) * weight;
                }
                temp.setRGB(x, y, ((int) a << 24) | ((int) red << 16) | ((int) green << 8) | (int) blue);
            }
        }
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                float a = 0, red = 0, green = 0, blue = 0;
                for (int k = -r; k <= r; k++) {
                    int py = Math.max(0, Math.min(height - 1, y + k));
                    int rgb = temp.getRGB(x, py);
                    float weight = kernel[k + r];
                    a += ((rgb >> 24) & 255) * weight;
                    red += ((rgb >> 16) & 255) * weight;
                    green += ((rgb >> 8) & 255) * weight;
                    blue += (rgb & 255) * weight;
                }
                output.setRGB(x, y, ((int) a << 24) | ((int) red << 16) | ((int) green << 8) | (int) blue);
            }
        }
        return output;
    }

    private static void assertSame(BufferedImage expected, BufferedImage actual) {
        assertEquals(expected.getWidth(), actual.getWidth());
        assertEquals(expected.getHeight(), actual.getHeight());
        assertEquals(expected.getType(), actual.getType());
        for (int y = 0; y < expected.getHeight(); y++) {
            for (int x = 0; x < expected.getWidth(); x++) {
                assertEquals("pixel " + x + "," + y, expected.getRGB(x, y), actual.getRGB(x, y));
            }
        }
    }

    @Test
    public void everyPixelMatchesTheOldBlur() {
        Random random = new Random(42);
        int[] types = {BufferedImage.TYPE_INT_ARGB, BufferedImage.TYPE_INT_RGB, BufferedImage.TYPE_4BYTE_ABGR};
        int[][] sizes = {{1, 1}, {3, 7}, {40, 24}, {97, 33}};
        int[] radii = {0, 1, 2, 3, 6, 12};
        for (int type : types) {
            for (int[] size : sizes) {
                BufferedImage image = new BufferedImage(size[0], size[1], type);
                for (int y = 0; y < size[1]; y++) {
                    for (int x = 0; x < size[0]; x++) {
                        image.setRGB(x, y, random.nextInt());
                    }
                }
                for (int radius : radii) {
                    assertSame(oldBlur(image, radius), GlowBlur.blur(image, radius));
                }
            }
        }
    }

    @Test
    public void glowShapeLikeDrawGlowMakesMatchesTheOldBlur() {
        int radius = 8;
        BufferedImage image = new BufferedImage(120 + radius * 4, 30 + radius * 4, BufferedImage.TYPE_INT_ARGB);
        for (int y = radius * 2; y < 30 + radius * 2; y++) {
            for (int x = radius * 2; x < 120 + radius * 2; x++) {
                image.setRGB(x, y, 0xC85AA0FF);
            }
        }
        assertSame(oldBlur(image, radius), GlowBlur.blur(image, radius));
    }
}
