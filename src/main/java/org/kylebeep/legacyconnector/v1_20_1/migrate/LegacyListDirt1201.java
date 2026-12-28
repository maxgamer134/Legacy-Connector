package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import net.minecraft.client.gui.screens.options.controls.KeyBindsList;
import net.minecraft.client.gui.screens.worldselection.WorldSelectionList;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.kylebeep.legacyconnector.util.LegacyCallers;

/**
 * The look of an old mod's selection list, read in {@code AbstractSelectionList.render} of 1.14.4, 1.15.2, 1.16.5, 1.17.1, 1.18.2, 1.19.2 and 1.20.1:
 * the dirt tile behind the rows, scrolling with them; the lighter tile from the top of the screen to the list and from the list to the bottom; a black
 * shade of four pixels inside both edges. 1.21.1 draws a see-through texture and two lines in their place, which stay for the game's and native mods' lists.
 *
 * <p>The tile is {@code textures/gui/options_background.png} or what a mod wrote in its place. 1.21.1 has no such file; a resource pack's is used, else the
 * layer answers it with {@code block/dirt}: the same picture as 1.20.1's, and ten of its 256 pixels are another brown than up to 1.19.2.
 *
 * <p>1.13.2 is left as it is: its original was not at hand to read.
 */
public final class LegacyListDirt1201 {
    private LegacyListDirt1201() {}

    /** Not an old mod's list. */
    public static final int NONE = 0;
    /** 1.14 and 1.15: no switches; the strips are drawn by {@code renderHoleBackground}, which a list can replace. */
    public static final int HOLES = 1;
    /** 1.16 to 1.19: {@code setRenderBackground} and {@code setRenderTopAndBottom}; the rows are not clipped, the strips cover what sticks out. */
    public static final int SWITCHES = 2;
    /** 1.20: the rows are clipped, and the tile starts at the list's right and bottom edge, as in 1.21.1. */
    public static final int CLIPPED = 3;

    /** The tile drawn {@code width} by {@code height} at a place, starting at the texture's pixel {@code u}, {@code v}. */
    public record Tiles(int x, int y, int width, int height, int u, int v) {
        boolean empty() {
            return width <= 0 || height <= 0;
        }
    }

    /** What a list of a version ({@code "1.18.2"}) looks like. */
    public static int era(String version) {
        if (version == null || !version.startsWith("1.")) return NONE;
        int end = 2;
        while (end < version.length() && Character.isDigit(version.charAt(end))) end++;
        if (end == 2) return NONE;
        return switch (Integer.parseInt(version.substring(2, Math.min(end, 5)))) {
            case 14, 15 -> HOLES;
            case 16, 17, 18, 19 -> SWITCHES;
            case 20 -> CLIPPED;
            default -> NONE;
        };
    }

    private static final ClassValue<Integer> ERAS = new ClassValue<>() {
        @Override
        protected Integer computeValue(Class<?> type) {
            // a list built on a native library's own list looks as that library draws it
            return LegacyCallers.fromTranslatedJar(belowTheGame(type)) ? era(LegacyCallers.writtenFor(type)) : NONE;
        }
    };

    /** The class of {@code type}'s line whose superclass is the game's. */
    private static Class<?> belowTheGame(Class<?> type) {
        Class<?> top = type;
        while (top.getSuperclass() != null && !top.getSuperclass().getName().startsWith("net.minecraft.")) top = top.getSuperclass();
        return top;
    }

    /** The game's class a list is or stands on. */
    private static Class<?> game(Class<?> type) {
        return type.getName().startsWith("net.minecraft.") ? type : belowTheGame(type).getSuperclass();
    }

    /**
     * How much further right than {@link #scrollbar} a list of this class had its bar, read in the {@code getScrollbarPosition} of each class (the same
     * numbers in 1.14.4, 1.15.2, 1.16.5, 1.17.1, 1.18.2, 1.19.2 and 1.20.1); -1 for the game's other lists, which keep today's place. A mod's own class
     * adds to it by itself.
     */
    public static int scrollbarShift(Class<?> type) {
        Class<?> game = game(type);
        if (game == AbstractSelectionList.class || game == ObjectSelectionList.class || game == ContainerObjectSelectionList.class) return 0;
        if (game == OptionsList.class) return 32;
        if (game == KeyBindsList.class) return 15;
        if (game == ServerSelectionList.class) return 30;
        if (game == WorldSelectionList.class || game.getName().equals(LANGUAGES)) return 20;
        return -1;
    }

    /** Not public in the game. */
    private static final String LANGUAGES = "net.minecraft.client.gui.screens.options.LanguageSelectScreen$LanguageSelectionList";

    /** The key list's rows were 220 and 32 wide, an options list's 400, read in {@code getRowWidth} of the same versions; the other lists' are the same today. */
    public static final int KEY_ROW = 252, OPTION_ROW = 400;

    /** What a list of this class looks like: {@link #NONE} for the game's own and native mods' classes. */
    public static int era(Class<?> type) {
        return ERAS.get(type);
    }

    private static final ThreadLocal<Integer> SCREEN_HEIGHT = new ThreadLocal<>();

