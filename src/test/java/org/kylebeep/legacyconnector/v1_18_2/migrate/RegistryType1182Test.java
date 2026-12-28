package org.kylebeep.legacyconnector.v1_18_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.StairBlock;
import org.junit.jupiter.api.Test;

/**
 * Forge 1.18.2's {@code getRegistryType()} is the class the entry's registry was declared for, not the entry's own class: LibX registers an entry
 * only when it equals {@code getRegistrySuperType()} of the event's registry.
 */
class RegistryType1182Test {
    @Test
    void anEntryAnswersItsRegistrysClass() {
        assertEquals(Block.class, RegistryNames1182.registryTypeOf(StairBlock.class));
        assertEquals(Block.class, RegistryNames1182.registryTypeOf(Block.class));
        assertEquals(Item.class, RegistryNames1182.registryTypeOf(BlockItem.class));
    }

    @Test
    void anObjectOfNoRegistryAnswersItsOwnClass() {
        assertEquals(String.class, RegistryNames1182.registryTypeOf(String.class));
    }

    @Test
    void worldgenRegistriesAndForgeWorldTypesAreTyped() {
        // Cyclops Core files entries by getRegistrySuperType(): biomes, structure features and Forge 40's world types each answer their own class
        assertEquals(net.minecraft.world.level.biome.Biome.class, org.kylebeep.legacyconnector.v1_18_2.Registry1182.typeOf(net.minecraft.core.registries.Registries.BIOME));
        assertEquals(org.kylebeep.legacyconnector.v1_18_2.world.structure.StructureFeature1182.class,
                org.kylebeep.legacyconnector.v1_18_2.Registry1182.typeOf(net.minecraft.core.registries.Registries.STRUCTURE_TYPE));
        assertEquals(org.kylebeep.legacyconnector.v1_18_2.world.ForgeWorldPreset1182.class, org.kylebeep.legacyconnector.v1_18_2.Registry1182.typeOf(
                net.minecraft.resources.ResourceKey.createRegistryKey(net.minecraft.resources.Identifier.fromNamespaceAndPath("forge", "world_types"))));
    }
    /**
     * Forge 40's {@code ForgeRegistryEntry} was the super class of every Forge registry's entry class (and {@code RecipeSerializer} extended
     * {@code IForgeRegistryEntry}): an entity type or recipe serializer held until its registration event is an entry before it is registered
     * (LibX filters its pending entries with {@code instanceof IForgeRegistryEntry}).
     */
    @Test
    void anEntryOfAForgeRegistryIsOneBeforeItIsRegistered() {
        org.junit.jupiter.api.Assertions.assertTrue(org.kylebeep.legacyconnector.v1_18_2.Registry1182.isEntryClass(net.minecraft.world.entity.EntityType.class));
        org.junit.jupiter.api.Assertions.assertTrue(org.kylebeep.legacyconnector.v1_18_2.Registry1182.isEntryClass(
                net.minecraft.world.level.block.entity.BlockEntityType.class));
        org.junit.jupiter.api.Assertions.assertTrue(org.kylebeep.legacyconnector.v1_18_2.Registry1182.isEntryClass(
                net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer.class));
        org.junit.jupiter.api.Assertions.assertTrue(org.kylebeep.legacyconnector.v1_18_2.Registry1182.isEntryClass(net.minecraft.world.level.biome.Biome.class));
        org.junit.jupiter.api.Assertions.assertFalse(org.kylebeep.legacyconnector.v1_18_2.Registry1182.isEntryClass(String.class));
        org.junit.jupiter.api.Assertions.assertFalse(org.kylebeep.legacyconnector.v1_18_2.Registry1182.isEntryClass(Object.class));
    }

    /** Forge 40 answered null for a vanilla registry it had no Forge registry for (Architectury then registers into the vanilla registry). */
    @Test
    void onlyRegistriesForge40HadAreForgeRegistries() {
        assertEquals(false, Registries1182.hadForgeRegistry(net.minecraft.resources.Identifier.withDefaultNamespace("worldgen/trunk_placer_type")));
        assertEquals(true, Registries1182.hadForgeRegistry(net.minecraft.resources.Identifier.withDefaultNamespace("worldgen/foliage_placer_type")));
        assertEquals(true, Registries1182.hadForgeRegistry(net.minecraft.resources.Identifier.withDefaultNamespace("block")));
        // Forge 40 had ForgeRegistries.ENCHANTMENTS; 1.21.1's enchantments are data, and the manager answers the legacy registry
        assertEquals(true, Registries1182.hadForgeRegistry(net.minecraft.resources.Identifier.withDefaultNamespace("enchantment")));
        assertEquals(true, Registries1182.hadForgeRegistry(net.minecraft.resources.Identifier.fromNamespaceAndPath("somemod", "things")));
    }
}
