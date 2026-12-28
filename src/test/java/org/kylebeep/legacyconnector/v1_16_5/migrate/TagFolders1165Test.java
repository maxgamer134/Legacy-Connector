package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** Forge 36's {@code tagFolder}: NeoForge's tag directory of the registry also reads the mod's old folder. */
class TagFolders1165Test {
    @AfterEach
    void reset() {
        TagFolders1165.clear();
    }

    @Test
    void oldFolderIsReadForTheRegistrysNeoForgeDirectory() {
        TagFolders1165.register(ResourceKey.createRegistryKey(Identifier.parse("mymod:gas")), "gases");
        assertEquals("tags/gases", TagFolders1165.oldDirectory("tags/mymod/gas"));
        assertNull(TagFolders1165.oldDirectory("tags/gases"), "the old folder is not aliased further");
    }

    @Test
    void slashesAreTrimmed() {
        TagFolders1165.register(ResourceKey.createRegistryKey(Identifier.parse("mymod:thing")), "/things/");
        assertEquals("tags/things", TagFolders1165.oldDirectory("tags/mymod/thing"));
    }

    @Test
    void sameFolderOrAVanillaRegistrysFolderIsNotRecorded() {
        TagFolders1165.register(ResourceKey.createRegistryKey(Identifier.parse("mymod:gas")), "mymod/gas");
        assertNull(TagFolders1165.oldDirectory("tags/mymod/gas"));
        TagFolders1165.register(ResourceKey.createRegistryKey(Identifier.parse("mymod:block_like")), "block");
        assertNull(TagFolders1165.oldDirectory("tags/mymod/block_like"));
        TagFolders1165.register(ResourceKey.createRegistryKey(Identifier.parse("mymod:none")), null);
        assertNull(TagFolders1165.oldDirectory("tags/mymod/none"));
    }

    @Test
    void vanillaDirectoriesMatchTheHost() {
        // the guard's names are the host's own tag folders
        assertEquals("tags/block", Registries.tagsDirPath(Registries.BLOCK));
        assertEquals("tags/item", Registries.tagsDirPath(Registries.ITEM));
    }

    @Test
    void tagLoadersAnswerTheir116NameAndFolder() {
        TagFolders1165.clear();
        net.minecraft.tags.TagLoader<Object> items = new net.minecraft.tags.TagLoader<>(id -> java.util.Optional.empty(), "tags/item");
        assertEquals("tags/items", TagFolders1165.tagLoaderDirectory(items));
        assertEquals("item", TagFolders1165.tagLoaderName(items));
        assertEquals("tags/items", org.kylebeep.legacyconnector.v1_20_1.migrate.Round11Compat.tagLoaderDirectory(items));
        net.minecraft.tags.TagLoader<Object> biomes = new net.minecraft.tags.TagLoader<>(id -> java.util.Optional.empty(), "tags/worldgen/biome");
        assertEquals("tags/worldgen/biome", TagFolders1165.tagLoaderDirectory(biomes));
        // Forge 36's tagFolder of the tile entity type registry
        net.minecraft.tags.TagLoader<Object> blockEntities = new net.minecraft.tags.TagLoader<>(id -> java.util.Optional.empty(), "tags/block_entity_type");
        assertEquals("tags/tile_entity_types", TagFolders1165.tagLoaderDirectory(blockEntities));
        assertEquals("tags/enchantments", TagFolders1165.legacyDirectory("tags/enchantment"));
        TagFolders1165.register(ResourceKey.createRegistryKey(Identifier.fromNamespaceAndPath("somemod", "gas")), "gases");
        net.minecraft.tags.TagLoader<Object> gases = new net.minecraft.tags.TagLoader<>(id -> java.util.Optional.empty(), "tags/somemod/gas");
        assertEquals("tags/gases", TagFolders1165.tagLoaderDirectory(gases));
        assertEquals("gases", TagFolders1165.tagLoaderName(gases));
        TagFolders1165.clear();
    }
}
