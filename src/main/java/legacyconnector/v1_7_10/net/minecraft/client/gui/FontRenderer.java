package legacyconnector.v1_7_10.net.minecraft.client.gui;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import javax.imageio.ImageIO;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureManager;
import legacyconnector.v1_7_10.net.minecraft.client.resources.IResourceManager;
import legacyconnector.v1_7_10.net.minecraft.client.resources.IResourceManagerReloadListener;
import legacyconnector.v1_7_10.net.minecraft.client.settings.GameSettings;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_7_10.org.lwjgl.opengl.GL11;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyText;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * Legacy font renderer. The game's own instance ({@link #INSTANCE}, {@code mc.fontRenderer}) is a view over the modern
 * {@link Font} and draws into the active GUI render context. Instances that mods construct themselves (custom fonts:
 * CoFH's, Immersive Engineering's nixie font, BuildCraft's package font) are 1.7.10's bitmap font renderer: glyphs of
 * the font texture and the unicode pages drawn through the GL emulation, with {@code renderDefaultChar},
 * {@code renderUnicodeChar}, {@code doDraw}, {@code setColor} and {@code bindTexture} as overridable hooks.
 */
public class FontRenderer implements IResourceManagerReloadListener {
    public static final FontRenderer INSTANCE = new FontRenderer();
    /** The characters of the 16x16 default font sheet, in sheet order (1.7.10's table). */
    private static final String CHARS = "ÀÁÂÈÊËÍÓÔÕÚßãõğİıŒœŞşŴŵžȇ\u0000\u0000\u0000\u0000\u0000\u0000\u0000 !\"#$%&'()*+,-./0123456789:;<=>?@ABCDEFGHIJKLMNOPQRSTUVWXYZ[\\]^_`abcdefghijklmnopqrstuvwxyz{|}~\u0000ÇüéâäàåçêëèïîìÄÅÉæÆôöòûùÿÖÜø£Ø×ƒáíóúñÑªº¿®¬½¼¡«»░▒▓│┤╡╢╖╕╣║╗╝╜╛┐└┴┬├─┼╞╟╚╔╩╦╠═╬╧╨╤╥╙╘╒╓╫╪┘┌█▄▌▐▀αβΓπΣσμτΦΘΩδ∞∅∈∩≡±≥≤⌠⌡÷≈°∙·√ⁿ²■\u0000";
    private static final ResourceLocation[] unicodePageLocations = new ResourceLocation[256];

    public int FONT_HEIGHT = 9;
    public Random fontRandom = new Random();
    /** The 32 legacy chat colours (16 and their shadows); mods read them, e.g. to colour their own text. */
    public int[] colorCode = legacyColors(false);
    protected int[] charWidth = new int[256];
    protected byte[] glyphWidth = new byte[65536];
    protected ResourceLocation locationFontTexture;
    protected TextureManager renderEngine;
    protected float posX;
    protected float posY;
    protected boolean unicodeFlag;
    protected boolean bidiFlag;
    protected float red;
    protected float blue;
    protected float green;
    protected float alpha;
    protected int textColor;
    protected boolean randomStyle;
    protected boolean boldStyle;
    protected boolean italicStyle;
    protected boolean underlineStyle;
    protected boolean strikethroughStyle;
    /** True for a bitmap font renderer a mod constructed; false for the game's modern-font view. */
    private final boolean mcc$bitmap;
    private boolean mcc$fontLoaded;

    /**
     * The game's font renderer: the modern font. Its {@code charWidth} and {@code glyphWidth} still hold 1.7.10's widths (read on each
     * resource reload, see {@link #onResourceManagerReload}): mods read the arrays by reflection to lay out and draw text with their own
     * renderers (MalisisCore's MinecraftFont keeps references to them and drew every glyph 0 wide while they were empty).
     */
    public FontRenderer() {
        this.mcc$bitmap = false;
        this.locationFontTexture = new ResourceLocation("textures/font/ascii.png");
    }

    public FontRenderer(GameSettings settings, ResourceLocation fontTexture, TextureManager textures, boolean unicode) {
        this.mcc$bitmap = true;
        this.locationFontTexture = fontTexture;
        this.renderEngine = textures != null ? textures : TextureManager.INSTANCE;
        this.unicodeFlag = unicode;
        this.colorCode = legacyColors(settings != null && settings.anaglyph);
        readGlyphSizes();
    }

    private static int[] legacyColors(boolean anaglyph) {
        int[] out = new int[32];
        for (int i = 0; i < 32; i++) {
            int j = (i >> 3 & 1) * 85;
            int r = (i >> 2 & 1) * 170 + j;
            int g = (i >> 1 & 1) * 170 + j;
            int b = (i & 1) * 170 + j;
            if (i == 6) r += 85;
            if (anaglyph) {
                int ar = (r * 30 + g * 59 + b * 11) / 100;
                int ag = (r * 30 + g * 70) / 100;
                int ab = (r * 30 + b * 70) / 100;
                r = ar;
                g = ag;
                b = ab;
            }
            if (i >= 16) {
                r /= 4;
                g /= 4;
                b /= 4;
            }
            out[i] = (r & 255) << 16 | (g & 255) << 8 | b & 255;
        }
        return out;
    }

    /**
     * The width of text before the game's font exists (Minecraft.font is created after mod loading): the widths of vanilla's ASCII
     * font. ProjectE paginates its manual in postInit with a ManualFontRenderer that asks getCharWidth, and a null font failed the mod.
     */
    private static int approximateWidth(String text) {
        int width = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == 32 || c == 'I') width += 4;
            else if (c == 't') width += 5;
            else if ("i!.,:;|'".indexOf(c) >= 0) width += 2;
            else if (c == 'l' || c == '`') width += 3;
            else if (c == 'f' || c == 'k' || c == '<' || c == '>' || c == '(' || c == ')' || c == '{' || c == '}' || c == '[' || c == ']' || c == '"' || c == '*') width += 5;
            else width += 6;
        }
        return width;
    }

    private static Font font() {
        var game = Minecraft.getInstance();
        return game == null ? null : game.font;
    }

    /**
     * The style the game's font view draws and measures with: the uniform (unicode) font while a mod has set the unicode flag. 1.7.10
     * drew every glyph from the unicode pages then; books (Botania's lexicon, DragonAPI's DelegateFontRenderer forwards the flag here)
     * measure words with the unicode glyph sizes and place them one at a time, so drawing them in the default font made them overlap.
     */
    private net.minecraft.network.chat.Style mcc$style() {
        return unicodeFlag ? net.minecraft.network.chat.Style.EMPTY.withFont(Minecraft.UNIFORM_FONT) : net.minecraft.network.chat.Style.EMPTY;
    }

    private net.minecraft.util.FormattedCharSequence mcc$unicode(String text) {
        return net.minecraft.locale.Language.getInstance().getVisualOrder(net.minecraft.network.chat.FormattedText.of(text, mcc$style()));
    }

    /**
     * As 1.7.10: the font texture's glyph widths are read again. The game's own instance (registered by {@link #mcc$registerGameFont} where
     * startGame registered it) reads the glyph sizes too; the arrays are filled in place, so references mods took earlier see them.
     */
    @Override
    public void onResourceManagerReload(IResourceManager manager) {
        readFontTexture();
        if (!mcc$bitmap) readGlyphSizes();
    }

    /**
     * Registers the game's font renderer and the enchanting table's with the mods' resource manager, as 1.7.10's startGame did after preInit (with the texture
     * manager): it is told right away and on every reload.
     */
    public static void mcc$registerGameFont() {
        if (mcc$gameFontRegistered) return;
        mcc$gameFontRegistered = true;
        var game = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft();
        // startGame made the enchanting table's alphabet right after the game's font: a renderer on the sheet the game still has
        if (game.standardGalacticFontRenderer == INSTANCE) {
            game.standardGalacticFontRenderer = new FontRenderer(legacyconnector.v1_7_10.net.minecraft.client.Minecraft.mcc$get$gameSettings(game),
                    new ResourceLocation("textures/font/ascii_sga.png"), TextureManager.INSTANCE, false);
        }
        if (game.getResourceManager() instanceof legacyconnector.v1_7_10.net.minecraft.client.resources.IReloadableResourceManager reloadable) {
            reloadable.registerReloadListener(INSTANCE);
            reloadable.registerReloadListener(game.standardGalacticFontRenderer);
        }
    }

    private static boolean mcc$gameFontRegistered;

    /** The bitmap font's glyph widths, read lazily for fonts no mod registered as a reload listener. */
    private void mcc$ensureFont() {
        if (!mcc$fontLoaded && mcc$bitmap) readFontTexture();
    }

    private void readFontTexture() {
        mcc$fontLoaded = true;
        BufferedImage image;
        try (InputStream in = getResourceInputStream(locationFontTexture)) {
            image = ImageIO.read(in);
        } catch (IOException | RuntimeException e) {
            return;
        }
        if (image == null) return;
        int w = image.getWidth(), h = image.getHeight();
        int[] pixels = new int[w * h];
        image.getRGB(0, 0, w, h, pixels, 0, w);
        org.kylebeep.legacyconnector.core.client.LegacyFontWidths.measure(pixels, w, h, charWidth);
    }

    private void readGlyphSizes() {
        try (InputStream in = getResourceInputStream(new ResourceLocation("font/glyph_sizes.bin"))) {
            in.read(glyphWidth);
        } catch (IOException | RuntimeException e) {
            byte[] sizes = org.kylebeep.legacyconnector.v1_7_10.client.LegacyFontPages.glyphSizes();
            if (sizes != null) System.arraycopy(sizes, 0, glyphWidth, 0, Math.min(sizes.length, glyphWidth.length));
        }
        // 1.7.10's glyph_sizes.bin had no glyph for the control characters (drawn as nothing, no width); the sizes measured from the
        // modern unicode font give their "control picture" boxes a width, and Enchiridion's book pages are full of SOH, STX and CR
        java.util.Arrays.fill(glyphWidth, 0, 32, (byte) 0);
    }

    private float renderCharAtPos(int index, char c, boolean italic) {
        return c == ' ' ? 4.0F : (index >= 0 && CHARS.indexOf(c) != -1 && !unicodeFlag ? renderDefaultChar(index, italic) : renderUnicodeChar(c, italic));
    }

    /** One glyph of the default font sheet (16x16 cells of 8 pixels) at the pen position. */
    protected float renderDefaultChar(int index, boolean italic) {
        float u = index % 16 * 8;
        float v = index / 16 * 8;
        float slant = italic ? 1.0F : 0.0F;
        bindTexture(locationFontTexture);
        float w = charWidth[index] - 0.01F;
        GL11.glBegin(GL11.GL_TRIANGLE_STRIP);
        GL11.glTexCoord2f(u / 128.0F, v / 128.0F);
        GL11.glVertex3f(posX + slant, posY, 0.0F);
        GL11.glTexCoord2f(u / 128.0F, (v + 7.99F) / 128.0F);
        GL11.glVertex3f(posX - slant, posY + 7.99F, 0.0F);
        GL11.glTexCoord2f((u + w - 1.0F) / 128.0F, v / 128.0F);
        GL11.glVertex3f(posX + w - 1.0F + slant, posY, 0.0F);
        GL11.glTexCoord2f((u + w - 1.0F) / 128.0F, (v + 7.99F) / 128.0F);
        GL11.glVertex3f(posX + w - 1.0F - slant, posY + 7.99F, 0.0F);
        GL11.glEnd();
        return charWidth[index];
    }

    protected ResourceLocation getUnicodePageLocation(int page) {
        if (unicodePageLocations[page] == null) {
            unicodePageLocations[page] = new ResourceLocation(String.format("textures/font/unicode_page_%02x.png", page));
        }
        return unicodePageLocations[page];
    }

    private void loadGlyphTexture(int page) {
        bindTexture(getUnicodePageLocation(page));
    }

    /** One glyph of a unicode page (16x16 cells of 16 pixels, drawn at half size). */
    protected float renderUnicodeChar(char c, boolean italic) {
        if (glyphWidth[c] == 0) return 0.0F;
        loadGlyphTexture(c / 256);
        int start = glyphWidth[c] >>> 4;
        int end = glyphWidth[c] & 15;
        float fs = start;
        float fe = end + 1;
        float u = c % 16 * 16 + fs;
        float v = (c & 255) / 16 * 16;
        float w = fe - fs - 0.02F;
        float slant = italic ? 1.0F : 0.0F;
        GL11.glBegin(GL11.GL_TRIANGLE_STRIP);
        GL11.glTexCoord2f(u / 256.0F, v / 256.0F);
        GL11.glVertex3f(posX + slant, posY, 0.0F);
        GL11.glTexCoord2f(u / 256.0F, (v + 15.98F) / 256.0F);
        GL11.glVertex3f(posX - slant, posY + 7.99F, 0.0F);
        GL11.glTexCoord2f((u + w) / 256.0F, v / 256.0F);
        GL11.glVertex3f(posX + w / 2.0F + slant, posY, 0.0F);
        GL11.glTexCoord2f((u + w) / 256.0F, (v + 15.98F) / 256.0F);
        GL11.glVertex3f(posX + w / 2.0F - slant, posY + 7.99F, 0.0F);
        GL11.glEnd();
        return (fe - fs) / 2.0F + 1.0F;
    }

    public int drawStringWithShadow(String text, int x, int y, int color) {
        return drawString(text, x, y, color, true);
    }

    public int drawString(String text, int x, int y, int color) {
        return drawString(text, x, y, color, false);
    }

    private int mcc$drawLine(String text, int x, int y, int color, boolean shadow) {
        // Legacy colors had no alpha; 0 alpha meant opaque.
        int argb = (color & 0xFC000000) == 0 ? color | 0xFF000000 : color;
        int end = mcc$drawModern(text, x, y, RenderContext.mcc$textColor(argb), shadow);
        RenderContext.mcc$leaveColor(org.kylebeep.legacyconnector.core.LegacyText.colorAfter(text, argb, colorCode));
        return end;
    }

    /** The line goes into the display list being compiled, in the font of the moment; where it ends is known without drawing. */
    private int mcc$listed(String raw, int x, int y, int color, boolean shadow) {
        String text = org.kylebeep.legacyconnector.core.LegacyText.knownCodes(LegacyText.stripLine(raw));
        boolean unicode = unicodeFlag;
        org.kylebeep.legacyconnector.v1_7_10.client.DisplayLists.whole(() -> {
            boolean now = unicodeFlag;
            unicodeFlag = unicode;
            try {
                mcc$drawLine(text, x, y, color, shadow);
            } finally {
                unicodeFlag = now;
            }
        });
        return x + getStringWidth(text) + (shadow ? 1 : 0);
    }

    /** One line in the game's own font, colours and styles by its codes. */
    private int mcc$drawModern(String text, int x, int y, int argb, boolean shadow) {
        var gui = RenderContext.gui();
        if (unicodeFlag && font() != null) {
            var seq = mcc$unicode(text);
            if (gui != null) return RenderContext.mcc$drawString(gui, font(), seq, x, y, argb, shadow);
            var pose = RenderContext.pose();
            if (pose == null) return x + getStringWidth(text);
            return font().drawInBatch(seq, x, y, argb, shadow, pose.last().pose(), RenderContext.buffers(),
                    RenderContext.depthTest() ? Font.DisplayMode.NORMAL : Font.DisplayMode.SEE_THROUGH, 0, RenderContext.vertexLight());
        }
        if (gui != null) return RenderContext.mcc$drawString(gui, font(), text, x, y, argb, shadow);
        var pose = RenderContext.pose();
        if (pose == null) return x + getStringWidth(text);
        // text in the world (Thaumcraft's aspect amounts over a jar, labels): drawn with the legacy matrix, as 1.7.10
        // did; without depth testing it shows through blocks
        return font().drawInBatch(text, x, y, argb, shadow, pose.last().pose(), RenderContext.buffers(),
                RenderContext.depthTest() ? Font.DisplayMode.NORMAL : Font.DisplayMode.SEE_THROUGH, 0, RenderContext.vertexLight());
    }

    public int drawString(String text, int x, int y, int color, boolean shadow) {
        enableAlpha(); // as 1.7.10 did first, whatever the text
        if (text == null) return 0;
        if (!mcc$bitmap) {
            if (org.kylebeep.legacyconnector.v1_7_10.client.DisplayLists.recording()) return mcc$listed(text, x, y, color, shadow);
            // DragonAPI's font keys (the text of another font; DelegateFontRenderer hands keyed strings it has no font
            // for to this one) are not drawn: see LegacyText
            return mcc$drawLine(org.kylebeep.legacyconnector.core.LegacyText.knownCodes(LegacyText.stripLine(text)), x, y, color, shadow);
        }
        resetStyles();
        int end;
        if (shadow) {
            end = renderString(text, x + 1, y + 1, color, true);
            end = Math.max(end, renderString(text, x, y, color, false));
        } else {
            end = renderString(text, x, y, color, false);
        }
        return end;
    }

    /** Right-to-left text in visual order (Arabic shaping, bidi reordering), as 1.7.10 did for bidi languages. */
    protected String bidiReorder(String text) {
        try {
            // ICU lives in its own class: no ICU type in this class's code (absent on a dedicated server, see BidiText)
            return org.kylebeep.legacyconnector.core.client.BidiText.reorder(text);
        } catch (LinkageError e) {
            return text;
        }
    }

    protected void resetStyles() {
        randomStyle = false;
        boldStyle = false;
        italicStyle = false;
        underlineStyle = false;
        strikethroughStyle = false;
    }

    private void renderStringAtPos(String text, boolean shadow) {
        mcc$ensureFont();
        for (int i = 0; i < text.length(); ++i) {
            char c = text.charAt(i);
            if (c == 167 && i + 1 < text.length()) {
                int code = "0123456789abcdefklmnor".indexOf(Character.toLowerCase(text.charAt(i + 1)));
                if (code < 16) {
                    resetStyles();
                    if (code < 0 || code > 15) code = 15;
                    if (shadow) code += 16;
                    int rgb = colorCode[code];
                    textColor = rgb;
                    setColor((rgb >> 16) / 255.0F, (rgb >> 8 & 255) / 255.0F, (rgb & 255) / 255.0F, alpha);
                } else if (code == 16) {
                    randomStyle = true;
                } else if (code == 17) {
                    boldStyle = true;
                } else if (code == 18) {
                    strikethroughStyle = true;
                } else if (code == 19) {
                    underlineStyle = true;
                } else if (code == 20) {
                    italicStyle = true;
                } else if (code == 21) {
                    resetStyles();
                    setColor(red, blue, green, alpha);
                }
                ++i;
                continue;
            }
            int index = CHARS.indexOf(c);
            if (randomStyle && index != -1) {
                int other;
                do {
                    other = fontRandom.nextInt(charWidth.length);
                } while (charWidth[index] != charWidth[other]);
                index = other;
            }
            float off = unicodeFlag ? 0.5F : 1.0F;
            boolean shift = (c == 0 || index == -1 || unicodeFlag) && shadow;
            if (shift) {
                posX -= off;
                posY -= off;
            }
            float advance = renderCharAtPos(index, c, italicStyle);
            if (shift) {
                posX += off;
                posY += off;
            }
            if (boldStyle) {
                posX += off;
                if (shift) {
                    posX -= off;
                    posY -= off;
                }
                renderCharAtPos(index, c, italicStyle);
                posX -= off;
                if (shift) {
                    posX += off;
                    posY += off;
                }
                ++advance;
            }
            doDraw(advance);
        }
    }

    /** Draws the strikethrough/underline of a glyph and advances the pen (Forge's hook). */
    protected void doDraw(float advance) {
        Tessellator t = Tessellator.mcc$get$instance();
        if (strikethroughStyle) {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            t.startDrawingQuads();
            t.addVertex(posX, posY + FONT_HEIGHT / 2, 0.0D);
            t.addVertex(posX + advance, posY + FONT_HEIGHT / 2, 0.0D);
            t.addVertex(posX + advance, posY + FONT_HEIGHT / 2 - 1.0F, 0.0D);
            t.addVertex(posX, posY + FONT_HEIGHT / 2 - 1.0F, 0.0D);
            t.draw();
            GL11.glEnable(GL11.GL_TEXTURE_2D);
        }
        if (underlineStyle) {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            t.startDrawingQuads();
            int lead = underlineStyle ? -1 : 0;
            t.addVertex(posX + lead, posY + FONT_HEIGHT, 0.0D);
            t.addVertex(posX + advance, posY + FONT_HEIGHT, 0.0D);
            t.addVertex(posX + advance, posY + FONT_HEIGHT - 1.0F, 0.0D);
            t.addVertex(posX + lead, posY + FONT_HEIGHT - 1.0F, 0.0D);
            t.draw();
            GL11.glEnable(GL11.GL_TEXTURE_2D);
        }
        posX += (int) advance;
    }

    private int renderStringAligned(String text, int x, int y, int width, int color, boolean shadow) {
        if (bidiFlag) x = x + width - getStringWidth(bidiReorder(text));
        return renderString(text, x, y, color, shadow);
    }

    /** Draws one run of text at (x, y) in the colour; returns the pen position after it. */
    protected int renderString(String text, int x, int y, int color, boolean shadow) {
        if (text == null) return 0;
        if (!mcc$bitmap) return drawString(text, x, y, color, shadow);
        if (bidiFlag) text = bidiReorder(text);
        if ((color & 0xFC000000) == 0) color |= 0xFF000000;
        if (shadow) color = (color & 0xFCFCFC) >> 2 | color & 0xFF000000;
        red = (color >> 16 & 255) / 255.0F;
        blue = (color >> 8 & 255) / 255.0F;
        green = (color & 255) / 255.0F;
        alpha = (color >> 24 & 255) / 255.0F;
        setColor(red, blue, green, alpha);
        posX = x;
        posY = y;
        renderStringAtPos(text, shadow);
        return (int) posX;
    }

    public int getStringWidth(String text) {
        if (text == null) return 0;
        if (!mcc$bitmap) {
            if (font() == null) return approximateWidth(LegacyText.stripLine(text));
            if (unicodeFlag) return font().width(mcc$unicode(LegacyText.stripLine(text)));
            return font().width(LegacyText.stripLine(text));
        }
        int width = 0;
        boolean bold = false;
        for (int i = 0; i < text.length(); ++i) {
            char c = text.charAt(i);
            int w = getCharWidth(c);
            if (w < 0 && i < text.length() - 1) {
                ++i;
                c = text.charAt(i);
                if (c != 'l' && c != 'L') {
                    if (c == 'r' || c == 'R') bold = false;
                } else {
                    bold = true;
                }
                w = 0;
            }
            width += w;
            if (bold && w > 0) ++width;
        }
        return width;
    }

    public int getCharWidth(char c) {
        // 1.7.10 gave control characters no width (their glyph_sizes entries are empty)
        if (!mcc$bitmap) return c == 167 ? -1 : LegacyText.isControl(c, true) ? 0 : font() == null ? approximateWidth(String.valueOf(c))
                : unicodeFlag ? font().width(mcc$unicode(String.valueOf(c))) : font().width(String.valueOf(c));
        mcc$ensureFont();
        if (c == 167) return -1;
        if (c == 32) return 4;
        int index = CHARS.indexOf(c);
        if (c > 0 && index != -1 && !unicodeFlag) return charWidth[index];
        if (glyphWidth[c] != 0) {
            int start = glyphWidth[c] >>> 4;
            int end = glyphWidth[c] & 15;
            if (end > 7) {
                end = 15;
                start = 0;
            }
            ++end;
            return (end - start) / 2 + 1;
        }
        return 0;
    }

    public String trimStringToWidth(String text, int width) {
        return trimStringToWidth(text, width, false);
    }

    public String trimStringToWidth(String text, int width, boolean reverse) {
        if (!mcc$bitmap) {
            text = LegacyText.stripLine(text);
            if (font() == null) return text;
            if (text.indexOf(167) < 0) {
                if (!reverse) return font().getSplitter().plainHeadByWidth(text, width, mcc$style());
                String r = new StringBuilder(text).reverse().toString();
                return new StringBuilder(font().getSplitter().plainHeadByWidth(r, width, mcc$style())).reverse().toString();
            }
            // the modern font's trimming counts the codes of the formatting as characters: 1.7.10's own loop
        }
        StringBuilder out = new StringBuilder();
        int used = 0;
        int start = reverse ? text.length() - 1 : 0;
        int step = reverse ? -1 : 1;
        boolean format = false, bold = false;
        for (int i = start; i >= 0 && i < text.length() && used < width; i += step) {
            char c = text.charAt(i);
            int w = getCharWidth(c);
            if (format) {
                format = false;
                if (c != 'l' && c != 'L') {
                    if (c == 'r' || c == 'R') bold = false;
                } else {
                    bold = true;
                }
            } else if (w < 0) {
                format = true;
            } else {
                used += w;
                if (bold) ++used;
            }
            if (used > width) break;
            if (reverse) out.insert(0, c);
            else out.append(c);
        }
        return out.toString();
    }

    private static String trimStringNewline(String text) {
        while (text != null && text.endsWith("\n")) text = text.substring(0, text.length() - 1);
        return text;
    }

    public void drawSplitString(String text, int x, int y, int width, int color) {
        if (!mcc$bitmap) {
            for (Object line : listFormattedStringToWidth(text, width)) {
                drawString((String) line, x, y, color);
                y += FONT_HEIGHT;
            }
            return;
        }
        resetStyles();
        textColor = color;
        text = trimStringNewline(text);
        for (Object line : listFormattedStringToWidth(text, width)) {
            renderStringAligned((String) line, x, y, width, textColor, false);
            y += FONT_HEIGHT;
        }
    }

    public int splitStringWidth(String text, int width) {
        return FONT_HEIGHT * listFormattedStringToWidth(text, width).size();
    }

    public List listFormattedStringToWidth(String text, int width) {
        return Arrays.asList(wrapFormattedStringToWidth(mcc$bitmap ? text : LegacyText.strip(text), width).split("\n"));
    }

    /** Line breaks where the text gets wider than {@code width}; each further line starts with the formatting codes in force at the end of the one before. */
    public String wrapFormattedStringToWidth(String text, int width) {
        StringBuilder out = new StringBuilder();
        while (true) {
            int cut = sizeStringToWidth(text, width);
            if (text.length() <= cut) return out.append(text).toString();
            String head = text.substring(0, cut);
            char c = text.charAt(cut);
            boolean space = c == ' ' || c == '\n';
            String rest = getFormatFromString(head) + text.substring(cut + (space ? 1 : 0));
            if (rest.length() >= text.length()) {
                // not one character fits: 1.7.10 called itself until the stack was full; here the line takes one
                if (cut + 1 == text.length()) return out.append(text).toString();
                head = text.substring(0, cut + 1);
                rest = getFormatFromString(head) + text.substring(cut + 1);
            }
            out.append(head).append('\n');
            text = rest;
        }
    }

    private int sizeStringToWidth(String text, int width) {
        int len = text.length();
        int used = 0, i = 0, lastSpace = -1;
        for (boolean bold = false; i < len; ++i) {
            char c = text.charAt(i);
            switch (c) {
                case '\n' -> --i;
                case 167 -> {
                    if (i < len - 1) {
                        ++i;
                        char f = text.charAt(i);
                        if (f != 'l' && f != 'L') {
                            if (f == 'r' || f == 'R' || isFormatColor(f)) bold = false;
                        } else {
                            bold = true;
                        }
                    }
                }
                default -> {
                    if (c == ' ') lastSpace = i;
                    used += getCharWidth(c);
                    if (bold) ++used;
                }
            }
            if (c == '\n') {
                ++i;
                lastSpace = i;
                break;
            }
            if (used > width) break;
        }
        return i != len && lastSpace != -1 && lastSpace < i ? lastSpace : i;
    }

    private static boolean isFormatColor(char c) {
        return c >= '0' && c <= '9' || c >= 'a' && c <= 'f' || c >= 'A' && c <= 'F';
    }

    private static boolean isFormatSpecial(char c) {
        return c >= 'k' && c <= 'o' || c >= 'K' && c <= 'O' || c == 'r' || c == 'R';
    }

    /** The colour and style codes in effect at the end of the text (carried onto the next wrapped line). */
    public static String getFormatFromString(String text) {
        String format = "";
        int i = -1;
        int len = text.length();
        while ((i = text.indexOf(167, i + 1)) != -1) {
            if (i < len - 1) {
                char c = text.charAt(i + 1);
                if (isFormatColor(c)) format = "§" + c;
                else if (isFormatSpecial(c)) format = format + "§" + c;
            }
        }
        return format;
    }

    public boolean getUnicodeFlag() {
        return unicodeFlag;
    }

    public void setUnicodeFlag(boolean flag) {
        this.unicodeFlag = flag;
    }

    public boolean getBidiFlag() {
        return bidiFlag;
    }

    public void setBidiFlag(boolean flag) {
        this.bidiFlag = flag;
    }

    /** Forge hooks of the bitmap renderer. */
    protected void setColor(float r, float g, float b, float a) {
        GL11.glColor4f(r, g, b, a);
    }

    protected void enableAlpha() {
        GL11.glEnable(GL11.GL_ALPHA_TEST);
    }

    protected void bindTexture(ResourceLocation location) {
        if (location == null) return;
        (renderEngine != null ? renderEngine : TextureManager.INSTANCE).bindTexture(location);
    }

    protected InputStream getResourceInputStream(ResourceLocation location) throws IOException {
        return legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().getResourceManager().getResource(location).getInputStream();
    }

    static Component literal(String s) {
        return LegacyText.literal(s);
    }
}
