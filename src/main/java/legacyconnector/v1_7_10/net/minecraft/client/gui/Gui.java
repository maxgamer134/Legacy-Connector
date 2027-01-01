package legacyconnector.v1_7_10.net.minecraft.client.gui;

import legacyconnector.v1_7_10.net.minecraft.util.IIcon;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/** 1.7.10 drawing helpers, drawn through the active {@code GuiGraphics}. */
public class Gui {
    public static final ResourceLocation optionsBackground = new ResourceLocation("textures/gui/options_background.png");
    public static final ResourceLocation statIcons = new ResourceLocation("textures/gui/container/stats_icons.png");
    public static final ResourceLocation icons = new ResourceLocation("textures/gui/icons.png");
    protected float zLevel;

    protected void drawHorizontalLine(int x1, int x2, int y, int color) {
        if (x2 < x1) {
            int t = x1;
            x1 = x2;
            x2 = t;
        }
        drawRect(x1, y, x2 + 1, y + 1, color);
    }

    protected void drawVerticalLine(int x, int y1, int y2, int color) {
        if (y2 < y1) {
            int t = y1;
            y1 = y2;
            y2 = t;
        }
        drawRect(x, y1 + 1, x + 1, y2, color);
    }

    public static void drawRect(int x1, int y1, int x2, int y2, int color) {
        if (mcc$inWorld()) { // an item renderer's charge bar: half transparent without the renderer asking
            legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glEnable(legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.GL_BLEND);
            mcc$plainBlend();
        }
        mcc$box(x1, y1, x2, y2, color);
        RenderContext.mcc$leaveColor(color);
        mcc$rectangleDone();
    }

    /** The picture of drawRect alone: for the places the old games drew a box without drawRect, which left the blending as it was. */
    public static void mcc$box(int x1, int y1, int x2, int y2, int color) {
        if (!mcc$inWorld() && org.kylebeep.legacyconnector.v1_7_10.client.DisplayLists.recording() && org.kylebeep.legacyconnector.v1_7_10.client.DisplayLists.whole(() -> mcc$box(x1, y1, x2, y2, color))) return;
        var gui = RenderContext.gui();
        if (gui != null) {
            RenderContext.mcc$fill(gui, x1, y1, x2, y2, color);
        } else if (mcc$inWorld()) mcc$flatQuad(x1, y1, x2, y2, color);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glEnable(legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.GL_TEXTURE_2D); // 1.7.10 switched it on again when done
    }

    /** The plain blend function; one that differs in the alpha factors only stays (a framebuffer's alpha alone shows them), so a screen's text is drawn in one go. */
    private static void mcc$plainBlend() {
        if (RenderContext.blendSrc() != 770 || RenderContext.blendDst() != 771) legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper.glBlendFunc(770, 771, 1, 0);
    }

    /** What 1.7.10 left behind a flat rectangle: textures on, blending off, the plain blend function. */
    private static void mcc$rectangleDone() {
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glDisable(legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.GL_BLEND);
        mcc$plainBlend();
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glEnable(legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.GL_TEXTURE_2D);
    }

    /** Whether a class has a method of {@code base} (with these parameters, returning nothing) of its own. */
    public static ClassValue<Boolean> mcc$overrides(Class<?> base, String name, Class<?>... parameters) {
        return new ClassValue<>() {
            @Override
            protected Boolean computeValue(Class<?> type) {
                var found = org.kylebeep.legacyconnector.util.OwnMethods.find(type, name, java.lang.invoke.MethodType.methodType(void.class, parameters));
                return found != null && found.declaredBy() != base;
            }
        };
    }

    /** The same behind a gradient, whose drawing also had the alpha test off and smooth shading. */
    public static void mcc$gradientDone() {
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glShadeModel(7424);
        mcc$rectangleDone();
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glEnable(3008);
    }

    /** Whether old code draws in the world (an item, a tile entity, a mob), where there is no screen: the old games' quads on the current matrix. */
    public static boolean mcc$inWorld() {
        return RenderContext.gui() == null && RenderContext.pose() != null;
    }

