package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.client.renderer.CubeMap;
import net.minecraft.resources.Identifier;

/**
 * The title screen's panorama and the menu background that 1.19.2/1.20.1 mods swap by writing Minecraft's constants (made writable by their access
 * transformers): {@code TitleScreen.CUBE_MAP} and {@code PANORAMA_OVERLAY} (each new title screen built its panorama from them), and the dirt tile
 * {@code GuiComponent.BACKGROUND_LOCATION} / {@code Screen.BACKGROUND_LOCATION} drawn behind menus while no world is loaded. 1.21.1 keeps one shared
 * panorama and a menu background texture as final constants, so the writes land here ({@code $put$} rows) and the client mixins
 * ({@code PanoramaRenderer1201Mixin}, {@code ScreenMenuBackground1201Mixin}) draw with them. Nothing written: the game's own.
 */
public final class MenuBackgrounds1201 {
    private MenuBackgrounds1201() {}

    private static volatile CubeMap panorama;
    private static volatile Identifier panoramaOverlay;
    private static volatile Identifier menuBackground;
    private static volatile Identifier edition;

    /** {@code TitleScreen.CUBE_MAP = map}. */
    public static void setPanorama(CubeMap map) {
        panorama = map == null || map == gameCubeMap() ? null : map;
    }

    /** {@code TitleScreen.CUBE_MAP}: a mod's, else the one behind 1.21.1's shared panorama. */
    public static CubeMap titleCubeMap() {
        CubeMap written = panorama;
        return written != null ? written : gameCubeMap();
    }

    private static CubeMap gameCubeMap() {
        var renderer = Round15ClientCompat.titlePanorama(null);
        return renderer == null ? null : ((org.kylebeep.legacyconnector.mixin.PanoramaRendererAccessor) renderer).legacyconnector$getCubeMap();
    }

    /** {@code TitleScreen.MINECRAFT_EDITION} (up to 1.19.2): the picture under the title logo. */
    public static Identifier titleEdition() {
        Identifier written = edition;
        return written != null ? written : net.minecraft.client.gui.components.LogoRenderer.MINECRAFT_EDITION;
    }

    /** {@code TitleScreen.MINECRAFT_EDITION = texture}. */
    public static void setTitleEdition(Identifier texture) {
        edition = net.minecraft.client.gui.components.LogoRenderer.MINECRAFT_EDITION.equals(texture) ? null : texture;
    }

    /** The picture a mod put under the title logo, or null. */
    public static Identifier writtenEdition() {
        return edition;
    }

    /** {@code TitleScreen.PANORAMA_OVERLAY = texture}. */
    public static void setPanoramaOverlay(Identifier texture) {
        panoramaOverlay = texture;
    }

    /** {@code Screen.BACKGROUND_LOCATION = texture} (1.20.1) or {@code GuiComponent.BACKGROUND_LOCATION = texture} (1.19.2); the old dirt tile puts the game's own back. */
    public static void setMenuBackground(Identifier texture) {
        menuBackground = DEFAULT_BACKGROUND.equals(texture) || net.minecraft.client.gui.screens.Screen.MENU_BACKGROUND.equals(texture) ? null : texture;
    }

    // 1.20.1's own textures: what the fields held before a mod wrote them. The dirt tiles are not in 1.21.1's assets, but the layer serves them
    // (LegacySplitSheets), so a read answers them; writing either back puts the game's own drawing back
    static final Identifier DEFAULT_BACKGROUND = Identifier.withDefaultNamespace("textures/gui/options_background.png");
    static final Identifier DEFAULT_LIGHT_DIRT = Identifier.withDefaultNamespace("textures/gui/light_dirt_background.png");
    static final Identifier DEFAULT_HEADER_SEPARATOR = Identifier.withDefaultNamespace("textures/gui/header_separator.png");
    static final Identifier DEFAULT_FOOTER_SEPARATOR = Identifier.withDefaultNamespace("textures/gui/footer_separator.png");

    private static volatile Identifier lightDirt;
    private static volatile Identifier headerSeparator;
    private static volatile Identifier footerSeparator;

    /*
     * The static @Accessor pairs of 1.20.1 fields 1.21.1 removed (Mixin1201.REMOVED_STATIC_FIELDS): the getter answers what the field holds (the mod's
     * value, else 1.20.1's), the setter stores it. A menu theme library swaps them all at once and puts the defaults back for the vanilla theme.
     */

    /** {@code Screen.BACKGROUND_LOCATION} read through an accessor. */
    public static Identifier menuBackgroundLocation() {
        Identifier written = menuBackground;
        return written != null ? written : DEFAULT_BACKGROUND;
    }

