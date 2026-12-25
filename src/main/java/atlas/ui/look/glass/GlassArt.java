package atlas.ui.look.glass;

import atlas.ui.look.gfx.Art;
import atlas.ui.look.gfx.Col;
import atlas.ui.look.gfx.Noise;

import javax.imageio.ImageIO;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.LinearGradientPaint;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.InputStream;
import java.util.Random;

final class GlassArt {
    private static BufferedImage vista;
    private static String vistaOf = "";

    private GlassArt() {
    }

    static synchronized BufferedImage vista(boolean dark) {
        String name = dark ? "vista-night" : "vista-day";
        if (!name.equals(vistaOf)) {
            try (InputStream in = GlassArt.class.getResourceAsStream("/assets/atlas/look/" + name + ".jpg")) {
                vista = ImageIO.read(in);
            } catch (Throwable e) {
                vista = plain(dark);
            }
            vistaOf = name;
        }
        return vista;
    }

    private static BufferedImage plain(boolean dark) {
        BufferedImage i = new BufferedImage(600, 253, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = i.createGraphics();
        g.setPaint(new LinearGradientPaint(0, 0, 0, 253, new float[]{0, 0.62F, 0.63F, 1}, dark
                ? new Color[]{new Color(0x10152A), new Color(0x2C3A63), new Color(0x141C33), new Color(0x0A0E1B)}
                : new Color[]{new Color(0x5F9DEB), new Color(0xD8E8FA), new Color(0x5D86A8), new Color(0x2F5C7E)}));
        g.fillRect(0, 0, 600, 253);
        g.dispose();
        return i;
    }

    static void wallpaper(Art a, boolean dark) {
        a.g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        a.g.drawImage(vista(dark), 0, 0, (int) a.w, (int) a.h, null);
    }

    static void soft(Art a, boolean dark, int veil) {
        BufferedImage small = scaled(vista(dark), (int) a.w, (int) a.h);
        tune(small, 1.35F, 1.0F);
        blur(small, 3);
        a.g.drawImage(small, 0, 0, null);
        a.rect(0, 0, a.w, a.h, veil);
    }

    static BufferedImage scaled(BufferedImage from, int w, int h) {
        BufferedImage now = from;
        while (now.getWidth() > w * 2) {
            BufferedImage half = new BufferedImage(now.getWidth() / 2, now.getHeight() / 2, BufferedImage.TYPE_INT_ARGB);
            draw(half, now);
            now = half;
        }
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        draw(out, now);
        return out;
    }

    private static void draw(BufferedImage into, BufferedImage from) {
        Graphics2D g = into.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(from, 0, 0, into.getWidth(), into.getHeight(), null);
        g.dispose();
    }

    private static void tune(BufferedImage i, float sat, float bright) {
        int[] d = ((DataBufferInt) i.getRaster().getDataBuffer()).getData();
        for (int n = 0; n < d.length; n++) {
            int c = d[n];
            float r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255, l = 0.2126F * r + 0.7152F * g + 0.0722F * b;
            d[n] = c & 0xFF000000 | b8((l + (r - l) * sat) * bright) << 16 | b8((l + (g - l) * sat) * bright) << 8 | b8((l + (b - l) * sat) * bright);
        }
    }

    private static int b8(float v) {
        return v < 0.0F ? 0 : v > 255.0F ? 255 : (int) v;
    }

    static void blur(BufferedImage i, int r) {
        int w = i.getWidth(), h = i.getHeight();
        int[] a = ((DataBufferInt) i.getRaster().getDataBuffer()).getData(), b = new int[a.length];
        for (int n = 0; n < 3; n++) {
            pass(a, b, w, h, r);
            pass(b, a, h, w, r);
        }
    }

    private static void pass(int[] from, int[] to, int w, int h, int r) {
        int n = r * 2 + 1;
        for (int y = 0; y < h; y++) {
            int o = y * w, sa = 0, sr = 0, sg = 0, sb = 0;
            for (int x = -r; x <= r; x++) {
                int c = from[o + Math.max(0, Math.min(w - 1, x))], q = c >>> 24;
                sa += q;
                sr += (c >> 16 & 255) * q;
                sg += (c >> 8 & 255) * q;
                sb += (c & 255) * q;
            }
            for (int x = 0; x < w; x++) {
                to[x * h + y] = sa == 0 ? 0 : (sa / n) << 24 | (sr / sa) << 16 | (sg / sa) << 8 | sb / sa;
                int out = from[o + Math.max(0, x - r)], in = from[o + Math.min(w - 1, x + r + 1)], q = out >>> 24, p = in >>> 24;
                sa += p - q;
                sr += (in >> 16 & 255) * p - (out >> 16 & 255) * q;
                sg += (in >> 8 & 255) * p - (out >> 8 & 255) * q;
                sb += (in & 255) * p - (out & 255) * q;
            }
        }
    }

    static void word(Art a, String t, String face, float size, float track, float s, float pad, float cx, float cy, float sw, float sh, boolean dark) {
        int w = Math.round((a.w + pad * 2) * s), h = Math.round((a.h + pad * 2) * s);
        BufferedImage wall = vista(dark);
        AffineTransform fit = AffineTransform.getScaleInstance(s, s);
        Path2D letters = Art.outline(t, 0, 0, face, size, track);
        AffineTransform at = new AffineTransform(fit);
        at.translate(pad, pad + a.h / 2);
        java.awt.Shape shape = at.createTransformedShape(letters);

        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);

        BufferedImage shade = mask(shape, w, h, 0, 5 * s, 0x610A1230);
        blur(shade, Math.max(1, Math.round(5.0F * s)));
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(shade, 0, 0, null);

        BufferedImage body = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D b = body.createGraphics();
        b.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        b.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        b.setColor(Color.WHITE);
        b.fill(shape);
        b.setComposite(AlphaComposite.SrcIn);
        float k = Math.max(sw / wall.getWidth(), sh / wall.getHeight()), iw = wall.getWidth() * k, ih = wall.getHeight() * k, ox = (sw - iw) / 2, oy = (sh - ih) / 2, m = 1.12F;
        BufferedImage far = scaled(wall, Math.max(8, Math.round(iw / 5)), Math.max(8, Math.round(ih / 5)));
        tune(far, 1.5F, 1.25F);
        blur(far, 2);
        float x = pad + a.w / 2 - (cx - ox) * m, y = pad + a.h / 2 - (cy - oy) * m;
        b.drawImage(far, Math.round(x * s), Math.round(y * s), Math.round(iw * m * s), Math.round(ih * m * s), null);
        b.setComposite(AlphaComposite.SrcAtop);
        float top = (pad + a.h * 0.2F) * s, low = (pad + a.h * 0.82F) * s;
        b.setPaint(new LinearGradientPaint(0, top, 0, low, new float[]{0.0F, 0.5F, 1.0F},
                new Color[]{new Color(255, 255, 255, 158), new Color(255, 255, 255, 56), new Color(255, 255, 255, 112)}));
        b.fillRect(0, 0, w, h);
        inner(b, shape, w, h, s, 0.45F, 0.5F, 0.9F, 0xFFFFFFFF);
        inner(b, shape, w, h, s, 0.45F, -0.4F, -0.6F, 0xE6FFFFFF);
        inner(b, shape, w, h, s, 2.4F, 1.5F, 3.0F, 0x8CFFFFFF);
        inner(b, shape, w, h, s, 2.0F, -1.0F, -3.0F, 0x47102860);
        b.dispose();
        g.drawImage(body, 0, 0, null);
        g.dispose();
        AffineTransform now = a.g.getTransform();
        a.g.setTransform(new AffineTransform());
        a.g.drawImage(out, 0, 0, null);
        a.g.setTransform(now);
    }