    /** The height an old list's constructor was given: 1.21.1's has no place for it, so it waits here for the constructor called next. */
    static void nextHeight(int height) {
        SCREEN_HEIGHT.set(height);
    }

    /** The height left by {@link #nextHeight}, once; -1 when the list was not built by old code. */
    public static int takeHeight() {
        Integer height = SCREEN_HEIGHT.get();
        if (height == null) return -1;
        SCREEN_HEIGHT.remove();
        return height;
    }

    /** The tiles behind the rows. Up to 1.19 they start at the list's top left corner; 1.20.1 passed the bottom right one as the start. */
    public static Tiles behind(int era, int left, int top, int right, int bottom, int scroll) {
        return new Tiles(left, top, right - left, bottom - top, era == CLIPPED ? right : left, (era == CLIPPED ? bottom : top) + scroll);
    }

    /** The strip from the top of the screen to the list: as wide as the list was built, which need not be its right edge. */
    public static Tiles above(int left, int top, int width) {
        return new Tiles(left, 0, width, top, 0, 0);
    }

    /** The strip from the list to the height it was built with. */
    public static Tiles below(int left, int bottom, int width, int height) {
        return new Tiles(left, bottom, width, height - bottom, 0, bottom);
    }

    /** Where the scroll bar was: from the middle of the width, whatever the list's left edge or its rows; some lists had it further ({@link #scrollbarShift}). */
    public static int scrollbar(int width, int shift) {
        return width / 2 + 124 + shift;
    }

    static Identifier tile() {
        Identifier written = MenuBackgrounds1201.menuBackground();
        return written != null ? written : MenuBackgrounds1201.DEFAULT_BACKGROUND;
    }

    public static void drawBehind(GuiGraphicsExtractor graphics, int era, Tiles tiles, MenuDirt1192 dirt) {
        if (era == CLIPPED) blit(graphics, tiles, 0.125F);
        else quad(graphics, tiles, 0, dirt.inner(), 255, 255, dirt.tile());
    }

    /** The screen's dirt in tiles of another size. */
    static void drawTiles(GuiGraphicsExtractor graphics, Tiles tiles, MenuDirt1192 dirt) {
        quad(graphics, tiles, 0, dirt.shade(), 255, 255, dirt.tile());
    }

    /** Both strips of a list of 1.16 or later. */
    public static void drawStrips(GuiGraphicsExtractor graphics, int era, Tiles above, Tiles below, MenuDirt1192 dirt) {
        if (era == CLIPPED) {
            blit(graphics, above, 0.25F);
            blit(graphics, below, 0.25F);
            return;
        }
        // over everything drawn there before, items included, and behind everything drawn after
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(519);
        quad(graphics, above, -100, dirt.shade(), 255, 255, dirt.tile());
        quad(graphics, below, -100, dirt.shade(), 255, 255, dirt.tile());
        RenderSystem.depthFunc(515);
        RenderSystem.disableDepthTest();
    }

    /** {@code renderHoleBackground(from, to, alphaFrom, alphaTo)} of 1.14 and 1.15. */
    public static void drawHole(GuiGraphicsExtractor graphics, int left, int width, int from, int to, int alphaFrom, int alphaTo) {
        quad(graphics, new Tiles(left, from, width, to - from, 0, from), 0, 64, alphaFrom, alphaTo, 32.0F);
    }

    public static void drawShades(GuiGraphicsExtractor graphics, int left, int top, int right, int bottom) {
        graphics.fillGradient(RenderType.guiOverlay(), left, top, right, top + 4, 0xFF000000, 0, 0);
        graphics.fillGradient(RenderType.guiOverlay(), left, bottom - 4, right, bottom, 0, 0xFF000000, 0);
    }

    private static void blit(GuiGraphicsExtractor graphics, Tiles t, float shade) {
        if (t.empty()) return;
        graphics.setColor(shade, shade, shade, 1.0F);
        graphics.blit(tile(), t.x, t.y, t.u, t.v, t.width, t.height, 32, 32);
        graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** Up to 1.19 the shade was the corners' colour, of 255. */
    private static void quad(GuiGraphicsExtractor graphics, Tiles t, int z, int shade, int alphaTop, int alphaBottom, float size) {
        if (t.empty()) return;
        RenderSystem.setShaderTexture(0, tile());
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        Matrix4f pose = graphics.pose().last().pose();
        float u0 = t.u / size, u1 = (t.u + t.width) / size, v0 = t.v / size, v1 = (t.v + t.height) / size;
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        b.addVertex(pose, t.x, t.y + t.height, z).setUv(u0, v1).setColor(shade, shade, shade, alphaBottom);
        b.addVertex(pose, t.x + t.width, t.y + t.height, z).setUv(u1, v1).setColor(shade, shade, shade, alphaBottom);
        b.addVertex(pose, t.x + t.width, t.y, z).setUv(u1, v0).setColor(shade, shade, shade, alphaTop);
        b.addVertex(pose, t.x, t.y, z).setUv(u0, v0).setColor(shade, shade, shade, alphaTop);
        BufferUploader.drawWithShader(b.buildOrThrow());
    }
}
