package org.kylepitcock.legacyconnector.v1_16_5.newbiome;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.area.AreaFactory;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.area.LazyArea;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.context.LazyAreaContext;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer.AddDeepOceanLayer;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer.AddIslandLayer;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer.IslandLayer;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer.Layers;
import org.kylepitcock.legacyconnector.v1_16_5.newbiome.layer.ZoomLayer;
import org.junit.jupiter.api.Test;

/** 1.16 biome layers: a small layer stack, as 1.16 computed it (the biome numbers need the game's registries: checked in the server run). */
class Layers1165Test {
    @Test
    void aLayerStackIsDeterministicAndMixesLandAndOcean() {
        AreaFactory<LazyArea> stack = build(1165L);
        LazyArea area = stack.make();
        LazyArea again = build(1165L).make();
        Set<Integer> seen = new HashSet<>();
        for (int x = -64; x < 64; x += 3) {
            for (int z = -64; z < 64; z += 3) {
                int v = area.get(x, z);
                assertEquals(v, again.get(x, z));
                seen.add(v);
            }
        }
        assertTrue(seen.contains(1), "land");
        assertTrue(seen.stream().anyMatch(Layers::isOcean), "ocean");
    }

    private static AreaFactory<LazyArea> build(long seed) {
        AreaFactory<LazyArea> f = IslandLayer.INSTANCE.run(new LazyAreaContext(25, seed, 1L));
        f = ZoomLayer.FUZZY.run(new LazyAreaContext(25, seed, 2000L), f);
        f = AddIslandLayer.INSTANCE.run(new LazyAreaContext(25, seed, 1L), f);
        f = ZoomLayer.NORMAL.run(new LazyAreaContext(25, seed, 2001L), f);
        f = AddDeepOceanLayer.INSTANCE.run(new LazyAreaContext(25, seed, 4L), f);
        return Layers.zoom(1000L, ZoomLayer.NORMAL, f, 2, s -> new LazyAreaContext(25, seed, s));
    }
}
