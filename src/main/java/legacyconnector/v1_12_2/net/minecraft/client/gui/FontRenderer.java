package legacyconnector.v1_12_2.net.minecraft.client.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import net.minecraft.client.gui.Font;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * 1.12.2 font renderer drawn with the modern font, which understands the same {@code §} formatting codes. In a GUI it draws through the
 * active {@code GuiGraphics}; elsewhere (text over blocks and entities) with the legacy matrix of the render context. Widths and wrapping
 * use the modern font's metrics, which match the 1.12 glyph widths of the default font.
 */
public class FontRenderer implements legacyconnector.v1_12_2.net.minecraft.client.resources.IResourceManagerReloadListener {
    /** The game's own. */
    public static final FontRenderer mcc$INSTANCE;

    public int FONT_HEIGHT = 9;
    public Random fontRandom = new Random();
    protected int[] colorCode = legacyColors();
    protected int[] charWidth = new int[256];
    protected byte[] glyphWidth = new byte[65536];
    /** The 256 glyph pages of the unicode font ({@code textures/font/unicode_page_XX.png}). */
    public static final ResourceLocation[] UNICODE_PAGE_LOCATIONS = new ResourceLocation[256];

    static {
        for (int page = 0; page < UNICODE_PAGE_LOCATIONS.length; page++) {
            UNICODE_PAGE_LOCATIONS[page] = new ResourceLocation(String.format("textures/font/unicode_page_%02x.png", page));
        }
        mcc$INSTANCE = mcc$gameFont();
    }

    protected ResourceLocation locationFontTexture = new ResourceLocation("textures/font/ascii.png");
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

    /** Mods' own font renderers are built through the 1.12 constructor below; this one is the game font's. */
    public FontRenderer() {
    }

    /**
     * 1.12's constructor: a font sheet, the texture manager and the unicode flag. A renderer on a sheet of its own (another alphabet)
     * draws the sheet's glyphs and measures them as 1.12 did; one on the game's sheet draws with the game font.
     */
    public FontRenderer(legacyconnector.v1_12_2.net.minecraft.client.settings.GameSettings gameSettingsIn, ResourceLocation location,
            legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureManager textureManagerIn, boolean unicode) {
        if (location != null) this.locationFontTexture = location;
        this.unicodeFlag = unicode;
    }

    /** Through the constructor and with the arguments 1.12 used, where mods' code in that constructor sees the game's renderer too. */
    private static FontRenderer mcc$gameFont() {
        legacyconnector.v1_12_2.net.minecraft.client.settings.GameSettings settings = null;
        legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureManager textures = null;
        var dist = net.neoforged.fml.loading.FMLEnvironment.dist;
        if (dist != null && dist.isClient() && net.minecraft.client.Minecraft.getInstance() != null) {
            var mc = legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft();
            settings = legacyconnector.v1_12_2.net.minecraft.client.Minecraft.mcc$get$gameSettings(mc);
            textures = mc == null ? null : mc.getTextureManager();
        }
        return new FontRenderer(settings, new ResourceLocation("textures/font/ascii.png"), textures, false);
    }

    private static int[] legacyColors() {
        int[] out = new int[32];
        for (int i = 0; i < 32; i++) {
            int j = (i >> 3 & 1) * 85;
            int r = (i >> 2 & 1) * 170 + j;
            int g = (i >> 1 & 1) * 170 + j;
            int b = (i & 1) * 170 + j;
            if (i == 6) r += 85;
            if (i >= 16) {
                r /= 4;
                g /= 4;
                b /= 4;
            }
            out[i] = (r & 255) << 16 | (g & 255) << 8 | b & 255;
        }
        return out;
    }

    private static Font font() {
        var game = net.minecraft.client.Minecraft.getInstance();
        return game == null ? null : game.font;
    }

    /**
     * Text in the unicode font, which a renderer with the unicode flag set drew with: its glyphs are narrower, and mods set the flag to fit more text
     * on a page (Botania's lexicon ran off the page in the default font).
     */
    private static net.minecraft.network.chat.Component mcc$uniform(String text) {
        return net.minecraft.network.chat.Component.literal(text).withStyle(mcc$uniformStyle());
    }

