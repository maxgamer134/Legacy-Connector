package org.kylebeep.legacyconnector.v1_13_2.migrate;

import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_15_2.migrate.Biomes1152;
import org.kylebeep.legacyconnector.v1_15_2.migrate.LegacyDecorator1152;
import org.kylebeep.legacyconnector.v1_16_5.newbiome.LegacyBiomeIds1165;
import org.kylebeep.legacyconnector.v1_17_1.world.FeatureDecorator1171;

/**
 * 1.13's static fields of {@code Biome} that 1.14 moved to {@code FeatureDecorator} and {@code SurfaceBuilder} and that have no field to go to today: a mod's
 * biome names them where it adds its features. By the SRG id, which is all a dropped member has ({@code none-name} rows of forward/1.13.2/mc-fields.tsv).
 */
public final class Biomes1132 {
    private Biomes1132() {}

    /** 1.13's {@code Biome.getBiome(number, fallback)}: the biome of an old number, else the fallback. */
    public static Biome biome(int number, Biome fallback) {
        return LegacyBiomeIds1165.registryById(Biomes1152.registry(), number) instanceof Biome biome ? biome : fallback;
    }

    /** The decorator under its 1.14 name. */
    public static FeatureDecorator1171 decorator(String field) {
        return LegacyDecorator1152.field(decoratorName(field));
    }

    static String decoratorName(String field) {
        return switch (field) {
            case "field_201910_e" -> "COUNT_HEIGHTMAP";
            case "field_201911_f" -> "COUNT_TOP_SOLID";
            case "field_201912_g" -> "COUNT_HEIGHTMAP_32";
            case "field_201913_h" -> "COUNT_HEIGHTMAP_DOUBLE";
            case "field_201914_i" -> "COUNT_HEIGHT_64";
            case "field_201915_j" -> "NOISE_HEIGHTMAP_32";
            case "field_201916_k" -> "NOISE_HEIGHTMAP_DOUBLE";
            case "field_201919_n" -> "CHANCE_HEIGHTMAP";
            case "field_201920_o" -> "CHANCE_HEIGHTMAP_DOUBLE";
            case "field_201921_p" -> "CHANCE_PASSTHROUGH";
            case "field_204908_s" -> "CHANCE_TOP_SOLID_HEIGHTMAP";
            case "field_201922_q" -> "COUNT_EXTRA_HEIGHTMAP";
            case "field_201923_r" -> "COUNT_RANGE";
            case "field_201924_s" -> "COUNT_BIASED_RANGE";
            case "field_201925_t" -> "COUNT_VERY_BIASED_RANGE";
            case "field_205162_x" -> "RANDOM_COUNT_RANGE";
            case "field_201926_u" -> "CHANCE_RANGE";
            case "field_201927_v" -> "COUNT_CHANCE_HEIGHTMAP";
            case "field_201928_w" -> "COUNT_CHANCE_HEIGHTMAP_DOUBLE";
            case "field_201929_x" -> "COUNT_DEPTH_AVERAGE";
            case "field_204617_B" -> "TOP_SOLID_HEIGHTMAP_RANGE";
            case "field_204618_C" -> "TOP_SOLID_HEIGHTMAP_NOISE_BIASED";
            case "field_201930_y" -> "FOREST_ROCK";
            case "field_201931_z" -> "HELL_FIRE";
            case "field_201885_E" -> "DUNGEONS";
            case "field_201887_G" -> "LIGHT_GEM_CHANCE";
            case "field_201889_I" -> "END_ISLAND";
            case "field_201890_J" -> "CHORUS_PLANT";
            case "field_203197_y" -> "TOP_SOLID_HEIGHTMAP";
            case "field_201886_F" -> "DARK_OAK_TREE";
            case "field_205161_N" -> "ICEBERG";
            case "field_201891_K" -> "END_GATEWAY";
            default -> throw new IllegalArgumentException("not a 1.13 biome decorator: " + field);
        };
    }

    /** The block states the surface builder configurations were made of. */
    public static BlockState state(String field) {
        return (switch (field) {
            case "field_205411_T" -> Blocks.AIR;
            case "field_203802_aB" -> Blocks.DIRT;
            case "field_203803_aC" -> Blocks.GRASS_BLOCK;
            case "field_203804_aD" -> Blocks.PODZOL;
            case "field_203805_aE" -> Blocks.GRAVEL;
            case "field_203806_aF" -> Blocks.STONE;
            case "field_203807_aG" -> Blocks.COARSE_DIRT;
            case "field_203956_U" -> Blocks.SAND;
            case "field_203957_V" -> Blocks.RED_SAND;
            case "field_203958_W" -> Blocks.WHITE_TERRACOTTA;
            case "field_203959_X" -> Blocks.MYCELIUM;
            case "field_205406_ae" -> Blocks.NETHERRACK;
            case "field_205407_af" -> Blocks.END_STONE;
            default -> throw new IllegalArgumentException("not a 1.13 biome block: " + field);
        }).defaultBlockState();
    }

    /** 1.13's {@code BiomeProvider.getBiome(pos, fallback)}: the biome of a block column. */
    public static Biome biomeAt(net.minecraft.world.level.biome.BiomeSource source, net.minecraft.core.BlockPos pos, Biome fallback) {
        Biome found = org.kylebeep.legacyconnector.v1_15_2.world.Generation1152.noiseBiome(source, pos.getX() >> 2, pos.getY() >> 2, pos.getZ() >> 2);
        return found != null ? found : fallback;
    }

    /** 1.13's {@code BiomeProvider.getBiomes(x, z, width, depth)}: the biome of every block column of the area, row by row along x (at sea level). */
    public static Biome[] biomes(net.minecraft.world.level.biome.BiomeSource source, int x, int z, int width, int depth) {
        Biome[] out = new Biome[width * depth];
        for (int dz = 0; dz < depth; dz++) {
            for (int dx = 0; dx < width; dx++) {
                out[dx + dz * width] = org.kylebeep.legacyconnector.v1_15_2.world.Generation1152.noiseBiome(source, (x + dx) >> 2, 63 >> 2, (z + dz) >> 2);
            }
        }
        return out;
    }
}
