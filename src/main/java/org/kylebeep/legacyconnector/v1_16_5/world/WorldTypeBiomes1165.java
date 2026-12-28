package org.kylebeep.legacyconnector.v1_16_5.world;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import org.kylebeep.legacyconnector.core.worldgen.BiomePlacement;
import org.kylebeep.legacyconnector.v1_16_5.migrate.ForgeWorldType1165;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The biomes of a 1.16 mod's world type in the overworld. Forge 36 offered a mod's {@code ForgeWorldType} on the create-world screen, and a mod whose
 * biomes came only from its own biome source (a layer stack) placed them only in worlds of that type. 1.21.1 has no world type registry, so the biomes
 * the type's biome source can make, and the vanilla overworld lacks, enter the overworld through the layer's biome placement ({@link BiomePlacement},
 * the pack's placement API), each modelled on the vanilla biome of the closest climate (temperature, downfall; an ocean on an ocean). The type's
 * source is built from the server's registries, as the create-world screen built it; the vanilla overworld stays as it is.
 */
public final class WorldTypeBiomes1165 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/WorldTypes1165");
    /** Forge 36's {@code BiomeManager.BiomeEntry} default: the weight a mod gave a biome it added to a climate list. */
    private static final int WEIGHT = 10;
    private static final Set<ResourceKey<Biome>> UNDERGROUND = Set.of(Biomes.LUSH_CAVES, Biomes.DRIPSTONE_CAVES, Biomes.DEEP_DARK);
    private static boolean installed;
    private static volatile List<BiomePlacement.Entry> cached;

    private WorldTypeBiomes1165() {
    }

    /** Called for each world type a mod makes: its biomes join the placement once a server's registries can build its source. */
    public static synchronized void install() {
        if (installed) return;
        installed = true;
        BiomePlacement.setEntries(WorldTypeBiomes1165::entries);
    }

    private static List<BiomePlacement.Entry> entries() {
        List<BiomePlacement.Entry> c = cached;
        if (c != null) return c;
        MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        // before a server (common setup) the sources cannot be built: nothing yet, asked again with the server's registries
        if (server == null) return List.of();
        Registry<Biome> biomes = server.registryAccess().lookupOrThrow(Registries.BIOME);
        Registry<NoiseGeneratorSettings> settings = server.registryAccess().lookupOrThrow(Registries.NOISE_SETTINGS);
        Set<ResourceKey<Biome>> vanilla = new LinkedHashSet<>();
        for (var pair : BiomePlacement.vanillaOverworld()) vanilla.add(pair.getSecond());
        List<BiomePlacement.Entry> out = new ArrayList<>();
        Set<ResourceKey<Biome>> seen = new LinkedHashSet<>();
        for (ForgeWorldType1165 type : ForgeWorldType1165.all()) {
            ChunkGenerator generator;
            try {
                generator = type.createChunkGenerator(biomes, settings, server.getWorldData().worldGenOptions().seed(), "");
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("A 1.16 world type's generator could not be built; its biomes stay out of the overworld", e);
                continue;
            }
            if (generator == null) continue;
            for (Holder<Biome> holder : generator.getBiomeSource().possibleBiomes()) {
                ResourceKey<Biome> key = holder.unwrapKey().orElseGet(() -> biomes.getResourceKey(holder.value()).orElse(null));
                if (key == null || vanilla.contains(key) || !seen.add(key)) continue;
                ResourceKey<Biome> analog = analog(biomes, biomes.getOrThrow(key), vanilla);
                if (analog != null) out.add(new BiomePlacement.Entry(key, analog, WEIGHT));
            }
        }
        if (!out.isEmpty()) LOG.info("1.16 world types: {} biome(s) placed in the overworld through the legacy biome placement", out.size());
        cached = List.copyOf(out);
        return cached;
    }

    /** The vanilla overworld biome of the closest climate, of the same kind (ocean or land; never an underground biome). */
    static ResourceKey<Biome> analog(Registry<Biome> biomes, Holder<Biome> biome, Set<ResourceKey<Biome>> vanilla) {
        boolean ocean = biome.is(BiomeTags.IS_OCEAN);
        float t = biome.value().getBaseTemperature();
        float d = biome.value().getModifiedClimateSettings().downfall();
        ResourceKey<Biome> best = null;
        double bestDistance = Double.MAX_VALUE;
        for (ResourceKey<Biome> key : vanilla) {
            if (UNDERGROUND.contains(key)) continue;
            Holder<Biome> v = biomes.get(key).orElse(null);
            if (v == null || v.is(BiomeTags.IS_OCEAN) != ocean || !ocean && (v.is(BiomeTags.IS_RIVER) || v.is(BiomeTags.IS_BEACH))) continue;
            double dt = v.value().getBaseTemperature() - t;
            double dd = v.value().getModifiedClimateSettings().downfall() - d;
            double distance = dt * dt + dd * dd;
            if (distance < bestDistance) {
                bestDistance = distance;
                best = key;
            }
        }
        return best;
    }

    static {
        // read from the closed world's biomes, its data packs' included
        org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(() -> {
            cached = null;
        });
    }
}
