package org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer;

import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.LegacyBiomeIds1165;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.area.AreaFactory;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.area.LazyArea;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 1.16's {@code Layer}: the end of a layer stack, read as biomes. A pixel is a 1.16 biome number ({@link LegacyBiomeIds1165}: the game's biomes
 * keep their 1.16 numbers, as Forge 36's biome registry did, mods' biomes follow); an unknown number reads as the ocean, logged once, where 1.16 threw
 * (a generator must not throw).
 */
public class Layer {
    private static final Logger LOGGER = LoggerFactory.getLogger("LegacyConnector/Layers1165");
    private static final java.util.Set<Integer> REPORTED = java.util.concurrent.ConcurrentHashMap.newKeySet();
    /** Public: mods read the area directly (1.16's field was private; mods opened it with access transformers). */
    public final LazyArea area;

    public Layer(AreaFactory<LazyArea> factory) {
        this.area = factory.make();
    }

    public Biome get(Registry<Biome> registry, int x, int z) {
        int id = this.area.get(x, z);
        ResourceKey<Biome> key = LegacyBiomeIds1165.key(id);
        Biome biome = key == null ? null : registry.get(key);
        if (biome != null) return biome;
        if (REPORTED.add(id)) LOGGER.error("Unknown biome id {} from a 1.16 biome layer (key {}); the ocean takes its place", id, key);
        Biome ocean = registry.get(net.minecraft.world.level.biome.Biomes.OCEAN);
        return ocean != null ? ocean : registry.byId(0);
    }
}
