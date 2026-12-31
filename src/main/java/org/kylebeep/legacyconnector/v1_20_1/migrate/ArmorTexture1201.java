package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

/**
 * Forge's {@code HumanoidArmorLayer.getArmorResource(entity, stack, slot, type)} (1.13 to 1.20.1), which named the texture of every armour piece the layer
 * drew. NeoForge 1.21.1 asks {@code ClientHooks.getArmorTexture} instead. The layer has the method again ({@code HumanoidArmorResourceLegacy1201Mixin}, an
 * {@code E} row of {@code mixin-targets.tsv}) and is asked through it, so an injection into it and a mod's own layer class that overrides it both name
 * the texture; the method itself answers with the texture 1.21.1 chose. Render thread only.
 */
public final class ArmorTexture1201 {
    private record Asked(ItemStack stack, String type, Supplier<ResourceLocation> game) {
    }

    private static Asked asked;

    private ArmorTexture1201() {
    }

    /** The texture of a piece the game draws: the layer's {@code getArmorResource}, {@code game} being 1.21.1's own choice. */
    public static ResourceLocation ask(Object layer, Entity entity, ItemStack stack, EquipmentSlot slot, String type, Supplier<ResourceLocation> game) {
        if (!(layer instanceof LegacyArmorResource own)) return game.get();
        Asked outer = asked;
        asked = new Asked(stack, type, game);
        try {
            ResourceLocation texture = own.getArmorResource(entity, stack, slot, type);
            return texture != null ? texture : game.get();
        } finally {
            asked = outer;
        }
    }

    /** The body of the put-back method: what the game chose for the piece it asks about, else (a mod asks by itself) Forge's rule. */
    public static ResourceLocation answer(Object layer, Entity entity, ItemStack stack, EquipmentSlot slot, String type) {
        Asked a = asked;
        if (a != null && a.stack() == stack && Objects.equals(a.type(), type)) return a.game().get();
        return Round7ClientCompat.armorResource(layer, entity, stack, slot, type);
    }
}
