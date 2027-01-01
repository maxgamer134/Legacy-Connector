package org.kylebeep.legacyconnector.v1_19_2.migrate;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.function.BiConsumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;

/**
 * Minecraft 1.19.2's {@code GuiComponent}, which 1.19.3 to 1.20 replaced by {@code GuiGraphics}. The class row of the 1.19.2 stage
 * ({@code forward/1.19.2/mc-classes.tsv}) renames {@code net/minecraft/client/gui/GuiComponent} to this class, so a mod class that extends it (a HUD
 * overlay) and a call {@code GuiComponent.fill(...)} land here. Members keep the 1.19.2 names and descriptors; drawing goes through {@link Gui1192}, which
 * draws immediately with the given {@code PoseStack} as 1.19.2 did. Classes that extended {@code GuiComponent} in 1.19.2 and still exist ({@code Screen},
 * {@code AbstractWidget}, {@code Gui}...) reach the same code through the {@code mc-calls.tsv} rows of stage 3 (instance methods take the receiver first).
 */
public abstract class LegacyGuiComponent {
    /** 1.19.2's dirt tile behind menus. */
    public static final ResourceLocation DEFAULT_BACKGROUND = ResourceLocation.withDefaultNamespace("textures/gui/options_background.png");
    /** The dirt tile behind menus. Not final: mods' access transformers made it writable on 1.19.2 to swap it (see {@code MenuBackgrounds1201}). */
    public static volatile ResourceLocation BACKGROUND_LOCATION = DEFAULT_BACKGROUND;
    public static final ResourceLocation STATS_ICON_LOCATION = ResourceLocation.withDefaultNamespace("textures/gui/container/stats_icons.png");
    public static final ResourceLocation GUI_ICONS_LOCATION = ResourceLocation.withDefaultNamespace("textures/gui/icons.png");

    /** The z level of this object's {@code blit} calls (1.19.2 {@code GuiComponent.blitOffset}). */
    public int blitOffset;

    public LegacyGuiComponent() {}

    protected void hLine(PoseStack ps, int minX, int maxX, int y, int color) {
        Gui1192.hLine(this, ps, minX, maxX, y, color);
    }

    protected void vLine(PoseStack ps, int x, int minY, int maxY, int color) {
        Gui1192.vLine(this, ps, x, minY, maxY, color);
    }

    public static void enableScissor(int minX, int minY, int maxX, int maxY) {
        Gui1192.enableScissor(minX, minY, maxX, maxY);
    }

    public static void disableScissor() {
        Gui1192.disableScissor();
    }

    public static void fill(PoseStack ps, int minX, int minY, int maxX, int maxY, int color) {
        Gui1192.fill(ps, minX, minY, maxX, maxY, color);
    }

    protected void fillGradient(PoseStack ps, int x1, int y1, int x2, int y2, int colorFrom, int colorTo) {
        Gui1192.fillGradient(this, ps, x1, y1, x2, y2, colorFrom, colorTo);
    }

    protected static void fillGradient(PoseStack ps, int x1, int y1, int x2, int y2, int colorFrom, int colorTo, int blitOffset) {
        Gui1192.fillGradient(ps, x1, y1, x2, y2, colorFrom, colorTo, blitOffset);
    }

    /**
     * 1.16's {@code AbstractGui.fillGradient(matrix, builder, x1, y1, x2, y2, z, colorFrom, colorTo)} (protected static, opened by access transformers; 1.17 moved it out): the four
     * vertices of the gradient written into the mod's own position-color buffer, top edge {@code colorFrom}, bottom {@code colorTo}, which the mod draws.
     */
    public static void fillGradient(org.joml.Matrix4f m, org.kylebeep.legacyconnector.v1_20_1.migrate.CompatBufferBuilder b, int x1, int y1, int x2, int y2,
            int z, int colorFrom, int colorTo) {
        float a1 = (colorFrom >> 24 & 255) / 255.0F, r1 = (colorFrom >> 16 & 255) / 255.0F, g1 = (colorFrom >> 8 & 255) / 255.0F, b1 = (colorFrom & 255) / 255.0F;
        float a2 = (colorTo >> 24 & 255) / 255.0F, r2 = (colorTo >> 16 & 255) / 255.0F, g2 = (colorTo >> 8 & 255) / 255.0F, b2 = (colorTo & 255) / 255.0F;
        b.vertex(m, x2, y1, z);
        b.color(r1, g1, b1, a1);
        b.endVertex();
        b.vertex(m, x1, y1, z);
        b.color(r1, g1, b1, a1);
        b.endVertex();
        b.vertex(m, x1, y2, z);
        b.color(r2, g2, b2, a2);
        b.endVertex();
        b.vertex(m, x2, y2, z);
        b.color(r2, g2, b2, a2);
        b.endVertex();
    }

