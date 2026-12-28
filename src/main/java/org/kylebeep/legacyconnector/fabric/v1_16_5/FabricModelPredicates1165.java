package org.kylebeep.legacyconnector.fabric.v1_16_5;

import legacyconnector.v1_21_1.net.minecraft.client.renderer.item.ItemProperties;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.item.ItemPropertyFunction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;

/**
 * Fabric API 1.16.5's {@code FabricModelPredicateProviderRegistry.register}: its 1.21.1 form takes only the clamped kind of function (1.17), which a
 * 1.16.5 mod's lambda or class is not. The game's own register calls take any function and leave the value as it is, as 1.16.5 did.
 */
public final class FabricModelPredicates1165 {
    private FabricModelPredicates1165() {}

    public static void register(Item item, Identifier id, ItemPropertyFunction function) {
        ItemProperties.register(item, id, function);
    }

    public static void register(Identifier id, ItemPropertyFunction function) {
        ItemProperties.registerGeneric(id, function);
    }
}
