package atlas.ui.look.gfx;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.GradientPaint;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;

public final class Art {
    public final Graphics2D g;
    public final float w, h;

    Art(Graphics2D g, float w, float h) {
        this.g = g;
        this.w = w;
        this.h = h;
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    }

    private static Color c(int argb) {
        return new Color(argb, true);
    }

    public void fill(Shape s, int c) {
        this.g.setColor(c(c));
        this.g.fill(s);
    }

    public void stroke(Shape s, int c, float t) {
        this.g.setColor(c(c));
        this.g.setStroke(new BasicStroke(t, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        this.g.draw(s);
    }

    public void rect(float x, float y, float w, float h, int c) {
        this.fill(new Rectangle2D.Float(x, y, w, h), c);
    }

    public void rr(float x, float y, float w, float h, float r, int c) {
        this.fill(new RoundRectangle2D.Float(x, y, w, h, r * 2.0F, r * 2.0F), c);
    }

    public void rrs(float x, float y, float w, float h, float r, int c, float t) {
        this.stroke(new RoundRectangle2D.Float(x + t / 2, y + t / 2, w - t, h - t, r * 2.0F - t, r * 2.0F - t), c, t);
    }

    public void grad(float x, float y, float w, float h, int a, int b) {
        this.g.setPaint(new GradientPaint(0, y, c(a), 0, y + h, c(b)));
        this.g.fill(new Rectangle2D.Float(x, y, w, h));
    }

    public void line(float x, float y, float x2, float y2, int c, float t) {
        this.g.setColor(c(c));
        this.g.setStroke(new BasicStroke(t, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
        this.g.draw(new Line2D.Float(x, y, x2, y2));
    }

    public void circ(float x, float y, float r, int c) {
        this.fill(new Ellipse2D.Float(x - r, y - r, r * 2, r * 2), c);
    }

    public void ring(float x, float y, float r, int c, float t) {
        this.stroke(new Ellipse2D.Float(x - r, y - r, r * 2, r * 2), c, t);
    }

    public void poly(int c, float... p) {
        this.fill(path(p), c);
    }

    public static Path2D.Float path(float... p) {
        Path2D.Float s = new Path2D.Float();
        s.moveTo(p[0], p[1]);
        for (int i = 2; i < p.length; i += 2) {
            s.lineTo(p[i], p[i + 1]);
        }
        s.closePath();
        return s;
    }

    public float text(String t, float x, float y, String file, float size, int c, float align, float track) {
        Fonts.Face face = Fonts.face(file);
        float w = Fonts.width(face, t, size, track), px = x - w * align, k = size / 100.0F;
        this.g.setColor(c(c));
        for (int i = 0; i < t.length(); i++) {
            char ch = t.charAt(i);
            java.awt.geom.AffineTransform at = java.awt.geom.AffineTransform.getTranslateInstance(px, y + size * 0.35F);
            at.scale(k, k);
            this.g.fill(at.createTransformedShape(face.fontFor(ch).createGlyphVector(Fonts.FRC, new char[]{ch}).getOutline()));
            px += (face.advance(ch) + track) * size;
        }
        return w;
    }

    public static Path2D outline(String t, float x, float y, String file, float size, float track) {
        Fonts.Face face = Fonts.face(file);
        Path2D.Float out = new Path2D.Float(Path2D.WIND_NON_ZERO);
        for (int i = 0; i < t.length(); i++) {
            char ch = t.charAt(i);
            java.awt.geom.AffineTransform at = java.awt.geom.AffineTransform.getTranslateInstance(x, y);
            at.scale(size / 100.0F, size / 100.0F);
            out.append(at.createTransformedShape(face.fontFor(ch).createGlyphVector(Fonts.FRC, new char[]{ch}).getOutline()), false);
            x += (face.advance(ch) + track) * size;
        }
        return out;
    }
}
