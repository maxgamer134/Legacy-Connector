package legacyconnector.v1_7_10.net.minecraft.world.gen.layer;

import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;

/** Hilly variants inside larger biomes (one in three, plus where the river noise allows). */
public class GenLayerHills extends GenLayer {
    /**
     * The river noise behind its zooms. The original never gave these zooms the world's seed (only the noise itself has it, through the river map), so
     * the mutated variants keep their shapes from world to world; seeding them here moves every one of them.
     */
    private final GenLayer rivers;

    public GenLayerHills(long seed, GenLayer biomes, GenLayer rivers) {
        super(seed);
        this.parent = biomes;
        this.rivers = rivers;
    }

    private static int hills(int b) {
        if (b == BiomeGenBase.desert.biomeID) return BiomeGenBase.desertHills.biomeID;
        if (b == BiomeGenBase.forest.biomeID) return BiomeGenBase.forestHills.biomeID;
        if (b == BiomeGenBase.birchForest.biomeID) return BiomeGenBase.birchForestHills.biomeID;
        if (b == BiomeGenBase.roofedForest.biomeID) return BiomeGenBase.plains.biomeID;
        if (b == BiomeGenBase.taiga.biomeID) return BiomeGenBase.taigaHills.biomeID;
        if (b == BiomeGenBase.megaTaiga.biomeID) return BiomeGenBase.megaTaigaHills.biomeID;
        if (b == BiomeGenBase.coldTaiga.biomeID) return BiomeGenBase.coldTaigaHills.biomeID;
        if (b == BiomeGenBase.icePlains.biomeID) return BiomeGenBase.iceMountains.biomeID;
        if (b == BiomeGenBase.jungle.biomeID) return BiomeGenBase.jungleHills.biomeID;
        if (b == BiomeGenBase.ocean.biomeID) return BiomeGenBase.deepOcean.biomeID;
        if (b == BiomeGenBase.extremeHills.biomeID) return BiomeGenBase.extremeHillsPlus.biomeID;
        if (b == BiomeGenBase.savanna.biomeID) return BiomeGenBase.savannaPlateau.biomeID;
        if (compareBiomesById(b, BiomeGenBase.mesaPlateau_F.biomeID)) return BiomeGenBase.mesa.biomeID;
        return b;
    }

    /**
     * As 1.7.10's {@code func_75904_a}: where the river noise says so, a biome becomes its mutated variant (id + 128, Sunflower Plains, Ice Spikes,
     * ...); elsewhere one in three becomes its hills variant (a mutated hills variant on the noise lines), kept only inside the biome. Coremod places
     * {@code CoremodSitesServer.MUTATION_TRY} (may it mutate) and {@code MUTATION_GET} (to which id) stand at both mutation tests.
     */
    @Override
    public int[] getInts(int x, int z, int w, int h) {
        int pw = w + 2;
        int[] in = parent.getInts(x - 1, z - 1, pw, h + 2);
        int[] river = rivers.getInts(x - 1, z - 1, pw, h + 2);
        int[] out = IntCache.getIntCache(w * h);
        for (int i = 0; i < h; i++) {
            for (int j = 0; j < w; j++) {
                initChunkSeed(j + x, i + z);
                int c = in[j + 1 + (i + 1) * pw];
                int r = river[j + 1 + (i + 1) * pw];
                boolean noise = (r - 2) % 29 == 0;
                if (c != 0 && r >= 2 && (r - 2) % 29 == 1 && c < 128) {
                    out[j + i * w] = mutated(x, z, j, i, c, c);
                } else if (nextInt(3) != 0 && !noise) {
                    out[j + i * w] = c;
                } else {
                    int hill = c == BiomeGenBase.plains.biomeID ? (nextInt(3) == 0 ? BiomeGenBase.forestHills.biomeID : BiomeGenBase.forest.biomeID)
                            : c == BiomeGenBase.deepOcean.biomeID && nextInt(3) == 0 ? (nextInt(2) == 0 ? BiomeGenBase.plains.biomeID : BiomeGenBase.forest.biomeID)
                            : hills(c);
                    if (noise && hill != c) hill = mutated(x, z, j, i, hill, c);
                    if (hill == c) {
                        out[j + i * w] = c;
                    } else {
                        int same = 0;
                        if (compareBiomesById(in[j + 1 + i * pw], c)) same++;
                        if (compareBiomesById(in[j + 2 + (i + 1) * pw], c)) same++;
                        if (compareBiomesById(in[j + (i + 1) * pw], c)) same++;
                        if (compareBiomesById(in[j + 1 + (i + 2) * pw], c)) same++;
                        out[j + i * w] = same >= 3 ? hill : c;
                    }
                }
            }
        }
        return out;
    }

    /** The mutated id of {@code biome} where it may mutate (1.7.10: when a biome is registered at id + 128), else {@code otherwise}. */
    private int mutated(int x, int z, int column, int row, int biome, int otherwise) {
        boolean vanilla = biome + 128 < BiomeGenBase.getBiomeGenArray().length && BiomeGenBase.getBiome(biome + 128) != null;
        if (!org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesServer.mutationAllowed(this, x, z, column, row, biome, vanilla)) return otherwise;
        return org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesServer.mutatedId(this, x, z, column, row, biome);
    }
}
