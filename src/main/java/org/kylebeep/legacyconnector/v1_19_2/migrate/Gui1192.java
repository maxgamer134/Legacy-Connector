package org.kylebeep.legacyconnector.v1_19_2.migrate;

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
    /** {@code PackEntry.screen} up to 1.19.2: the screen its list is on. */
    public static net.minecraft.client.gui.screens.Screen packEntryScreen(net.minecraft.client.gui.screens.packs.TransferableSelectionList.PackEntry entry) {
        return entry.parent.screen;
    }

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
     * Bridge argument for a 1.21.1 method that gained a {@code GuiGraphics} the old caller has no way to pass (an {@code @Invoker} of a 1.16-1.19
     * method that drew without a matrix argument, {@code EditBox.renderHighlight(int, int, int, int)}): the graphics of the frame being drawn, or a
     * scratch one with an identity matrix before any.
     */
    public static GuiGraphics frameGraphics() {
        return graphics(null);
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

    /** {@code Gui.renderTextureOverlay(texture, alpha)}: a texture over the whole screen (the frost of powder snow, mods' own vignettes). */
    public static void textureOverlay(net.minecraft.client.gui.Gui gui, net.minecraft.resources.ResourceLocation texture, float alpha) {
        GuiGraphics g = frameGraphics();
        int width = g.guiWidth(), height = g.guiHeight();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.setColor(1, 1, 1, alpha);
        g.blit(texture, 0, 0, -90, 0, 0, width, height, width, height);
        g.setColor(1, 1, 1, 1);
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }

    /** NeoForge lets an item bring its own scope only in later 21.1 builds; before, the game draws the spyglass's for every item. */
    private static final class ItemScopes { // asked on first use: this helper's own initialiser must not load game classes
        static final boolean THERE = org.kylebeep.legacyconnector.core.HostHas.method(
                net.neoforged.neoforge.client.extensions.common.IClientItemExtensions.class, "getScopeOverlayTexture", net.minecraft.world.item.ItemStack.class);
    }
    private static final net.minecraft.resources.ResourceLocation SPYGLASS_SCOPE =
            net.minecraft.resources.ResourceLocation.withDefaultNamespace("textures/misc/spyglass_scope.png");

    private static net.minecraft.resources.ResourceLocation scopeTexture(net.minecraft.world.item.ItemStack used) {
        return ItemScopes.THERE ? net.neoforged.neoforge.client.extensions.common.IClientItemExtensions.of(used).getScopeOverlayTexture(used) : SPYGLASS_SCOPE;
    }

    /** {@code Gui.renderSpyglassOverlay(scale)}: the scope of the item in use in a square of the screen, black around it. */
    public static void spyglassOverlay(net.minecraft.client.gui.Gui gui, float scale) {
        GuiGraphics g = frameGraphics();
        int width = g.guiWidth(), height = g.guiHeight();
        int size = net.minecraft.util.Mth.floor(Math.min(width, height) * scale);
        int left = (width - size) / 2, top = (height - size) / 2, right = left + size, bottom = top + size;
        net.minecraft.world.entity.player.Player player = Minecraft.getInstance().player;
        net.minecraft.world.item.ItemStack used = player == null ? net.minecraft.world.item.ItemStack.EMPTY : player.getUseItem();
        RenderSystem.enableBlend();
        g.blit(scopeTexture(used), left, top, -90, 0, 0, size, size, size, size);
        RenderSystem.disableBlend();
        var type = net.minecraft.client.renderer.RenderType.guiOverlay();
        g.fill(type, 0, bottom, width, height, -90, 0xFF000000);
        g.fill(type, 0, 0, width, top, -90, 0xFF000000);
        g.fill(type, 0, top, left, bottom, -90, 0xFF000000);
        g.fill(type, right, top, width, bottom, -90, 0xFF000000);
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

    /**
     * Textured quad with the shader texture the mod bound; vertex order and UV corners as 1.19.2's {@code innerBlit} (public: mods call the private 1.16-1.19.2
     * method, opened by their access transformers, through their own screens; mc-calls.tsv fan-out rows).
     */
    public static void innerBlit(Matrix4f m, int x1, int x2, int y1, int y2, int z, float u0, float u1, float v0, float v1) {
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        b.addVertex(m, x1, y2, z).setUv(u0, v1);
        b.addVertex(m, x2, y2, z).setUv(u1, v1);
        b.addVertex(m, x2, y1, z).setUv(u1, v0);
        b.addVertex(m, x1, y1, z).setUv(u0, v0);
        // a legacy blit has no colour per vertex: GL's current colour (a 1.16 mod's raw glColor) coloured it
        org.kylebeep.legacyconnector.core.glsl.GlCurrentColour.legacyDraw(() -> BufferUploader.drawWithShader(b.buildOrThrow()));
    }

    /** {@code innerBlit(PoseStack, x1, x2, y1, y2, z, uWidth, vHeight, u, v, textureWidth, textureHeight)} of 1.19.2. */
    public static void innerBlit(PoseStack ps, int x1, int x2, int y1, int y2, int z, int uWidth, int vHeight, float u, float v, int textureWidth, int textureHeight) {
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
        float[] aside = org.kylebeep.legacyconnector.v1_16_5.migrate.Render1165.beginVertexColor();
        BufferUploader.drawWithShader(buf.buildOrThrow());
        org.kylebeep.legacyconnector.v1_16_5.migrate.Render1165.endVertexColor(aside);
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
        float[] aside = org.kylebeep.legacyconnector.v1_16_5.migrate.Render1165.beginVertexColor();
        BufferUploader.drawWithShader(buf.buildOrThrow());
        org.kylebeep.legacyconnector.v1_16_5.migrate.Render1165.endVertexColor(aside);
        RenderSystem.disableBlend();
    }

    // ------------------------------------------------------------------ GuiComponent (static members: same descriptors as 1.19.2)

    public static void fill(PoseStack ps, int minX, int minY, int maxX, int maxY, int color) {
        innerFill(matrix(ps), minX, minY, maxX, maxY, color);
    }

    /**
     * The static {@code fillGradient(matrix, builder, x1, y1, x2, y2, blitOffset, colorFrom, colorTo)}: the gradient's four vertices written into the
     * caller's own position-colour buffer, which it draws ({@link LegacyGuiComponent#fillGradient(org.joml.Matrix4f,
     * org.kylebeep.legacyconnector.v1_20_1.migrate.CompatBufferBuilder, int, int, int, int, int, int, int)}).
     */
    public static void fillGradient(Matrix4f m, org.kylebeep.legacyconnector.v1_20_1.migrate.CompatBufferBuilder b, int x1, int y1, int x2, int y2, int z,
            int colorFrom, int colorTo) {
        LegacyGuiComponent.fillGradient(m, b, x1, y1, x2, y2, z, colorFrom, colorTo);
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
        return text(font, ps, text, x, y, color, shadow, font.isBidirectional());
    }

    private static int text(Font font, PoseStack ps, String text, float x, float y, int color, boolean shadow, boolean bidirectional) {
        if (text == null) return 0;
        MultiBufferSource.BufferSource src = textSource();
        int r = font.drawInBatch(text, x, y, color, shadow, matrix(ps), src, Font.DisplayMode.NORMAL, 0, 15728880, bidirectional);
        float[] aside = org.kylebeep.legacyconnector.v1_16_5.migrate.Render1165.beginVertexColor();
        src.endBatch();
        org.kylebeep.legacyconnector.v1_16_5.migrate.Render1165.endVertexColor(aside);
        return r;
    }

    private static int text(Font font, PoseStack ps, FormattedCharSequence text, float x, float y, int color, boolean shadow) {
        if (text == null) return 0;
        MultiBufferSource.BufferSource src = textSource();
        int r = font.drawInBatch(text, x, y, color, shadow, matrix(ps), src, Font.DisplayMode.NORMAL, 0, 15728880);
        float[] aside = org.kylebeep.legacyconnector.v1_16_5.migrate.Render1165.beginVertexColor();
        src.endBatch();
        org.kylebeep.legacyconnector.v1_16_5.migrate.Render1165.endVertexColor(aside);
        return r;
    }

    public static int draw(Font font, PoseStack ps, String text, float x, float y, int color) {
        Integer own = OwnFonts1192.ask(font, String.class, ps, text, x, y, color, false);
        return own != null ? own : drawBody(font, ps, text, x, y, color);
    }

    /** {@code super.draw(pose, text, x, y, color)}. */
    public static int drawBody(Font font, PoseStack ps, String text, float x, float y, int color) {
        return text(font, ps, text, x, y, color, false);
    }

    public static int draw(Font font, PoseStack ps, FormattedCharSequence text, float x, float y, int color) {
        Integer own = OwnFonts1192.ask(font, FormattedCharSequence.class, ps, text, x, y, color, false);
        return own != null ? own : drawBody(font, ps, text, x, y, color);
    }

    /** {@code super.draw(pose, text, x, y, color)}. */
    public static int drawBody(Font font, PoseStack ps, FormattedCharSequence text, float x, float y, int color) {
        return text(font, ps, text, x, y, color, false);
    }

    public static int draw(Font font, PoseStack ps, Component text, float x, float y, int color) {
        Integer own = OwnFonts1192.ask(font, Component.class, ps, text, x, y, color, false);
        return own != null ? own : drawBody(font, ps, text, x, y, color);
    }

    /** {@code super.draw(pose, text, x, y, color)}. */
    public static int drawBody(Font font, PoseStack ps, Component text, float x, float y, int color) {
        return text(font, ps, text == null ? null : text.getVisualOrderText(), x, y, color, false);
    }

    public static int drawShadow(Font font, PoseStack ps, String text, float x, float y, int color) {
        Integer own = OwnFonts1192.ask(font, String.class, ps, text, x, y, color, true);
        return own != null ? own : drawShadowBody(font, ps, text, x, y, color);
    }

    /** {@code super.drawShadow(pose, text, x, y, color)}. */
    public static int drawShadowBody(Font font, PoseStack ps, String text, float x, float y, int color) {
        return text(font, ps, text, x, y, color, true);
    }

    public static int drawShadow(Font font, PoseStack ps, FormattedCharSequence text, float x, float y, int color) {
        Integer own = OwnFonts1192.ask(font, FormattedCharSequence.class, ps, text, x, y, color, true);
        return own != null ? own : drawShadowBody(font, ps, text, x, y, color);
    }

    /** {@code super.drawShadow(pose, text, x, y, color)}. */
    public static int drawShadowBody(Font font, PoseStack ps, FormattedCharSequence text, float x, float y, int color) {
        return text(font, ps, text, x, y, color, true);
    }

    public static int drawShadow(Font font, PoseStack ps, Component text, float x, float y, int color) {
        Integer own = OwnFonts1192.ask(font, Component.class, ps, text, x, y, color, true);
        return own != null ? own : drawShadowBody(font, ps, text, x, y, color);
    }

    /** {@code super.drawShadow(pose, text, x, y, color)}. */
    public static int drawShadowBody(Font font, PoseStack ps, Component text, float x, float y, int color) {
        return text(font, ps, text == null ? null : text.getVisualOrderText(), x, y, color, true);
    }

    /** {@code drawShadow(PoseStack, String, x, y, color, bidirectional)} (the flag turns right-to-left letters into their joined shapes). */
    public static int drawShadow(Font font, PoseStack ps, String text, float x, float y, int color, boolean bidi) {
        Integer own = OwnFonts1192.askShadow(font, ps, text, x, y, color, bidi);
        return own != null ? own : drawShadowBody(font, ps, text, x, y, color, bidi);
    }

    public static int drawShadowBody(Font font, PoseStack ps, String text, float x, float y, int color, boolean bidi) {
        return text(font, ps, text, x, y, color, true, bidi);
    }

    /** {@code Font.drawWordWrap(FormattedText, x, y, lineWidth, color)}: 1.19.2 drew at the identity matrix, line by line. */
    public static void drawWordWrap(Font font, FormattedText text, int x, int y, int lineWidth, int color) {
        if (!OwnFonts1192.askWordWrap(font, text, x, y, lineWidth, color)) drawWordWrapBody(font, text, x, y, lineWidth, color);
    }

    public static void drawWordWrapBody(Font font, FormattedText text, int x, int y, int lineWidth, int color) {
        for (FormattedCharSequence line : font.split(text, lineWidth)) {
            text(font, null, line, (float) x, (float) y, color, false);
            y += 9;
        }
    }

    // ------------------------------------------------------------------ Screen

    /** The nearest {@code renderBackground} with these parameters a mod's screen class declares: a wheel menu that fades its background in, a window over another. */
    private static ClassValue<java.util.Optional<java.lang.invoke.MethodHandle>> ownBackground(Class<?>... params) {
        return new ClassValue<>() {
            @Override
            protected java.util.Optional<java.lang.invoke.MethodHandle> computeValue(Class<?> type) {
                var own = org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201.nearest(type,
                        org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201::belowTheGame, "renderBackground", void.class, params);
                return own == null ? java.util.Optional.empty() : java.util.Optional.of(own.handle());
            }
        };
    }

    private static final ClassValue<java.util.Optional<java.lang.invoke.MethodHandle>> OWN_BACKGROUND = ownBackground(PoseStack.class);
    private static final ClassValue<java.util.Optional<java.lang.invoke.MethodHandle>> OWN_BACKGROUND_AT = ownBackground(PoseStack.class, int.class);

    /** {@code screen.renderBackground(PoseStack)}, called on a type above the screen's own class: the screen's own method, else the game's. */
    public static void renderBackground(Screen screen, PoseStack ps) {
        var own = OWN_BACKGROUND.get(screen.getClass());
        if (own.isEmpty()) backgroundBody(screen, ps);
        else org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201.invoke(own.get(), screen, ps);
    }

    /**
     * {@code ClientCompat.ownOldBackground} for a screen of 1.19.2 or older: its own {@code renderBackground(PoseStack)}, else the two-argument one the
     * game's one-argument method went on to. False when it has neither.
     */
    public static boolean ownOldBackground(Screen screen, GuiGraphics graphics) {
        var own = OWN_BACKGROUND.get(screen.getClass());
        if (own.isPresent()) {
            org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201.invoke(own.get(), screen, pose(graphics));
            return true;
        }
        var at = OWN_BACKGROUND_AT.get(screen.getClass());
        if (at.isEmpty()) return false;
        org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201.invoke(at.get(), screen, pose(graphics), 0);
        return true;
    }

    /** {@code super.renderBackground(PoseStack)}: 1.19.2's body, {@code this.renderBackground(pose, 0)}. */
    public static void backgroundBody(Screen screen, PoseStack ps) {
        renderBackground(screen, ps, 0);
    }

    /** {@code screen.renderBackground(PoseStack, int vOffset)}. */
    public static void renderBackground(Screen screen, PoseStack ps, int vOffset) {
        var own = OWN_BACKGROUND_AT.get(screen.getClass());
        if (own.isEmpty()) backgroundBody(screen, ps, vOffset);
        else org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201.invoke(own.get(), screen, ps, vOffset);
    }

    /** {@code super.renderBackground(PoseStack, int vOffset)}: asks for the background the 1.20.1 way ({@code ClientCompat.background}); the offset only moved the dirt texture. */
    public static void backgroundBody(Screen screen, PoseStack ps, int vOffset) {
        org.kylebeep.legacyconnector.v1_20_1.migrate.ClientCompat.background(screen, graphics(ps));
    }

    /** 1.19.4's {@code Screen.renderDirtBackground(PoseStack)}. */
    public static void renderDirtBackground(Screen screen, PoseStack ps) {
        org.kylebeep.legacyconnector.v1_20_1.migrate.MenuBackgrounds1201.drawDirt(graphics(ps), screen.width, screen.height, 0,
                org.kylebeep.legacyconnector.v1_20_1.migrate.MenuDirt1192.of(screen));
    }

    /** 1.19.4's {@code InventoryScreen.renderEntityInInventoryFollowsMouse(PoseStack, ...)}. */
    public static void renderEntityInInventoryFollowsMouse(PoseStack ps, int x, int y, int scale, float mouseX, float mouseY, LivingEntity entity) {
        org.kylebeep.legacyconnector.v1_20_1.migrate.MiddleClientCompat.renderEntityInInventoryFollowsMouse(graphics(ps), x, y, scale, mouseX, mouseY, entity);
    }

    /** 1.19.4's {@code InventoryScreen.renderEntityInInventoryFollowsAngle(PoseStack, ...)}. */
    public static void renderEntityInInventoryFollowsAngle(PoseStack ps, int x, int y, int scale, float angleX, float angleY, LivingEntity entity) {
        org.kylebeep.legacyconnector.v1_20_1.migrate.MiddleClientCompat.renderEntityInInventoryFollowsAngle(graphics(ps), x, y, scale, angleX, angleY, entity);
    }

    /** {@code Screen.renderDirtBackground(int vOffset)}. */
    public static void renderDirtBackground(Screen screen, int vOffset) {
        org.kylebeep.legacyconnector.v1_20_1.migrate.MenuBackgrounds1201.drawDirt(graphics(), screen.width, screen.height, vOffset,
                org.kylebeep.legacyconnector.v1_20_1.migrate.MenuDirt1192.of(screen));
    }

    /** The nearest {@code getTooltipFromItem(ItemStack)} a mod's screen class declares: an instance method up to 1.19.4, which every item tooltip of the screen asked. */
    private static final ClassValue<java.util.Optional<java.lang.invoke.MethodHandle>> OWN_TOOLTIP = new ClassValue<>() {
        @Override
        protected java.util.Optional<java.lang.invoke.MethodHandle> computeValue(Class<?> type) {
            var own = org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201.nearest(type,
                    org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201::belowTheGame, "getTooltipFromItem", List.class, ItemStack.class);
            return own == null ? java.util.Optional.empty() : java.util.Optional.of(own.handle());
        }
    };

    /** {@code screen.getTooltipFromItem(stack)}: the screen's own method, else the game's lines. */
    public static List<Component> tooltipOfItem(Screen screen, ItemStack stack) {
        var own = OWN_TOOLTIP.get(screen.getClass());
        if (own.isEmpty()) return getTooltipFromItem(screen, stack);
        try {
            return tooltipLines((List<?>) own.get().invoke(screen, stack));
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    /** The lines an old {@code getTooltipFromItem} answers as components: 1.15.2 screens answer strings. */
    @SuppressWarnings("unchecked")
    public static List<Component> tooltipLines(List<?> lines) {
        for (Object line : lines) {
            if (!(line instanceof String)) continue;
            List<Component> out = new java.util.ArrayList<>(lines.size());
            for (Object l : lines) out.add(l instanceof String text ? Component.literal(text) : (Component) l);
            return out;
        }
        return (List<Component>) lines;
    }

    /** {@code super.getTooltipFromItem(stack)}: the game's lines. */
    public static List<Component> getTooltipFromItem(Screen screen, ItemStack stack) {
        return Screen.getTooltipFromItem(Minecraft.getInstance(), stack);
    }

    private static Font font() {
        return Minecraft.getInstance().font;
    }

    public static void renderTooltip(Screen screen, PoseStack ps, ItemStack stack, int x, int y) {
        if (!org.kylebeep.legacyconnector.v1_16_5.migrate.ItemTooltip1165.draw(screen, ps, stack, x, y, null)) itemTooltip(screen, ps, stack, x, y);
    }

    /** 1.19.2's body of {@code Screen.renderTooltip(pose, stack, x, y)}: the lines of {@code this.getTooltipFromItem(stack)} and the stack's image. */
    public static void itemTooltip(Screen screen, PoseStack ps, ItemStack stack, int x, int y) {
        if (OwnTooltips1192.onTheWayOfAnItem(screen.getClass())) OwnTooltips1192.ofItem(screen, ps, stack, tooltipOfItem(screen, stack), stack.getTooltipImage(), x, y);
        else if (OWN_TOOLTIP.get(screen.getClass()).isEmpty()) graphics(ps).renderTooltip(font(), stack, x, y);
        else graphics(ps).renderTooltip(font(), tooltipOfItem(screen, stack), stack.getTooltipImage(), stack, x, y);
    }

    public static void renderTooltip(Screen screen, PoseStack ps, List<Component> lines, Optional<TooltipComponent> image, int x, int y) {
        if (!OwnTooltips1192.ask(screen, OwnTooltips1192.Shape.IMAGE, ps, lines, image, x, y)) OwnTooltips1192.imageBody(screen, ps, lines, image, x, y);
    }

    public static void renderTooltip(Screen screen, PoseStack ps, List<Component> lines, Optional<TooltipComponent> image, int x, int y, ItemStack stack) {
        if (!OwnTooltips1192.ask(screen, OwnTooltips1192.Shape.IMAGE_STACK, ps, lines, image, x, y, stack)) OwnTooltips1192.imageBody(screen, ps, lines, image, x, y, stack);
    }

    public static void renderTooltip(Screen screen, PoseStack ps, List<Component> lines, Optional<TooltipComponent> image, int x, int y, Font font) {
        if (!OwnTooltips1192.ask(screen, OwnTooltips1192.Shape.IMAGE_FONT, ps, lines, image, x, y, font)) OwnTooltips1192.imageBody(screen, ps, lines, image, x, y, font);
    }

    public static void renderTooltip(Screen screen, PoseStack ps, List<Component> lines, Optional<TooltipComponent> image, int x, int y, Font font,
            ItemStack stack) {
        if (!OwnTooltips1192.ask(screen, OwnTooltips1192.Shape.IMAGE_FONT_STACK, ps, lines, image, x, y, font, stack)) OwnTooltips1192.imageBody(screen, ps, lines, image, x, y, font, stack);
    }

    public static void renderTooltip(Screen screen, PoseStack ps, Component text, int x, int y) {
        if (!OwnTooltips1192.ask(screen, OwnTooltips1192.Shape.TEXT, ps, text, x, y)) OwnTooltips1192.textBody(screen, ps, text, x, y);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void renderTooltip(Screen screen, PoseStack ps, List lines, int x, int y) {
        if (!OwnTooltips1192.ask(screen, OwnTooltips1192.Shape.LAID_OUT, ps, lines, x, y)) OwnTooltips1192.laidOutBody(screen, ps, lines, x, y);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void renderTooltip(Screen screen, PoseStack ps, List lines, int x, int y, Font font) {
        if (!OwnTooltips1192.ask(screen, OwnTooltips1192.Shape.LAID_OUT_FONT, ps, lines, x, y, font)) OwnTooltips1192.laidOutBody(screen, ps, lines, x, y, font);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void renderComponentTooltip(Screen screen, PoseStack ps, List lines, int x, int y) {
        if (!OwnTooltips1192.ask(screen, OwnTooltips1192.Shape.LINES, ps, lines, x, y)) OwnTooltips1192.linesBody(screen, ps, lines, x, y);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void renderComponentTooltip(Screen screen, PoseStack ps, List lines, int x, int y, ItemStack stack) {
        if (!OwnTooltips1192.ask(screen, OwnTooltips1192.Shape.LINES_STACK, ps, lines, x, y, stack)) OwnTooltips1192.linesBody(screen, ps, lines, x, y, stack);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void renderComponentTooltip(Screen screen, PoseStack ps, List lines, int x, int y, Font font) {
        if (!OwnTooltips1192.ask(screen, OwnTooltips1192.Shape.LINES_FONT, ps, lines, x, y, font)) OwnTooltips1192.linesBody(screen, ps, lines, x, y, font);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void renderComponentTooltip(Screen screen, PoseStack ps, List lines, int x, int y, Font font, ItemStack stack) {
        if (!OwnTooltips1192.ask(screen, OwnTooltips1192.Shape.LINES_FONT_STACK, ps, lines, x, y, font, stack)) OwnTooltips1192.linesBody(screen, ps, lines, x, y, font, stack);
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
        // 1.16-1.19.2 drew GUI items with the model-view matrix, uploaded by the item renderer itself; a mod that moved the item there (JEI 9's
        // ingredient grid: mulPoseMatrix onto RenderSystem.getModelViewStack(), then the item at 0, 0) relied on that upload. 1.21.1's
        // GuiGraphics.renderItem does not upload, so every such item drew at the origin. GuiGraphics flushes the item before it returns.
        com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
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

    /**
     * {@code renderAndDecorateItem(entity, stack, x, y, seed)}: the entity was nullable until 1.19.4 (JEI 1.16 draws its ingredient list with none); 1.21.1's
     * public overload reads the entity's level, so a null entity draws as 1.21.1's {@code renderFakeItem} does (no entity, the client level).
     */
    public static void renderAndDecorateItem(Object itemRenderer, LivingEntity entity, ItemStack stack, int x, int y, int seed) {
        if (entity == null) items(g -> g.renderFakeItem(stack, x, y, seed));
        else items(g -> g.renderItem(entity, stack, x, y, seed));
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
        Focus1192.tellFocused(widget, widget.isFocused());
        return widget.isFocused();
    }

    /** Per class: a legacy {@code changeFocus(boolean)} override it declares or inherits (the mod's own focus rule), else none. */
    private static final ClassValue<java.lang.invoke.MethodHandle> FOCUS_OVERRIDE = new ClassValue<>() {
        @Override protected java.lang.invoke.MethodHandle computeValue(Class<?> type) {
            for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
                if (c.getName().startsWith("net.minecraft.")) break;
                try {
                    java.lang.reflect.Method m = c.getDeclaredMethod("changeFocus", boolean.class);
                    if (m.getReturnType() != boolean.class || java.lang.reflect.Modifier.isStatic(m.getModifiers())) continue;
                    m.setAccessible(true);
                    return java.lang.invoke.MethodHandles.lookup().unreflect(m);
                } catch (NoSuchMethodException | IllegalAccessException | RuntimeException ignored) {
                    // not declared here (or not reachable): look further up
                }
            }
            return null;
        }
    };

    /**
     * {@code changeFocus(forward)} of any 1.16-1.19.2 event listener: its own override if it has one (a mod widget or screen), else what 1.19.2's
     * default did: a widget toggles its focus ({@link #changeFocus(AbstractWidget, boolean)}), a container moves focus to its next child
     * ({@link #changeFocus(net.minecraft.client.gui.components.events.ContainerEventHandler, boolean)}), anything else refuses.
     */
    public static boolean listenerChangeFocus(Object listener, boolean forward) {
        // typed Object, not a client class: a common class holding the call must still link on a dedicated server
        if (listener == null) return false;
        java.lang.invoke.MethodHandle own = FOCUS_OVERRIDE.get(listener.getClass());
        if (own != null) {
            try {
                return (boolean) own.invoke(listener, forward);
            } catch (RuntimeException | Error e) {
                throw e;
            } catch (Throwable t) {
                throw new RuntimeException(t);
            }
        }
        if (listener instanceof AbstractWidget w) return changeFocus(w, forward);
        if (listener instanceof net.minecraft.client.gui.components.events.ContainerEventHandler c) return changeFocus(c, forward);
        return false;
    }

    /** {@code super.changeFocus(forward)} of a listener that is neither a widget nor a container: 1.16-1.19.2's interface default refused. */
    public static boolean noChangeFocus(Object listener, boolean forward) {
        return false;
    }

    /**
     * 1.16-1.19.2 {@code ContainerEventHandler.changeFocus(forward)} (gone in 1.19.3, where keyboard navigation became focus paths), the old default body:
     * the focused child keeps the focus if it can move it inside itself; otherwise the children after it (before it, going back) are asked in turn and the
     * first one that takes the focus becomes the focused child; none: no child is focused and the answer is false.
     */
    public static boolean changeFocus(net.minecraft.client.gui.components.events.ContainerEventHandler handler, boolean forward) {
        net.minecraft.client.gui.components.events.GuiEventListener focused = handler.getFocused();
        if (focused != null && listenerChangeFocus(focused, forward)) return true;
        List<? extends net.minecraft.client.gui.components.events.GuiEventListener> children = handler.children();
        int index = focused == null ? -1 : children.indexOf(focused);
        int start = focused != null && index >= 0 ? index + (forward ? 1 : 0) : (forward ? 0 : children.size());
        java.util.ListIterator<? extends net.minecraft.client.gui.components.events.GuiEventListener> it = children.listIterator(start);
        while (forward ? it.hasNext() : it.hasPrevious()) {
            net.minecraft.client.gui.components.events.GuiEventListener next = forward ? it.next() : it.previous();
            if (listenerChangeFocus(next, forward)) {
                handler.setFocused(next);
                return true;
            }
        }
        handler.setFocused(null);
        return false;
    }

    public static int renderCentered(MultiLineLabel label, PoseStack ps, int x, int y) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.MiddleClientCompat.renderCentered(label, graphics(ps), x, y);
    }

    public static int renderCentered(MultiLineLabel label, PoseStack ps, int x, int y, int lineHeight, int color) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.MiddleClientCompat.renderCentered(label, graphics(ps), x, y, lineHeight, color);
    }

    public static int renderLeftAligned(MultiLineLabel label, PoseStack ps, int x, int y, int lineHeight, int color) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.MiddleClientCompat.renderLeftAligned(label, graphics(ps), x, y, lineHeight, color);
    }

    /** {@code MultiLineLabel.renderLeftAlignedNoShadow(poseStack, x, y, lineHeight, color)}: the bottom of the text, as 1.19.2 returned it. */
    public static int renderLeftAlignedNoShadow(MultiLineLabel label, PoseStack ps, int x, int y, int lineHeight, int color) {
        return label.renderLeftAlignedNoShadow(graphics(ps), x, y, lineHeight, color);
    }

    /** {@code InventoryScreen.renderEntityInInventory(x, y, scale, mouseX, mouseY, entity)} (1.19.2: the mouse offsets, before the rotation became explicit). */
    public static void renderEntityInInventory(int x, int y, int scale, float mouseX, float mouseY, LivingEntity entity) {
        org.kylebeep.legacyconnector.v1_20_1.migrate.MiddleClientCompat.renderEntityInInventoryFollowsMouse(graphics(), x, y, scale, mouseX, mouseY, entity);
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

    /** {@code CustomizeGuiOverlayEvent.Chat.getPosY()}: up to 1.19.2 the chat was posted 48 above the bottom edge, 1.21.1 posts the same place as 40. */
    public static int chatPosY(net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent.Chat event) {
        return event.getPosY() - 8;
    }

    public static void setChatPosY(net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent.Chat event, int y) {
        event.setPosY(y + 8);
    }

    public static PoseStack overlayPose(net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent event) {
        return pose(event.getGuiGraphics());
    }

    /**
     * {@code screen.renderFloatingItem(stack, x, y, altText)} (the dragged item under the cursor): 1.20 takes the {@code GuiGraphics} first; the same
     * call of the 1.16.5 chain does the work.
     */
    public static void renderFloatingItem(net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen,
            net.minecraft.world.item.ItemStack stack, int x, int y, String altText) {
        org.kylebeep.legacyconnector.v1_16_5.client.ScreenCalls1165.renderFloatingItem(screen, stack, x, y, altText);
    }

    /**
     * 1.18-1.19 {@code AdvancementTab.drawContents(poseStack)}: the tab drew at the origin of a stack the screen had moved to its inside; the first
     * call centred the tab's scroll on its widgets (mods call it for that alone, then read the bounds). 1.20 passes the inside's corner instead.
     */
    public static void drawAdvancementContents(net.minecraft.client.gui.screens.advancements.AdvancementTab tab, PoseStack poseStack) {
        tab.drawContents(graphics(poseStack), 0, 0);
    }

    /** 1.19.2's {@code TitleScreen.WarningLabel.render(poseStack, alpha)}. */
    public static void renderWarningLabel(org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyWarningLabel1201 label, PoseStack ps, int alpha) {
        label.render(graphics(ps), alpha);
    }

    /** The experience number: what the hooks of the old method answered when that is not the player's level, else 1.21.1's read, which a native mod may have changed. */
    public static int shownLevel(int read, int hooked, int player) {
        return Math.max(0, hooked) == Math.max(0, player) ? read : hooked;
    }
}
