package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Queries that took the World in 1.8.9 to 1.10.2 (collision box, isReplaceable) get a World over a block view. */
class AccessWorld1122Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    private static BlockGetter stoneAtOrigin() {
        return new BlockGetter() {
            @Override
            public BlockEntity getBlockEntity(BlockPos pos) {
                return null;
            }

            @Override
            public BlockState getBlockState(BlockPos pos) {
                return pos.equals(new BlockPos(0, 64, 0)) ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState();
            }

            @Override
            public FluidState getFluidState(BlockPos pos) {
                return getBlockState(pos).getFluidState();
            }

            @Override
            public int getHeight() {
                return 384;
            }

            @Override
            public int getMinY() {
                return -64;
            }
        };
    }

    private static legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos at(int y) {
        return new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(0, y, 0);
    }

    @Test
    void aViewReadsAsAWorldWithoutALevel() {
        World world = (World) AccessWorld1122.of(WorldBridge1122.access(stoneAtOrigin()));
        assertSame(legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE, world.getBlockState(at(64)).getBlock());
        assertTrue(world.isAirBlock(at(65)));
        assertFalse(world.isAirBlock(at(64)));
        assertTrue(world.isSideSolid(at(64), EnumFacing.UP));
        assertTrue(world.isBlockNormalCube(at(64), false));
        assertTrue(world.isBlockFullCube(at(64)));
        assertTrue(world.isBlockLoaded(at(64)));
        assertNull(world.getTileEntity(at(64)));
        assertSame(world, AccessWorld1122.of(world));
        assertNull(AccessWorld1122.of(null));
    }
}
