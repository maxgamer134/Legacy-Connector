package org.kylebeep.legacyconnector.v1_15_2.migrate;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.kylebeep.legacyconnector.v1_19_2.migrate.Gui1192;

/**
 * GUI drawing of Minecraft 1.15.2 on 1.21.1 (forward stage A0, {@code forward/1.15.2/mc-calls.tsv}, {@code mc-bridges.tsv}). 1.15 drew without a
 * matrix argument: what the screen had applied (a container's offset) was in the GL model-view matrix; 1.16 passed a {@code PoseStack} instead. A 1.15
 * screen's {@code render(int, int, float)} is reached through the 1.16-shaped bridge {@code render(PoseStack, ...)} and the 1.19.2 stage's
 * {@code render(GuiGraphicsExtractor, ...)} ({@link Gui1192#pose}), which remembers the frame's graphics object; the 1.15 drawing calls here draw with its
 * matrix ({@link #pose()}), or the identity outside a screen (a block entity renderer drawing text uses the model-view matrix the mod set up).
 *
 * <p>Render thread only, as the GUI is. Text that was a {@code String} in 1.15 widgets is a literal component.
 */
public final class Gui1152 {
    private Gui1152() {}

    /** The matrix stack 1.15 drawing implies: the current frame's graphics object's stack, or a fresh identity one outside a frame. */
    public static PoseStack pose() {
        GuiGraphicsExtractor g = Gui1192.current();
        return g != null ? g.pose() : new PoseStack();
    }

    /** {@code =args} token: the frame's graphics object for a 1.15 call whose 1.21.1 form takes one ({@code super.render(mouseX, mouseY, partial)}). */
    public static GuiGraphicsExtractor graphics() {
        return Gui1192.frameGraphics();
    }

    private static PoseStack stack(Matrix4f m) {
        PoseStack ps = new PoseStack();
        if (m != null) ps.last().pose().set(m);
        return ps;
    }

    /** A 1.15 widget message ({@code String}) as a component. */
    public static Component literal(String s) {
        return Component.literal(s == null ? "" : s);
    }

    // ------------------------------------------------------------------ Font

    public static int draw(Font font, String text, float x, float y, int color) {
        return Gui1192.draw(font, pose(), text, x, y, color);
    }

    public static int drawShadow(Font font, String text, float x, float y, int color) {
        return Gui1192.drawShadow(font, Gui1192.current() != null ? level(pose()) : pose(), text, x, y, color);
    }

    /**
     * The matrix for shadowed text of a screen. Today's font lifts the letters 0.03 above their shadow; the fonts of 1.13 and 1.14 drew both at one depth,
     * and mods lay a picture at the text's own depth over it: a text box's marked words are a rectangle under a logic operation, which passed the
     * shadow and missed the letters. Depth is scaled down so the step is lost in the depth buffer; a tilted matrix keeps it (letters and shadow would
     * flicker), and so does text in the world.
     */
    static PoseStack level(PoseStack pose) {
        Matrix4f m = pose.last().pose();
        if (m.m02() != 0.0F || m.m12() != 0.0F) return pose;
        return stack(new Matrix4f(m).scale(1.0F, 1.0F, 1.0F / 1024.0F));
    }

    public static void drawWordWrap(Font font, String text, int x, int y, int width, int color) {
        Gui1192.drawWordWrap(font, FormattedText.of(text == null ? "" : text), x, y, width, color);
    }

    public static String substrByWidth(Font font, String text, int width) {
        return substrByWidth(font, text, width, false);
    }

    public static String substrByWidth(Font font, String text, int width, boolean reverse) {
        return Wrap1152.substrByWidth(c -> charWidth(font, c), text, width, reverse);
    }

    /** 1.15's {@code listFormattedStringToWidth}: the text broken into lines of at most {@code width} pixels, each beginning with the codes in force. */
    public static List<String> split(Font font, String text, int width) {
        return Wrap1152.split(c -> charWidth(font, c), text == null ? "" : text, width);
    }

    public static String insertLineBreaks(Font font, String text, int width) {
        return Wrap1152.insertLineBreaks(c -> charWidth(font, c), text == null ? "" : text, width);
    }

    /** The width of one character for {@link Wrap1152}, whose lines are cut by it. */
    static float charWidth(Font font, String c) {
        return font.getSplitter().stringWidth(c);
    }

    public static float charWidth(Font font, char c) {
        return c == 167 ? 0 : charWidth(font, String.valueOf(c));
    }

    public static void setBidirectional(Font font, boolean bidi) {}

    // ------------------------------------------------------------------ GuiComponent (1.15: no matrix argument); self is the component (any owner)

    public static void hLine(Object self, int minX, int maxX, int y, int color) {
        Gui1192.hLine(self, pose(), minX, maxX, y, color);
    }

    public static void vLine(Object self, int x, int minY, int maxY, int color) {
        Gui1192.vLine(self, pose(), x, minY, maxY, color);
    }

    public static void fill(int minX, int minY, int maxX, int maxY, int color) {
        Gui1192.fill(pose(), minX, minY, maxX, maxY, color);
    }

