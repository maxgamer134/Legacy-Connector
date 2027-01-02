package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.Arrays;
import java.util.function.UnaryOperator;
import legacyconnector.v1_12_2.net.minecraft.world.WorldType;
import legacyconnector.v1_12_2.net.minecraft.world.biome.Biome;
import legacyconnector.v1_12_2.net.minecraft.world.gen.layer.GenLayer;
import legacyconnector.v1_12_2.net.minecraft.world.gen.layer.IntCache;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.terraingen.WorldTypeEvent;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import org.kylebeep.legacyconnector.core.worldgen.LayerConversions;

/** 1.12.2's side of {@link LayerConversions}: a layer that answers the biome asked about, under whatever the mods put over it. */
final class LayerConversion1122 implements LayerConversions.Era {
    @Override
    public LayerConversions.Layer open(long seed) {
        return open(seed, original -> {
            var event = new WorldTypeEvent.InitBiomeGens(WorldType.DEFAULT, seed, original);
            MinecraftForge.TERRAIN_GEN_BUS.post(event);
            return event.getNewBiomeGens();
        });
    }

    static LayerConversions.Layer open(long seed, UnaryOperator<GenLayer[]> mods) {
        Asked asked = new Asked();
        GenLayer[] made = mods.apply(new GenLayer[] {asked, asked});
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
    public int oldId(Holder<net.minecraft.world.level.biome.Biome> holder) {
        var key = holder.unwrapKey().orElse(null);
        if (key == null || !key.location().getNamespace().equals("minecraft")) return -1;
        String path = key.location().getPath();
        if (path.endsWith("caves") || path.equals("deep_dark")) return -1; // no old biome is underground
        Biome legacy = BiomeBridge1122.legacy(holder);
        return legacy == null ? -1 : Biome.getIdForBiome(legacy);
    }

    @Override
    public ResourceKey<net.minecraft.world.level.biome.Biome> modern(int oldId) {
        Biome biome = Biome.getBiomeForId(oldId);
        if (biome == null || BiomeBridge1122.isModBiome(biome)) return null;
        var ids = BiomeBridge1122.modernIds(biome);
        return ids.isEmpty() ? null : ResourceKey.create(Registries.BIOME, ids.get(0));
    }
}
