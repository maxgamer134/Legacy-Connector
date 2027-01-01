package legacyconnector.v1_12_2.net.minecraft.client.gui;

import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * 1.12.2 drawing helpers, drawn through the active {@code GuiGraphics} of the hosting modern screen. Textured rectangles use the texture
 * last bound through the render context ({@code TextureManager.bindTexture}).
 */
public class Gui {
    public static final ResourceLocation OPTIONS_BACKGROUND = new ResourceLocation("textures/gui/options_background.png");
    public static final ResourceLocation STAT_ICONS = new ResourceLocation("textures/gui/container/stats_icons.png");
    public static final ResourceLocation ICONS = new ResourceLocation("textures/gui/icons.png");
    protected float zLevel;

    public Gui() {
    }

    protected void drawHorizontalLine(int startX, int endX, int y, int color) {
        if (endX < startX) {
            int t = startX;
            startX = endX;
            endX = t;
        }
        drawRect(startX, y, endX + 1, y + 1, color);
    }

    protected void drawVerticalLine(int x, int startY, int endY, int color) {
        if (endY < startY) {
            int t = startY;
            startY = endY;
            endY = t;
        }
        drawRect(x, startY + 1, x + 1, endY, color);
    }

    public static void drawRect(int left, int top, int right, int bottom, int color) {
        mcc$box(left, top, right, bottom, color);
        legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.mcc$leaveColor(color);
        mcc$rectangleDone();
    }

    /** The picture of drawRect alone: for the places the old games drew a box without drawRect, which left the blending as it was. */
    public static void mcc$box(int left, int top, int right, int bottom, int color) {
        if (org.kylebeep.legacyconnector.v1_7_10.client.DisplayLists.recording() && org.kylebeep.legacyconnector.v1_7_10.client.DisplayLists.whole(() -> mcc$box(left, top, right, bottom, color))) return;
        var gui = RenderContext.gui();
        // over what was drawn before when the legacy code runs without depth testing (a tooltip box lies over the item icons)
        if (gui != null) RenderContext.mcc$fill(gui, left, top, right, bottom, color);
        legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.enableTexture2D(); // 1.12.2 switched it on again when done
    }

    /**
     * What 1.12.2 left behind a flat rectangle: textures on, blending off, the plain blend function. (Its function had alpha factors of its own, which only
     * a framebuffer's alpha shows; a function that is the plain one but for them stays, so the text of a screen is not drawn piece by piece.)
     */
    private static void mcc$rectangleDone() {
        legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.disableBlend();
        if (RenderContext.blendSrc() != 770 || RenderContext.blendDst() != 771) legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.enableTexture2D();
    }

    /** The same behind a gradient, whose drawing also had the alpha test off and smooth shading. */
    public static void mcc$gradientDone() {
        legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.shadeModel(7424);
        mcc$rectangleDone();
        legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.enableAlpha();
    }

    /** A picture that goes into a display list: at the zLevel it was compiled with. */
    private boolean mcc$listed(Runnable draw) {
        float at = zLevel;
        return org.kylebeep.legacyconnector.v1_7_10.client.DisplayLists.whole(() -> {
            float now = zLevel;
            zLevel = at;
            try {
                draw.run();
            } finally {
                zLevel = now;
            }
        });
    }

    protected void drawGradientRect(int left, int top, int right, int bottom, int startColor, int endColor) {
        if (org.kylebeep.legacyconnector.v1_7_10.client.DisplayLists.recording() && mcc$listed(() -> mcc$gradientHere(left, top, right, bottom, startColor, endColor))) return;
        mcc$gradientHere(left, top, right, bottom, startColor, endColor);
    }

    private void mcc$gradientHere(int left, int top, int right, int bottom, int startColor, int endColor) {
        var gui = RenderContext.gui();
        if (gui == null) {
            mcc$gradientDone();
            return;
        }
        // 1.12 drew the gradient at zLevel: tooltips raise it to 300 (and drop the depth test) to lie over the item icons and their counts,
        // which the modern screen draws at z 100 to 200; at z 0 the icons, the stack counts and tab titles covered the tooltip
        mcc$gradient(gui, Math.max(0, (int) zLevel), left, top, right, bottom, startColor, endColor);
    }

