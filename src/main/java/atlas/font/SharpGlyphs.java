package atlas.font;

import net.minecraft.client.Minecraft;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;

/**
 * The letters of one font again, made larger, for text that is drawn larger than the font's own picture.
 *
 * <p>Only the picture changes. Widths, heights and positions stay those of the font's own cells, so nothing in the
 * interface moves. Larger pictures are made on a thread of their own; until one is ready the old one is drawn.
 */
public final class SharpGlyphs {
    /** The letters stand this far into their cell, as in the font's own picture. */
    private static final float INSET = 2.0F;
    private static final int KEPT = 3;
    private static final float LARGEST_LETTER = 192.0F;
    private static final int LARGEST_TEXTURE = 4096;

    private static final ExecutorService MAKER = Executors.newSingleThreadExecutor(new ThreadFactory() {
        @Override
        public Thread newThread(Runnable work) {
            Thread thread = new Thread(work, "Atlas letters");
            thread.setDaemon(true);
            thread.setPriority(Thread.MIN_PRIORITY + 1);
            return thread;
        }
    });

    private final Font font;
    private final boolean antiAlias;
    private final int[] widths;
    private final int[] heights;
    private final int ascent;
    private final List<Sheet> ready = new ArrayList<Sheet>(KEPT);
    private Future<Sheet> making;
    private float asked;
    /** The largest step that fits; lowered when one turns out not to. */
    private float limit;

    public SharpGlyphs(Font font, boolean antiAlias, int[] widths, int[] heights, int ascent) {
        this.font = font;
        this.antiAlias = antiAlias;
        this.widths = widths;
        this.heights = heights;
        this.ascent = ascent;
        this.limit = LARGEST_LETTER / Math.max(1.0F, font.getSize2D());
    }

    /**
     * The picture for letters that cover {@code needed} times the pixels of the font's own picture, or null when that
     * one should be drawn.
     */
    public Sheet at(float needed) {
        float step = TextDensity.step(needed, this.limit);
        if (step <= 1.0F || !Minecraft.getMinecraft().isCallingFromMinecraftThread()) {
            return null;
        }
        this.collect();
        Sheet best = null;
        for (int i = 0; i < this.ready.size(); i++) {
            Sheet sheet = this.ready.get(i);
            if (sheet.scale >= step && sheet.scale <= step * 1.6F && (best == null || sheet.scale < best.scale)) {
                best = sheet;
            }
        }
        if (best == null) {
            if (this.making == null) {
                this.start(step);
            }
            // Until it is there, the nearest one there is.
            for (int i = 0; i < this.ready.size(); i++) {
                Sheet sheet = this.ready.get(i);
                if (best == null || Math.abs(sheet.scale - step) < Math.abs(best.scale - step)) {
                    best = sheet;
                }
            }
        }
        if (best != null && this.ready.get(this.ready.size() - 1) != best) {
            this.ready.remove(best);
            this.ready.add(best);
        }
        return best;
    }

    private void start(final float step) {
        this.asked = step;
        this.making = MAKER.submit(new java.util.concurrent.Callable<Sheet>() {
            @Override
            public Sheet call() {
                return make(font, antiAlias, widths, heights, ascent, step);
            }
        });
    }

    private void collect() {
        if (this.making == null || !this.making.isDone()) {
            return;
        }
        Sheet made = null;
        try {
            made = this.making.get();
        } catch (Exception e) {
            atlas.util.Swallowed.note("SharpGlyphs.make", e);
        }
        this.making = null;
        if (made == null) {
            this.limit = this.asked - 0.01F;
            return;
        }
        made.upload();
        if (this.ready.size() >= KEPT) {
            this.ready.remove(0).free();
        }
        this.ready.add(made);
    }

    /** Gives the textures back. On the thread that draws. */
    public void free() {
        if (this.making != null) {
            this.making.cancel(false);
            this.making = null;
        }
        for (Sheet sheet : this.ready) {
            sheet.free();
        }
        this.ready.clear();
    }

