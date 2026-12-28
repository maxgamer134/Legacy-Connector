package org.kylebeep.legacyconnector.v1_16_5.newbiome;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.ToIntFunction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import org.kylebeep.legacyconnector.core.worldgen.BiomeVariants;
import org.kylebeep.legacyconnector.v1_16_5.newbiome.context.Context;
import org.kylebeep.legacyconnector.v1_16_5.newbiome.layer.BiomeEdgeLayer;
import org.kylebeep.legacyconnector.v1_16_5.newbiome.layer.Layers;
import org.kylebeep.legacyconnector.v1_16_5.newbiome.layer.RegionHillsLayer;
import org.kylebeep.legacyconnector.v1_16_5.newbiome.layer.RiverMixerLayer;
import org.kylebeep.legacyconnector.v1_16_5.newbiome.layer.ShoreLayer;
import org.kylebeep.legacyconnector.v1_16_5.world.BiomeTerrain1165;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MixedIn1201;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * What 1.16's overworld layers make of a biome with the mods' hooks in them ({@link BiomeVariants} places it). The vanilla overworld runs no layers since
 * 1.18, so the layers' stand-ins are asked one pixel at a time: a pixel inside a biome of the hills layer, a pixel between its neighbours of the edge and
 * shore layers, a river's of the river layer. The game's own answers (desert hills, beaches, rivers) are left out: 1.21.1 has its own.
 */
public final class LayerVariants1165 implements BiomeVariants.Source {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Biomes");
    /** River noise whose {@code (n - 2) % 29} is 2: not 1 (the mutated variant) and not 0 (mutation of the hill). */
    private static final int PLAIN_NOISE = 4;
    private static final int RIVER = 7;
    private static final int BEACH = 16;
    /** 1.16's oceans have depth -1 (frozen, warm, ...) and -1.8 (deep), its rivers -0.5, its swamps -0.2. */
    private static final float OCEAN_DEPTH = -0.75F;
    private static final int MOST_KEPT = 50_000;

    private record Between(int biome, int north, int east, int south, int west) {}

    private final Map<Between, List<BiomeVariants.Variant>> between = new ConcurrentHashMap<>();
    private final Set<String> warned = ConcurrentHashMap.newKeySet();

    @Override
    public boolean hooked() {
        between.clear(); // a new server: mods read their lists again
        return MixedIn1201.any(RegionHillsLayer.class) || MixedIn1201.any(ShoreLayer.class) || MixedIn1201.any(BiomeEdgeLayer.class)
                || MixedIn1201.any(RiverMixerLayer.class);
    }

    @Override
    public boolean submerged(ResourceKey<Biome> biome) {
        return BiomeTerrain1165.depth(biome.identifier().toString()) < OCEAN_DEPTH;
    }

    @Override
    public List<BiomeVariants.Variant> inside(ResourceKey<Biome> biome) {
        int id = LegacyBiomeIds1165.id(biome.identifier());
        return ask("inside", biome, id, id, false, context -> RegionHillsLayer.INSTANCE.applyPixel(context, (x, z) -> id, (x, z) -> PLAIN_NOISE, 0, 0));
    }

    @Override
    public List<BiomeVariants.Variant> river(ResourceKey<Biome> biome) {
        int id = LegacyBiomeIds1165.id(biome.identifier());
        return ask("in a river of", biome, id, RIVER, false, context -> RiverMixerLayer.INSTANCE.applyPixel(context, (x, z) -> id, (x, z) -> RIVER, 0, 0));
    }

    @Override
    public List<BiomeVariants.Variant> beside(ResourceKey<Biome> biome, ResourceKey<Biome> north, ResourceKey<Biome> east, ResourceKey<Biome> south,
            ResourceKey<Biome> west) {
        Between key = new Between(id(biome), id(north), id(east), id(south), id(west));
        List<BiomeVariants.Variant> known = between.get(key);
        if (known != null) return known;
        // a mod's biome beside an ocean is a beach without hooks: when it answers itself, a mod lets it reach the water
        boolean sea = Layers.isOcean(key.north) || Layers.isOcean(key.east) || Layers.isOcean(key.south) || Layers.isOcean(key.west);
        List<BiomeVariants.Variant> made = ask("beside others", biome, key.biome, BEACH, sea, context -> {
            int edge = BiomeEdgeLayer.INSTANCE.apply(context, key.north, key.east, key.south, key.west, key.biome);
            return edge != key.biome ? edge : ShoreLayer.INSTANCE.apply(context, key.north, key.east, key.south, key.west, key.biome);
        });
        if (between.size() < MOST_KEPT) between.put(key, made);
        return made;
    }

    private static int id(ResourceKey<Biome> biome) {
        return LegacyBiomeIds1165.id(biome.identifier());
    }

    /** The answers of a pixel of {@code biome} that hooks gave: not {@code plain}, the layer's own, and the biome itself only where {@code itself} says so. */
    private List<BiomeVariants.Variant> ask(String where, ResourceKey<Biome> biome, int id, int plain, boolean itself, ToIntFunction<Context> pixel) {
        List<BiomeVariants.Variant> out = new ArrayList<>();
        try {
            boolean games = isGames(biome);
            for (Map.Entry<Integer, Double> answer : LayerDraws1165.of(pixel).entrySet()) {
                if (answer.getKey() == plain || answer.getKey() == id && (games || !itself)) continue;
                ResourceKey<Biome> made = LegacyBiomeIds1165.key(answer.getKey());
                if (made == null || games && isGames(made)) continue;
                out.add(new BiomeVariants.Variant(made, answer.getValue(), top(made) > top(biome) + 0.05F));
            }
        } catch (RuntimeException | LinkageError e) {
            if (warned.add(where + biome.identifier())) LOG.warn("1.16's map layers could not be asked for {} {}", where, biome.identifier(), e);
            return List.of();
        }
        return List.copyOf(out);
    }

    private static boolean isGames(ResourceKey<Biome> biome) {
        return biome.identifier().getNamespace().equals("minecraft");
    }

    /** How high 1.16's terrain went in a biome. */
    private static float top(ResourceKey<Biome> biome) {
        String id = biome.identifier().toString();
        return BiomeTerrain1165.depth(id) + BiomeTerrain1165.scale(id);
    }
}
