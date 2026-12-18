package org.kylepitcock.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A mod's isBeaconBase becomes the beacon base tag only when every state of the block says yes. */
class BeaconBases1122Test {
    @BeforeAll static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static IBlockState state(int meta) {
        return (IBlockState) java.lang.reflect.Proxy.newProxyInstance(IBlockState.class.getClassLoader(), new Class<?>[] {IBlockState.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "hashCode" -> meta;
                    case "equals" -> proxy == args[0];
                    case "toString" -> "metal " + meta;
                    default -> null;
                });
    }

    /** A storage block of four metals; the first two may be built into a beacon pyramid (it reads its own state from the world). */
    static class Metals extends Block {
        final IBlockState[] states = {state(0), state(1), state(2), state(3)};

        Metals() {
            super(Material.IRON);
        }

        @Override
        public IBlockState getStateFromMeta(int meta) {
            return states[meta & 3];
        }

        @Override
        public int getMetaFromState(IBlockState state) {
            for (int i = 0; i < 4; i++) if (states[i] == state) return i;
            return 0;
        }

        @Override
        public boolean isBeaconBase(IBlockAccess world, BlockPos pos, BlockPos beacon) {
            var here = world.getBlockState(pos);
            return here == states[0] || here == states[1];
        }
    }

    static class Plain extends Block {
        Plain() {
            super(Material.IRON);
        }
    }

    @Test void everyStateSayingYesJoins() {
        assertTrue(BeaconBases1122.everyStateIsBase(new Metals(), Set.of(0, 1)));
    }

    @Test void aBlockWithOneStateSayingNoStaysOut() {
        assertFalse(BeaconBases1122.everyStateIsBase(new Metals(), Set.of(0, 1, 2, 3)));
    }

    @Test void aBlockWithoutTheOverrideStaysOut() {
        assertFalse(BeaconBases1122.everyStateIsBase(new Plain(), Set.of(0)));
    }
}
