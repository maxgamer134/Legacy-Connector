package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.function.BiConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.MultiLineLabel;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

/**
 * GUI drawing of Minecraft 1.19.2 ({@code GuiComponent}, {@code PoseStack} parameters, {@code Font.draw}) on the 1.21.1 host (forward stage C, stage 3:
 * {@code forward/1.19.2/mc-calls.tsv}, {@code mc-bridges.tsv}).
 *
 * <p>How a 1.19.2 screen meets 1.21.1: the host calls {@code render(GuiGraphics, ...)}; the bridge the loader adds calls the mod's
 * {@code render(PoseStack, ...)} with {@link #pose(GuiGraphics)}, which remembers that graphics object as the current one. Drawing that needs a
 * {@code GuiGraphics} (tooltips, items) finds it again through {@link #graphics(PoseStack)}. Primitive drawing ({@code blit}, {@code fill},
 * {@code fillGradient}, text) does what 1.19.2 did: it draws immediately with the matrix of the {@code PoseStack} it is given and the shader texture
 * the mod bound ({@code RenderSystem.setShaderTexture}), so it also works with a stack that is not the screen's (a block entity renderer drawing text).
 *
 * <p>Render thread only, as the GUI is.
 */
public final class Gui1192 {
    private Gui1192() {}

    // ------------------------------------------------------------------ the current GuiGraphics

    private static GuiGraphics current;
    private static GuiGraphics scratch;

    /**
     * Bridge argument: the {@code PoseStack} of the {@code GuiGraphics} the host passes to a 1.21.1-shaped method, given to the mod's 1.19.2 method.
     * Remembers the graphics object for drawing that needs one.
     */
    public static PoseStack pose(GuiGraphics graphics) {
        if (graphics == null) return new PoseStack();
        current = graphics;
        handedOut.set(graphics.pose().last().pose());
        return graphics.pose();
    }

    /**
     * The matrix of the current graphics object when it was handed to the mod: what the host had applied (container offsets and the like, which
     * 1.19.2 kept in the model-view matrix). {@code ItemRenderer}'s 1.19.2 GUI item methods take no {@code PoseStack} and drew with the model-view
     * matrix only, so the mod's own transforms on its stack after that point do not move them; {@link #items} draws with this matrix.
     */
    private static final org.joml.Matrix4f handedOut = new org.joml.Matrix4f();

    /** The graphics object last handed to a bridged method, or null before the first one. */
    public static GuiGraphics current() {
        return current;
    }

    /**
     * A {@code GuiGraphics} drawing with the matrix of {@code ps}: the current one when {@code ps} is its stack (the usual case: the stack a bridge
     * handed out), otherwise a scratch one whose top matrix is a copy of {@code ps}'s (a stack the mod made itself, or one from a Forge event).
     */
    public static GuiGraphics graphics(PoseStack ps) {
        GuiGraphics g = current;
        if (g != null && (ps == null || g.pose() == ps)) return g;
        Minecraft mc = Minecraft.getInstance();
        GuiGraphics s = scratch;
        if (s == null) scratch = s = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
        PoseStack sp = s.pose();
        sp.setIdentity();
        if (ps != null) {
            sp.last().pose().set(ps.last().pose());
            sp.last().normal().set(ps.last().normal());
        }
        return s;
    }

    /** {@link #graphics(PoseStack)} without a stack: the current graphics object, or a fresh one at the identity matrix. */
    static GuiGraphics graphics() {
        return graphics(null);
    }

    // ------------------------------------------------------------------ blit offset (GuiComponent's z level, per object)

    private static final Map<Object, Integer> BLIT_OFFSETS = Collections.synchronizedMap(new WeakHashMap<>());

    /** {@code GuiComponent.getBlitOffset()} on any 1.19.2 GuiComponent (a Screen, a widget, the Gui). */
    public static int getBlitOffset(Object self) {
        if (self instanceof LegacyGuiComponent c) return c.blitOffset;
        if (self == null) return 0;
        Integer v = BLIT_OFFSETS.get(self);
        return v == null ? 0 : v;
    }