    private static BufferedImage mask(java.awt.Shape shape, int w, int h, float dx, float dy, int c) {
        BufferedImage i = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = i.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.translate(dx, dy);
        g.setColor(new Color(c, true));
        g.fill(shape);
        g.dispose();
        return i;
    }

    private static void inner(Graphics2D into, java.awt.Shape shape, int w, int h, float s, float soft, float dx, float dy, int c) {
        BufferedImage i = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = i.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(c, true));
        g.fillRect(0, 0, w, h);
        g.setComposite(AlphaComposite.DstOut);
        g.translate(dx * s, dy * s);
        g.setColor(Color.WHITE);
        g.fill(shape);
        g.dispose();
        blur(i, Math.max(1, Math.round(soft * s)));
        into.drawImage(i, 0, 0, null);
    }

    private static final String[][] SKIES = {{"#89C4FF", "#E4F3FF", "#5E9BD6", "#3F7F6E", "#255B45"}, {"#FFB27A", "#FFE2B8", "#D07A6A", "#8B4A62", "#4B2B4E"},
            {"#7FD6D0", "#E8FBF4", "#5AA9A6", "#2F7E7A", "#1C5358"}, {"#B7A4FF", "#F1E6FF", "#8D78D6", "#5D4AA8", "#352A6E"}, {"#FFD36E", "#FFF3CC", "#E3A94B", "#A9763A", "#5E4326"}};

    static void land(Art a, String seed) {
        Random r = new Random(Col.hash(seed));
        Noise n = new Noise(seed);
        String[] c = SKIES[r.nextInt(SKIES.length)];
        float w = a.w, h = a.h;
        a.grad(0, 0, w, h, Col.of(c[0]), Col.of(c[1]));
        a.circ(w * (0.2F + r.nextFloat() * 0.6F), h * (0.24F + r.nextFloat() * 0.14F), h * 0.09F, 0xD9FFFFFF);
        for (int l = 0; l < 3; l++) {
            Path2D.Float p = new Path2D.Float();
            p.moveTo(0, h);
            int st = 6 + l * 2;
            for (int x = 0; x <= w + st; x += st) {
                float y = h * (0.42F + l * 0.17F) - (n.at(x / (60.0F - l * 8) + l * 9, l * 3.3F, 3) - 0.3F) * h * (0.5F - l * 0.1F);
                float q = Math.round(y / st) * st;
                p.lineTo(x, q);
                p.lineTo(x + st, q);
            }
            p.lineTo(w + 20, h);
            p.closePath();
            a.fill(p, Col.of(c[2 + l]));
        }
    }
}