    private static net.minecraft.network.chat.Style mcc$uniformStyle() {
        return net.minecraft.network.chat.Style.EMPTY.withFont(net.minecraft.client.Minecraft.UNIFORM_FONT);
    }

    /**
     * 1.12 read the sheet's glyph widths and the unicode glyph sizes again here. Drawing with the game font does not use them, but mods
     * read both arrays by reflection to lay out text with renderers of their own (some keep references to them
     * and would draw every glyph 0 wide while they are empty), so they are filled in place.
     */
    @Override
    public void onResourceManagerReload(legacyconnector.v1_12_2.net.minecraft.client.resources.IResourceManager manager) {
        if (!net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return;
        mcc$sheetRead = false;
        mcc$readSheet();
        try (var in = net.minecraft.client.Minecraft.getInstance().getResourceManager()
                .open(net.minecraft.resources.ResourceLocation.withDefaultNamespace("font/glyph_sizes.bin"))) {
            in.readNBytes(glyphWidth, 0, glyphWidth.length);
        } catch (java.io.IOException | RuntimeException e) {
            byte[] sizes = org.kylebeep.legacyconnector.v1_7_10.client.LegacyFontPages.glyphSizes();
            if (sizes != null) System.arraycopy(sizes, 0, glyphWidth, 0, Math.min(sizes.length, glyphWidth.length));
        }
    }

    public int drawStringWithShadow(String text, float x, float y, int color) {
        return drawString(text, x, y, color, true);
    }

    public int drawString(String text, int x, int y, int color) {
        return drawString(text, (float) x, (float) y, color, false);
    }

    public int drawString(String text, float x, float y, int color, boolean dropShadow) {
        enableAlpha(); // as 1.12 did first, whatever the text: glyph sheets drawn with it off are solid, and what is drawn next has it on
        if (text == null) return 0;
        if (mcc$perCharacter()) {
            // 1.12: the shadow pass one pixel down and right, then the text, both through renderString
            resetStyles();
            int end = 0;
            if (dropShadow) end = renderString(text, x + 1.0F, y + 1.0F, color, true);
            return Math.max(end, renderString(text, x, y, color, false));
        }
        return mcc$drawModern(text, x, y, color, dropShadow);
    }

    protected void enableAlpha() {
        legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.enableAlpha();
    }

    /** The run goes into the display list being compiled, in the font of the moment; where it ends is known without drawing. */
    private int mcc$listed(String text, float x, float y, int color, boolean dropShadow) {
        boolean unicode = unicodeFlag;
        org.kylebeep.legacyconnector.v1_7_10.client.DisplayLists.whole(() -> {
            boolean now = unicodeFlag;
            unicodeFlag = unicode;
            try {
                mcc$drawModern(text, x, y, color, dropShadow);
            } finally {
                unicodeFlag = now;
            }
        });
        return (int) x + getStringWidth(text) + (dropShadow ? 1 : 0);
    }

    /** One run of text drawn with the modern font (the whole string at once). */
    private int mcc$drawModern(String text, float x, float y, int color, boolean dropShadow) {
        if (org.kylebeep.legacyconnector.v1_7_10.client.DisplayLists.recording()) return mcc$listed(text, x, y, color, dropShadow);
        if (bidiFlag) text = bidiReorder(text);
        text = org.kylebeep.legacyconnector.core.LegacyText.knownCodes(text);
        // legacy colours had no alpha; 0 alpha meant opaque
        int argb = (color & 0xFC000000) == 0 ? color | 0xFF000000 : color;
        int end = mcc$drawRun(text, x, y, argb, dropShadow);
        legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.mcc$leaveColor(org.kylebeep.legacyconnector.core.LegacyText.colorAfter(text, argb, colorCode));
        return end;
    }

    /** The run in exactly this colour (an alpha the old alpha test did not let through draws nothing); the current colour stays. */
    private int mcc$drawRun(String text, float x, float y, int color, boolean dropShadow) {
        int argb = RenderContext.mcc$textColor(color);
        if (argb >>> 24 < 26) return (int) x + getStringWidth(text);
        var gui = RenderContext.gui();
        // a screen that disabled the depth test draws over what it drew before (Botania's tooltip box is at z=300, its text at z=0)
        // text with colours a mod's own renderer decodes (three private-use characters): decoded here, not drawn as boxes
        var styled = org.kylebeep.legacyconnector.core.PrivateUseColors.styled(text, unicodeFlag ? mcc$uniformStyle() : net.minecraft.network.chat.Style.EMPTY);
        if (gui != null) return styled != null ? RenderContext.mcc$drawString(gui, font(), styled.getVisualOrderText(), x, y, argb, dropShadow)
                : RenderContext.mcc$drawString(gui, font(), text, x, y, argb, dropShadow);
        var pose = RenderContext.pose();
        if (pose == null) return (int) x + getStringWidth(text);
        // text in the world (labels over blocks): drawn with the legacy matrix; without depth testing it shows through blocks
        var mode = RenderContext.depthTest() ? Font.DisplayMode.NORMAL : Font.DisplayMode.SEE_THROUGH;
        if (styled != null) return font().drawInBatch(styled, x, y, argb, dropShadow, pose.last().pose(), RenderContext.buffers(), mode, 0, RenderContext.vertexLight());
        return font().drawInBatch(text, x, y, argb, dropShadow, pose.last().pose(), RenderContext.buffers(),
                mode, 0, RenderContext.vertexLight());
    }

    /**
     * Draws one run of text and returns the pen position after it. 1.12: the colour (a shadow is a quarter as bright), the pen, then
     * {@link #renderStringAtPos}; a renderer that does not override the character hooks draws the run with the modern font at once.
     */
    protected int renderString(String text, float x, float y, int color, boolean dropShadow) {
        if (text == null) return 0;
        if (!mcc$perCharacter()) {
            int end = mcc$drawModern(text, x, y, color, dropShadow);
            posX = end;
            posY = y;
            return end;
        }
        if (bidiFlag) text = bidiReorder(text);
        if ((color & 0xFC000000) == 0) color |= 0xFF000000;
        if (dropShadow) color = (color & 0xFCFCFC) >> 2 | color & 0xFF000000;
        red = (color >> 16 & 255) / 255.0F;
        blue = (color >> 8 & 255) / 255.0F;
        green = (color & 255) / 255.0F;
        alpha = (color >> 24 & 255) / 255.0F;
        setColor(red, blue, green, alpha);
        posX = x;
        posY = y;
        renderStringAtPos(text, dropShadow);
        return (int) posX;
    }

    /** 1.12: walks the text, applying {@code §} codes (colours, styles, reset) and drawing each character through {@link #renderChar(char, boolean)}. */
    protected void renderStringAtPos(String text, boolean shadow) {
        if (!mcc$perCharacter()) {
            // renderString calls this in 1.12, so not through it: a mod's renderer may override it with a call back here
            posX = mcc$drawRun(org.kylebeep.legacyconnector.core.LegacyText.knownCodes(text), posX, posY, mcc$color(), shadow);
            return;
        }
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == 167 && i + 1 < text.length()) {
                int code = "0123456789abcdefklmnor".indexOf(Character.toLowerCase(text.charAt(i + 1)));
                if (code < 16) {
                    resetStyles();
                    if (code < 0) code = 15;
                    if (shadow) code += 16;
                    textColor = colorCode[code];
                    setColor((textColor >> 16) / 255.0F, (textColor >> 8 & 255) / 255.0F, (textColor & 255) / 255.0F, alpha);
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
                } else {
                    resetStyles();
                    setColor(red, blue, green, alpha);
                }
                i++;
                continue;
            }
            int index = ASCII.indexOf(c);
            if (randomStyle && index != -1) { // scrambled: another character as wide, each time it is drawn
                int width = getCharWidth(c);
                do {
                    index = fontRandom.nextInt(ASCII.length());
                    c = ASCII.charAt(index);
                } while (width != getCharWidth(c));
            }
            float offset = index == -1 || unicodeFlag ? 0.5F : 1.0F;
            boolean shift = (c == 0 || index == -1 || unicodeFlag) && shadow;
            if (shift) {
                posX -= offset;
                posY -= offset;
            }
            float advance = renderChar(c, italicStyle);
            if (shift) {
                posX += offset;
                posY += offset;
            }
            if (boldStyle) {
                posX += offset;
                if (shift) {
                    posX -= offset;
                    posY -= offset;
                }
                renderChar(c, italicStyle);
                posX -= offset;
                if (shift) {
                    posX += offset;
                    posY += offset;
                }
                advance++;
            }
            doDraw(advance);
        }
    }

    /** 1.12's index of a character on the ASCII sheet ({@code textures/font/ascii.png}), -1 for one drawn from a unicode page. */
    private static final String ASCII = "\u00c0\u00c1\u00c2\u00c8\u00ca\u00cb\u00cd\u00d3\u00d4\u00d5\u00da\u00df\u00e3\u00f5\u011f\u0130\u0131\u0152\u0153\u015e\u015f\u0174\u0175\u017e\u0207\u0000\u0000\u0000\u0000\u0000\u0000\u0000"
            + " !\"#$%&'()*+,-./0123456789:;<=>?@ABCDEFGHIJKLMNOPQRSTUVWXYZ[\\]^_`abcdefghijklmnopqrstuvwxyz{|}~\u0000"
            + "\u00c7\u00fc\u00e9\u00e2\u00e4\u00e0\u00e5\u00e7\u00ea\u00eb\u00e8\u00ef\u00ee\u00ec\u00c4\u00c5\u00c9\u00e6\u00c6\u00f4\u00f6\u00f2\u00fb\u00f9\u00ff\u00d6\u00dc\u00f8\u00a3\u00d8\u00d7\u0192"
            + "\u00e1\u00ed\u00f3\u00fa\u00f1\u00d1\u00aa\u00ba\u00bf\u00ae\u00ac\u00bd\u00bc\u00a1\u00ab\u00bb\u2591\u2592\u2593\u2502\u2524\u2561\u2562\u2556\u2555\u2563\u2551\u2557\u255d\u255c\u255b\u2510"
            + "\u2514\u2534\u252c\u251c\u2500\u253c\u255e\u255f\u255a\u2554\u2569\u2566\u2560\u2550\u256c\u2567\u2568\u2564\u2565\u2559\u2558\u2552\u2553\u256b\u256a\u2518\u250c\u2588\u2584\u258c\u2590\u2580"
            + "\u03b1\u03b2\u0393\u03c0\u03a3\u03c3\u03bc\u03c4\u03a6\u0398\u03a9\u03b4\u221e\u2205\u2208\u2229\u2261\u00b1\u2265\u2264\u2320\u2321\u00f7\u2248\u00b0\u2219\u00b7\u221a\u207f\u00b2\u25a0\u0000";

    /** The ASCII sheet's glyph at {@code index} (1.12 passed the sheet index, not the character). */
    protected float renderDefaultChar(int index, boolean italic) {
        if (index < 0 || index >= ASCII.length()) return 0.0F;
        if (mcc$ownSheet()) return Sheet.glyph(this, index, italic);
        return mcc$char(ASCII.charAt(index), italic);
    }

    /** True when this renderer was built on a font sheet other than the game's ASCII sheet. */
    private boolean mcc$ownSheet() {
        var loc = locationFontTexture;
        return loc != null && !("minecraft".equals(loc.getNamespace()) && "textures/font/ascii.png".equals(loc.getPath()));
    }

    private boolean mcc$sheetRead;

    /** 1.12's {@code readFontTexture}, once: each glyph's width is its last column with an opaque pixel. */
    private void mcc$readSheet() {
        if (mcc$sheetRead) return;
        mcc$sheetRead = true;
        try {
            Sheet.widths(this, charWidth);
        } catch (Exception | LinkageError e) {
            for (int i = 0; i < 256; i++) charWidth[i] = mcc$defaultWidth(i < ASCII.length() ? ASCII.charAt(i) : ' ');
        }
    }

    /** Client-only drawing of a renderer's own font sheet. */
    @net.neoforged.api.distmarker.OnlyIn(net.neoforged.api.distmarker.Dist.CLIENT)
    private static final class Sheet {
        static void widths(FontRenderer r, int[] charWidth) throws java.io.IOException {
            var res = net.minecraft.client.Minecraft.getInstance().getResourceManager().getResourceOrThrow(r.locationFontTexture.mcc$modern());
            try (var in = res.open(); var image = com.mojang.blaze3d.platform.NativeImage.read(in)) {
                int w = image.getWidth(), h = image.getHeight();
                int[] pixels = new int[w * h];
                // NativeImage is ABGR: alpha is the top byte, which is all the measurement looks at
                for (int y = 0; y < h; y++) {
                    for (int x = 0; x < w; x++) pixels[x + y * w] = image.getPixelRGBA(x, y);
                }
                org.kylebeep.legacyconnector.core.client.LegacyFontWidths.measure(pixels, w, h, charWidth);
            }
        }

        /** 1.12's {@code renderDefaultChar} quad from the sheet, at the pen, in the current colour. */
        static float glyph(FontRenderer r, int index, boolean italic) {
            r.mcc$readSheet();
            int width = r.charWidth[index];
            var gui = RenderContext.gui();
            org.joml.Matrix4f matrix;
            net.minecraft.client.renderer.MultiBufferSource buffers;
            int light;
            if (gui != null) {
                RenderContext.mcc$tint(gui);
                matrix = gui.pose().last().pose();
                buffers = gui.bufferSource();
                light = net.minecraft.client.renderer.LightTexture.FULL_BRIGHT;
            } else {
                var pose = RenderContext.pose();
                if (pose == null || RenderContext.buffers() == null) return width;
                matrix = pose.last().pose();
                buffers = RenderContext.buffers();
                light = RenderContext.vertexLight();
            }
            var vc = buffers.getBuffer(net.minecraft.client.renderer.RenderType.text(r.locationFontTexture.mcc$modern()));
            float u = index % 16 * 8, v = index / 16 * 8, k = italic ? 1.0F : 0.0F, f = width - 0.01F;
            int color = gui != null ? -1 : r.mcc$color(); // in a screen the GL colour multiplies what is drawn
            float x = r.posX, y = r.posY;
            vc.addVertex(matrix, x + k, y, 0.0F).setColor(color).setUv(u / 128.0F, v / 128.0F).setLight(light);
            vc.addVertex(matrix, x - k, y + 7.99F, 0.0F).setColor(color).setUv(u / 128.0F, (v + 7.99F) / 128.0F).setLight(light);
            vc.addVertex(matrix, x + f - 1.0F - k, y + 7.99F, 0.0F).setColor(color).setUv((u + f - 1.0F) / 128.0F, (v + 7.99F) / 128.0F).setLight(light);
            vc.addVertex(matrix, x + f - 1.0F + k, y, 0.0F).setColor(color).setUv((u + f - 1.0F) / 128.0F, v / 128.0F).setLight(light);
            return width;
        }
    }

    protected float renderUnicodeChar(char ch, boolean italic) {
        return mcc$char(ch, italic);
    }

    /** Draws one character at the pen position and returns its advance (1.12: spaces, then the ASCII sheet or a unicode page). */
    protected float renderChar(char ch, boolean italic) {
        if (ch == 160 || ch == ' ') return 4.0F;
        int index = ASCII.indexOf(ch);
        return index != -1 && !unicodeFlag ? renderDefaultChar(index, italic) : renderUnicodeChar(ch, italic);
    }

    /** Forge: after a character, the underline and strikethrough of its advance (in the current colour), then the pen moves on. */
    protected void doDraw(float f) {
        int color = mcc$color();
        if (strikethroughStyle) Gui.mcc$box((int) posX, (int) (posY + FONT_HEIGHT / 2.0F), (int) (posX + f), (int) (posY + FONT_HEIGHT / 2.0F) + 1, color);
        if (underlineStyle) Gui.mcc$box((int) posX - 1, (int) (posY + FONT_HEIGHT), (int) (posX + f), (int) (posY + FONT_HEIGHT) + 1, color);
        posX += (float) (int) f;
    }

    /** The current colour: 1.12 drew glyphs in the GL colour, which a renderer may change per character ({@link #setColor}, GlStateManager.color). */
    private int mcc$color() {
        return RenderContext.mcc$currentColor();
    }

    /** One character of the game's font at the pen, slanted if asked, and its advance (a slanted one is no wider). */
    private float mcc$char(char ch, boolean italic) {
        boolean bidi = bidiFlag;
        bidiFlag = false; // the run was put in order already; the style's code must stay in front
        try {
            mcc$drawRun(mcc$slanted(ch, italic), posX, posY, mcc$color(), false);
        } finally {
            bidiFlag = bidi;
        }
        return getCharWidth(ch);
    }

    /** The character as the modern font is given it: a slanted one behind the code for italic. */
    public static String mcc$slanted(char ch, boolean italic) {
        return italic ? "\u00a7o" + ch : String.valueOf(ch);
    }

    private float renderChar(char ch) {
        return mcc$char(ch, false);
    }

    private static final java.util.Map<Class<?>, Boolean> PER_CHARACTER = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * A mod's renderer that overrides how characters, runs or their lines are drawn (colours carried by marker characters, a glyph
     * sheet of its own) draws through 1.12's character loop so its overrides run; the game's renderer draws runs at once.
     */
    private boolean mcc$perCharacter() {
        if (mcc$ownSheet()) return true;
        Class<?> type = getClass();
        if (type == FontRenderer.class) return false;
        return PER_CHARACTER.computeIfAbsent(type, t -> mcc$overrides(t, "renderChar", char.class, boolean.class)
                || mcc$overrides(t, "renderDefaultChar", int.class, boolean.class) || mcc$overrides(t, "renderUnicodeChar", char.class, boolean.class)
                || mcc$overrides(t, "renderStringAtPos", String.class, boolean.class) || mcc$overrides(t, "renderString", String.class, float.class, float.class, int.class, boolean.class)
                || mcc$overrides(t, "doDraw", float.class) || mcc$overrides(t, "setColor", float.class, float.class, float.class, float.class));
    }

    private static boolean mcc$overrides(Class<?> type, String name, Class<?>... params) {
        for (Class<?> c = type; c != null && c != FontRenderer.class; c = c.getSuperclass()) {
            try {
                c.getDeclaredMethod(name, params);
                return true;
            } catch (NoSuchMethodException e) {
                // keep looking up the hierarchy
            }
        }
        return false;
    }

    protected void resetStyles() {
        randomStyle = false;
        boldStyle = false;
        italicStyle = false;
        underlineStyle = false;
        strikethroughStyle = false;
    }

    /** Sets the colour glyphs are drawn in (1.12's GL colour); the run's own colour stays in {@code red}/{@code blue}/{@code green} for {@code §r}. */
    protected void setColor(float r, float g, float b, float a) {
        legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.color(r, g, b, a);
    }

    protected void bindTexture(ResourceLocation location) {
        RenderContext.bindTexture(location.mcc$modern());
    }

    private String bidiReorder(String text) {
        try {
            java.text.Bidi bidi = new java.text.Bidi(text, java.text.Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT);
            if (!bidi.isMixed() && bidi.isLeftToRight()) return text;
            StringBuilder sb = new StringBuilder();
            for (int run = bidi.getRunCount() - 1; run >= 0; run--) {
                String part = text.substring(bidi.getRunStart(run), bidi.getRunLimit(run));
                sb.append((bidi.getRunLevel(run) & 1) == 1 ? new StringBuilder(part).reverse() : part);
            }
            return sb.toString();
        } catch (RuntimeException e) {
            return text;
        }
    }

    public int getStringWidth(String text) {
        if (text == null) return 0;
        // colours a mod's own renderer decodes take no room, also when the mod measures their characters one by one to wrap a line
        text = org.kylebeep.legacyconnector.core.PrivateUseColors.strip(text);
        if (font() == null) {
            int width = 0;
            for (int i = 0; i < text.length(); i++) {
                char c = text.charAt(i);
                if (c == 167 && i + 1 < text.length()) {
                    i++; // a formatting code has no width
                    continue;
                }
                width += mcc$defaultWidth(c);
            }
            return width;
        }
        if (mcc$ownSheet()) {
            int width = 0;
            boolean bold = false;
            for (int i = 0; i < text.length(); i++) {
                char c = text.charAt(i);
                int w = getCharWidth(c);
                if (w < 0 && i + 1 < text.length()) {
                    char code = Character.toLowerCase(text.charAt(++i));
                    if (code == 'l') bold = true;
                    else if (code == 'r') bold = false;
                    w = 0;
                }
                width += w;
                if (bold && w > 0) width++;
            }
            return width;
        }
        return unicodeFlag ? font().width(mcc$uniform(text)) : font().width(text);
    }

    public int getCharWidth(char character) {
        if (character == 167) return -1;
        if (character == ' ') return 4;
        if (org.kylebeep.legacyconnector.core.PrivateUseColors.channel(character)) return 0;
        int sheetIndex = mcc$ownSheet() && !unicodeFlag ? ASCII.indexOf(character) : -1;
        if (sheetIndex >= 0) {
            mcc$readSheet();
            return charWidth[sheetIndex];
        }
        // 1.12: a unicode glyph's width from the glyph sizes, which a renderer with a sheet of its own draws by
        int size = mcc$ownSheet() ? glyphWidth[character] & 255 : 0;
        if (size != 0) return ((size & 15) + 1 - (size >>> 4)) / 2 + 1;
        if (font() == null) return mcc$defaultWidth(character);
        // measured here, never through getStringWidth: vanilla's getCharWidth read its width tables, and a mod's renderer that overrides
        // getStringWidth to add up getCharWidth would otherwise recurse until the stack overflows
        String text = String.valueOf(character);
        return unicodeFlag ? font().width(mcc$uniform(text)) : font().width(text);
    }

    /**
     * The default font's advance of a character, for text measured before the modern client has its font (mods build their font
     * renderers and wrap text during init; Immersive Engineering's manual font): vanilla's ASCII widths, 6 for anything else.
     */
    private static int mcc$defaultWidth(char c) {
        if (c == ' ') return 4;
        if ("!',.:;i|".indexOf(c) >= 0) return 2;
        if ("`l".indexOf(c) >= 0) return 3;
        if ("It[]".indexOf(c) >= 0) return 4;
        if ("\"()*<>fk{}".indexOf(c) >= 0) return 5;
        return 6;
    }

    public String trimStringToWidth(String text, int width) {
        return trimStringToWidth(text, width, false);
    }

    public String trimStringToWidth(String text, int width, boolean reverse) {
        if (text == null) return "";
        // the modern font's trimming counts the codes of the formatting as characters
        if (text.indexOf(167) >= 0 || org.kylebeep.legacyconnector.core.PrivateUseColors.any(text)) return mcc$trimByCharacter(text, width, reverse);
        if (unicodeFlag) {
            var splitter = font().getSplitter();
            return reverse ? splitter.plainTailByWidth(text, width, mcc$uniformStyle()) : splitter.plainHeadByWidth(text, width, mcc$uniformStyle());
        }
        return reverse ? font().plainSubstrByWidth(text, width, true) : font().plainSubstrByWidth(text, width);
    }

    /** 1.12's own loop over {@link #getCharWidth}, for text with characters or codes the modern font would give a width. */
    private String mcc$trimByCharacter(String text, int width, boolean reverse) {
        StringBuilder out = new StringBuilder();
        int used = 0;
        boolean code = false, bold = false;
        for (int i = reverse ? text.length() - 1 : 0; i >= 0 && i < text.length() && used < width; i += reverse ? -1 : 1) {
            char c = text.charAt(i);
            int w = getCharWidth(c);
            if (code) {
                code = false;
                if (c == 'l' || c == 'L') bold = true;
                else if (c == 'r' || c == 'R') bold = false;
            } else if (w < 0) {
                code = true;
            } else {
                used += w;
                if (bold) used++;
            }
            if (used > width) break;
            if (reverse) out.insert(0, c);
            else out.append(c);
        }
        return out.toString();
    }

    public void drawSplitString(String str, int x, int y, int wrapWidth, int textColor) {
        resetStyles();
        this.textColor = textColor;
        for (String line : listFormattedStringToWidth(str, wrapWidth)) {
            drawString(line, (float) x, (float) y, textColor, false);
            y += FONT_HEIGHT;
        }
    }

    public int getWordWrappedHeight(String str, int maxLength) {
        return FONT_HEIGHT * listFormattedStringToWidth(str, maxLength).size();
    }

    public void setUnicodeFlag(boolean unicodeFlag) {
        this.unicodeFlag = unicodeFlag;
    }

    public boolean getUnicodeFlag() {
        return unicodeFlag;
    }

    public void setBidiFlag(boolean bidiFlag) {
        this.bidiFlag = bidiFlag;
    }

    public boolean getBidiFlag() {
        return bidiFlag;
    }

    /** Splits text into lines no wider than {@code wrapWidth}, carrying the formatting of each line over to the next (1.12 behaviour). */
    public List<String> listFormattedStringToWidth(String str, int wrapWidth) {
        return str == null ? new ArrayList<>() : java.util.Arrays.asList(wrapFormattedStringToWidth(str, wrapWidth).split("\n"));
    }

    /** The text with a line break wherever a line would get wider than {@code wrapWidth}; each line begins with the formatting the one before ended with. */
    public String wrapFormattedStringToWidth(String str, int wrapWidth) {
        int i = sizeStringToWidth(str, wrapWidth);
        if (str.length() <= i) return str;
        String head = str.substring(0, i);
        char c = str.charAt(i);
        boolean space = c == ' ' || c == '\n';
        String tail = getFormatFromString(head) + str.substring(i + (space ? 1 : 0));
        // nothing fits into a width smaller than one character: 1.12.2 went on until it crashed
        if (i == 0 && tail.length() >= str.length()) return head + "\n" + tail;
        return head + "\n" + wrapFormattedStringToWidth(tail, wrapWidth);
    }

    /** How many characters of {@code str} fit into {@code wrapWidth}, preferring to break at a space or newline. */
    protected int sizeStringToWidth(String str, int wrapWidth) {
        int len = str.length();
        int width = 0;
        int i = 0;
        int lastSpace = -1;
        boolean bold = false;
        for (; i < len; ++i) {
            char c = str.charAt(i);
            switch (c) {
                case '\n' -> {
                    --i;
                }
                case ' ' -> {
                    lastSpace = i;
                    width += getCharWidth(c);
                    if (bold) ++width;
                }
                case 167 -> {
                    if (i < len - 1) {
                        ++i;
                        char f = str.charAt(i);
                        if (f == 'l' || f == 'L') bold = true;
                        else if (f == 'r' || f == 'R' || isFormatColor(f)) bold = false;
                    }
                }
                default -> {
                    width += getCharWidth(c);
                    if (bold) ++width;
                }
            }
            if (c == '\n') {
                ++i;
                lastSpace = i;
                break;
            }
            if (width > wrapWidth) break;
        }
        return i != len && lastSpace != -1 && lastSpace < i ? lastSpace : i;
    }

    private static boolean isFormatColor(char c) {
        return c >= '0' && c <= '9' || c >= 'a' && c <= 'f' || c >= 'A' && c <= 'F';
    }

    private static boolean isFormatSpecial(char c) {
        return c >= 'k' && c <= 'o' || c >= 'K' && c <= 'O' || c == 'r' || c == 'R';
    }

    /** The colour and style codes in effect at the end of {@code text}. */
    public static String getFormatFromString(String text) {
        StringBuilder sb = new StringBuilder();
        int i = -1;
        int len = text.length();
        while ((i = text.indexOf(167, i + 1)) != -1) {
            if (i < len - 1) {
                char c = text.charAt(i + 1);
                if (isFormatColor(c)) sb.setLength(0);
                if (isFormatColor(c) || isFormatSpecial(c)) sb.append('§').append(c);
            }
        }
        return sb.toString();
    }

    /** The RGB of a colour code character ({@code 0}-{@code f}). */
    public int getColorCode(char character) {
        int i = "0123456789abcdef".indexOf(Character.toLowerCase(character));
        return i >= 0 && i < 16 ? colorCode[i] : -1;
    }

    // ---- gap batch (kept together at the end)

    /** Phantom: the texture manager the font sheets load through (redirected to {@link #mcc$get$renderEngine}). */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureManager renderEngine;

    public static legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureManager mcc$get$renderEngine(FontRenderer f) {
        return legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().getTextureManager();
    }
}