    /** {@code GuiComponent.setBlitOffset(int)}. */
    public static void setBlitOffset(Object self, int offset) {
        if (self instanceof LegacyGuiComponent c) {
            c.blitOffset = offset;
        } else if (self != null) {
            if (offset == 0) BLIT_OFFSETS.remove(self);
            else BLIT_OFFSETS.put(self, offset);
        }
    }

    // ------------------------------------------------------------------ primitives (1.19.2 GuiComponent.innerBlit / innerFill / fillGradient)

    static Matrix4f matrix(PoseStack ps) {
        return ps == null ? new Matrix4f() : ps.last().pose();
    }

    /** Textured quad with the shader texture the mod bound; vertex order and UV corners as 1.19.2's {@code innerBlit}. */
    static void innerBlit(Matrix4f m, int x1, int x2, int y1, int y2, int z, float u0, float u1, float v0, float v1) {
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        b.addVertex(m, x1, y2, z).setUv(u0, v1);
        b.addVertex(m, x2, y2, z).setUv(u1, v1);
        b.addVertex(m, x2, y1, z).setUv(u1, v0);
        b.addVertex(m, x1, y1, z).setUv(u0, v0);
        BufferUploader.drawWithShader(b.buildOrThrow());
    }

    /** {@code innerBlit(PoseStack, x1, x2, y1, y2, z, uWidth, vHeight, u, v, textureWidth, textureHeight)} of 1.19.2. */
    static void innerBlit(PoseStack ps, int x1, int x2, int y1, int y2, int z, int uWidth, int vHeight, float u, float v, int textureWidth, int textureHeight) {
        innerBlit(matrix(ps), x1, x2, y1, y2, z, (u + 0.0F) / textureWidth, (u + uWidth) / textureWidth, (v + 0.0F) / textureHeight,
                (v + vHeight) / textureHeight);
    }

    static void innerFill(Matrix4f m, int minX, int minY, int maxX, int maxY, int color) {
        if (minX < maxX) {
            int t = minX;
            minX = maxX;
            maxX = t;
        }
        if (minY < maxY) {
            int t = minY;
            minY = maxY;
            maxY = t;
        }
        float a = (color >> 24 & 255) / 255.0F;
        float r = (color >> 16 & 255) / 255.0F;
        float g = (color >> 8 & 255) / 255.0F;
        float b = (color & 255) / 255.0F;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        buf.addVertex(m, minX, maxY, 0.0F).setColor(r, g, b, a);
        buf.addVertex(m, maxX, maxY, 0.0F).setColor(r, g, b, a);
        buf.addVertex(m, maxX, minY, 0.0F).setColor(r, g, b, a);
        buf.addVertex(m, minX, minY, 0.0F).setColor(r, g, b, a);
        BufferUploader.drawWithShader(buf.buildOrThrow());
        RenderSystem.disableBlend();
    }

    static void gradient(Matrix4f m, int x1, int y1, int x2, int y2, int z, int from, int to) {
        float a1 = (from >> 24 & 255) / 255.0F;
        float r1 = (from >> 16 & 255) / 255.0F;
        float g1 = (from >> 8 & 255) / 255.0F;
        float b1 = (from & 255) / 255.0F;
        float a2 = (to >> 24 & 255) / 255.0F;
        float r2 = (to >> 16 & 255) / 255.0F;
        float g2 = (to >> 8 & 255) / 255.0F;
        float b2 = (to & 255) / 255.0F;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        buf.addVertex(m, x2, y1, z).setColor(r1, g1, b1, a1);
        buf.addVertex(m, x1, y1, z).setColor(r1, g1, b1, a1);
        buf.addVertex(m, x1, y2, z).setColor(r2, g2, b2, a2);
        buf.addVertex(m, x2, y2, z).setColor(r2, g2, b2, a2);
        BufferUploader.drawWithShader(buf.buildOrThrow());
        RenderSystem.disableBlend();
    }

    // ------------------------------------------------------------------ GuiComponent (static members: same descriptors as 1.19.2)

    public static void fill(PoseStack ps, int minX, int minY, int maxX, int maxY, int color) {
        innerFill(matrix(ps), minX, minY, maxX, maxY, color);
    }

