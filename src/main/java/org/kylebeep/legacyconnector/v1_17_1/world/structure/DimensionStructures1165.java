package org.kylebeep.legacyconnector.v1_17_1.world.structure;

import com.google.common.collect.MapMaker;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.io.Reader;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceProvider;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The structure settings of a dimension as its 1.16 or 1.17 noise settings file lists them. 1.16.5's {@code generator.getSettings()} was the
 * {@code structures} part of that file and nothing else: a structure it leaves out has no grid in the dimension until a mod puts one into the map. The
 * loader keeps that part beside the dimension ({@code data/<namespace>/legacyconnector/structure_settings_1165/<path>.json}, its
 * {@code NoiseSettings1165.STRUCTURE_LIST_FOLDER}), because 1.21.1's noise settings have no place for it.
 */
final class DimensionStructures1165 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector");

    static final String FOLDER = "legacyconnector/structure_settings_1165";

    /** Read once for each noise settings object (empty: no file); by identity and weak, as a server reads its noise settings anew. */
    private static final Map<NoiseGeneratorSettings, Optional<StructureSettings1171>> READ = new MapMaker().weakKeys().makeMap();

    private DimensionStructures1165() {}

    /** The settings of the running server's dimension with these noise settings, or null without a file. */
    static StructureSettings1171 of(NoiseGeneratorSettings noise) {
        Optional<StructureSettings1171> known = READ.get(noise);
        if (known != null) return known.orElse(null);
        MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return null;
        var stems = server.registryAccess().registry(Registries.LEVEL_STEM).orElse(null);
        return stems == null ? null : of(noise, stems.entrySet(), server.getResourceManager());
    }

    /** As above, among these dimensions. */
    static StructureSettings1171 of(NoiseGeneratorSettings noise, Iterable<Map.Entry<ResourceKey<LevelStem>, LevelStem>> dimensions, ResourceProvider files) {
        return READ.computeIfAbsent(noise, k -> {
            for (Map.Entry<ResourceKey<LevelStem>, LevelStem> d : dimensions) {
                if (!(d.getValue().generator() instanceof NoiseBasedChunkGenerator g) || g.generatorSettings().value() != k) continue;
                StructureSettings1171 found = read(d.getKey().location(), files);
                if (found != null) return Optional.of(found);
            }
            return Optional.empty();
        }).orElse(null);
    }

    private static StructureSettings1171 read(ResourceLocation dimension, ResourceProvider files) {
        Optional<Resource> file = files.getResource(dimension.withPath(path -> FOLDER + "/" + path + ".json"));
        if (file.isEmpty()) return null;
        try (Reader r = file.get().openAsReader()) {
            return settings(JsonParser.parseReader(r).getAsJsonObject());
        } catch (IOException | RuntimeException e) {
            LOG.warn("1.16 structure settings of {} unreadable: {}", dimension, e.toString());
            return null;
        }
    }

    /** The {@code structures} part: no stronghold rings unless it has them; a structure nobody registered and a grid 1.16's codec refuses are left out. */
    static StructureSettings1171 settings(JsonObject structures) {
        Map<StructureFeature1171<?>, StructureFeatureConfiguration1171> grids = new HashMap<>();
        if (structures.get("structures") instanceof JsonObject list) {
            for (Map.Entry<String, JsonElement> e : list.entrySet()) {
                StructureFeature1171<?> feature = named(ResourceLocation.tryParse(e.getKey()));
                if (feature == null) continue;
                StructureFeatureConfiguration1171.CODEC.parse(JsonOps.INSTANCE, e.getValue())
                        .resultOrPartial(why -> LOG.warn("1.16 structure grid of {} left out: {}", e.getKey(), why)).ifPresent(grid -> grids.put(feature, grid));
            }
        }
        Optional<StrongholdConfiguration1171> stronghold = structures.has("stronghold")
                ? StrongholdConfiguration1171.CODEC.parse(JsonOps.INSTANCE, structures.get("stronghold")).result() : Optional.empty();
        return new StructureSettings1171(stronghold, grids);
    }

    /** The feature 1.16's registry had under the id: a vanilla one (in the name map without a namespace), one a mod registered or put into the name map. */
    private static StructureFeature1171<?> named(ResourceLocation id) {
        if (id == null) return null;
        if (id.getNamespace().equals("minecraft")) return StructureFeature1171.STRUCTURES_REGISTRY.get(id.getPath());
        if (BuiltInRegistries.STRUCTURE_TYPE.get(id) instanceof StructureFeature1171<?> registered) return registered;
        return StructureFeature1171.STRUCTURES_REGISTRY.get(id.toString());
    }
}
