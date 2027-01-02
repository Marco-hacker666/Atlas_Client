package atlas.font;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;

import java.awt.*;
import java.io.File;
import java.io.InputStream;
import java.util.LinkedHashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class CFontRenderer extends CFont {
    private static final char SECTION = '§';

    private static final int SHADOW_MASK = 0xC8141414;

    protected CFont.CharData[] boldChars = new CFont.CharData[256];
    protected CFont.CharData[] italicChars = new CFont.CharData[256];
    protected CFont.CharData[] boldItalicChars = new CFont.CharData[256];

    public int FONT_HEIGHT = 9;

    private final int[] colorCode = new int[32];

    private boolean useMCustomFont = false;

    public CFontRenderer(Font font, boolean antiAlias, boolean fractionalMetrics) {
        super(font, antiAlias, fractionalMetrics);
        setupMinecraftColorcodes();
    }

    String nameFontTTF;

    public CFontRenderer(String NameFontTTF, float size, int fonttype, boolean antiAlias, boolean fractionalMetrics) {
        super(getFontFromTTF(NameFontTTF + ".ttf", size, fonttype), antiAlias, fractionalMetrics);
        this.nameFontTTF = NameFontTTF;
        this.useMCustomFont = NameFontTTF.equalsIgnoreCase("mc");
        setupMinecraftColorcodes();
    }

    public String getNameFontTTF() {
        return this.nameFontTTF;
    }

    public float drawString(String text, float x, float y, int color) {
        if (useMCustomFont) {
            return Minecraft.getMinecraft().fontRendererObj.drawString(text, x, y, color, false);
        }
        return drawString(text, x, y, color, false);
    }

    public float drawString(String text, double x, double y, int color) {
        if (useMCustomFont) {
            return Minecraft.getMinecraft().fontRendererObj.drawString(text, (float) x, (float) y, color, false);
        }
        return drawString(text, x, y, color, false);
    }

    public float drawStringWithShadow(String text, float x, float y, int color) {
        if (useMCustomFont) {
            return Minecraft.getMinecraft().fontRendererObj.drawString(text, x, y, color, true);
        }
        float shadowWidth = drawString(text, x + 1.0f, y + 1.0f, color, true);
        return Math.max(shadowWidth, drawString(text, x, y, color, false));
    }

    public float drawStringWithShadow(String text, double x, double y, int color) {
        if (useMCustomFont) {
            return Minecraft.getMinecraft().fontRendererObj.drawString(text, (float) x, (float) y, color, true);
        }
        float shadowWidth = drawString(text, x + 1.0f, y + 1.0f, color, true);
        return Math.max(shadowWidth, drawString(text, x, y, color, false));
    }

    public float drawCenteredString(String text, float x, float y, int color) {
        if (useMCustomFont) {
            int width = Minecraft.getMinecraft().fontRendererObj.getStringWidth(text);
            return Minecraft.getMinecraft().fontRendererObj.drawString(text, x - width / 2f, y, color, false);
        }
        return drawString(text, x - getStringWidth(text) / 2, y, color);
    }

    public float drawCenteredString(String text, double x, double y, int color) {
        if (useMCustomFont) {
            int width = Minecraft.getMinecraft().fontRendererObj.getStringWidth(text);
            return Minecraft.getMinecraft().fontRendererObj.drawString(text, (float) (x - width / 2f), (float) y, color, false);
        }
        return drawString(text, x - getStringWidth(text) / 2, y, color);
    }

    public float drawCenteredStringWithShadow(String text, float x, float y, int color) {
        if (useMCustomFont) {
            int width = Minecraft.getMinecraft().fontRendererObj.getStringWidth(text);
            return Minecraft.getMinecraft().fontRendererObj.drawString(text, x - width / 2f, y, color, true);
        }
        float shadowWidth = drawString(text, x - getStringWidth(text) / 2 + 0.45D, y + 0.5D, color, true);
        return drawString(text, x - getStringWidth(text) / 2, y, color);
    }

    public void drawStringWithOutline(String text, double x, double y, int color) {
        drawString(text, x - .5, y, 0x000000);
        drawString(text, x + .5, y, 0x000000);
        drawString(text, x, y - .5, 0x000000);
        drawString(text, x, y + .5, 0x000000);
        drawString(text, x, y, color);
    }

    public void drawCenteredStringWithOutline(String text, double x, double y, int color) {
        drawCenteredString(text, x - .5, y, 0x000000);
        drawCenteredString(text, x + .5, y, 0x000000);
        drawCenteredString(text, x, y - .5, 0x000000);
        drawCenteredString(text, x, y + .5, 0x000000);
        drawCenteredString(text, x, y, color);
    }

    public float drawCenteredStringWithShadow(String text, double x, double y, int color) {
        float shadowWidth = drawString(text, x - getStringWidth(text) / 2 + 0.45D, y + 0.5D, color, true);
        return drawString(text, x - getStringWidth(text) / 2, y, color);
    }

    public float drawString(String text, double x, double y, int color, boolean shadow) {
        text = atlas.module.modules.NickHider.apply(text);
        Minecraft mc = Minecraft.getMinecraft();
        x -= 1;

        if (text == null) {
            return 0.0F;
        }

        if (color == 553648127) {
            color = 16777215;
        }

        if ((color & 0xFC000000) == 0) {
            color |= -16777216;
        }

        if (shadow) {
            color = (color & 0xFCFCFC) >> 2 | color & SHADOW_MASK;
        }

        CFont.CharData[] currentData = this.charData;
        float alpha = (color >> 24 & 0xFF) / 255.0F;
        // The letters are two pixels for every unit of the interface; anything larger on the screen needs larger ones.
        SharpGlyphs.Sheet sharp = this.sharp(TextDensity.guiFactor() * TextDensity.scale() / 2.0F);
        int letters = sharp == null ? tex.getGlTextureId() : sharp.texture();
        boolean randomCase = false;
        boolean bold = false;
        boolean italic = false;
        boolean strikethrough = false;
        boolean underline = false;
        boolean render = true;
        x *= 2.0D;
        y = (y - 2.0D) * 2.0D;

        if (render) {
            GL11.glPushMatrix();
            GlStateManager.scale(0.5D, 0.5D, 0.5D);
            GlStateManager.enableBlend();
            GlStateManager.blendFunc(770, 771);
            GlStateManager.color((color >> 16 & 0xFF) / 255.0F, (color >> 8 & 0xFF) / 255.0F, (color & 0xFF) / 255.0F, alpha);
            int size = text.length();
            GlStateManager.enableTexture2D();
            GlStateManager.bindTexture(letters);

            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);

            GlStateManager.bindTexture(letters);

            boolean batch = false;
            for (int i = 0; i < size; i++) {
                char character = text.charAt(i);
                if (character == SECTION && (i < size)) {
                    if (batch) {
                        GL11.glEnd();
                        batch = false;
                    }
                    int colorIndex = 21;

                    if (i + 1 < size) {
                        colorIndex = "0123456789abcdefklmnor".indexOf(Character.toLowerCase(text.charAt(i + 1)));
                    }

                    if (colorIndex < 16) {
                        bold = false;
                        italic = false;
                        randomCase = false;
                        underline = false;
                        strikethrough = false;
                        GlStateManager.bindTexture(letters);
                        currentData = this.charData;

                        if ((colorIndex < 0) || (colorIndex > 15)) {
                            colorIndex = 15;
                        }

                        if (shadow) {
                            colorIndex += 16;
                        }

                        int colorcode = this.colorCode[colorIndex];
                        GlStateManager.color((colorcode >> 16 & 0xFF) / 255.0F, (colorcode >> 8 & 0xFF) / 255.0F, (colorcode & 0xFF) / 255.0F, alpha);
                    } else if (colorIndex == 16) {
                        randomCase = true;
                    } else if (colorIndex == 17) {
                        bold = true;

                        if (italic) {
                            currentData = this.charData;
                        } else {
                            currentData = this.charData;
                        }
                    } else if (colorIndex == 18) {
                        strikethrough = true;
                    } else if (colorIndex == 19) {
                        underline = true;
                    } else if (colorIndex == 20) {
                        italic = true;

                        if (bold) {
                            currentData = this.charData;
                        } else {
                            currentData = this.charData;
                        }
                    } else if (colorIndex == 21) {
                        bold = false;
                        italic = false;
                        randomCase = false;
                        underline = false;
                        strikethrough = false;
                        GlStateManager.color((color >> 16 & 0xFF) / 255.0F, (color >> 8 & 0xFF) / 255.0F, (color & 0xFF) / 255.0F, alpha);
                        GlStateManager.bindTexture(letters);
                        currentData = this.charData;
                    }

                    i++;
                } else if ((character < currentData.length) && (character >= 0)) {
                    if (!batch) {
                        GL11.glBegin(GL11.GL_TRIANGLES);
                        batch = true;
                    }
                    if (sharp == null) {
                        drawChar(currentData, character, (float) x, (float) y);
                    } else {
                        sharp.letter(character, x, y);
                    }

                    if ((strikethrough || underline) && batch) {
                        GL11.glEnd();
                        batch = false;
                    }
                    if (strikethrough) {
                        drawLine(x, y + currentData[character].height / 2, x + currentData[character].width - 8.0D, y + currentData[character].height / 2, 1.0F);
                    }

                    if (underline) {
                        drawLine(x, y + currentData[character].height - 2.0D, x + currentData[character].width - 8.0D, y + currentData[character].height - 2.0D, 1.0F);
                    }

                    x += currentData[character].width - 8 + this.charOffset;
                }
            }

            if (batch) {
                GL11.glEnd();
            }
            GL11.glHint(GL11.GL_POLYGON_SMOOTH_HINT, GL11.GL_DONT_CARE);
            GL11.glPopMatrix();
        }

        return (float) x / 2.0F;
    }

    public int getStringWidth(String text) {
        if (text == null) {
            return 0;
        }
        text = atlas.module.modules.NickHider.apply(text);
        if (useMCustomFont) {
            return Minecraft.getMinecraft().fontRendererObj.getStringWidth(text);
        }
        if (text == null) {
            return measureWidth(null);
        }

        java.util.concurrent.ConcurrentHashMap<String, Integer> cache = this.widthCache;
        Integer known = cache.get(text);
        if (known != null) {
            return known;
        }
        int measured = measureWidth(text);
        if (cache.size() >= WIDTH_CACHE_LIMIT) {
            cache.clear();
        }
        cache.put(text, measured);
        return measured;
    }

    private static final int WIDTH_CACHE_LIMIT = 4096;
    private final java.util.concurrent.ConcurrentHashMap<String, Integer> widthCache =
            new java.util.concurrent.ConcurrentHashMap<String, Integer>();

    @Override
    public net.minecraft.client.renderer.texture.DynamicTexture setupTexture(Font font, boolean antiAlias,
                                                                           boolean fractionalMetrics, CFont.CharData[] chars) {
        if (this.widthCache != null) {
            this.widthCache.clear();
        }
        net.minecraft.client.renderer.texture.DynamicTexture made = super.setupTexture(font, antiAlias, fractionalMetrics, chars);
        if (this.widthCache != null) {
            this.widthCache.clear();
        }
        return made;
    }

    private int measureWidth(String text) {
        int width = 0;
        CFont.CharData[] currentData = this.charData;
        boolean bold = false;
        boolean italic = false;
        int size = text.length();

        for (int i = 0; i < size; i++) {
            char character = text.charAt(i);

            if (character == SECTION && (i < size)) {
                int colorIndex = i + 1 < size ? "0123456789abcdefklmnor".indexOf(Character.toLowerCase(text.charAt(i + 1))) : 21;

                if (colorIndex < 16) {
                    bold = false;
                    italic = false;
                    currentData = this.charData;
                } else if (colorIndex == 17) {
                    bold = true;

                    if (italic) {
                        currentData = this.charData;
                    } else {
                        currentData = this.charData;
                    }
                } else if (colorIndex == 20) {
                    italic = true;

                    if (bold) {
                        currentData = this.charData;
                    } else {
                        currentData = this.charData;
                    }
                } else if (colorIndex == 21) {
                    bold = false;
                    italic = false;
                    currentData = this.charData;
                }

                i++;
            } else if ((character < currentData.length) && (character >= 0)) {
                width += currentData[character].width - 8 + this.charOffset;
            }
        }

        return width / 2;
    }

    public int getStringWidthCust(String text) {
        if (text == null) {
            return 0;
        }

        int width = 0;
        CFont.CharData[] currentData = this.charData;
        boolean bold = false;
        boolean italic = false;
        int size = text.length();

        for (int i = 0; i < size; i++) {
            char character = text.charAt(i);

            if ((String.valueOf(character).equals("�")) && (i < size)) {
                int colorIndex = i + 1 < size ? "0123456789abcdefklmnor".indexOf(Character.toLowerCase(text.charAt(i + 1))) : 21;

                if (colorIndex < 16) {
                    bold = false;
                    italic = false;
                    currentData = this.charData;
                } else if (colorIndex == 17) {
                    bold = true;

                    if (italic) {
                        currentData = this.charData;
                    } else {
                        currentData = this.charData;
                    }
                } else if (colorIndex == 20) {
                    italic = true;

                    if (bold) {
                        currentData = this.charData;
                    } else {
                        currentData = this.charData;
                    }
                } else if (colorIndex == 21) {
                    bold = false;
                    italic = false;
                    currentData = this.charData;
                }

                i++;
            } else if ((character < currentData.length) && (character >= 0)) {
                width += currentData[character].width - 8 + this.charOffset;
            }
        }

        return (width - this.charOffset) / 2;
    }

    public void setFont(Font font) {
        super.setFont(font);
    }

    public void setAntiAlias(boolean antiAlias) {
        super.setAntiAlias(antiAlias);
    }

    public void setFractionalMetrics(boolean fractionalMetrics) {
        super.setFractionalMetrics(fractionalMetrics);
    }

    protected DynamicTexture texBold;
    protected DynamicTexture texItalic;
    protected DynamicTexture texItalicBold;

    private void drawLine(double x, double y, double x1, double y1, float width) {
        GlStateManager.disableTexture2D();
        GL11.glLineWidth(width);
        GL11.glBegin(GL11.GL_LINES);
        GL11.glVertex2d(x, y);
        GL11.glVertex2d(x1, y1);
        GL11.glEnd();
        GlStateManager.enableTexture2D();
    }

    public List<String> wrapWords(String text, double width) {
        List finalWords = new ArrayList();

        if (getStringWidth(text) > width) {
            String[] words = text.split(" ");
            String currentWord = "";
            char lastColorCode = 65535;

            for (String word : words) {
                for (int i = 0; i < word.toCharArray().length; i++) {
                    char c = word.toCharArray()[i];

                    if ((String.valueOf(c).equals("�")) && (i < word.toCharArray().length - 1)) {
                        lastColorCode = word.toCharArray()[(i + 1)];
                    }
                }

                if (getStringWidth(currentWord + word + " ") < width) {
                    currentWord = currentWord + word + " ";
                } else {
                    finalWords.add(currentWord);
                    currentWord = "" + lastColorCode + word + " ";
                }
            }

            if (currentWord.length() > 0) if (getStringWidth(currentWord) < width) {
                finalWords.add("" + lastColorCode + currentWord + " ");
                currentWord = "";
            } else {
                for (String s : formatString(currentWord, width)) {
                    finalWords.add(s);
                }
            }
        } else {
            finalWords.add(text);
        }

        return finalWords;
    }

    public List<String> formatString(String string, double width) {
        List finalWords = new ArrayList();
        String currentWord = "";
        char lastColorCode = 65535;
        char[] chars = string.toCharArray();

        for (int i = 0; i < chars.length; i++) {
            char c = chars[i];

            if ((String.valueOf(c).equals("�")) && (i < chars.length - 1))
            {
                lastColorCode = chars[(i + 1)];
            }

            if (getStringWidth(currentWord + c) < width) {
                currentWord = currentWord + c;
            } else {
                finalWords.add(currentWord);
                currentWord = "" + lastColorCode + String.valueOf(c);
            }
        }

        if (currentWord.length() > 0) {
            finalWords.add(currentWord);
        }

        return finalWords;
    }

    private void setupMinecraftColorcodes() {
        for (int index = 0; index < 32; index++) {
            int noClue = (index >> 3 & 0x1) * 85;
            int red = (index >> 2 & 0x1) * 170 + noClue;
            int green = (index >> 1 & 0x1) * 170 + noClue;
            int blue = (index >> 0 & 0x1) * 170 + noClue;

            if (index == 6) {
                red += 85;
            }

            if (index >= 16) {
                red /= 4;
                green /= 4;
                blue /= 4;
            }

            this.colorCode[index] = ((red & 0xFF) << 16 | (green & 0xFF) << 8 | blue & 0xFF);
        }
    }

    public static Font getFontFromTTF(String fontFileName, float fontSize, int fontType) {
        String lowerCaseFileName = fontFileName.toLowerCase(Locale.ROOT);
        ResourceLocation[] locations = new ResourceLocation[]{
                new ResourceLocation("atlas", "font/" + fontFileName),
                new ResourceLocation("atlas", "font/" + lowerCaseFileName),
                new ResourceLocation("client/fonts/" + fontFileName),
                new ResourceLocation("client/fonts/" + lowerCaseFileName)
        };

        for (ResourceLocation location : locations) {
            try {
                Font font = Font.createFont(fontType, Minecraft.getMinecraft().getResourceManager().getResource(location).getInputStream());
                return font.deriveFont(fontSize);
            } catch (Exception ignored) {
            }
        }

        String[] classpathPaths = new String[]{
                "/assets/atlas/font/" + fontFileName,
                "/assets/atlas/font/" + lowerCaseFileName,
                "/assets/client/fonts/" + fontFileName,
                "/assets/client/fonts/" + lowerCaseFileName
        };
        for (String path : classpathPaths) {
            try {
                InputStream stream = CFontRenderer.class.getResourceAsStream(path);
                if (stream != null) {
                    Font font = Font.createFont(fontType, stream);
                    stream.close();
                    return font.deriveFont(fontSize);
                }
            } catch (Exception ignored) {
            }
        }

        for (File file : getDevFontFiles(fontFileName, lowerCaseFileName)) {
            if (!file.isFile()) {
                continue;
            }
            try {
                Font font = Font.createFont(fontType, file);
                return font.deriveFont(fontSize);
            } catch (Exception ignored) {
            }
        }

        System.err.println("[Atlas] Failed to load CFontRenderer font: " + fontFileName);
        return new Font("Default", fontType, (int) fontSize);
    }

    private static Set<File> getDevFontFiles(String fontFileName, String lowerCaseFileName) {
        Set<File> files = new LinkedHashSet<>();
        addDevFontFiles(files, new File(System.getProperty("user.dir")), fontFileName, lowerCaseFileName);

        try {
            File codeSource = new File(CFontRenderer.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            addDevFontFiles(files, codeSource, fontFileName, lowerCaseFileName);
        } catch (Exception ignored) {
        }

        return files;
    }

    private static void addDevFontFiles(Set<File> files, File start, String fontFileName, String lowerCaseFileName) {
        File current = start;
        if (current != null && current.isFile()) {
            current = current.getParentFile();
        }

        for (int i = 0; current != null && i < 8; i++) {
            files.add(new File(current, "src/main/resources/assets/atlas/font/" + fontFileName));
            files.add(new File(current, "src/main/resources/assets/atlas/font/" + lowerCaseFileName));
            files.add(new File(current, "assets/atlas/font/" + fontFileName));
            files.add(new File(current, "assets/atlas/font/" + lowerCaseFileName));
            current = current.getParentFile();
        }
    }

    public float getMiddleOfBox(float height) {
        return height / 2f - getHeight() / 2f;
    }
}