    /** The static {@code fillGradient(PoseStack, x1, y1, x2, y2, colorFrom, colorTo, blitOffset)}. */
    public static void fillGradient(PoseStack ps, int x1, int y1, int x2, int y2, int colorFrom, int colorTo, int blitOffset) {
        gradient(matrix(ps), x1, y1, x2, y2, blitOffset, colorFrom, colorTo);
    }

    public static void enableScissor(int minX, int minY, int maxX, int maxY) {
        var window = Minecraft.getInstance().getWindow();
        int height = window.getHeight();
        double scale = window.getGuiScale();
        double x = minX * scale;
        double y = height - maxY * scale;
        double w = (maxX - minX) * scale;
        double h = (maxY - minY) * scale;
        RenderSystem.enableScissor((int) x, (int) y, Math.max(0, (int) w), Math.max(0, (int) h));
    }

    public static void disableScissor() {
        RenderSystem.disableScissor();
    }

    public static void drawCenteredString(PoseStack ps, Font font, String text, int x, int y, int color) {
        drawShadow(font, ps, text, (float) (x - font.width(text) / 2), (float) y, color);
    }

    public static void drawCenteredString(PoseStack ps, Font font, Component text, int x, int y, int color) {
        FormattedCharSequence seq = text.getVisualOrderText();
        drawShadow(font, ps, seq, (float) (x - font.width(seq) / 2), (float) y, color);
    }

    public static void drawCenteredString(PoseStack ps, Font font, FormattedCharSequence text, int x, int y, int color) {
        drawShadow(font, ps, text, (float) (x - font.width(text) / 2), (float) y, color);
    }

    public static void drawString(PoseStack ps, Font font, String text, int x, int y, int color) {
        drawShadow(font, ps, text, (float) x, (float) y, color);
    }

    public static void drawString(PoseStack ps, Font font, FormattedCharSequence text, int x, int y, int color) {
        drawShadow(font, ps, text, (float) x, (float) y, color);
    }

    public static void drawString(PoseStack ps, Font font, Component text, int x, int y, int color) {
        drawShadow(font, ps, text, (float) x, (float) y, color);
    }

    /** {@code blit(PoseStack, x, y, blitOffset, width, height, TextureAtlasSprite)}: the sprite's UVs, the bound texture (1.19.2 did not bind the atlas). */
    public static void blit(PoseStack ps, int x, int y, int blitOffset, int width, int height, TextureAtlasSprite sprite) {
        innerBlit(matrix(ps), x, x + width, y, y + height, blitOffset, sprite.getU0(), sprite.getU1(), sprite.getV0(), sprite.getV1());
    }

    /** {@code blit(PoseStack, x, y, blitOffset, u, v, width, height, textureWidth, textureHeight)} (1.19.2 divides u by the 9th and v by the 10th argument). */
    public static void blit(PoseStack ps, int x, int y, int blitOffset, float u, float v, int width, int height, int textureWidth, int textureHeight) {
        innerBlit(ps, x, x + width, y, y + height, blitOffset, width, height, u, v, textureWidth, textureHeight);
    }

    /** {@code blit(PoseStack, x, y, width, height, u, v, uWidth, vHeight, textureWidth, textureHeight)}: a region scaled to width x height. */
    public static void blit(PoseStack ps, int x, int y, int width, int height, float u, float v, int uWidth, int vHeight, int textureWidth,
            int textureHeight) {
        innerBlit(ps, x, x + width, y, y + height, 0, uWidth, vHeight, u, v, textureWidth, textureHeight);
    }

    /** {@code blit(PoseStack, x, y, u, v, width, height, textureWidth, textureHeight)}. */
    public static void blit(PoseStack ps, int x, int y, float u, float v, int width, int height, int textureWidth, int textureHeight) {
        blit(ps, x, y, width, height, u, v, width, height, textureWidth, textureHeight);
    }

    // ------------------------------------------------------------------ GuiComponent (instance members: the receiver comes first)

    public static void hLine(Object self, PoseStack ps, int minX, int maxX, int y, int color) {
        if (maxX < minX) {
            int t = minX;
            minX = maxX;
            maxX = t;
        }
        fill(ps, minX, y, maxX + 1, y + 1, color);
    }

