package org.kylebeep.legacyconnector.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.client.event.ComputeFovModifierEvent;

/** The narrowed view while an old mod's bow is drawn: the game gives it to its own bow only. */
public final class OldBowZoom {
    private OldBowZoom() {}

    /** Forge 1.12.2 gave it to every {@code ItemBow}, before {@code FOVUpdateEvent}. */
    public static void before1122(ComputeFovModifierEvent event) {
        before1122(event, ModBows.source(event.getPlayer().getUseItem().getItem()));
    }

    static void before1122(ComputeFovModifierEvent event, String sourceVersion) {
        if (ModBows.is1122(event.getPlayer().getUseItem().getItem()) && !gameBowOnly(sourceVersion)) zoom(event);
    }

    /** A bow of a 1.8 to 1.11.2 mod, once the 1.12.2 event was posted: as {@link #after1710}. */
    public static void afterOlder(ComputeFovModifierEvent event, float before) {
        afterOlder(event, before, org.kylebeep.legacyconnector.core.LegacyConfig.modernWeaponCombat(), ModBows.source(event.getPlayer().getUseItem().getItem()));
    }

    static void afterOlder(ComputeFovModifierEvent event, float before, boolean modernCombat, String sourceVersion) {
        after(event, before, modernCombat, ModBows.is1122(event.getPlayer().getUseItem().getItem()) && gameBowOnly(sourceVersion));
    }

    /**
     * Whether the game a mod was made for asked for its own bow by name, so that a mod had to change the view for its own. So the games of 1.8.9 to 1.11.2
     * did, and Forge 1.8.9 left it so; whether a Forge from 1.9 to 1.11.2 already asked for any {@code ItemBow} is not known, and a bow whose mod did
     * nothing gets the zoom either way while {@code items.modernCombat} is on.
     */
    static boolean gameBowOnly(String sourceVersion) {
        return sourceVersion.matches("1\\.(8|9|10|11)(\\..*)?");
    }

    /**
     * 1.7.10 gave it to the game's bow only and left the others to {@code FOVUpdateEvent}: a bow whose mod changed the view itself ({@code before}
     * is the value that event was given) keeps that alone, one whose mod did nothing gets the game's as part of {@code items.modernCombat}. With that
     * setting off it is 1.7.10's: no zoom.
     */
    public static void after1710(ComputeFovModifierEvent event, float before) {
        after1710(event, before, org.kylebeep.legacyconnector.core.LegacyConfig.modernWeaponCombat());
    }

    static void after1710(ComputeFovModifierEvent event, float before, boolean modernCombat) {
        after(event, before, modernCombat, ModBows.is1710(event.getPlayer().getUseItem().getItem()));
    }

    static void after(ComputeFovModifierEvent event, float before, boolean modernCombat, boolean bow) {
        if (bow && modernCombat && event.getNewFovModifier() == before) zoom(event);
    }

    private static void zoom(ComputeFovModifierEvent event) {
        float drawn = drawn(event.getPlayer());
        if (drawn > 0) event.setNewFovModifier(zoomed(event.getNewFovModifier(), event.getFovModifier(), drawn, Minecraft.getInstance().options.fovEffectScale().get().floatValue()));
    }

    /** {@code now} with the game's bow zoom, as if it had been in {@code raw} when the game weakened that by the player's "FOV Effects" setting. */
    static float zoomed(float now, float raw, float drawn, float effects) {
        return now - effects * raw * drawn * 0.15F;
    }

    /** How far the bow in use is drawn, by the game's formula. */
    static float drawn(Player player) {
        if (!player.isUsingItem()) return 0;
        float drawn = player.getTicksUsingItem() / 20.0F;
        return drawn > 1.0F ? 1.0F : drawn * drawn;
    }
}