    /** 1.16 and 1.19.2's {@code innerBlit(matrix, x1, x2, y1, y2, z, u0, u1, v0, v1)} (private, opened by mods' access transformers): a textured quad. */
    public static void innerBlit(org.joml.Matrix4f m, int x1, int x2, int y1, int y2, int z, float u0, float u1, float v0, float v1) {
        Gui1192.innerBlit(m, x1, x2, y1, y2, z, u0, u1, v0, v1);
    }

    /** The private one with the pose stack, {@code (matrix, x1, x2, y1, y2, z, width, height, u, v, textureWidth, textureHeight)}: mods look it up by name. */
    public static void innerBlit(PoseStack ps, int x1, int x2, int y1, int y2, int z, int width, int height, float u, float v, int textureWidth, int textureHeight) {
        innerBlit(ps.last().pose(), x1, x2, y1, y2, z, (u + 0.0F) / textureWidth, (u + width) / textureWidth, (v + 0.0F) / textureHeight, (v + height) / textureHeight);
    }

    public static void drawCenteredString(PoseStack ps, Font font, String text, int x, int y, int color) {
        Gui1192.drawCenteredString(ps, font, text, x, y, color);
    }

    public static void drawCenteredString(PoseStack ps, Font font, Component text, int x, int y, int color) {
        Gui1192.drawCenteredString(ps, font, text, x, y, color);
    }

    public static void drawCenteredString(PoseStack ps, Font font, FormattedCharSequence text, int x, int y, int color) {
        Gui1192.drawCenteredString(ps, font, text, x, y, color);
    }

    public static void drawString(PoseStack ps, Font font, String text, int x, int y, int color) {
        Gui1192.drawString(ps, font, text, x, y, color);
    }

    public static void drawString(PoseStack ps, Font font, FormattedCharSequence text, int x, int y, int color) {
        Gui1192.drawString(ps, font, text, x, y, color);
    }

    public static void drawString(PoseStack ps, Font font, Component text, int x, int y, int color) {
        Gui1192.drawString(ps, font, text, x, y, color);
    }

    public void blitOutlineBlack(int width, int height, BiConsumer<Integer, Integer> boxXY) {
        Gui1192.blitOutlineBlack(this, width, height, boxXY);
    }

    public static void blit(PoseStack ps, int x, int y, int blitOffset, int width, int height, TextureAtlasSprite sprite) {
        Gui1192.blit(ps, x, y, blitOffset, width, height, sprite);
    }

    public void blit(PoseStack ps, int x, int y, int u, int v, int width, int height) {
        Gui1192.blit(this, ps, x, y, u, v, width, height);
    }

    public static void blit(PoseStack ps, int x, int y, int blitOffset, float u, float v, int width, int height, int textureWidth, int textureHeight) {
        Gui1192.blit(ps, x, y, blitOffset, u, v, width, height, textureWidth, textureHeight);
    }

    public static void blit(PoseStack ps, int x, int y, int width, int height, float u, float v, int uWidth, int vHeight, int textureWidth,
            int textureHeight) {
        Gui1192.blit(ps, x, y, width, height, u, v, uWidth, vHeight, textureWidth, textureHeight);
    }

    public static void blit(PoseStack ps, int x, int y, float u, float v, int width, int height, int textureWidth, int textureHeight) {
        Gui1192.blit(ps, x, y, u, v, width, height, textureWidth, textureHeight);
    }

    public int getBlitOffset() {
        return blitOffset;
    }

    public void setBlitOffset(int blitOffset) {
        this.blitOffset = blitOffset;
    }
}