    /** Null when the letters don't fit a texture at this size. */
    static Sheet make(Font font, boolean antiAlias, int[] widths, int[] heights, int ascent, float scale) {
        int count = widths.length;
        int[] xs = new int[count];
        int[] ys = new int[count];
        int[] ws = new int[count];
        int[] hs = new int[count];
        long area = 0L;
        for (int i = 0; i < count; i++) {
            ws[i] = (int) Math.ceil(widths[i] * scale);
            hs[i] = (int) Math.ceil(heights[i] * scale);
            area += (long) (ws[i] + 1) * (hs[i] + 1);
        }
        int width = 256;
        while (width < LARGEST_TEXTURE && (long) width * width < area) {
            width <<= 1;
        }
        int bottom = place(ws, hs, xs, ys, width);
        if (bottom > LARGEST_TEXTURE) {
            return null;
        }
        int height = 64;
        while (height < bottom) {
            height <<= 1;
        }

        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setFont(font.deriveFont(font.getSize2D() * scale));
        g.setColor(Color.WHITE);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, antiAlias
                ? RenderingHints.VALUE_TEXT_ANTIALIAS_ON : RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        for (int i = 0; i < count; i++) {
            g.setClip(xs[i], ys[i], ws[i], hs[i]);
            g.drawString(String.valueOf((char) i), xs[i] + INSET * scale, ys[i] + ascent * scale);
        }
        g.dispose();

        int[] pixels = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
        IntBuffer data = BufferUtils.createIntBuffer(pixels.length);
        for (int i = 0; i < pixels.length; i++) {
            // White all over: with black behind the letters the smoothing would draw a dark rim around them.
            pixels[i] |= 0x00FFFFFF;
        }
        data.put(pixels);
        data.flip();
        return new Sheet(scale, width, height, xs, ys, ws, hs, data);
    }

    private static int place(int[] ws, int[] hs, int[] xs, int[] ys, int width) {
        int x = 0;
        int y = 0;
        int row = 0;
        for (int i = 0; i < ws.length; i++) {
            if (x > 0 && x + ws[i] > width) {
                x = 0;
                y += row + 1;
                row = 0;
            }
            xs[i] = x;
            ys[i] = y;
            x += ws[i] + 1;
            row = Math.max(row, hs[i]);
        }
        return y + row;
    }

    public static final class Sheet {
        final float scale;
        final int width;
        final int height;
        final int[] xs;
        final int[] ys;
        final int[] ws;
        final int[] hs;
        IntBuffer data;
        private int id = -1;

        Sheet(float scale, int width, int height, int[] xs, int[] ys, int[] ws, int[] hs, IntBuffer data) {
            this.scale = scale;
            this.width = width;
            this.height = height;
            this.xs = xs;
            this.ys = ys;
            this.ws = ws;
            this.hs = hs;
            this.data = data;
        }

        public int texture() {
            return this.id;
        }

        private void upload() {
            this.id = net.minecraft.client.renderer.texture.TextureUtil.glGenTextures();
            net.minecraft.client.renderer.GlStateManager.bindTexture(this.id);
            GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0);
            GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0);
            GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0);
            GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 4);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, this.width, this.height, 0, GL12.GL_BGRA,
                    GL12.GL_UNSIGNED_INT_8_8_8_8_REV, this.data);
            this.data = null;
        }

        void free() {
            if (this.id != -1) {
                net.minecraft.client.renderer.texture.TextureUtil.deleteTexture(this.id);
                this.id = -1;
            }
        }

        /** Two triangles for one letter, with its cell at x and y in the font's own pixels. Inside glBegin. */
        public void letter(int c, double x, double y) {
            double right = x + this.ws[c] / this.scale;
            double bottom = y + this.hs[c] / this.scale;
            float u1 = this.xs[c] / (float) this.width;
            float v1 = this.ys[c] / (float) this.height;
            float u2 = (this.xs[c] + this.ws[c]) / (float) this.width;
            float v2 = (this.ys[c] + this.hs[c]) / (float) this.height;
            GL11.glTexCoord2f(u2, v1);
            GL11.glVertex2d(right, y);
            GL11.glTexCoord2f(u1, v1);
            GL11.glVertex2d(x, y);
            GL11.glTexCoord2f(u1, v2);
            GL11.glVertex2d(x, bottom);
            GL11.glTexCoord2f(u1, v2);
            GL11.glVertex2d(x, bottom);
            GL11.glTexCoord2f(u2, v2);
            GL11.glVertex2d(right, bottom);
            GL11.glTexCoord2f(u2, v1);
            GL11.glVertex2d(right, y);
        }
    }
}
