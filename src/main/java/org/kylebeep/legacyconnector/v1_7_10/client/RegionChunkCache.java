package org.kylebeep.legacyconnector.v1_7_10.client;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.world.ChunkCache;
import legacyconnector.v1_7_10.net.minecraft.world.EnumSkyBlock;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection;
import net.minecraft.core.BlockPos;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.world.level.LightLayer;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockAccessView;

/** The {@link ChunkCache} a section is rebuilt from, over the modern copy of the blocks: a mesh thread must not read the live chunks. */
final class RegionChunkCache extends ChunkCache {
    private final BlockAndTintGetter region;
    private final IBlockAccess view;

    RegionChunkCache(World world, BlockAndTintGetter region, int x, int y, int z) {
        super(null, x - 1, y - 1, z - 1, x + 16, y + 16, z + 16, 1);
        this.region = region;
        this.view = BlockAccessView.of(region);
        this.worldObj = world;
        this.isEmpty = false;
    }

    @Override
    public Block getBlock(int x, int y, int z) {
        return view.getBlock(x, y, z);
    }

    @Override
    public TileEntity getTileEntity(int x, int y, int z) {
        return view.getTileEntity(x, y, z);
    }

    @Override
    public int getLightBrightnessForSkyBlocks(int x, int y, int z, int min) {
        return view.getLightBrightnessForSkyBlocks(x, y, z, min);
    }

    @Override
    public int getSkyBlockTypeBrightness(EnumSkyBlock type, int x, int y, int z) {
        return region.getBrightness(type == EnumSkyBlock.Sky ? LightLayer.SKY : LightLayer.BLOCK, new BlockPos(x, y, z));
    }

    @Override
    public int getBlockMetadata(int x, int y, int z) {
        return view.getBlockMetadata(x, y, z);
    }

    @Override
    public int isBlockProvidingPowerTo(int x, int y, int z, int side) {
        return view.isBlockProvidingPowerTo(x, y, z, side);
    }

    @Override
    public boolean isAirBlock(int x, int y, int z) {
        return view.isAirBlock(x, y, z);
    }

    @Override
    public BiomeGenBase getBiomeGenForCoords(int x, int z) {
        return view.getBiomeGenForCoords(x, z);
    }

    @Override
    public boolean isSideSolid(int x, int y, int z, ForgeDirection side, boolean defaultValue) {
        return view.isSideSolid(x, y, z, side, defaultValue);
    }

    @Override
    public net.minecraft.world.level.block.state.BlockState mcc$modernState(int x, int y, int z) {
        return view.mcc$modernState(x, y, z);
    }

    @Override
    public net.minecraft.world.level.BlockGetter mcc$blockGetter() {
        return region;
    }

    @Override
    public int mcc$blockTint(int x, int y, int z, int kind) {
        return view.mcc$blockTint(x, y, z, kind);
    }
}