    /** The old games' gradient with the state it left behind: blending off, alpha test and texture on. */
    public static void mcc$gradient(net.minecraft.client.gui.GuiGraphics gui, int z, int left, int top, int right, int bottom, int startColor, int endColor) {
        var type = RenderContext.mcc$guiDepthOff() ? net.minecraft.client.renderer.RenderType.guiOverlay() : net.minecraft.client.renderer.RenderType.gui();
        RenderContext.mcc$unmodulated(gui, () -> gui.fillGradient(type, left, top, right, bottom, startColor, endColor, z));
        mcc$gradientDone();
    }

    public void drawCenteredString(FontRenderer font, String text, int x, int y, int color) {
        if (font == null) font = FontRenderer.mcc$INSTANCE;
        font.drawStringWithShadow(text, (float) (x - font.getStringWidth(text) / 2), (float) y, color);
    }

    public void drawString(FontRenderer font, String text, int x, int y, int color) {
        if (font == null) font = FontRenderer.mcc$INSTANCE;
        font.drawStringWithShadow(text, (float) x, (float) y, color);
    }

    /** Blits a region of the bound texture, taken as 256x256 (the classic behaviour). */
    public void drawTexturedModalRect(int x, int y, int textureX, int textureY, int width, int height) {
        if (org.kylebeep.legacyconnector.v1_7_10.client.DisplayLists.recording() && mcc$listed(() -> mcc$picture(x, y, textureX, textureY, width, height))) return;
        mcc$picture(x, y, textureX, textureY, width, height);
    }

    private void mcc$picture(int x, int y, int textureX, int textureY, int width, int height) {
        var gui = RenderContext.gui();
        if (gui == null || RenderContext.mcc$flat(gui, x, y, zLevel, width, height)) return;
        RenderContext.mcc$tint(gui);
        if (zLevel == 0.0F) {
            gui.blit(RenderContext.texture(), x, y, textureX, textureY, width, height);
            return;
        }
        // drawn at the gui's zLevel, as 1.12's quad was (Techguns lays a half transparent slot over the items its fabricator expects at
        // zLevel 300, to fade them; at depth 0 the overlay was under the items and they showed at full strength)
        var pose = gui.pose();
        pose.pushPose();
        pose.translate(0.0F, 0.0F, zLevel);
        gui.blit(RenderContext.texture(), x, y, textureX, textureY, width, height);
        pose.popPose();
    }

    public void drawTexturedModalRect(float xCoord, float yCoord, int minU, int minV, int maxU, int maxV) {
        if (org.kylebeep.legacyconnector.v1_7_10.client.DisplayLists.recording() && mcc$listed(() -> mcc$pictureAt(xCoord, yCoord, minU, minV, maxU, maxV))) return;
        mcc$pictureAt(xCoord, yCoord, minU, minV, maxU, maxV);
    }

    private void mcc$pictureAt(float xCoord, float yCoord, int minU, int minV, int maxU, int maxV) {
        var gui = RenderContext.gui();
        if (gui == null || RenderContext.mcc$flat(gui, xCoord, yCoord, zLevel, maxU, maxV)) return;
        RenderContext.mcc$tint(gui);
        var pose = gui.pose();
        pose.pushPose();
        pose.translate(xCoord - (int) xCoord, yCoord - (int) yCoord, zLevel);
        gui.blit(RenderContext.texture(), (int) xCoord, (int) yCoord, minU, minV, maxU, maxV);
        pose.popPose();
    }

    /**
     * Draws a sprite of the bound atlas (normally the blocks atlas) at its full UV range, scaled to the size given. A sprite the modern
     * blocks atlas has is drawn from there; any other is drawn with its own UVs from the bound texture.
     */
    public void drawTexturedModalRect(int xCoord, int yCoord, legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite textureSprite, int widthIn, int heightIn) {
        if (org.kylebeep.legacyconnector.v1_7_10.client.DisplayLists.recording() && mcc$listed(() -> mcc$sprite(xCoord, yCoord, textureSprite, widthIn, heightIn))) return;
        mcc$sprite(xCoord, yCoord, textureSprite, widthIn, heightIn);
    }