    public static void vLine(Object self, PoseStack ps, int x, int minY, int maxY, int color) {
        if (maxY < minY) {
            int t = minY;
            minY = maxY;
            maxY = t;
        }
        fill(ps, x, minY + 1, x + 1, maxY, color);
    }

    /** The instance {@code fillGradient(PoseStack, x1, y1, x2, y2, colorFrom, colorTo)}: at the object's blit offset. */
    public static void fillGradient(Object self, PoseStack ps, int x1, int y1, int x2, int y2, int colorFrom, int colorTo) {
        gradient(matrix(ps), x1, y1, x2, y2, getBlitOffset(self), colorFrom, colorTo);
    }

    /** The instance {@code blit(PoseStack, x, y, u, v, width, height)}: a 256 x 256 texture at the object's blit offset. */
    public static void blit(Object self, PoseStack ps, int x, int y, int u, int v, int width, int height) {
        blit(ps, x, y, getBlitOffset(self), (float) u, (float) v, width, height, 256, 256);
    }

    public static void blitOutlineBlack(Object self, int width, int height, BiConsumer<Integer, Integer> boxXY) {
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.SRC_ALPHA,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        boxXY.accept(width + 1, height);
        boxXY.accept(width - 1, height);
        boxXY.accept(width, height + 1);
        boxXY.accept(width, height - 1);
        RenderSystem.defaultBlendFunc();
        boxXY.accept(width, height);
    }

    // ------------------------------------------------------------------ Font (1.19.2 draw / drawShadow: immediate, with the stack's matrix)

    private static ByteBufferBuilder textBuffer;

    private static MultiBufferSource.BufferSource textSource() {
        ByteBufferBuilder b = textBuffer;
        if (b == null) textBuffer = b = new ByteBufferBuilder(1536);
        return MultiBufferSource.immediate(b);
    }

    private static int text(Font font, PoseStack ps, String text, float x, float y, int color, boolean shadow) {
        if (text == null) return 0;
        MultiBufferSource.BufferSource src = textSource();
        int r = font.drawInBatch(text, x, y, color, shadow, matrix(ps), src, Font.DisplayMode.NORMAL, 0, 15728880);
        src.endBatch();
        return r;
    }

    private static int text(Font font, PoseStack ps, FormattedCharSequence text, float x, float y, int color, boolean shadow) {
        if (text == null) return 0;
        MultiBufferSource.BufferSource src = textSource();
        int r = font.drawInBatch(text, x, y, color, shadow, matrix(ps), src, Font.DisplayMode.NORMAL, 0, 15728880);
        src.endBatch();
        return r;
    }

    public static int draw(Font font, PoseStack ps, String text, float x, float y, int color) {
        return text(font, ps, text, x, y, color, false);
    }

    public static int draw(Font font, PoseStack ps, FormattedCharSequence text, float x, float y, int color) {
        return text(font, ps, text, x, y, color, false);
    }

    public static int draw(Font font, PoseStack ps, Component text, float x, float y, int color) {
        return text(font, ps, text == null ? null : text.getVisualOrderText(), x, y, color, false);
    }

    public static int drawShadow(Font font, PoseStack ps, String text, float x, float y, int color) {
        return text(font, ps, text, x, y, color, true);
    }

    public static int drawShadow(Font font, PoseStack ps, FormattedCharSequence text, float x, float y, int color) {
        return text(font, ps, text, x, y, color, true);
    }

    public static int drawShadow(Font font, PoseStack ps, Component text, float x, float y, int color) {
        return text(font, ps, text == null ? null : text.getVisualOrderText(), x, y, color, true);
    }

    /** {@code drawShadow(PoseStack, String, x, y, color, transparency)} (Forge's overload; the flag was the bidi switch). */
    public static int drawShadow(Font font, PoseStack ps, String text, float x, float y, int color, boolean bidi) {
        return text(font, ps, text, x, y, color, true);
    }

