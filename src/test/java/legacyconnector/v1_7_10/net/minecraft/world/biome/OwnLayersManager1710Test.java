package legacyconnector.v1_7_10.net.minecraft.world.biome;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A chunk manager made without vanilla's layers (a mod dimension with layers of its own) answers the single column lookup through the method it overrides. */
class OwnLayersManager1710Test {
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** Desert west of x = 0, plains east of it; the z = 5 row is ocean. */
    private static final class OwnLayers extends WorldChunkManager {
        int blocks;

        static BiomeGenBase at(int x, int z) {
            return z == 5 ? BiomeGenBase.ocean : x < 0 ? BiomeGenBase.desert : BiomeGenBase.plains;
        }

        @Override
        public BiomeGenBase[] getBiomeGenAt(BiomeGenBase[] out, int x, int z, int w, int h, boolean cache) {
            blocks++;
            BiomeGenBase[] biomes = new BiomeGenBase[w * h];
            for (int i = 0; i < biomes.length; i++) biomes[i] = at(x + i % w, z + i / w);
            return biomes;
        }
    }

    @Test
    void theColumnLookupAsksTheOverriddenMethodOncePerBlockOfColumns() {
        OwnLayers manager = new OwnLayers();
        for (int x = -16; x < 16; x++) {
            for (int z = 0; z < 16; z++) assertSame(OwnLayers.at(x, z), manager.getBiomeGenAt(x, z), x + "," + z);
        }
        assertEquals(2, manager.blocks, "two blocks of 16x16 columns were asked for");
    }
}
