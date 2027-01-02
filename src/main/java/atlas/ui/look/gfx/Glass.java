package atlas.ui.look.gfx;

import atlas.ui.impl.clickgui.atlas.LiquidSource;
import atlas.util.render.FramebufferCompat;
import atlas.util.render.MobileSafe;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.shader.Framebuffer;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

public final class Glass {
    public static final class Kind {
        public final float bezel, refract, dispersion;

        public final float soft, clear;
        public final float saturation, brightness, specular, shade;
        public final int tint;

        public final boolean sharp;

        public Kind(float bezel, float refract, float dispersion, float soft, float clear, float saturation, float brightness, int tint, float specular, float shade) {
            this.bezel = bezel;
            this.refract = refract;
            this.dispersion = dispersion;
            this.soft = soft;
            this.clear = clear;
            this.saturation = saturation;
            this.brightness = brightness;
            this.tint = tint;
            this.specular = specular;
            this.shade = shade;
            this.sharp = soft <= 0.0F;
        }
    }

    private static final int LEVELS = 4;
    private static final float SPREAD = 2.6F;

    private static final int TEX = 0, SHARP = 1, CLEAR = 2, SOFT = 3, RES = 4, RECT = 5, UNIT = 6, RADIUS = 7, BEZEL = 8,
            REFRACT = 9, DISPERSION = 10, SATURATION = 11, BRIGHTNESS = 12, TINT = 13, SPECULAR = 14, SHADE = 15, TOUCH = 16, ALPHA = 17;

    private static boolean tried, compiled;
    private static GlassProgram glass, down, up;
    private static Framebuffer copy;
    private static final Framebuffer[] CHAIN = new Framebuffer[LEVELS];
    private static int width, height;

    private boolean grounded;

    float touchX, touchY, touch;

    static boolean available() {
        if (MobileSafe.active() || !FramebufferCompat.available()) {
            return false;
        }
        if (!tried) {
            tried = true;
            try {
                if (OpenGlHelper.shadersSupported && OpenGlHelper.isFramebufferEnabled()) {
                    glass = new GlassProgram(LiquidSource.QUAD, GlassShader.FRAGMENT, "uTex", "uSharp", "uClear", "uSoft", "uRes", "uRect", "uUnit", "uRadius", "uBezel",
                            "uRefract", "uDisp", "uSat", "uBright", "uTint", "uSpec", "uShade", "uTouch", "uAlpha");
                    down = new GlassProgram(LiquidSource.PASS, LiquidSource.DOWN, "uTex", "uHalf", "uOffset");
                    up = new GlassProgram(LiquidSource.PASS, LiquidSource.UP, "uTex", "uHalf", "uOffset");
                    compiled = glass.getProgramID() != 0 && down.getProgramID() != 0 && up.getProgramID() != 0;
                }
            } catch (Throwable t) {
                compiled = false;
            }
        }
        return compiled;
    }

    void frame() {
        this.grounded = false;
    }

    private static void targets(int w, int h) {
        if (copy != null && width == w && height == h) {
            return;
        }
        width = w;
        height = h;
        copy = target(copy, w, h);
        for (int i = 0; i < LEVELS; i++) {
            CHAIN[i] = target(CHAIN[i], Math.max(1, w >> i + 1), Math.max(1, h >> i + 1));
        }
    }

    private static Framebuffer target(Framebuffer old, int w, int h) {
        Framebuffer f = old;
        if (f == null) {
            f = new Framebuffer(w, h, false);
        } else {
            f.createBindFramebuffer(w, h);
        }
        GlStateManager.bindTexture(f.framebufferTexture);
        Gl.clampEdges();
        GlStateManager.bindTexture(0);
        return f;
    }

