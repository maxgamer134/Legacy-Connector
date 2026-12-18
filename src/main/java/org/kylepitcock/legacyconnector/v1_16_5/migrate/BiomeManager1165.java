package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import com.google.common.collect.ImmutableList;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import org.kylepitcock.legacyconnector.core.worldgen.BiomePlacement;

/**
 * Forge 36's {@code BiomeManager}: a mod adds its overworld biome to a climate type's list with a weight ({@code addBiome}). Forge 37 removed it (1.18
 * biomes are placed by climate parameters). The entries go to the layer's legacy biome placement ({@link BiomePlacement}), each modelled on a vanilla
 * biome of its type, as the 1.7.10 and 1.12.2 biome lists are. Forge's own vanilla entries are not listed ({@code getBiomes} returns what mods added).
 */
public final class BiomeManager1165 {
    public enum BiomeType {
        DESERT, DESERT_LEGACY, WARM, COOL, ICY;

        /** The vanilla biome a mod biome of this type shares climate points with. */
        ResourceKey<Biome> analog() {
            return switch (this) {
                case DESERT, DESERT_LEGACY -> Biomes.DESERT;
                case WARM -> Biomes.PLAINS;
                case COOL -> Biomes.TAIGA;
                case ICY -> Biomes.SNOWY_PLAINS;
            };
        }
    }

    public static class BiomeEntry {
        private final ResourceKey<Biome> key;
        /** {@code WeightedRandom.Item.weight}. */
        public final int weight;

        public BiomeEntry(ResourceKey<Biome> key, int weight) {
            this.key = key;
            this.weight = weight;
        }

        public ResourceKey<Biome> getKey() {
            return key;
        }

        public int getWeight() {
            return weight;
        }
    }

    private static final Map<BiomeType, List<BiomeEntry>> BIOMES = new EnumMap<>(BiomeType.class);
    private static final List<ResourceKey<Biome>> ADDITIONAL = new ArrayList<>();
    private static boolean installed;

    private BiomeManager1165() {}

    public static synchronized boolean addBiome(BiomeType type, BiomeEntry entry) {
        if (type == null || entry == null || entry.getKey() == null) return false;
        BIOMES.computeIfAbsent(type, t -> new ArrayList<>()).add(entry);
        if (!installed) {
            installed = true;
            BiomePlacement.setEntries(BiomeManager1165::entries);
        }
        return true;
    }

    public static synchronized boolean removeBiome(BiomeType type, BiomeEntry entry) {
        List<BiomeEntry> list = BIOMES.get(type);
        return list != null && list.removeIf(e -> e == entry || e.getKey().equals(entry.getKey()));
    }

    public static synchronized ImmutableList<BiomeEntry> getBiomes(BiomeType type) {
        List<BiomeEntry> list = BIOMES.get(type);
        return list == null ? ImmutableList.of() : ImmutableList.copyOf(list);
    }

    public static synchronized void addAdditionalOverworldBiomes(ResourceKey<Biome> biome) {
        if (biome != null && !ADDITIONAL.contains(biome)) ADDITIONAL.add(biome);
    }

    public static synchronized List<ResourceKey<Biome>> getAdditionalOverworldBiomes() {
        return ImmutableList.copyOf(ADDITIONAL);
    }

    public static synchronized boolean isTypeListModded(BiomeType type) {
        List<BiomeEntry> list = BIOMES.get(type);
        return list != null && !list.isEmpty();
    }

    private static synchronized List<BiomePlacement.Entry> entries() {
        List<BiomePlacement.Entry> out = new ArrayList<>();
        for (Map.Entry<BiomeType, List<BiomeEntry>> e : BIOMES.entrySet()) {
            for (BiomeEntry b : e.getValue()) {
                if (b.weight > 0 && b.getKey().isFor(Registries.BIOME)) out.add(new BiomePlacement.Entry(b.getKey(), e.getKey().analog(), b.weight));
            }
        }
        return out;
    }
}