    public static void fill(Matrix4f m, int minX, int minY, int maxX, int maxY, int color) {
        Gui1192.fill(stack(m), minX, minY, maxX, maxY, color);
    }

    public static void fillGradient(Object self, int x1, int y1, int x2, int y2, int from, int to) {
        Gui1192.fillGradient(self, pose(), x1, y1, x2, y2, from, to);
    }

    public static void drawCenteredString(Object self, Font font, String text, int x, int y, int color) {
        drawShadow(font, text, x - font.width(text) / 2, y, color);
    }

    public static void drawRightAlignedString(Object self, Font font, String text, int x, int y, int color) {
        drawShadow(font, text, x - font.width(text), y, color);
    }

    public static void drawString(Object self, Font font, String text, int x, int y, int color) {
        drawShadow(font, text, x, y, color);
    }

    public static void blit(int x, int y, int z, int width, int height, TextureAtlasSprite sprite) {
        Gui1192.blit(pose(), x, y, z, width, height, sprite);
    }

    public static void blit(Object self, int x, int y, int u, int v, int width, int height) {
        Gui1192.blit(self, pose(), x, y, u, v, width, height);
    }

    public static void blit(int x, int y, int z, float u, float v, int width, int height, int texWidth, int texHeight) {
        Gui1192.blit(pose(), x, y, z, u, v, width, height, texWidth, texHeight);
    }

    public static void blit(int x, int y, int width, int height, float u, float v, int uWidth, int vHeight, int texWidth, int texHeight) {
        Gui1192.blit(pose(), x, y, width, height, u, v, uWidth, vHeight, texWidth, texHeight);
    }

    public static void blit(int x, int y, float u, float v, int width, int height, int texWidth, int texHeight) {
        Gui1192.blit(pose(), x, y, u, v, width, height, texWidth, texHeight);
    }

    public static void innerBlit(int x1, int x2, int y1, int y2, int z, float u0, float u1, float v0, float v1) {
        Gui1192.innerBlit(pose().last().pose(), x1, x2, y1, y2, z, u0, u1, v0, v1);
    }

    // ------------------------------------------------------------------ Screen

    public static void renderBackground(Screen screen) {
        Gui1192.renderBackground(screen, pose());
    }

    public static void renderBackground(Screen screen, int vOffset) {
        Gui1192.renderBackground(screen, pose(), vOffset);
    }

    /** 1.15's {@code renderTooltip(List<String>, x, y)} (also {@code renderComponentTooltip}'s string form). */
    public static void renderTooltip(Screen screen, List<String> lines, int x, int y) {
        Gui1192.renderComponentTooltip(screen, pose(), components(lines), x, y);
    }

    public static void renderTooltip(Screen screen, List<String> lines, int x, int y, Font font) {
        Gui1192.renderComponentTooltip(screen, pose(), components(lines), x, y, font);
    }

    public static void renderTooltip(Screen screen, String line, int x, int y) {
        Gui1192.renderTooltip(screen, pose(), Component.literal(line), x, y);
    }

    public static void renderTooltip(Screen screen, ItemStack stack, int x, int y) {
        Gui1192.renderTooltip(screen, pose(), stack, x, y);
    }

    /** 1.15's {@code getTooltipFromItem}: the lines as formatted strings. */
    public static List<String> getTooltipFromItem(Screen screen, ItemStack stack) {
        List<String> out = new ArrayList<>();
        for (Component c : Gui1192.getTooltipFromItem(screen, stack)) out.add(Text1152.getColoredString(c));
        return out;
    }

    private static List<Component> components(List<String> lines) {
        List<Component> out = new ArrayList<>(lines.size());
        for (Object o : lines) out.add(o instanceof Component c ? c : Component.literal(String.valueOf(o)));
        return out;
    }

    // ------------------------------------------------------------------ widgets: String messages

    public static String getMessage(net.minecraft.client.gui.components.AbstractWidget w) {
        return Text1152.getColoredString(w.getMessage());
    }

    public static void setMessage(net.minecraft.client.gui.components.AbstractWidget w, String message) {
        w.setMessage(literal(message));
    }

    /** {@code keyMapping.getTranslatedKeyMessage()}: a String in 1.15, a Component since 1.16. */
    public static String keyMessage(net.minecraft.client.KeyMapping key) {
        return org.kylebeep.legacyconnector.v1_19_2.migrate.KeyNames1192.message(key).getString();
    }

    /** {@code options.thirdPersonView} (0 first person, 1 behind, 2 in front): 1.16's camera type. */
    public static int thirdPersonView(net.minecraft.client.Options options) {
        return options.getCameraType().ordinal();
    }

    public static void setThirdPersonView(net.minecraft.client.Options options, int view) {
        net.minecraft.client.CameraType[] types = net.minecraft.client.CameraType.values();
        options.setCameraType(types[Math.floorMod(view, types.length)]);
    }

