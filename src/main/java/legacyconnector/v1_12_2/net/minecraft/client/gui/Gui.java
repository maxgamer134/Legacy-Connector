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
        var gui = RenderContext.gui();
        // over what was drawn before when the legacy code runs without depth testing (a tooltip box lies over the item icons)
        if (gui != null) RenderContext.mcc$fill(gui, left, top, right, bottom, color);
    }

    protected void drawGradientRect(int left, int top, int right, int bottom, int startColor, int endColor) {
        var gui = RenderContext.gui();
        if (gui == null) return;
        // 1.12 drew the gradient at zLevel: tooltips raise it to 300 (and drop the depth test) to lie over the item icons and their counts,
        // which the modern screen draws at z 100 to 200; at z 0 the icons, the stack counts and tab titles covered the tooltip
        int z = Math.max(0, (int) zLevel);
        var type = RenderContext.mcc$guiDepthOff() ? net.minecraft.client.renderer.rendertype.RenderType.guiOverlay() : net.minecraft.client.renderer.rendertype.RenderType.gui();
        gui.fillGradient(type, left, top, right, bottom, startColor, endColor, z);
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
        var gui = RenderContext.gui();
        if (gui == null) return;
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
        var gui = RenderContext.gui();
        if (gui == null) return;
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
        var gui = RenderContext.gui();
        if (gui == null || textureSprite == null) return;
        // 1.12.2 always drew the bound texture with the sprite's uvs: a sprite the mod placed itself on a sheet of its own has none in the atlas
        var modern = textureSprite.mcc$placedByMod() && !net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS.equals(RenderContext.texture())
                ? null : textureSprite.mcc$modern();
        if (modern != null) {
            gui.blit(xCoord, yCoord, (int) zLevel, widthIn, heightIn, modern);
        } else {
            mcc$blitUV(xCoord, yCoord, widthIn, heightIn, textureSprite.getMinU(), textureSprite.getMinV(), textureSprite.getMaxU(), textureSprite.getMaxV());
        }
    }

    /** Blits the bound texture's UV rectangle (0..1 coordinates) to a screen rectangle. */
    public static void mcc$blitUV(int x, int y, int width, int height, float u0, float v0, float u1, float v1) {
        var gui = RenderContext.gui();
        if (gui == null) return;
        final int res = 65536;
        gui.blit(RenderContext.texture(), x, y, width, height, u0 * res, v0 * res, Math.round((u1 - u0) * res), Math.round((v1 - v0) * res), res, res);
    }

    public static void drawModalRectWithCustomSizedTexture(int x, int y, float u, float v, int width, int height, float textureWidth, float textureHeight) {
        var gui = RenderContext.gui();
        if (gui != null) {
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
        var gui = RenderContext.gui();
        if (gui != null) gui.blit(RenderContext.texture(), x, y, width, height, u, v, uWidth, vHeight, (int) tileWidth, (int) tileHeight);
    }
}
