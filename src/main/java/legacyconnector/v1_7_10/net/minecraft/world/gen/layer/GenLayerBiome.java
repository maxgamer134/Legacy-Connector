package legacyconnector.v1_7_10.net.minecraft.world.gen.layer;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.util.WeightedRandom;
import legacyconnector.v1_7_10.net.minecraft.world.WorldType;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import legacyconnector.v1_7_10.net.minecraftforge.common.BiomeManager;
import org.kylebeep.legacyconnector.v1_6_4.bridge.TypeBiomes;

/** Turns climate codes into biomes, picking weighted entries from Forge's BiomeManager lists. */
public class GenLayerBiome extends GenLayer {
    @SuppressWarnings("unchecked")
    private final List<BiomeManager.BiomeEntry>[] biomes = new ArrayList[BiomeManager.BiomeType.values().length];
    /** The list of a mod's world type from before 1.7, which had no climates; else null. */
    private final BiomeGenBase[] mcc$old;

    public GenLayerBiome(long seed, GenLayer parent, WorldType worldType) {
        super(seed);
        this.parent = parent;
        this.mcc$old = TypeBiomes.drawn(worldType);
        for (BiomeManager.BiomeType type : BiomeManager.BiomeType.values()) {
            biomes[type.ordinal()] = new ArrayList<>(BiomeManager.getBiomes(type));
        }
        if (worldType == WorldType.DEFAULT_1_1) {
            // behind the entries of mods, which 1.7.10 kept here (1.12.2 dropped them)
            for (BiomeGenBase b : new BiomeGenBase[] {BiomeGenBase.desert, BiomeGenBase.forest, BiomeGenBase.extremeHills, BiomeGenBase.swampland,
                    BiomeGenBase.plains, BiomeGenBase.taiga}) biomes[BiomeManager.BiomeType.DESERT.ordinal()].add(new BiomeManager.BiomeEntry(b, 10));
        } else {
            biomes[BiomeManager.BiomeType.DESERT.ordinal()].addAll(BiomeManager.mcc$gameDesert());
        }
        // what mods from before 1.7 gave to or took from this type and not the default one
        List<BiomeGenBase> less = TypeBiomes.less(worldType);
        if (!less.isEmpty()) for (List<BiomeManager.BiomeEntry> list : biomes) list.removeIf(e -> less.contains(e.biome));
        for (BiomeGenBase b : TypeBiomes.more(worldType)) biomes[BiomeManager.BiomeType.WARM.ordinal()].add(new BiomeManager.BiomeEntry(b, 10));
    }

    @Override
    public int[] getInts(int x, int z, int w, int h) {
        int[] in = parent.getInts(x, z, w, h);
        int[] out = IntCache.getIntCache(w * h);
        for (int i = 0; i < h; i++) {
            for (int j = 0; j < w; j++) {
                initChunkSeed(j + x, i + z);
                int k = in[j + i * w];
                int special = (k & 3840) >> 8;
                k &= -3841;
                if (isBiomeOceanic(k)) out[j + i * w] = k;
                else if (k == BiomeGenBase.mushroomIsland.biomeID) out[j + i * w] = k;
                else if (mcc$old != null && k >= 1 && k <= 4) out[j + i * w] = oldBiome(k == 4);
                // the special variants (and the fallback) are coremod places: a hook answers the biome id in their stead (CoremodSitesGen.SPECIAL_BIOME)
                else if (k == 1) out[j + i * w] = special > 0 ? (nextInt(3) == 0 ? specialBiome(0, BiomeGenBase.mesaPlateau.biomeID, special)
                        : specialBiome(1, BiomeGenBase.mesaPlateau_F.biomeID, special)) : getWeightedBiomeEntry(BiomeManager.BiomeType.DESERT).biome.biomeID;
                else if (k == 2) out[j + i * w] = special > 0 ? specialBiome(2, BiomeGenBase.jungle.biomeID, special)
                        : getWeightedBiomeEntry(BiomeManager.BiomeType.WARM).biome.biomeID;
                else if (k == 3) out[j + i * w] = special > 0 ? specialBiome(3, BiomeGenBase.megaTaiga.biomeID, special)
                        : getWeightedBiomeEntry(BiomeManager.BiomeType.COOL).biome.biomeID;
                else if (k == 4) out[j + i * w] = getWeightedBiomeEntry(BiomeManager.BiomeType.ICY).biome.biomeID;
                else out[j + i * w] = specialBiome(4, BiomeGenBase.mushroomIsland.biomeID, special);
            }
        }
        return out;
    }

    /** Every biome alike; in the snow taiga or else the ice plains. */
    private int oldBiome(boolean snow) {
        BiomeGenBase b = mcc$old.length == 0 ? BiomeGenBase.plains : mcc$old[nextInt(mcc$old.length)];
        return snow && b != BiomeGenBase.taiga ? BiomeGenBase.icePlains.biomeID : b.biomeID;
    }

    /** 1.7.10 read these biome ids where coremods put their own choice of biome: the hook's id, or {@code vanilla} without one. */
    private static int specialBiome(int place, int vanilla, int special) {
        return org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesGen.specialBiome(place, vanilla, special);
    }

    protected BiomeManager.BiomeEntry getWeightedBiomeEntry(BiomeManager.BiomeType type) {
        // Mods add entries for biomes they disabled in their config (biome == null): those never generate.
        List<BiomeManager.BiomeEntry> list = new java.util.ArrayList<>(biomes[type.ordinal()].size());
        for (BiomeManager.BiomeEntry e : biomes[type.ordinal()]) if (e != null && e.biome != null && e.itemWeight > 0) list.add(e);
        if (list.isEmpty()) return new BiomeManager.BiomeEntry(BiomeGenBase.plains, 1);
        int total = WeightedRandom.getTotalWeight(list);
        // the game's own list in steps of ten: the same numbers as before Forge's lists, so a seed kept its biomes
        int pick = BiomeManager.isTypeListModded(type) || total < 10 ? nextInt(Math.max(1, total)) : nextInt(total / 10) * 10;
        for (BiomeManager.BiomeEntry e : list) {
            pick -= e.itemWeight;
            if (pick < 0) return e;
        }
        return list.get(0);
    }
}
