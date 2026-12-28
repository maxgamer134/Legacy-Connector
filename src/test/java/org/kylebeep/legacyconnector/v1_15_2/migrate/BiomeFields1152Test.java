package org.kylebeep.legacyconnector.v1_15_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.neoforged.neoforge.common.world.ModifiableBiomeInfo;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_18_2.world.BiomeLoading1182;

/** What a 1.15 mod writes to the fields of a game biome in its setup is in the biome the world loads. */
class BiomeFields1152Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        if (net.neoforged.fml.loading.LoadingModList.get() == null) {
            net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        }
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static ModifiableBiomeInfo.BiomeInfo.Builder load(Biome biome, String id) {
        var builder = ModifiableBiomeInfo.BiomeInfo.Builder.copyOf(biome.modifiableBiomeInfo().getOriginalBiomeInfo());
        BiomeFields1152.apply(new BiomeLoading1182(Identifier.parse(id), null, builder), Identifier.parse(id));
        return builder;
    }

    @Test
    void writtenValuesGoIntoTheLoadingBiome() {
        Biome plains = Biomes1152.vanillaField("PLAINS");
        assertEquals(0.8F, BiomeFields1152.temperature(plains));
        assertEquals(Biome.Precipitation.RAIN, BiomeFields1152.precipitation(plains));
        assertEquals(Biome.Precipitation.NONE, BiomeFields1152.precipitation(Biomes1152.vanillaField("DESERT")));

        BiomeFields1152.setTemperature(plains, -0.5F);
        assertEquals(Biome.Precipitation.SNOW, BiomeFields1152.precipitation(plains));
        BiomeFields1152.setPrecipitation(plains, Biome.Precipitation.NONE);
        BiomeFields1152.setWaterColor(plains, 0x393939);
        BiomeFields1152.setWaterFogColor(plains, 0x050533);
        assertEquals(-0.5F, BiomeFields1152.temperature(plains));
        assertEquals(0x393939, BiomeFields1152.waterColor(plains));

        var loaded = load(plains, "minecraft:plains").build();
        assertEquals(-0.5F, loaded.climateSettings().temperature());
        assertEquals(plains.getModifiedClimateSettings().downfall(), loaded.climateSettings().downfall());
        assertFalse(loaded.climateSettings().hasPrecipitation());
        assertEquals(0x393939, loaded.effects().getWaterColor());
        assertEquals(0x050533, loaded.effects().getWaterFogColor());
        // another biome keeps its own
        assertEquals(plains.getSpecialEffects().getFogColor(), loaded.effects().getFogColor());
        Biome forest = Biomes1152.vanillaField("FOREST");
        assertEquals(forest.getBaseTemperature(), load(forest, "minecraft:forest").build().climateSettings().temperature());
    }

    @Test
    void aSpawnAddedThroughTheFieldIsRemembered() {
        Biome forest = Biomes1152.vanillaField("FOREST");
        var spawn = new MobSpawnSettings.SpawnerData(EntityType.STRAY, 320, 4, 4);
        BiomeFields1152.spawners(forest).computeIfAbsent(MobCategory.MONSTER, c -> new java.util.ArrayList<>()).add(spawn);
        assertTrue(Biomes1152.getMobs(forest, MobCategory.MONSTER).contains(spawn));
        assertTrue(BiomeFields1152.spawners(forest).get(MobCategory.MONSTER).contains(spawn));
    }

    @Test
    void aFunctionMadeOfEntries() {
        org.kylebeep.legacyconnector.v1_16_5.migrate.FunctionEntry1165 entry = (manager, source, queue, limit) -> {};
        var id = Identifier.parse("mod:own");
        var function = org.kylebeep.legacyconnector.v1_16_5.migrate.Misc1165.commandFunction(id, new org.kylebeep.legacyconnector.v1_16_5.migrate.FunctionEntry1165[] {entry, entry});
        assertEquals(id, function.id());
        assertEquals(2, ((net.minecraft.commands.functions.InstantiatedFunction<?>) function).entries().size());
    }
}