    /** drawRect outside a screen (an item renderer drawing its own charge bar): 1.7.10's untextured quad on the current matrix. */
    private static void mcc$flatQuad(int x1, int y1, int x2, int y2, int color) {
        var t = legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator.mcc$get$instance();
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glDisable(legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.GL_TEXTURE_2D);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glColor4f((color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F,
                (color >>> 24) / 255F);
        t.startDrawingQuads();
        t.addVertex(Math.min(x1, x2), Math.max(y1, y2), 0.0D);
        t.addVertex(Math.max(x1, x2), Math.max(y1, y2), 0.0D);
        t.addVertex(Math.max(x1, x2), Math.min(y1, y2), 0.0D);
        t.addVertex(Math.min(x1, x2), Math.min(y1, y2), 0.0D);
        t.draw();
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glEnable(legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.GL_TEXTURE_2D);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glColor4f(1F, 1F, 1F, 1F);
    }

    /**
     * A textured quad on the bound texture at zLevel, as 1.7.10 drew every GUI primitive: item renderers (and tile entity renderers)
     * call the Gui helpers where there is no modern screen to blit to (IC2's texture copier draws its slot icon this way, #324).
     */
    private void mcc$quad(double x, double y, double width, double height, double minU, double minV, double maxU, double maxV) {
        mcc$quadAt(x, y, zLevel, width, height, minU, minV, maxU, maxV);
    }

    public static void mcc$quadAt(double x, double y, double zLevel, double width, double height, double minU, double minV, double maxU, double maxV) {
        var t = legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator.mcc$get$instance();
        t.startDrawingQuads();
        t.addVertexWithUV(x, y + height, zLevel, minU, maxV);
        t.addVertexWithUV(x + width, y + height, zLevel, maxU, maxV);
        t.addVertexWithUV(x + width, y, zLevel, maxU, minV);
        t.addVertexWithUV(x, y, zLevel, minU, minV);
        t.draw();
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

    protected void drawGradientRect(int x1, int y1, int x2, int y2, int colorTop, int colorBottom) {
        if (!mcc$inWorld() && org.kylebeep.legacyconnector.v1_7_10.client.DisplayLists.recording() && mcc$listed(() -> Gui.this.mcc$gradientHere(x1, y1, x2, y2, colorTop, colorBottom))) return;
        mcc$gradientHere(x1, y1, x2, y2, colorTop, colorBottom);
    }

    private void mcc$gradientHere(int x1, int y1, int x2, int y2, int colorTop, int colorBottom) {
        var gui = RenderContext.gui();
        if (gui == null) {
            if (mcc$inWorld()) mcc$gradientQuad(x1, y1, x2, y2, colorTop, colorBottom);
            mcc$gradientDone();
            return;
        }
        // 1.7.10 drew the gradient at zLevel (tooltips raise it to 300 to lie over items); a lowered one stays at z 0 as it always did here
        mcc$gradient(gui, Math.max(0, (int) zLevel), x1, y1, x2, y2, colorTop, colorBottom);
    }

    private void mcc$gradientQuad(int x1, int y1, int x2, int y2, int colorTop, int colorBottom) {
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glDisable(legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.GL_TEXTURE_2D);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glEnable(legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.GL_BLEND);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glDisable(3008);
        mcc$plainBlend();
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glShadeModel(7425);
        var t = legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator.mcc$get$instance();
        t.startDrawingQuads();
        t.setColorRGBA_F((colorTop >> 16 & 255) / 255.0F, (colorTop >> 8 & 255) / 255.0F, (colorTop & 255) / 255.0F, (colorTop >>> 24) / 255.0F);
        t.addVertex(x2, y1, zLevel);
        t.addVertex(x1, y1, zLevel);
        t.setColorRGBA_F((colorBottom >> 16 & 255) / 255.0F, (colorBottom >> 8 & 255) / 255.0F, (colorBottom & 255) / 255.0F, (colorBottom >>> 24) / 255.0F);
        t.addVertex(x1, y2, zLevel);
        t.addVertex(x2, y2, zLevel);
        t.draw();
    }

    /** The old games' gradient with the state it left behind: blending off, alpha test and texture on. */
    public static void mcc$gradient(net.minecraft.client.gui.GuiGraphics gui, int z, int x1, int y1, int x2, int y2, int colorTop, int colorBottom) {
        var type = RenderContext.mcc$guiDepthOff() ? net.minecraft.client.renderer.RenderType.guiOverlay() : net.minecraft.client.renderer.RenderType.gui();
        RenderContext.mcc$unmodulated(gui, () -> gui.fillGradient(type, x1, y1, x2, y2, colorTop, colorBottom, z));
        mcc$gradientDone();
    }

    public void drawCenteredString(FontRenderer font, String text, int x, int y, int color) {
        font.drawStringWithShadow(text, x - font.getStringWidth(text) / 2, y, color);
    }

    public void drawString(FontRenderer font, String text, int x, int y, int color) {
        font.drawStringWithShadow(text, x, y, color);
    }

    /** Blits a 256x256-texture region from the bound texture (the classic 1.7.10 behaviour). */
    public void drawTexturedModalRect(int x, int y, int u, int v, int width, int height) {
        if (!mcc$inWorld() && org.kylebeep.legacyconnector.v1_7_10.client.DisplayLists.recording() && mcc$listed(() -> mcc$picture(x, y, u, v, width, height))) return;
        mcc$picture(x, y, u, v, width, height);
    }

    private void mcc$picture(int x, int y, int u, int v, int width, int height) {
        var gui = RenderContext.gui();
        if (gui == null) {
            if (mcc$inWorld()) mcc$quad(x, y, width, height, u / 256.0D, v / 256.0D, (u + width) / 256.0D, (v + height) / 256.0D);
            return;
        }
        // blit draws at once while legacy Tessellator geometry waits in the batch: flush it first so the order stays 1.7.10's
        // (Thaumcraft's darkening overlay, batched, covered the Thaumonomicon frame blitted after it)
        RenderContext.mcc$flushGui(gui);
        mcc$blitRaised(gui, x, y, u, v, width, height);
    }

    /** Where the item on the cursor begins: the game draws it at 232 + 150, its model reaches some way towards the player and away. */
    private static final float BELOW_CARRIED = 370.0F;

    /** How far a rectangle at zLevel is raised from {@code base}: one below the old tooltips' 300 lay under the carried item, wherever the screen draws now. */
    public static float mcc$raise(float base, float zLevel) {
        if (zLevel <= 0.0F) return 0.0F;
        return zLevel >= 300.0F ? zLevel : Math.max(0.0F, Math.min(zLevel, BELOW_CARRIED - base));
    }

    /** The rectangle at zLevel, as 1.7.10's quad was: one that is raised above the items of a screen covers them. A lowered one stays at 0, like the gradient. */
    public final void mcc$blitRaised(net.minecraft.client.gui.GuiGraphics gui, int x, int y, int u, int v, int width, int height) {
        float z = mcc$raise(gui.pose().last().pose().m32(), zLevel);
        // a key list's translucent black background (it came out as a piece of the bound texture, narrower than its text)
        if (RenderContext.mcc$flat(gui, x, y, z, width, height)) return;
        RenderContext.mcc$tint(gui);
        org.kylebeep.legacyconnector.v1_7_10.client.SidePanels.drawn(gui.pose(), x, y, width, height);
        gui.pose().pushPose();
        gui.pose().translate(0.0F, 0.0F, z);
        try {
            if (!mcc$blitVanillaSheet(gui, x, y, u, v, width, height)) gui.blit(RenderContext.texture(), x, y, u, v, width, height);
        } finally {
            gui.pose().popPose();
        }
    }

    /**
     * Forge 1.4.7: a screen binds {@code /terrain.png} or {@code /gui/items.png} and draws a tile of it by pixel position (a tank gauge
     * tiles the liquid's block texture, {@code index % 16 * 16, index / 16 * 16}; Thermal Expansion, BuildCraft, Forestry). Those sheets do
     * not exist any more: each 16x16 cell is the sprite the sheet tables name ({@code SpriteSheets147}), so the rectangle is drawn cell by
     * cell from the block atlas, partial cells included. False when another texture is bound.
     */
    private static boolean mcc$blitVanillaSheet(net.minecraft.client.gui.GuiGraphics gui, int x, int y, int u, int v, int width, int height) {
        String sheet = RenderContext.sheet();
        if (sheet == null) return false;
        String norm = org.kylebeep.legacyconnector.v1_6_4.bridge.SpriteSheets147.normalize(sheet);
        boolean terrain = norm.equals(org.kylebeep.legacyconnector.v1_6_4.bridge.SpriteSheets147.TERRAIN);
        if (!terrain && !norm.equals(org.kylebeep.legacyconnector.v1_6_4.bridge.SpriteSheets147.ITEMS)) return false;
        if (u < 0 || v < 0 || width <= 0 || height <= 0) return true;
        var atlas = net.minecraft.client.Minecraft.getInstance().getTextureAtlas(net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS);
        for (int py = v; py < v + height; ) {
            int cellV = py >> 4, offV = py & 15, h = Math.min(16 - offV, v + height - py);
            for (int px = u; px < u + width; ) {
                int cellU = px >> 4, offU = px & 15, w = Math.min(16 - offU, u + width - px);
                int index = cellV * 16 + cellU;
                // past the sheet's sixteen rows lie the virtual tiles (ModLoader's, and those of items newer than the sheet)
                if (org.kylebeep.legacyconnector.v1_6_4.bridge.SpriteSheets147.drawnTile(sheet, index) == index) {
                    IIcon icon = org.kylebeep.legacyconnector.v1_6_4.bridge.SpriteSheets147.icon(sheet, index, terrain);
                    if (icon != null) {
                        var sprite = atlas.apply(net.minecraft.resources.ResourceLocation.parse(icon.mcc$modernName()));
                        int sw = sprite.contents().width(), sh = sprite.contents().height();
                        float du = sprite.getU1() - sprite.getU0(), dv = sprite.getV1() - sprite.getV0();
                        if (du > 0 && dv > 0) {
                            int atlasW = Math.round(sw / du), atlasH = Math.round(sh / dv);
                            gui.blit(sprite.atlasLocation(), x + px - u, y + py - v, w, h,
                                    sprite.getU0() * atlasW + offU * sw / 16.0F, sprite.getV0() * atlasH + offV * sh / 16.0F,
                                    Math.max(1, w * sw / 16), Math.max(1, h * sh / 16), atlasW, atlasH);
                        }
                    }
                }
                px += w;
            }
            py += h;
        }
        return true;
    }

    public void drawTexturedModelRectFromIcon(int x, int y, IIcon icon, int width, int height) {
        if (!mcc$inWorld() && org.kylebeep.legacyconnector.v1_7_10.client.DisplayLists.recording() && mcc$listed(() -> mcc$icon(x, y, icon, width, height))) return;
        mcc$icon(x, y, icon, width, height);
    }

    private void mcc$icon(int x, int y, IIcon icon, int width, int height) {
        org.kylebeep.legacyconnector.v1_7_10.client.IconDrawLog.record(x, y, icon, width, height);
        var gui = RenderContext.gui();
        if (icon == null || (gui == null && RenderContext.pose() == null)) return;
        if (gui == null || !(icon instanceof legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureAtlasSprite)
                && !icon.getClass().getName().startsWith("legacyconnector.")) {
            // a mod's own IIcon is a UV rectangle on the texture the mod bound (OpenMods' FakeIcons on the guide book
            // sheet; the left page mirrored, minU > maxU): drawn as 1.7.10 did, a quad on the bound texture
            mcc$quad(x, y, width, height, icon.getMinU(), icon.getMinV(), icon.getMaxU(), icon.getMaxV());
            return;
        }
        RenderContext.mcc$flushGui(gui);
        RenderContext.mcc$tint(gui);
        var sprite =net.minecraft.client.Minecraft.getInstance().getTextureAtlas(net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS)
                .apply(net.minecraft.resources.ResourceLocation.parse(icon.mcc$modernName()));
        gui.pose().pushPose();
        gui.pose().translate(0.0F, 0.0F, Math.max(0.0F, zLevel));
        gui.blit(x, y, 0, width, height, sprite);
        gui.pose().popPose();
    }

    /** An icon at the zLevel of the renderer that draws it ({@code RenderItem.renderIcon}). */
    public static void mcc$iconAt(int x, int y, IIcon icon, int width, int height, float zLevel) {
        Gui at = new Gui();
        at.zLevel = zLevel;
        at.drawTexturedModelRectFromIcon(x, y, icon, width, height);
    }

    public static void drawModalRectWithCustomSizedTexture(int x, int y, float u, float v, int width, int height, float texW, float texH) {
        if (!mcc$inWorld() && org.kylebeep.legacyconnector.v1_7_10.client.DisplayLists.recording() && org.kylebeep.legacyconnector.v1_7_10.client.DisplayLists.whole(() -> drawModalRectWithCustomSizedTexture(x, y, u, v, width, height, texW, texH))) return;
        var gui = RenderContext.gui();
        if (gui == null) {
            if (mcc$inWorld()) mcc$quadAt(x, y, 0.0D, width, height, u / texW, v / texH, (u + width) / texW, (v + height) / texH);
            return;
        }
        RenderContext.mcc$flushGui(gui);
        RenderContext.mcc$tint(gui);
        gui.blit(RenderContext.texture(), x, y, u, v, width, height, (int) texW, (int) texH);
    }

    /** 1.7.10's options background (the dirt tile); {@code textures/gui/options_background.png} is gone, the block texture is the same image. */
    public static final net.minecraft.resources.ResourceLocation MCC_OPTIONS_BACKGROUND = net.minecraft.resources.ResourceLocation.withDefaultNamespace("textures/block/dirt.png");

    /**
     * Tiles the options background over a rectangle as 1.7.10's lists did with the Tessellator: 32 screen pixels per tile, the texture
     * moved up by {@code vScroll} pixels, tinted with {@code rgb}.
     */
    public static void mcc$drawOptionsBackground(int x1, int y1, int x2, int y2, float vScroll, int rgb) {
        var gui = RenderContext.gui();
        if (gui == null || x2 <= x1 || y2 <= y1) return;
        gui.setColor((rgb >> 16 & 255) / 255.0F, (rgb >> 8 & 255) / 255.0F, (rgb & 255) / 255.0F, 1.0F);
        gui.blit(MCC_OPTIONS_BACKGROUND, x1, y1, x2 - x1, y2 - y1, x1, y1 + vScroll, x2 - x1, y2 - y1, 32, 32);
        RenderContext.mcc$colorBack(gui);
    }

    public static void drawScaledCustomSizeModalRect(int x, int y, float u, float v, int uW, int vH, int width, int height, float texW, float texH) {
        if (!mcc$inWorld() && org.kylebeep.legacyconnector.v1_7_10.client.DisplayLists.recording() && org.kylebeep.legacyconnector.v1_7_10.client.DisplayLists.whole(() -> drawScaledCustomSizeModalRect(x, y, u, v, uW, vH, width, height, texW, texH))) return;
        var gui = RenderContext.gui();
        if (gui == null) {
            if (mcc$inWorld()) mcc$quadAt(x, y, 0.0D, width, height, u / texW, v / texH, (u + uW) / texW, (v + vH) / texH);
            return;
        }
        RenderContext.mcc$tint(gui);
        gui.blit(RenderContext.texture(), x, y, width, height, u, v, uW, vH, (int) texW, (int) texH);
    }
}
