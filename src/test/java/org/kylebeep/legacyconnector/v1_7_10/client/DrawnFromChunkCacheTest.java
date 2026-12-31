package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_7_10.net.minecraft.world.ChunkCache;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.AccessWorld;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockAccessView;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BuildHeight;

/** 1.7.10 drew the blocks of a chunk from a {@link ChunkCache}; mods look for that class. */
class DrawnFromChunkCacheTest {
    private static final BlockPos AT = new BlockPos(-3, -20, 37);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** A redstone block at one place, light 7 there. */
    private static final class Region implements BlockAndTintGetter {
        @Override public float getShade(Direction d, boolean shade) { return 1; }
        @Override public LevelLightEngine getLightEngine() { throw new UnsupportedOperationException(); }
        @Override public int getBrightness(LightLayer layer, BlockPos pos) { return pos.equals(AT) && layer == LightLayer.BLOCK ? 7 : 0; }
        @Override public int getBlockTint(BlockPos pos, ColorResolver resolver) { return -1; }
        @Override public BlockEntity getBlockEntity(BlockPos pos) { return null; }
        @Override public BlockState getBlockState(BlockPos pos) { return (pos.equals(AT) ? Blocks.REDSTONE_BLOCK : Blocks.AIR).defaultBlockState(); }
        @Override public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
        @Override public int getHeight() { return 384; }
        @Override public int getMinBuildHeight() { return -64; }
    }

    @Test
    void theViewIsAChunkCacheThatReadsTheRegion() {
        Region region = new Region();
        IBlockAccess view = BlockAccessView.of(region);
        World world = (World) AccessWorld.of(view);
        IBlockAccess drawn = RegionChunkCache.drawing(view, world, region, AT);
        ChunkCache cache = assertInstanceOf(ChunkCache.class, drawn);
        assertSame(world, cache.worldObj);
        int x = AT.getX(), y = AT.getY(), z = AT.getZ();
        assertSame(view.getBlock(x, y, z), drawn.getBlock(x, y, z));
        assertEquals(false, drawn.isAirBlock(x, y, z));
        assertEquals(true, drawn.isAirBlock(x, y + 1, z));
        assertEquals(7 << 4, drawn.getLightBrightnessForSkyBlocks(x, y, z, 0));
        assertEquals(15, drawn.mcc$weakSignal(x, y, z, 1));
    }

    @Test
    void whatAsksTheViewBehindItStillFindsIt() {
        Region region = new Region();
        IBlockAccess view = BlockAccessView.of(region);
        IBlockAccess drawn = RegionChunkCache.drawing(view, (World) AccessWorld.of(view), region, AT);
        World asWorld = (World) AccessWorld.of(drawn);
        assertEquals(-64, BuildHeight.bottom(asWorld));
        assertEquals(320, BuildHeight.top(asWorld));
        assertEquals(true, asWorld.isBlockFullCube(AT.getX(), AT.getY(), AT.getZ()));
    }

    @Test
    void withoutAWorldTheViewStays() {
        Region region = new Region();
        IBlockAccess view = BlockAccessView.of(region);
        assertSame(view, RegionChunkCache.drawing(view, null, region, AT));
    }
}