    /** Forge 1.15's {@code GuiUtils.drawHoveringText(lines, mouseX, mouseY, screenWidth, screenHeight, maxWidth, font)}: Forge 36's form at the frame's pose. */
    public static void drawHoveringText(List<String> lines, int mouseX, int mouseY, int screenWidth, int screenHeight, int maxTextWidth, Font font) {
        org.kylebeep.legacyconnector.v1_16_5.client.gui.Gui1165.drawHoveringText(ItemStack.EMPTY, pose(), components(lines), mouseX, mouseY, screenWidth,
                screenHeight, maxTextWidth, font);
    }

    /** {@code GuiUtils.drawHoveringText(stack, lines, ...)}: as above, for the stack (tooltip events see it). */
    public static void drawHoveringText(ItemStack stack, List<String> lines, int mouseX, int mouseY, int screenWidth, int screenHeight, int maxTextWidth, Font font) {
        org.kylebeep.legacyconnector.v1_16_5.client.gui.Gui1165.drawHoveringText(stack, pose(), components(lines), mouseX, mouseY, screenWidth,
                screenHeight, maxTextWidth, font);
    }

    /** Forge 1.15's {@code GuiUtils.drawGradientRect(zLevel, left, top, right, bottom, startColor, endColor)}: vanilla's vertical gradient fill. */
    public static void drawGradientRect(int zLevel, int left, int top, int right, int bottom, int startColor, int endColor) {
        GuiGraphicsExtractor g = graphics();
        if (g != null) g.fillGradient(left, top, right, bottom, zLevel, startColor, endColor);
    }

    /** 1.15's {@code RenderTypeLookup.getRenderType(stack)}: 1.16 added whether the item is drawn directly (true: in a GUI or hand, no fabulous sorting). */
    public static net.minecraft.client.renderer.rendertype.RenderType itemRenderType(ItemStack stack) {
        return legacyconnector.v1_21_1.net.minecraft.client.renderer.ItemBlockRenderTypes.getRenderType(stack, true);
    }

    /** 1.15's {@code RenderTypeLookup.getRenderType(state)}: the entity layer a block drawn as an entity uses (1.16: with the direct flag). */
    public static net.minecraft.client.renderer.rendertype.RenderType blockRenderType(net.minecraft.world.level.block.state.BlockState state) {
        return legacyconnector.v1_21_1.net.minecraft.client.renderer.ItemBlockRenderTypes.getRenderType(state, true);
    }

    /** 1.15's {@code options.fancyGraphics} (1.16: the graphics mode). */
    public static boolean fancyGraphics(net.minecraft.client.Options options) {
        return options.graphicsMode().get() != net.minecraft.client.GraphicsStatus.FAST;
    }

    public static void setFancyGraphics(net.minecraft.client.Options options, boolean fancy) {
        options.graphicsMode().set(fancy ? net.minecraft.client.GraphicsStatus.FANCY : net.minecraft.client.GraphicsStatus.FAST);
    }

    /** 1.15's {@code minecraft.getFontManager()}: no object (1.21.1 keeps it private); its only 1.15 use, {@code get(fontId)}, is {@link #font}. */
    public static net.minecraft.client.gui.font.FontManager fontManager(net.minecraft.client.Minecraft minecraft) {
        return null;
    }

    /** 1.15's {@code fontManager.get(fontId)}: the game's font (1.16 picks the font set per text style; a mod's text keeps the default set). */
    public static Font font(net.minecraft.client.gui.font.FontManager manager, net.minecraft.resources.Identifier id) {
        return net.minecraft.client.Minecraft.getInstance().font;
    }

    /** {@code new AbstractWidget(x, y, text)}: 200 by 20. */
    public static int widgetWidth() {
        return 200;
    }

    public static int widgetHeight() {
        return 20;
    }

    /** {@code selectionList.renderBackground()}: empty in 1.14 and 1.15, a place for a list's own drawing. */
    public static void renderBackground(net.minecraft.client.gui.components.AbstractSelectionList<?> list) {}

    /** The strips above and below a list of 1.14 or 1.15: {@code renderHoleBackground(0, top, 255, 255)} and {@code (bottom, height, 255, 255)}, the list's own if it has one. */
    public static void renderHoles(net.minecraft.client.gui.components.AbstractSelectionList<?> list, int top, int bottom, int height) {
        com.mojang.blaze3d.systems.RenderSystem.disableDepthTest();
        if (list instanceof LegacyListHoles1152 own) {
            own.renderHoleBackground(0, top, 255, 255);
            own.renderHoleBackground(bottom, height, 255, 255);
        } else {
            renderHoleBackground(list, 0, top, 255, 255);
            renderHoleBackground(list, bottom, height, 255, 255);
        }
    }

    /** {@code selectionList.renderHoleBackground(from, to, alphaFrom, alphaTo)}: the dirt between two heights, as wide as the list was built. */
    public static void renderHoleBackground(net.minecraft.client.gui.components.AbstractSelectionList<?> list, int from, int to, int alphaFrom, int alphaTo) {
        GuiGraphicsExtractor g = graphics();
        if (g != null) org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyListDirt1201.drawHole(g, list.getX(),
                ((org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyListLook) list).legacyconnector$oldWidth(), from, to, alphaFrom, alphaTo);
    }
}