    /** {@code Screen.BACKGROUND_LOCATION} written through an accessor. */
    public static void menuBackgroundLocation(Identifier texture) {
        setMenuBackground(texture);
    }

    /** {@code CreateWorldScreen.LIGHT_DIRT_BACKGROUND}: the tile 1.20.1 filled the world creation screen with. */
    public static Identifier lightDirtBackground() {
        Identifier written = lightDirt;
        return written != null ? written : DEFAULT_LIGHT_DIRT;
    }

    public static void lightDirtBackground(Identifier texture) {
        lightDirt = DEFAULT_LIGHT_DIRT.equals(texture) || net.minecraft.client.gui.screens.worldselection.CreateWorldScreen.TAB_HEADER_BACKGROUND.equals(texture) ? null : texture;
    }

    /** {@code CreateWorldScreen.HEADER_SEPERATOR}: the line under the tab bar (1.21.1: {@code Screen.HEADER_SEPARATOR}, also above lists). */
    public static Identifier headerSeparator() {
        Identifier written = headerSeparator;
        return written != null ? written : DEFAULT_HEADER_SEPARATOR;
    }

    public static void headerSeparator(Identifier texture) {
        headerSeparator = DEFAULT_HEADER_SEPARATOR.equals(texture) ? null : texture;
    }

    /** {@code CreateWorldScreen.FOOTER_SEPERATOR}: the line above the footer buttons (1.21.1: {@code Screen.FOOTER_SEPARATOR}, also below lists). */
    public static Identifier footerSeparator() {
        Identifier written = footerSeparator;
        return written != null ? written : DEFAULT_FOOTER_SEPARATOR;
    }

    public static void footerSeparator(Identifier texture) {
        footerSeparator = DEFAULT_FOOTER_SEPARATOR.equals(texture) ? null : texture;
    }

    /** The texture to draw where 1.21.1 draws {@code vanilla} as the menu header separator: a mod's, else vanilla's. */
    public static Identifier headerSeparatorOr(Identifier vanilla) {
        Identifier written = headerSeparator;
        return written != null ? written : vanilla;
    }

    /** As {@link #headerSeparatorOr}, for the footer separator. */
    public static Identifier footerSeparatorOr(Identifier vanilla) {
        Identifier written = footerSeparator;
        return written != null ? written : vanilla;
    }

    /** The world creation screen's tile a mod put in place of 1.20.1's light dirt, or null. */
    public static Identifier writtenLightDirt() {
        return lightDirt;
    }

    public static CubeMap panorama() {
        return panorama;
    }

    public static Identifier panoramaOverlay() {
        return panoramaOverlay;
    }

    /**
     * {@code Screen.renderDirtBackground}: the opaque dirt tile over the whole screen, 32 pixels wide and a quarter as bright (colour 64 of 255 up to 1.19.2,
     * 0.25 in 1.20.1), or the tile a mod wrote in its place. Up to 1.19.2 the caller's offset moved the picture by whole tiles; 1.20.1 has no offset.
     */
    public static void drawDirt(net.minecraft.client.gui.GuiGraphicsExtractor graphics, int width, int height, int offset, float shade) {
        Identifier written = menuBackground();
        graphics.setColor(shade, shade, shade, 1.0F);
        graphics.blit(written != null ? written : DEFAULT_BACKGROUND, 0, 0, 0, 0.0F, dirtTop(offset), width, height, 32, 32);
        graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** The dirt of 1.16.5 to 1.19.2, with the numbers a mod may have changed. */
    public static void drawDirt(net.minecraft.client.gui.GuiGraphicsExtractor graphics, int width, int height, int offset, MenuDirt1192 dirt) {
        if (dirt.tile() == MenuDirt1192.GAME.tile()) {
            drawDirt(graphics, width, height, offset, dirt.shade() / 255.0F);
            return;
        }
        LegacyListDirt1201.drawTiles(graphics, new LegacyListDirt1201.Tiles(0, 0, width, height, 0, Math.round(offset * dirt.tile())), dirt);
    }

    /** The first row of the picture for {@code offset}, which was added to the texture coordinate: one is a whole tile of 32. */
    static float dirtTop(int offset) {
        return offset * 32.0F;
    }

    /** The menu background a mod put in place of the dirt tile, or null. */
    public static Identifier menuBackground() {
        Identifier written = menuBackground;
        if (written != null) return written;
        Identifier legacy = org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyGuiComponent.BACKGROUND_LOCATION;
        return legacy == null || legacy.equals(org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyGuiComponent.DEFAULT_BACKGROUND) ? null : legacy;
    }
}
