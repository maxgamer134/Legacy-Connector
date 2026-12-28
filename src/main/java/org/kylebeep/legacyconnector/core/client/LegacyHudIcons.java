package org.kylebeep.legacyconnector.core.client;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.Set;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/**
 * The texture a legacy HUD handler finds bound. Up to 1.19.2 the game drew hearts, armour, food, bubbles, the bars and the crosshair from
 * {@code textures/gui/icons.png}, and Forge posted the events of these elements with that sheet bound (1.12.2 and 1.16.5 bound it before the event,
 * 1.18.2 and 1.19.2 in every overlay, so it was still bound from the one before). A handler that draws its own hearts blits the sheet's cells
 * without binding it. 1.21.1 draws sprites and leaves whatever texture was used last, and the cells came from that one.
 */
public final class LegacyHudIcons {
    private LegacyHudIcons() {}

    private static final Identifier ICONS = Identifier.withDefaultNamespace("textures/gui/icons.png");

    /** The layers once drawn from the sheet. Not the experience level: its number is text, which left the font bound. */
    private static final Set<Identifier> LAYERS = Set.of(VanillaGuiLayers.CROSSHAIR, VanillaGuiLayers.BOSS_OVERLAY, VanillaGuiLayers.JUMP_METER,
            VanillaGuiLayers.EXPERIENCE_BAR, VanillaGuiLayers.PLAYER_HEALTH, VanillaGuiLayers.ARMOR_LEVEL, VanillaGuiLayers.FOOD_LEVEL,
            VanillaGuiLayers.VEHICLE_HEALTH, VanillaGuiLayers.AIR_LEVEL);

    public static boolean drawnFromIcons(Identifier layer) {
        return LAYERS.contains(layer);
    }

    /** Binds the sheet when the layer's element was drawn from it; called before a legacy event of the layer is posted. */
    public static void bind(Identifier layer) {
        if (LAYERS.contains(layer)) RenderSystem.setShaderTexture(0, ICONS);
    }
}
