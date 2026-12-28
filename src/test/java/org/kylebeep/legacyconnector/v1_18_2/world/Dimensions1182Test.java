package org.kylebeep.legacyconnector.v1_18_2.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.Lifecycle;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Set;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 1.18.2 dimension types made in code and the layer's 1.18.2 dimension source (DimensionTypes1182, ModDimensions1182, WritableAccess1182). */
class Dimensions1182Test {
    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void aDimensionTypeOf1182KeepsItsPartsAndItsDragonFight() {
        // AE2 11's spatial storage type: fixed time, no sky light, the full 1.18 height
        DimensionType type = DimensionTypes1182.create(OptionalLong.of(12000L), false, false, false, false, 1.0D, false, false, false, false, false, 0, 256, 256,
                BlockTags.INFINIBURN_OVERWORLD, Identifier.fromNamespaceAndPath("ae2", "spatial_storage"), 0.0F);
        assertEquals(0, type.minY());
        assertEquals(256, type.height());
        assertEquals(12000L, type.fixedTime().getAsLong());
        assertEquals(15, type.monsterSettings().monsterSpawnBlockLightLimit(), "1.18.2 counted block light in the 0..7 test, no separate limit");
        assertFalse(DimensionTypes1182.createDragonFight(type));
        DimensionType fight = DimensionTypes1182.create(OptionalLong.empty(), false, false, false, false, 1.0D, true, false, false, false, false, -64, 384, 384,
                BlockTags.INFINIBURN_END, Identifier.fromNamespaceAndPath("test", "arena"), 0.0F);
        assertTrue(DimensionTypes1182.createDragonFight(fight), "as made");
    }

    @Test
    void theWritableAccessAnswersTheGivenTypesAndTheRestFromTheWorld() {
        MappedRegistry<DimensionType> types = ModDimensions1182.gamesTypes();
        assertEquals(Set.of(BuiltinDimensionTypes.OVERWORLD, BuiltinDimensionTypes.OVERWORLD_CAVES, BuiltinDimensionTypes.NETHER, BuiltinDimensionTypes.END),
                types.registryKeySet());
        WritableAccess1182 access = WritableAccess1182.withTypes(types, new RegistryAccess.ImmutableRegistryAccess(List.of()));
        assertSame(types, access.ownedWritableRegistryOrThrow(Registries.DIMENSION_TYPE));
        assertSame(access, DimensionTypes1182.registerBuiltin(access));
        assertEquals(1, access.registries().count());
    }

    @Test
    void withoutModsTheSourceWritesNoneOfTheGamesOwnDimensions() {
        String key = "legacyconnector.forge1201.sources";
        String old = System.getProperty(key);
        System.setProperty(key, "test=1.18.2");
        try {
            MappedRegistry<DimensionType> types = new MappedRegistry<>(Registries.DIMENSION_TYPE, Lifecycle.stable());
            MappedRegistry<LevelStem> stems = new MappedRegistry<>(Registries.LEVEL_STEM, Lifecycle.stable());
            // no biomes or noise settings here: the game's own nether and end are left out, the mods' stems (none) are written
            ModDimensions1182.collect(types, stems, new RegistryAccess.ImmutableRegistryAccess(List.of()), 0L);
            assertEquals(0, types.size(), "the game's own dimension types come from data");
            assertEquals(0, stems.size());
            var made = DimensionTypes1182.defaultDimensions(WritableAccess1182.withTypes(ModDimensions1182.gamesTypes(),
                    new RegistryAccess.ImmutableRegistryAccess(List.of())), 0L);
            assertEquals(Set.<ResourceKey<LevelStem>>of(), made.registryKeySet());
        } finally {
            if (old == null) System.clearProperty(key);
            else System.setProperty(key, old);
        }
    }
}
