package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.Arrays;
import java.util.function.UnaryOperator;
import legacyconnector.v1_7_10.net.minecraft.world.WorldType;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import legacyconnector.v1_7_10.net.minecraft.world.gen.layer.GenLayer;
import legacyconnector.v1_7_10.net.minecraft.world.gen.layer.IntCache;
import legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.TerrainGen;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import org.kylebeep.legacyconnector.core.worldgen.LayerConversions;

/** 1.7.10's side of {@link LayerConversions}: a layer that answers the biome asked about, under whatever the mods put over it. */
final class LayerConversion1710 implements LayerConversions.Era {
    @Override
    public LayerConversions.Layer open(long seed) {
        return open(seed, original -> TerrainGen.getModdedBiomeGenerators(WorldType.DEFAULT, seed, original));
    }

    static LayerConversions.Layer open(long seed, UnaryOperator<GenLayer[]> mods) {
        Asked asked = new Asked();
        GenLayer[] made = mods.apply(new GenLayer[] {asked, asked, asked});
        if (made == null || made.length == 0 || made[0] == null || made[0] == asked) return null;
        GenLayer map = made[0];
        map.initWorldGenSeed(seed);
        return (id, x, z) -> {
            asked.id = id;
            asked.read = false;
            int out = map.getInts(x, z, 1, 1)[0];
            return asked.read ? out : id;
        };
    }

    private static final class Asked extends GenLayer {
        int id;
        boolean read;

        Asked() {
            super(1L);
        }

        @Override
        public int[] getInts(int x, int z, int w, int h) {
            read = true;
            int[] out = IntCache.getIntCache(w * h);
            Arrays.fill(out, 0, w * h, id);
            return out;
        }
    }

    @Override
    public int oldId(Holder<Biome> holder) {
        var key = holder.unwrapKey().orElse(null);
        if (key == null || !key.location().getNamespace().equals("minecraft")) return -1;
        String path = key.location().getPath();
        if (path.endsWith("caves") || path.equals("deep_dark")) return -1; // no old biome is underground
        BiomeGenBase legacy = LegacyEntitySpawns.legacyBiome(key.location());
        return legacy == null ? -1 : legacy.biomeID;
    }

    @Override
    public ResourceKey<Biome> modern(int oldId) {
        BiomeGenBase biome = BiomeGenBase.mcc$biomeOrOcean(oldId);
        if (biome == null || biome.biomeID != oldId || biome.mcc$isModBiome()) return null;
        var id = LegacyEntitySpawns.modernBiome(biome);
        return id == null ? null : ResourceKey.create(Registries.BIOME, id);
    }
}
