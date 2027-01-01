package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Optional;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagLoader;
import org.junit.jupiter.api.Test;

/** The folder of a registry's tags has one name for a mod of 1.18.2 to 1.20.1, whether it asks the tag manager or the tag loader. */
class TagFolderNames1201Test {
    @Test
    void theManagerAndTheLoaderNameTheSameFolder() {
        for (var key : List.of(Registries.ITEM, Registries.BLOCK, Registries.FLUID, Registries.ENTITY_TYPE, Registries.GAME_EVENT, Registries.BIOME, Registries.POTION)) {
            TagLoader<Object> loader = new TagLoader<>(id -> Optional.empty(), Registries.tagsDirPath(key));
            assertEquals(Round11Compat.tagLoaderDirectory(loader), Round11Compat.tagDir(key));
            assertEquals(PackPaths1201.legacyTagDirectory(Registries.tagsDirPath(key)), Round11Compat.tagDir(key));
        }
    }

    @Test
    void theNamesAreTheOldOnes() {
        assertEquals("tags/items", Round11Compat.tagDir(Registries.ITEM));
        assertEquals("tags/entity_types", Round11Compat.tagDir(Registries.ENTITY_TYPE));
        assertEquals("tags/worldgen/biome", Round11Compat.tagDir(Registries.BIOME));
    }

    @Test
    void aLoaderOfTheModsOwnReadsTheFolderOfToday() {
        assertEquals("tags/item", PackPaths1201.modernFolder(Round11Compat.tagDir(Registries.ITEM)));
        assertEquals("tags/worldgen/biome", PackPaths1201.modernFolder("tags/worldgen/biome"));
        assertEquals("tags/my_registry", PackPaths1201.modernFolder("tags/my_registry"));
    }
}