    /** {@code Font.drawWordWrap(FormattedText, x, y, lineWidth, color)}: 1.19.2 drew at the identity matrix, line by line. */
    public static void drawWordWrap(Font font, FormattedText text, int x, int y, int lineWidth, int color) {
        for (FormattedCharSequence line : font.split(text, lineWidth)) {
            text(font, null, line, (float) x, (float) y, color, false);
            y += 9;
        }
    }

    // ------------------------------------------------------------------ Screen

    /** {@code Screen.renderBackground(PoseStack)}: asks for the background the 1.20.1 way (see {@code ClientCompat.renderBackground}). */
    public static void renderBackground(Screen screen, PoseStack ps) {
        org.kylepitcock.legacyconnector.v1_20_1.migrate.ClientCompat.renderBackground(screen, graphics(ps));
    }

    /** {@code Screen.renderBackground(PoseStack, int vOffset)}: the offset only moved the dirt texture. */
    public static void renderBackground(Screen screen, PoseStack ps, int vOffset) {
        renderBackground(screen, ps);
    }

    /** {@code Screen.renderDirtBackground(int vOffset)}. */
    public static void renderDirtBackground(Screen screen, int vOffset) {
        org.kylepitcock.legacyconnector.v1_20_1.migrate.ClientCompat.renderDirtBackground(screen, graphics());
    }

    public static List<Component> getTooltipFromItem(Screen screen, ItemStack stack) {
        return Screen.getTooltipFromItem(Minecraft.getInstance(), stack);
    }

    private static Font font() {
        return Minecraft.getInstance().font;
    }

    public static void renderTooltip(Screen screen, PoseStack ps, ItemStack stack, int x, int y) {
        graphics(ps).renderTooltip(font(), stack, x, y);
    }

    public static void renderTooltip(Screen screen, PoseStack ps, List<Component> lines, Optional<TooltipComponent> image, int x, int y) {
        graphics(ps).renderTooltip(font(), lines, image, x, y);
    }

    public static void renderTooltip(Screen screen, PoseStack ps, List<Component> lines, Optional<TooltipComponent> image, int x, int y, ItemStack stack) {
        graphics(ps).renderTooltip(font(), lines, image, stack, x, y);
    }

    public static void renderTooltip(Screen screen, PoseStack ps, List<Component> lines, Optional<TooltipComponent> image, int x, int y, Font font) {
        graphics(ps).renderTooltip(font == null ? font() : font, lines, image, x, y);
    }

    public static void renderTooltip(Screen screen, PoseStack ps, List<Component> lines, Optional<TooltipComponent> image, int x, int y, Font font,
            ItemStack stack) {
        graphics(ps).renderTooltip(font == null ? font() : font, lines, image, stack, x, y);
    }

