package org.kylebeep.legacyconnector.v1_12_2.dimension;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.block.BlockFalling;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class FailedPopulation1122Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void sandFallsAsBeforeAfterAPopulationThatThrew() {
        assertThrows(IllegalStateException.class, () -> LegacyChunkGenerator1122.falling(() -> {
            BlockFalling.mcc$set$fallInstantly(true);
            assertTrue(BlockFalling.mcc$get$fallInstantly());
            throw new IllegalStateException("half way");
        }));
        assertFalse(BlockFalling.mcc$get$fallInstantly());
    }
}
