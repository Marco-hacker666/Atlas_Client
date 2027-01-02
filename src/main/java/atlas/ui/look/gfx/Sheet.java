package atlas.ui.look.gfx;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.font.GlyphVector;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class Sheet {
    static final int SIZE = 2048;

    static final float WHITE = 3.0F / SIZE;

    static final class Region {
        float u0, v0, u1, v1;
        int w, h;

        float dx, dy;
        int epoch;
        boolean empty;
        Sheet of;
        int px;
    }

    private static final class Raster {
        int w, h;
        float dx, dy;
        int[] pixels;
    }

    static final class Letters {
        final Fonts.Face face;
        final float px;
        final float halo;
        final Region[] latin = new Region[0x250];
        final Map<Character, Region> rest = new HashMap<Character, Region>();
        final ConcurrentHashMap<Character, Raster> ready = new ConcurrentHashMap<Character, Raster>();
        final Font font;
        private Font system;

        Letters(Fonts.Face face, float px, float halo) {
            this.face = face;
            this.px = px;
            this.halo = halo;
            this.font = face.font.deriveFont(px);
        }

        private Font fontFor(char c) {
            if (this.face.font.canDisplay(c)) {
                return this.font;
            }
            if (this.system == null) {
                this.system = this.face.fontFor(c).deriveFont(this.px);
            }
            return this.system;
        }

        private Raster draw(char c) {
            GlyphVector v = this.fontFor(c).createGlyphVector(Fonts.FRC, new char[]{c});
            Shape shape = v.getOutline();
            if (this.halo > 0.0F) {
                Path2D.Float both = new Path2D.Float(Path2D.WIND_NON_ZERO);
                both.append(new BasicStroke(this.halo * 2.0F, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND).createStrokedShape(shape), false);
                both.append(shape, false);
                shape = both;
            }
            return raster(shape, null, 0.0F, 0.0F);
        }
    }

    final boolean raw;
    private int texture;
    private int x = 8, y = 1, rowHeight = 6;
    int epoch = 1;
    private ByteBuffer upload = BufferUtils.createByteBuffer(256 * 256 * 4);
    private final Map<String, Region> icons = new HashMap<String, Region>();
    private final ConcurrentHashMap<String, Letters> letters = new ConcurrentHashMap<String, Letters>();
    private final Letters[] recent = new Letters[64];

    Runnable beforeReset;

    Sheet(boolean raw) {
        this.raw = raw;
    }

    int texture() {
        if (this.texture == 0) {
            this.texture = GL11.glGenTextures();
            Gl.bind(this.raw, this.texture);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
            Gl.unpackPlain();
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, SIZE, SIZE, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
            this.white();
        }
        return this.texture;
    }

    private void white() {
        this.upload.clear();
        for (int i = 0; i < 6 * 6 * 4; i++) {
            this.upload.put((byte) 255);
        }
        this.upload.flip();
        Gl.unpackPlain();
        GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 6, 6, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, this.upload);
    }

    Letters letters(Fonts.Face face, float px, float halo) {
        float q = Math.max(4.0F, Math.round(px * 4.0F) / 4.0F);
        int at = (face.number * 13 + (int) (q * 4.0F) + (int) (halo * 4.0F) * 29) & this.recent.length - 1;
        Letters seen = this.recent[at];
        if (seen != null && seen.face == face && seen.px == q && seen.halo == halo) {
            return seen;
        }
        String key = face.file + '@' + q + '@' + halo;
        Letters l = this.letters.get(key);
        if (l == null) {
            Letters made = new Letters(face, q, halo);
            l = this.letters.putIfAbsent(key, made);
            if (l == null) {
                l = made;
            }
        }
        this.recent[at] = l;
        return l;
    }

    public java.util.List<String> used() {
        java.util.List<String> out = new java.util.ArrayList<String>();
        for (Letters l : this.letters.values()) {
            if (l.halo == 0.0F && l.px <= 60.0F) {
                out.add(l.face.file + ' ' + l.px);
            }
        }
        return out;
    }

    public void prepare(String file, float px) {
        Letters l = this.letters(Fonts.face(file), px, 0.0F);
        for (char c = '!'; c <= '~'; c++) {
            if (l.latin[c] == null && !l.ready.containsKey(c)) {
                l.ready.put(c, l.draw(c));
            }
        }
    }

    Region letter(Letters l, char c) {
        Region r = c < l.latin.length ? l.latin[c] : l.rest.get(c);
        if (r != null && r.epoch == this.epoch) {
            return r;
        }
        Raster raster = l.ready.remove(c);
        if (raster == null) {
            raster = l.draw(c);
        }
        r = this.put(raster);
        if (c < l.latin.length) {
            l.latin[c] = r;
        } else {
            l.rest.put(c, r);
        }
        return r;
    }

    Region icon(Icons set, Icons.Icon icon, int part, int px) {
        if (icon == null || icon.parts[part] == null) {
            return null;
        }
        Region seen = icon.recent[part][px & 7];
        if (seen != null && seen.of == this && seen.px == px && seen.epoch == this.epoch) {
            return seen;
        }
        String key = icon.id + part + '@' + px + (part == 0 ? set.stroke : set.accentStroke);
        Region r = this.icons.get(key);
        if (r == null || r.epoch != this.epoch) {
            float k = px / 24.0F;
            BasicStroke stroke = part == 0 || part == 3 ? new BasicStroke((part == 0 ? set.stroke : set.accentStroke), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND) : null;
            Shape shape = stroke == null ? icon.parts[part] : stroke.createStrokedShape(icon.parts[part]);
            this.icons.put(key, r = this.put(raster(shape, AffineTransform.getScaleInstance(k, k), -px / 2.0F, -px / 2.0F)));
        }
        r.of = this;
        r.px = px;
        icon.recent[part][px & 7] = r;
        return r;
    }

    private static Raster raster(Shape shape, AffineTransform at, float dx, float dy) {
        if (at != null) {
            shape = at.createTransformedShape(shape);
        }
        Raster out = new Raster();
        Rectangle2D b = shape.getBounds2D();
        if (b.getWidth() <= 0.0 && b.getHeight() <= 0.0) {
            return out;
        }
        int left = (int) Math.floor(b.getMinX()) - 1, top = (int) Math.floor(b.getMinY()) - 1;
        out.w = Math.min(SIZE / 2, (int) Math.ceil(b.getMaxX()) + 1 - left);
        out.h = Math.min(SIZE / 2, (int) Math.ceil(b.getMaxY()) + 1 - top);
        out.dx = left + dx;
        out.dy = top + dy;
        BufferedImage image = new BufferedImage(out.w, out.h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.translate(-left, -top);
        g.setColor(Color.WHITE);
        g.fill(shape);
        g.dispose();
        out.pixels = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
        return out;
    }

    private Region put(Raster q) {
        Region r = new Region();
        r.epoch = this.epoch;
        if (q.pixels == null) {
            r.empty = true;
            return r;
        }
        if (this.x + q.w + 1 > SIZE) {
            this.x = 1;
            this.y += this.rowHeight + 1;
            this.rowHeight = 0;
        }
        if (this.y + q.h + 1 > SIZE) {
            this.startOver();
            r.epoch = this.epoch;
        }
        int need = q.w * q.h * 4;
        if (this.upload.capacity() < need) {
            this.upload = BufferUtils.createByteBuffer(need * 2);
        }
        this.upload.clear();
        for (int p : q.pixels) {
            this.upload.put((byte) 255).put((byte) 255).put((byte) 255).put((byte) (p >>> 24));
        }
        this.upload.flip();
        Gl.bind(this.raw, this.texture());
        Gl.unpackPlain();
        GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, this.x, this.y, q.w, q.h, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, this.upload);
        r.w = q.w;
        r.h = q.h;
        r.dx = q.dx;
        r.dy = q.dy;
        r.u0 = this.x / (float) SIZE;
        r.v0 = this.y / (float) SIZE;
        r.u1 = (this.x + q.w) / (float) SIZE;
        r.v1 = (this.y + q.h) / (float) SIZE;
        this.x += q.w + 1;
        this.rowHeight = Math.max(this.rowHeight, q.h);
        return r;
    }

    private void startOver() {
        if (this.beforeReset != null) {
            this.beforeReset.run();
        }
        this.epoch++;
        this.x = 8;
        this.y = 1;
        this.rowHeight = 6;
        this.icons.clear();

        if (this.letters.size() > 60) {
            this.letters.clear();
            java.util.Arrays.fill(this.recent, null);
        }
    }

    void delete() {
        if (this.texture != 0) {
            if (this.raw) {
                GL11.glDeleteTextures(this.texture);
            } else {
                net.minecraft.client.renderer.GlStateManager.deleteTexture(this.texture);
            }
            this.texture = 0;
        }
    }
}
