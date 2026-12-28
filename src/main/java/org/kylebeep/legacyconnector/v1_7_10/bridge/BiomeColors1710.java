package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.core.worldgen.LegacyBiomeColors;
import org.kylebeep.legacyconnector.core.worldgen.LegacyClimate;

/** The 1.7.10 {@code BiomeEvent} colour listeners, asked for the modern biome that is the legacy one ({@link LegacyBiomeColors}). */
public final class BiomeColors1710 implements LegacyBiomeColors.Lane {
    public static final BiomeColors1710 LANE = new BiomeColors1710();
    /** Whether the biome's own grass or foliage method reaches the event: a biome class with a fixed colour never posted it. */
    private final Map<BiomeGenBase, boolean[]> posts = new ConcurrentHashMap<>();

    private BiomeColors1710() {}

    @Override
    public int apply(LegacyBiomeColors.Kind kind, Identifier id, int color) {
        BiomeGenBase biome = LegacyEntitySpawns.ownLegacyBiome(id);
        return biome == null ? color : apply(kind, biome, color);
    }

    private static boolean reaches(java.util.function.Supplier<Integer> colour) {
        try {
            return LegacyBiomeColors.probe(colour).posts();
        } catch (RuntimeException | LinkageError e) {
            return false; // the biome's own method cannot run here
        }
    }

    int apply(LegacyBiomeColors.Kind kind, BiomeGenBase biome, int color) {
        if (kind == LegacyBiomeColors.Kind.WATER) {
            // the old water colour multiplied a blue texture: only a listener's answer is converted, the modern colour has no legacy form
            int before = LegacyBiomeColors.probe(biome::getWaterColorMultiplier).value(), after = biome.getWaterColorMultiplier();
            return after == before ? color : LegacyClimate.modernWater(after);
        }
        boolean grass = kind == LegacyBiomeColors.Kind.GRASS;
        boolean[] reaches = posts.computeIfAbsent(biome, b -> new boolean[] {reaches(() -> b.getBiomeGrassColor(0, 64, 0)), reaches(() -> b.getBiomeFoliageColor(0, 64, 0))});
        if (!reaches[grass ? 0 : 1]) return color;
        int answer = grass ? biome.getModdedBiomeGrassColor(color) : biome.getModdedBiomeFoliageColor(color);
        return (answer & 0xFFFFFF) == (color & 0xFFFFFF) ? color : answer & 0xFFFFFF | color & 0xFF000000;
    }
}
