package org.kylebeep.legacyconnector.v1_16_5.newbiome.layer;

import java.util.ArrayList;
import java.util.List;
import org.kylebeep.legacyconnector.v1_16_5.migrate.BiomeManager1165;
import org.kylebeep.legacyconnector.v1_16_5.newbiome.LegacyBiomeIds1165;
import org.kylebeep.legacyconnector.v1_16_5.newbiome.context.Context;
import org.kylebeep.legacyconnector.v1_16_5.newbiome.layer.traits.C0Transformer;

/**
 * 1.16's {@code BiomeInitLayer} (MCP BiomeLayer) as Forge 36 patched it: the climate zones become biomes picked by weight from Forge's
 * {@code BiomeManager} lists. Forge's vanilla entries (desert 30, savanna 20, plains 10; legacy desert zone: desert, forest, mountains, swamp,
 * plains, taiga 10 each; warm: forest, dark forest, mountains, plains, birch forest, swamp 10 each; cool: forest, mountains, taiga, plains 10 each;
 * icy: snowy tundra 30, snowy taiga 10) plus what mods added through {@link BiomeManager1165}. A list no mod touched rolls in steps of 10, as
 * Forge's did ({@code nextRandom(total / 10) * 10}). Mods' biomes are numbered by {@link LegacyBiomeIds1165}.
 */
public class BiomeInitLayer implements C0Transformer {
    private static final int[][] VANILLA = {
            {2, 30, 35, 20, 1, 10},                          // DESERT
            {2, 10, 4, 10, 3, 10, 6, 10, 1, 10, 5, 10},      // DESERT_LEGACY
            {4, 10, 29, 10, 3, 10, 1, 10, 27, 10, 6, 10},    // WARM
            {4, 10, 3, 10, 5, 10, 1, 10},                    // COOL
            {12, 30, 30, 10}};                               // ICY
    private final boolean legacyDesert;
    private final int[][] ids = new int[5][];
    private final int[][] weights = new int[5][];
    private final boolean[] modded = new boolean[5];

    private final int fixedBiome;

    public BiomeInitLayer(boolean legacyDesert) {
        this(legacyDesert, -1);
    }

    /** 1.14's and 1.15's: a world setting could name one biome for the whole layer (-1: none). */
    public BiomeInitLayer(boolean legacyDesert, int fixedBiome) {
        this.legacyDesert = legacyDesert;
        this.fixedBiome = fixedBiome;
        for (BiomeManager1165.BiomeType type : BiomeManager1165.BiomeType.values()) {
            int t = type.ordinal();
            List<int[]> entries = new ArrayList<>();
            for (int i = 0; i < VANILLA[t].length; i += 2) entries.add(new int[] {VANILLA[t][i], VANILLA[t][i + 1]});
            List<BiomeManager1165.BiomeEntry> added = BiomeManager1165.getBiomes(type);
            for (BiomeManager1165.BiomeEntry entry : added) {
                int id = LegacyBiomeIds1165.id(entry.getKey().identifier());
                if (id >= 0) entries.add(new int[] {id, entry.getWeight()});
            }
            modded[t] = BiomeManager1165.isTypeListModded(type);
            ids[t] = entries.stream().mapToInt(e -> e[0]).toArray();
            weights[t] = entries.stream().mapToInt(e -> e[1]).toArray();
        }
    }

    @Override
    public int apply(Context context, int value) {
        if (fixedBiome >= 0) return fixedBiome;
        int special = (value & 3840) >> 8;
        value &= -3841;
        if (Layers.isOcean(value) || value == 14) return value;
        switch (value) {
            case 1:
                if (special > 0) return context.nextRandom(3) == 0 ? 39 : 38;
                return pick(BiomeManager1165.BiomeType.DESERT, context);
            case 2:
                if (special > 0) return 21;
                return pick(BiomeManager1165.BiomeType.WARM, context);
            case 3:
                if (special > 0) return 32;
                return pick(BiomeManager1165.BiomeType.COOL, context);
            case 4:
                return pick(BiomeManager1165.BiomeType.ICY, context);
            default:
                return 14;
        }
    }

    /** Forge 36's {@code getBiome}: {@code WeightedRandom.getWeightedItem(list, roll)}. */
    private int pick(BiomeManager1165.BiomeType type, Context context) {
        if (type == BiomeManager1165.BiomeType.DESERT && legacyDesert) type = BiomeManager1165.BiomeType.DESERT_LEGACY;
        int t = type.ordinal();
        int total = 0;
        for (int w : weights[t]) total += w;
        int roll = modded[t] ? context.nextRandom(total) : context.nextRandom(total / 10) * 10;
        for (int i = 0; i < ids[t].length; i++) {
            roll -= weights[t][i];
            if (roll < 0) return ids[t][i];
        }
        return ids[t].length == 0 ? 14 : ids[t][ids[t].length - 1];
    }
}