    private void mcc$sprite(int xCoord, int yCoord, legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite textureSprite, int widthIn, int heightIn) {
        var gui = RenderContext.gui();
        if (gui == null || textureSprite == null) return;
        // 1.12.2 always drew the bound texture with the sprite's uvs: a sprite the mod placed itself on a sheet of its own has none in the atlas
        var modern = textureSprite.mcc$placedByMod() && !net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS.equals(RenderContext.texture())
                ? null : textureSprite.mcc$modern();
        if (modern != null) {
            RenderContext.mcc$tint(gui);
            gui.blit(xCoord, yCoord, (int) zLevel, widthIn, heightIn, modern);
        } else {
            mcc$blitUV(xCoord, yCoord, widthIn, heightIn, textureSprite.getMinU(), textureSprite.getMinV(), textureSprite.getMaxU(), textureSprite.getMaxV());
        }
    }

    /** Blits the bound texture's UV rectangle (0..1 coordinates) to a screen rectangle. */
    public static void mcc$blitUV(int x, int y, int width, int height, float u0, float v0, float u1, float v1) {
        if (org.kylebeep.legacyconnector.v1_7_10.client.DisplayLists.recording() && org.kylebeep.legacyconnector.v1_7_10.client.DisplayLists.whole(() -> mcc$blitUV(x, y, width, height, u0, v0, u1, v1))) return;
        var gui = RenderContext.gui();
        if (gui == null) return;
        RenderContext.mcc$tint(gui);
        final int res = 65536;
        gui.blit(RenderContext.texture(), x, y, width, height, u0 * res, v0 * res, Math.round((u1 - u0) * res), Math.round((v1 - v0) * res), res, res);
    }

    public static void drawModalRectWithCustomSizedTexture(int x, int y, float u, float v, int width, int height, float textureWidth, float textureHeight) {
        if ((RenderContext.gui() != null || RenderContext.pose() == null) && org.kylebeep.legacyconnector.v1_7_10.client.DisplayLists.recording() && org.kylebeep.legacyconnector.v1_7_10.client.DisplayLists.whole(() -> drawModalRectWithCustomSizedTexture(x, y, u, v, width, height, textureWidth, textureHeight))) return;
        var gui = RenderContext.gui();
        if (gui != null) {
            RenderContext.mcc$tint(gui);
            gui.blit(RenderContext.texture(), x, y, u, v, width, height, (int) textureWidth, (int) textureHeight);
            return;
        }
        // outside a gui frame (an item or entity renderer drawing a flat image in the world, as MDX's spear does): 1.12's immediate quad
        // at the current matrix, with the bound texture
        float f = 1.0F / textureWidth;
        float f1 = 1.0F / textureHeight;
        var tessellator = legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator.getInstance();
        var buffer = tessellator.getBuffer();
        buffer.begin(7, legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.DefaultVertexFormats.POSITION_TEX);
        buffer.pos(x, y + height, 0.0D).tex(u * f, (v + height) * f1).endVertex();
        buffer.pos(x + width, y + height, 0.0D).tex((u + width) * f, (v + height) * f1).endVertex();
        buffer.pos(x + width, y, 0.0D).tex((u + width) * f, v * f1).endVertex();
        buffer.pos(x, y, 0.0D).tex(u * f, v * f1).endVertex();
        tessellator.draw();
    }

    public static void drawScaledCustomSizeModalRect(int x, int y, float u, float v, int uWidth, int vHeight, int width, int height, float tileWidth, float tileHeight) {
        if (org.kylebeep.legacyconnector.v1_7_10.client.DisplayLists.recording() && org.kylebeep.legacyconnector.v1_7_10.client.DisplayLists.whole(() -> drawScaledCustomSizeModalRect(x, y, u, v, uWidth, vHeight, width, height, tileWidth, tileHeight))) return;
        var gui = RenderContext.gui();
        if (gui == null) return;
        RenderContext.mcc$tint(gui);
        gui.blit(RenderContext.texture(), x, y, width, height, u, v, uWidth, vHeight, (int) tileWidth, (int) tileHeight);
    }
}
