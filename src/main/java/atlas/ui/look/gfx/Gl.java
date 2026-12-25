package atlas.ui.look.gfx;

import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL14;

final class Gl {
    private Gl() {
    }

    static void bind(boolean raw, int texture) {
        if (raw) {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        } else {
            GlStateManager.bindTexture(texture);
        }
    }

    static void unpackPlain() {
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 1);
        GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0);
    }

    static int begin(boolean raw, int width, int height) {
        int was = 0;
        if (!raw) {
            was = (GL11.glIsEnabled(GL11.GL_BLEND) ? 1 : 0) | (GL11.glIsEnabled(GL11.GL_ALPHA_TEST) ? 2 : 0)
                    | (GL11.glIsEnabled(GL11.GL_CULL_FACE) ? 4 : 0) | (GL11.glIsEnabled(GL11.GL_DEPTH_TEST) ? 8 : 0)
                    | (GL11.glIsEnabled(GL11.GL_LIGHTING) ? 16 : 0) | (GL11.glIsEnabled(GL11.GL_TEXTURE_2D) ? 32 : 0);
        }
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        GL11.glOrtho(0.0, width, height, 0.0, -1.0, 1.0);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        state(raw);
        return was;
    }

    static void state(boolean raw) {
        if (raw) {
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glDisable(GL11.GL_ALPHA_TEST);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glShadeModel(GL11.GL_SMOOTH);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            return;
        }
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.disableAlpha();
        GlStateManager.disableCull();
        GlStateManager.disableDepth();
        GlStateManager.disableLighting();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GlStateManager.shadeModel(GL11.GL_SMOOTH);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GL14.glBlendEquation(GL14.GL_FUNC_ADD);
    }

    static void end(boolean raw, int was) {
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPopMatrix();
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPopMatrix();
        if (raw) {
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            return;
        }
        GlStateManager.shadeModel(GL11.GL_FLAT);
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        if ((was & 1) == 0) {
            GlStateManager.disableBlend();
        }
        if ((was & 2) != 0) {
            GlStateManager.enableAlpha();
        }
        if ((was & 4) != 0) {
            GlStateManager.enableCull();
        }
        if ((was & 8) != 0) {
            GlStateManager.enableDepth();
        }
        if ((was & 16) != 0) {
            GlStateManager.enableLighting();
        }
        if ((was & 32) == 0) {
            GlStateManager.disableTexture2D();
        }
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.bindTexture(0);
    }

    static void clampEdges() {
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
    }
}
