package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Queries that took the World up to 1.6.4 (getLightOpacity...) get a World over the light engine's block view. */
class AccessWorldTest {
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
            public int getMinBuildHeight() {
                return -64;
            }
        };
    }

    @Test
    void aViewReadsAsAWorldWithoutALevel() {
        World world = (World) AccessWorld.of(BlockAccessView.of(stoneAtOrigin()));
        assertSame(legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone, world.getBlock(0, 64, 0));
        assertEquals(0, world.getBlockMetadata(0, 64, 0));
        assertTrue(world.isAirBlock(0, 65, 0));
        assertFalse(world.isAirBlock(0, 64, 0));
        assertTrue(world.isSideSolid(0, 64, 0, ForgeDirection.UP, false));
        assertTrue(world.isBlockNormalCubeDefault(0, 64, 0, false));
        assertFalse(world.isBlockNormalCubeDefault(0, 65, 0, true));
        assertTrue(world.isBlockFullCube(0, 64, 0));
        assertTrue(world.blockExists(0, 64, 0));
        assertNull(world.getTileEntity(0, 64, 0));
    }

    @Test
    void aWorldStaysItself() {
        Object world = AccessWorld.of(BlockAccessView.of(stoneAtOrigin()));
        assertSame(world, AccessWorld.of(world));
        assertNull(AccessWorld.of(null));
    }

    /** Light and heights come from the view, not from the open sky of a world a mod made. */
    @Test
    void aDarkViewIsDark() {
        var dark = (legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getLightBrightnessForSkyBlocks" -> 2 << 20 | 5 << 4;
                    case "getBlock" -> (int) args[1] == 64 ? legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone : legacyconnector.v1_7_10.net.minecraft.init.Blocks.air;
                    case "isAirBlock" -> (int) args[1] != 64;
                    case "getHeight" -> 256;
                    default -> throw new AssertionError(method.getName());
                });
        World world = (World) AccessWorld.of(dark);
        assertEquals(5, world.getBlockLightValue(0, 70, 0));
        assertEquals(5, world.getBlockLightValue_do(0, 70, 0, true));
        assertEquals(5, world.getBlockLightValue_do(0, 70, 0, false));
        assertEquals(5, world.getBlockLightValue_do(0, -3, 0, true));
        assertEquals(2, world.getSkyBlockTypeBrightness(legacyconnector.v1_7_10.net.minecraft.world.EnumSkyBlock.Sky, 0, 70, 0));
        assertEquals(5, world.getSkyBlockTypeBrightness(legacyconnector.v1_7_10.net.minecraft.world.EnumSkyBlock.Block, 0, 70, 0));
        assertEquals(65, world.getHeightValue(0, 0));
        assertEquals(65, world.getTopSolidOrLiquidBlock(0, 0));
        assertEquals(65, world.getPrecipitationHeight(0, 0));
    }
}
