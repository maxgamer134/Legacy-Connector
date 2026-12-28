package org.kylebeep.legacyconnector.v1_18_2.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.worldgen.LegacyWorldPresetPack;

/**
 * A Forge 40 world type ({@code ForgeWorldPreset}) a mod registers becomes a world preset in {@code #minecraft:normal}, named by the type's translation
 * key, whose generator stores the type's id alone and builds the mod's generator with the world's seed.
 */
class WorldPresetGenerator1182Test {
    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void registeredTypeIsAPresetInTheNormalTagAndBuildsTheModsGeneratorPerSeed() {
        Identifier id = Identifier.fromNamespaceAndPath("m", "sky_islands");
        long[] seen = {0};
        var lookup = net.minecraft.data.registries.VanillaRegistries.createLookup();
        ForgeWorldPreset1182 type = new ForgeWorldPreset1182((ForgeWorldPreset1182.IBasicChunkGeneratorFactory) (registries, seed) -> {
            seen[0] = seed;
            return new FlatLevelSource(FlatLevelGeneratorSettings.getDefault(lookup.lookupOrThrow(net.minecraft.core.registries.Registries.BIOME),
                    lookup.lookupOrThrow(net.minecraft.core.registries.Registries.STRUCTURE_SET),
                    lookup.lookupOrThrow(net.minecraft.core.registries.Registries.PLACED_FEATURE)));
        });
        WorldPresets1182.offer(Map.of(id, type));

        Map<String, Supplier<byte[]>> out = new HashMap<>();
        LegacyWorldPresetPack.contribute(out, WorldPresets1182.presets());
        assertTrue(new String(out.get("data/minecraft/tags/worldgen/world_preset/normal.json").get()).contains("\"m:sky_islands\""));
        JsonObject preset = com.google.gson.JsonParser.parseString(new String(out.get("data/m/worldgen/world_preset/sky_islands.json").get()))
                .getAsJsonObject();
        JsonObject generator = preset.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld").getAsJsonObject("generator");
        assertEquals("legacyconnector:forge_world_preset_1182", generator.get("type").getAsString());
        assertEquals("m:sky_islands", generator.get("world_preset").getAsString());
        assertEquals("generator.m.sky_islands", WorldPresets1182.presets().get(0).translationKey());

        // the generator decodes from the preset object (vanilla's other fields are ignored) and writes the id alone
        WorldPresetGenerator1182 g = WorldPresetGenerator1182.CODEC.codec().parse(JsonOps.INSTANCE, generator).getOrThrow();
        assertEquals(id, g.preset());
        assertEquals("{\"world_preset\":\"m:sky_islands\"}", WorldPresetGenerator1182.CODEC.codec().encodeStart(JsonOps.INSTANCE, g).getOrThrow().toString());
        ChunkGenerator built = g.buildWith(null, 42L);
        assertTrue(built instanceof FlatLevelSource, "the mod's generator: " + built);
        assertEquals(42L, seen[0]);

        // a type no loaded mod registered builds nothing (the world falls back to vanilla's generator)
        assertNull(new WorldPresetGenerator1182(Identifier.fromNamespaceAndPath("gone", "type")).buildWith(null, 1L));
        assertSame(type, WorldPresets1182.get(id));
    }
}
