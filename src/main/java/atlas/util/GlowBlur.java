package atlas.util;

import java.awt.image.BufferedImage;

/**
 * The two-pass Gaussian blur behind GlowUtils. It reads and writes whole int arrays instead of calling
 * getRGB/setRGB once per kernel tap, with the same kernel, the same sums in the same order and the same
 * rounding, so every pixel comes out exactly as before.
 */
final class GlowBlur {
    private GlowBlur() {
    }

    static float[] createKernel(int radius) {
        int r = Math.max(radius, 2);
        int size = r * 2 + 1;
        float[] kernel = new float[size];

        float sigma = r / 2f;
        float sigma22 = 2f * sigma * sigma;

        float total = 0f;

        for (int i = -r; i <= r; i++) {
            float distance = i * i;
            float value = (float) Math.exp(-distance / sigma22);

            kernel[i + r] = value;
            total += value;
        }

        for (int i = 0; i < kernel.length; i++) {
            kernel[i] /= total;
        }

        return kernel;
    }

    static BufferedImage blur(BufferedImage image, int radius) {
        int width = image.getWidth();
        int height = image.getHeight();

        float[] kernel = createKernel(radius);
        int r = radius;

        int[] source = image.getRGB(0, 0, width, height, null, 0, width);
        int[] temp = new int[width * height];
        int[] result = new int[width * height];

        for (int y = 0; y < height; y++) {
            int row = y * width;
            for (int x = 0; x < width; x++) {
                float a = 0, red = 0, green = 0, blue = 0;

                for (int k = -r; k <= r; k++) {
                    int px = Math.max(0, Math.min(width - 1, x + k));
                    int rgb = source[row + px];
                    float weight = kernel[k + r];

                    a += ((rgb >> 24) & 255) * weight;
                    red += ((rgb >> 16) & 255) * weight;
                    green += ((rgb >> 8) & 255) * weight;
                    blue += (rgb & 255) * weight;
                }

                temp[row + x] = ((int) a << 24) | ((int) red << 16) | ((int) green << 8) | (int) blue;
            }
        }

        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                float a = 0, red = 0, green = 0, blue = 0;

                for (int k = -r; k <= r; k++) {
                    int py = Math.max(0, Math.min(height - 1, y + k));
                    int rgb = temp[py * width + x];
                    float weight = kernel[k + r];

                    a += ((rgb >> 24) & 255) * weight;
                    red += ((rgb >> 16) & 255) * weight;
                    green += ((rgb >> 8) & 255) * weight;
                    blue += (rgb & 255) * weight;
                }

                result[y * width + x] = ((int) a << 24) | ((int) red << 16) | ((int) green << 8) | (int) blue;
            }
        }

        BufferedImage output = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        output.setRGB(0, 0, width, height, result, 0, width);
        return output;
    }
}