    public static void renderTooltip(Screen screen, PoseStack ps, Component text, int x, int y) {
        graphics(ps).renderTooltip(font(), text, x, y);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void renderTooltip(Screen screen, PoseStack ps, List lines, int x, int y) {
        graphics(ps).renderTooltip(font(), (List<? extends FormattedCharSequence>) lines, x, y);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void renderTooltip(Screen screen, PoseStack ps, List lines, int x, int y, Font font) {
        graphics(ps).renderTooltip(font == null ? font() : font, (List<? extends FormattedCharSequence>) lines, x, y);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void renderComponentTooltip(Screen screen, PoseStack ps, List lines, int x, int y) {
        graphics(ps).renderComponentTooltip(font(), (List<? extends FormattedText>) lines, x, y, ItemStack.EMPTY);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void renderComponentTooltip(Screen screen, PoseStack ps, List lines, int x, int y, ItemStack stack) {
        graphics(ps).renderComponentTooltip(font(), (List<? extends FormattedText>) lines, x, y, stack == null ? ItemStack.EMPTY : stack);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void renderComponentTooltip(Screen screen, PoseStack ps, List lines, int x, int y, Font font) {
        graphics(ps).renderComponentTooltip(font == null ? font() : font, (List<? extends FormattedText>) lines, x, y, ItemStack.EMPTY);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void renderComponentTooltip(Screen screen, PoseStack ps, List lines, int x, int y, Font font, ItemStack stack) {
        graphics(ps).renderComponentTooltip(font == null ? font() : font, (List<? extends FormattedText>) lines, x, y,
                stack == null ? ItemStack.EMPTY : stack);
    }

    public static void renderComponentHoverEffect(Screen screen, PoseStack ps, Style style, int x, int y) {
        graphics(ps).renderComponentHoverEffect(font(), style, x, y);
    }

    // ------------------------------------------------------------------ items in screens (1.19.2 ItemRenderer GUI methods)

    /** {@code ItemRenderer.blitOffset} (a public field in 1.19.2): the extra z of items drawn through the methods below. */
    private static float itemBlitOffset;

    public static float getItemBlitOffset(Object itemRenderer) {
        return itemBlitOffset;
    }

    public static void setItemBlitOffset(Object itemRenderer, float offset) {
        itemBlitOffset = offset;
    }

    /** Runs {@code draw} on the current graphics with the item blit offset applied as a z translation (1.19.2 put items at 100 + blitOffset). */
    private static void items(java.util.function.Consumer<GuiGraphics> draw) {
        GuiGraphics g = graphics();
        boolean handed = g == current;
        float z = itemBlitOffset;
        if (z == 0.0F && (!handed || g.pose().last().pose().equals(handedOut))) {
            draw.accept(g);
            return;
        }
        g.pose().pushPose();
        // the item ignores what the mod did to its stack since it got it (1.19.2 drew GUI items with the model-view matrix alone); a mod that wanted
        // its transforms on the item put them into the model-view matrix, which 1.21.1 still applies (ClientCompat.getModelViewStack)
        if (handed) g.pose().last().pose().set(handedOut);
        g.pose().translate(0.0F, 0.0F, z);
        try {
            draw.accept(g);
        } finally {
            g.pose().popPose();
        }
    }

    /** {@code renderGuiItem(stack, x, y)}: no entity, no decorations. */
    public static void renderGuiItem(Object itemRenderer, ItemStack stack, int x, int y) {
        items(g -> g.renderFakeItem(stack, x, y));
    }

    /** {@code renderGuiItem(stack, x, y, BakedModel)}: the model the mod picked is the item's own in nearly every case. */
    public static void renderGuiItem(Object itemRenderer, ItemStack stack, int x, int y, Object model) {
        items(g -> g.renderFakeItem(stack, x, y));
    }

    public static void renderAndDecorateItem(Object itemRenderer, ItemStack stack, int x, int y) {
        items(g -> g.renderItem(stack, x, y));
    }

    public static void renderAndDecorateItem(Object itemRenderer, ItemStack stack, int x, int y, int seed) {
        items(g -> g.renderItem(stack, x, y, seed));
    }

    public static void renderAndDecorateItem(Object itemRenderer, ItemStack stack, int x, int y, int seed, int depth) {
        items(g -> g.renderItem(stack, x, y, seed, depth));
    }

    public static void renderAndDecorateItem(Object itemRenderer, LivingEntity entity, ItemStack stack, int x, int y, int seed) {
        items(g -> g.renderItem(entity, stack, x, y, seed));
    }

    public static void renderAndDecorateFakeItem(Object itemRenderer, ItemStack stack, int x, int y) {
        items(g -> g.renderFakeItem(stack, x, y));
    }

    public static void renderGuiItemDecorations(Object itemRenderer, Font font, ItemStack stack, int x, int y) {
        items(g -> g.renderItemDecorations(font, stack, x, y));
    }

    public static void renderGuiItemDecorations(Object itemRenderer, Font font, ItemStack stack, int x, int y, String text) {
        items(g -> g.renderItemDecorations(font, stack, x, y, text));
    }

    // ------------------------------------------------------------------ widgets and labels

    /** {@code EditBox.setFocus(boolean)} / {@code AbstractWidget.setFocused}: renamed in 1.19.4. */
    public static void setFocus(AbstractWidget widget, boolean focused) {
        widget.setFocused(focused);
    }

    /**
     * {@code EditBox.setFocus(boolean)} as the row calls it: typed with the call's own receiver class, so verifying the caller compares equal names and
     * loads nothing (an {@code AbstractWidget} parameter made the verifier load both client classes, and a common class holding such a call, a Quark
     * module found by reflection, failed to link on a dedicated server).
     */
    public static void setFocus(net.minecraft.client.gui.components.EditBox box, boolean focused) {
        box.setFocused(focused);
    }

    /** {@code changeFocus(boolean)} of 1.19.2 widgets: toggled focus and answered whether the widget kept it (keyboard navigation is the screen's now). */
    public static boolean changeFocus(AbstractWidget widget, boolean forward) {
        if (!widget.active || !widget.visible) return false;
        widget.setFocused(!widget.isFocused());
        return widget.isFocused();
    }

    public static int renderCentered(MultiLineLabel label, PoseStack ps, int x, int y) {
        return org.kylepitcock.legacyconnector.v1_20_1.migrate.MiddleClientCompat.renderCentered(label, graphics(ps), x, y);
    }

    public static int renderCentered(MultiLineLabel label, PoseStack ps, int x, int y, int lineHeight, int color) {
        return org.kylepitcock.legacyconnector.v1_20_1.migrate.MiddleClientCompat.renderCentered(label, graphics(ps), x, y, lineHeight, color);
    }

    public static int renderLeftAligned(MultiLineLabel label, PoseStack ps, int x, int y, int lineHeight, int color) {
        return org.kylepitcock.legacyconnector.v1_20_1.migrate.MiddleClientCompat.renderLeftAligned(label, graphics(ps), x, y, lineHeight, color);
    }

    /** {@code MultiLineLabel.renderLeftAlignedNoShadow(poseStack, x, y, lineHeight, color)}: the bottom of the text, as 1.19.2 returned it. */
    public static int renderLeftAlignedNoShadow(MultiLineLabel label, PoseStack ps, int x, int y, int lineHeight, int color) {
        return label.renderLeftAlignedNoShadow(graphics(ps), x, y, lineHeight, color);
    }

    /** {@code InventoryScreen.renderEntityInInventory(x, y, scale, mouseX, mouseY, entity)} (1.19.2: the mouse offsets, before the rotation became explicit). */
    public static void renderEntityInInventory(int x, int y, int scale, float mouseX, float mouseY, LivingEntity entity) {
        org.kylepitcock.legacyconnector.v1_20_1.migrate.MiddleClientCompat.renderEntityInInventoryFollowsMouse(graphics(), x, y, scale, mouseX, mouseY, entity);
    }

    // ------------------------------------------------------------------ GuiComponent constants read through a subclass (mc-fields.tsv)

    public static net.minecraft.resources.ResourceLocation backgroundLocation() {
        return LegacyGuiComponent.BACKGROUND_LOCATION;
    }

    public static net.minecraft.resources.ResourceLocation statsIconLocation() {
        return LegacyGuiComponent.STATS_ICON_LOCATION;
    }

    public static net.minecraft.resources.ResourceLocation guiIconsLocation() {
        return LegacyGuiComponent.GUI_ICONS_LOCATION;
    }

    // ------------------------------------------------------------------ Forge/NeoForge client events: getPoseStack() became getGuiGraphics()

    public static PoseStack guiLayerPose(net.neoforged.neoforge.client.event.RenderGuiLayerEvent event) {
        return pose(event.getGuiGraphics());
    }

    public static PoseStack guiPose(net.neoforged.neoforge.client.event.RenderGuiEvent event) {
        return pose(event.getGuiGraphics());
    }

    public static PoseStack screenRenderPose(net.neoforged.neoforge.client.event.ScreenEvent.Render event) {
        return pose(event.getGuiGraphics());
    }

    @SuppressWarnings("removal")
    public static PoseStack backgroundRenderedPose(net.neoforged.neoforge.client.event.ScreenEvent.BackgroundRendered event) {
        return pose(event.getGuiGraphics());
    }

    public static PoseStack containerRenderPose(net.neoforged.neoforge.client.event.ContainerScreenEvent.Render event) {
        return pose(event.getGuiGraphics());
    }

    public static PoseStack tooltipPose(net.neoforged.neoforge.client.event.RenderTooltipEvent event) {
        return pose(event.getGraphics());
    }

    public static PoseStack overlayPose(net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent event) {
        return pose(event.getGuiGraphics());
    }
}
