package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.core.client.ComposedSheets;
import org.kylebeep.legacyconnector.core.client.SheetArt;

/**
 * 1.7.10's {@code textures/gui/icons.png} (crosshair, hearts, armor, air, food, experience bar, jump bar). Vanilla replaced the
 * sheet with separate HUD sprites in 1.20.2, but mods that draw their own health bar or read these icons still blit from it, so
 * it is composed once from the modern sprites at the old positions and registered under the old name.
 */
public final class LegacyIcons {
    public static final ResourceLocation LOCATION = ResourceLocation.withDefaultNamespace("textures/gui/icons.png");

    private LegacyIcons() {}

    /** Registers the sheet the first time anything binds it (render thread). */
    public static void ensure() {
        ComposedSheets.ensure(LOCATION, LegacyIcons::compose);
    }

    /** The sheet (256x256 times the packs' scale, the caller's to close or keep), or null while the game's sprites are not loaded yet. */
    public static NativeImage compose() {
        // Bound before the game's resources had loaded (a mod binding it while it starts), no sprite is found: an empty sheet kept for
        // good drew Tinkers' Construct's hearts invisible. Nothing is registered then, and the next bind tries again.
        return SheetArt.compose(256, 256, 8, LegacyIcons::places);
    }

    private static void places(SheetArt sheet) {
        // every cell of the sheet up to 1.20.1 (absorption, frozen and mount hearts, ping bars, ...)
        for (var cell : org.kylebeep.legacyconnector.core.client.LegacyGuiIcons.layout()) sheet.put(cell.sprite(), cell.x(), cell.y());
        // crosshair, health containers and hearts (normal, blinking, poisoned, withered), hardcore row
        put(sheet, "crosshair", 0, 0);
        put(sheet, "heart/container", 16, 0);
        put(sheet, "heart/container_blinking", 25, 0);
        put(sheet, "heart/full", 52, 0);
        put(sheet, "heart/half", 61, 0);
        put(sheet, "heart/full_blinking", 70, 0);
        put(sheet, "heart/half_blinking", 79, 0);
        put(sheet, "heart/poisoned_full", 88, 0);
        put(sheet, "heart/poisoned_half", 97, 0);
        put(sheet, "heart/poisoned_full_blinking", 106, 0);
        put(sheet, "heart/poisoned_half_blinking", 115, 0);
        put(sheet, "heart/withered_full", 124, 0);
        put(sheet, "heart/withered_half", 133, 0);
        put(sheet, "heart/withered_full_blinking", 142, 0);
        put(sheet, "heart/withered_half_blinking", 151, 0);
        put(sheet, "heart/hardcore_full", 52, 45);
        put(sheet, "heart/hardcore_half", 61, 45);
        put(sheet, "heart/container_hardcore", 16, 45);
        // armor, air, food
        put(sheet, "armor_empty", 16, 9);
        put(sheet, "armor_half", 25, 9);
        put(sheet, "armor_full", 34, 9);
        put(sheet, "air", 16, 18);
        put(sheet, "air_bursting", 25, 18);
        put(sheet, "food_empty", 16, 27);
        put(sheet, "food_empty", 25, 27);
        put(sheet, "food_full", 52, 27);
        put(sheet, "food_half", 61, 27);
        put(sheet, "food_empty_hunger", 88, 27);
        put(sheet, "food_full_hunger", 88, 27);
        put(sheet, "food_half_hunger", 97, 27);
        // experience and jump bars
        put(sheet, "experience_bar_background", 0, 64);
        put(sheet, "experience_bar_progress", 0, 69);
        put(sheet, "jump_bar_background", 0, 84);
        put(sheet, "jump_bar_progress", 0, 89);
        // attack indicator row of 1.9+ (1.12): hotbar variant 18x18, crosshair bar 16x4 and the full-charge sword 16x16
        put(sheet, "hotbar_attack_indicator_background", 0, 94);
        put(sheet, "hotbar_attack_indicator_progress", 18, 94);
        put(sheet, "crosshair_attack_indicator_background", 36, 94);
        put(sheet, "crosshair_attack_indicator_progress", 52, 94);
        put(sheet, "crosshair_attack_indicator_full", 68, 94);
    }

    private static void put(SheetArt sheet, String hudSprite, int x, int y) {
        sheet.put("hud/" + hudSprite, x, y);
    }
}
