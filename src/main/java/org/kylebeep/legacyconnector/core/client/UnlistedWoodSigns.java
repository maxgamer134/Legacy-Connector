package org.kylebeep.legacyconnector.core.client;

import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.blockentity.HangingSignRenderer;
import net.minecraft.client.renderer.blockentity.SignRenderer;
import net.minecraft.client.resources.model.Material;
import net.minecraft.world.level.block.state.properties.WoodType;

/**
 * Signs of a wood type nobody registered. Up to 1.16.5 all signs were drawn with one model, and the texture was named after the wood when the sign was drawn, so
 * a mod could make a {@code WoodType} and stop there. Since 1.17 the game makes a model and a texture entry for each registered type when it loads; a sign of any
 * other type ended the game as soon as it came into view. Such a type gets the standard sign's model (all types have the same one) and the texture of its name.
 */
public final class UnlistedWoodSigns {
    private UnlistedWoodSigns() {}

    /** The standing and wall sign, as {@code LayerDefinitions} makes it for every registered type. */
    public static ModelPart sign() {
        return SignRenderer.createSignLayer().bakeRoot();
    }

    /** The hanging sign. */
    public static ModelPart hangingSign() {
        return HangingSignRenderer.createHangingSignLayer().bakeRoot();
    }

    /** The texture {@code known} has for the wood, or the one made from its name, which is kept there like {@code Sheets.addWoodType} does. */
    public static Material material(Material found, Map<WoodType, Material> known, WoodType wood, java.util.function.Function<WoodType, Material> byName) {
        return found != null || wood == null ? found : known.computeIfAbsent(wood, byName);
    }
}