    private static void take(int x, int y, int w, int h, boolean blur) {
        int x0 = Math.max(0, x), y0 = Math.max(0, y), x1 = Math.min(width, x + w), y1 = Math.min(height, y + h);
        if (x1 <= x0 || y1 <= y0) {
            return;
        }
        GlStateManager.bindTexture(copy.framebufferTexture);
        GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, x0, y0, x0, y0, x1 - x0, y1 - y0);
        if (!blur) {
            return;
        }
        boolean scissored = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        GlStateManager.disableBlend();
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        int source = copy.framebufferTexture;
        for (int i = 0; i < LEVELS; i++) {
            pass(down, source, CHAIN[i], x0, y0, x1, y1, i + 1);
            source = CHAIN[i].framebufferTexture;
        }
        for (int i = LEVELS - 1; i > 0; i--) {
            pass(up, CHAIN[i].framebufferTexture, CHAIN[i - 1], x0, y0, x1, y1, i);
        }
        GL20.glUseProgram(0);
        if (!scissored) {
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
        }
        Minecraft.getMinecraft().getFramebuffer().bindFramebuffer(true);
        GlStateManager.enableBlend();
    }

    private static void pass(GlassProgram shader, int source, Framebuffer into, int x0, int y0, int x1, int y1, int shift) {
        into.bindFramebuffer(true);
        int m = 6;
        GL11.glScissor(Math.max(0, (x0 >> shift) - m), Math.max(0, (y0 >> shift) - m), (x1 - x0 >> shift) + m * 2 + 1, (y1 - y0 >> shift) + m * 2 + 1);
        shader.init();
        shader.number(0, 0);
        shader.set(1, 0.5F / into.framebufferWidth, 0.5F / into.framebufferHeight);
        shader.set(2, SPREAD);
        GlStateManager.bindTexture(source);
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glTexCoord2f(0.0F, 0.0F);
        GL11.glVertex2f(-1.0F, -1.0F);
        GL11.glTexCoord2f(1.0F, 0.0F);
        GL11.glVertex2f(1.0F, -1.0F);
        GL11.glTexCoord2f(1.0F, 1.0F);
        GL11.glVertex2f(1.0F, 1.0F);
        GL11.glTexCoord2f(0.0F, 1.0F);
        GL11.glVertex2f(-1.0F, 1.0F);
        GL11.glEnd();
    }

    void ground(int screenW, int screenH, int[] clip) {
        if (!this.grounded) {
            this.under(screenW, screenH, 0, 0, 1, 1, GROUND, 1, false, clip);
        }
    }

    void ground(int screenW, int screenH, float x, float y, float w, float h, int[] clip) {
        if (!this.grounded) {
            this.under(screenW, screenH, x, y, w, h, GROUND, 1, true, clip);
            this.grounded = true;
        }
    }

    private static final Kind GROUND = new Kind(0, 0, 0, 1, 0, 1, 1, 0, 0, 0);

    boolean under(int screenW, int screenH, float x, float y, float w, float h, Kind kind, float k, boolean fresh, int[] clip) {
        if (!fresh && !kind.sharp && this.grounded && clip == null) {
            return true;
        }
        try {
            targets(screenW, screenH);
            Minecraft.getMinecraft().getFramebuffer().bindFramebuffer(false);
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            if (fresh || kind.sharp) {
                int bottom = Math.round(screenH - y - h), m = (int) Math.ceil((kind.refract * 1.3F + (kind.sharp ? 2.0F : 16.0F)) * k);
                take((int) Math.floor(x) - m, bottom - m, (int) Math.ceil(w) + m * 2, (int) Math.ceil(h) + m * 2, !kind.sharp);
            } else if (!this.grounded) {
                take(0, 0, screenW, screenH, true);
                this.grounded = true;
            }
            if (clip != null) {
                GL11.glEnable(GL11.GL_SCISSOR_TEST);
                GL11.glScissor(clip[0], screenH - clip[1] - clip[3], clip[2], clip[3]);
            }
            return true;
        } catch (Throwable t) {
            compiled = false;
            System.err.println("[Atlas] glass off: " + t);
            return false;
        } finally {
            GL20.glUseProgram(0);
            Minecraft.getMinecraft().getFramebuffer().bindFramebuffer(true);
            Gl.state(false);
        }
    }

    boolean pane(int screenW, int screenH, float x, float y, float w, float h, float r, Kind kind, float k, float alpha) {
        try {
            int blurred = kind.sharp ? copy.framebufferTexture : CHAIN[0].framebufferTexture;
            GlStateManager.blendFunc(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GlStateManager.setActiveTexture(OpenGlHelper.lightmapTexUnit);
            GlStateManager.bindTexture(copy.framebufferTexture);
            GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
            GlStateManager.bindTexture(blurred);
            GlassProgram s = glass;
            s.init();
            s.number(TEX, 0);
            s.number(SHARP, 1);
            float bezel = Math.min(kind.bezel * k, Math.min(w, h) * 0.5F);
            s.set(CLEAR, kind.clear);
            s.set(SOFT, kind.soft);
            s.set(RES, screenW, screenH);
            s.set(RECT, x, screenH - y - h, w, h);
            s.set(UNIT, Math.max(1.0F, k * 0.8F));
            s.set(RADIUS, Math.min(r, Math.min(w, h) / 2.0F));
            s.set(BEZEL, bezel);
            s.set(REFRACT, kind.refract * k * Math.min(1.0F, bezel / (kind.bezel * k)));
            s.set(DISPERSION, kind.dispersion);
            s.set(SATURATION, kind.saturation);
            s.set(BRIGHTNESS, kind.brightness);
            int t = kind.tint;
            s.set(TINT, (t >> 16 & 255) / 255.0F, (t >> 8 & 255) / 255.0F, (t & 255) / 255.0F, (t >>> 24) / 255.0F);
            s.set(SPECULAR, kind.specular);
            s.set(SHADE, kind.shade);
            boolean near = this.touch > 0.0F && this.touchX > x - 20.0F * k && this.touchX < x + w + 20.0F * k && this.touchY > y - 20.0F * k && this.touchY < y + h + 20.0F * k;
            s.set(TOUCH, this.touchX, screenH - this.touchY, near ? this.touch : 0.0F, 46.0F * k);
            s.set(ALPHA, alpha);
            GL11.glBegin(GL11.GL_QUADS);
            GL11.glVertex2f(x - 1.0F, y - 1.0F);
            GL11.glVertex2f(x - 1.0F, y + h + 1.0F);
            GL11.glVertex2f(x + w + 1.0F, y + h + 1.0F);
            GL11.glVertex2f(x + w + 1.0F, y - 1.0F);
            GL11.glEnd();
            return true;
        } catch (Throwable t) {
            compiled = false;
            System.err.println("[Atlas] glass off: " + t);
            return false;
        } finally {
            GL20.glUseProgram(0);
            Minecraft.getMinecraft().getFramebuffer().bindFramebuffer(true);
            GlStateManager.setActiveTexture(OpenGlHelper.lightmapTexUnit);
            GlStateManager.bindTexture(0);
            GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
            Gl.state(false);
        }
    }
}
