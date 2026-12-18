package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import net.minecraft.client.renderer.CubeMap;
import net.minecraft.resources.ResourceLocation;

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
    private static volatile ResourceLocation panoramaOverlay;
    private static volatile ResourceLocation menuBackground;

    /** {@code TitleScreen.CUBE_MAP = map}. */
    public static void setPanorama(CubeMap map) {
        panorama = map;
    }

    /** {@code TitleScreen.PANORAMA_OVERLAY = texture}. */
    public static void setPanoramaOverlay(ResourceLocation texture) {
        panoramaOverlay = texture;
    }

    /** {@code Screen.BACKGROUND_LOCATION = texture} (1.20.1) or {@code GuiComponent.BACKGROUND_LOCATION = texture} (1.19.2). */
    public static void setMenuBackground(ResourceLocation texture) {
        menuBackground = texture;
    }

    public static CubeMap panorama() {
        return panorama;
    }

    public static ResourceLocation panoramaOverlay() {
        return panoramaOverlay;
    }

    /** The menu background a mod put in place of the dirt tile, or null. */
    public static ResourceLocation menuBackground() {
        ResourceLocation written = menuBackground;
        if (written != null) return written;
        ResourceLocation legacy = org.kylepitcock.legacyconnector.v1_19_2.migrate.LegacyGuiComponent.BACKGROUND_LOCATION;
        return legacy == null || legacy.equals(org.kylepitcock.legacyconnector.v1_19_2.migrate.LegacyGuiComponent.DEFAULT_BACKGROUND) ? null : legacy;
    }
}
