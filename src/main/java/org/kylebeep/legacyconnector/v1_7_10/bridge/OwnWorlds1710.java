package org.kylebeep.legacyconnector.v1_7_10.bridge;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk;

/**
 * Blocks of a world a mod made itself (to draw a building, to measure one): 1.7.10's {@code World} methods over the chunks of the provider the world's
 * class answers in {@code createChunkProvider}. A world without such a provider holds nothing: air everywhere, and every write is refused.
 */
public final class OwnWorlds1710 {
    private OwnWorlds1710() {}

    private static boolean outside(int x, int y, int z) {
        return x < -30000000 || z < -30000000 || x >= 30000000 || z >= 30000000 || y < 0 || y >= 256;
    }

    private static Chunk chunk(World world, int x, int z) {
        return world.getChunkFromChunkCoords(x >> 4, z >> 4);
    }

    public static Block block(World world, int x, int y, int z) {
        Block block = outside(x, y, z) ? null : chunk(world, x, z).getBlock(x & 15, y, z & 15);
        return block == null ? Blocks.air : block;
    }

    public static int metadata(World world, int x, int y, int z) {
        return outside(x, y, z) ? 0 : chunk(world, x, z).getBlockMetadata(x & 15, y, z & 15);
    }

    public static boolean setBlock(World world, int x, int y, int z, Block block, int meta, int flags) {
        if (outside(x, y, z)) return false;
        Chunk chunk = chunk(world, x, z);
        if (chunk instanceof legacyconnector.v1_7_10.net.minecraft.world.chunk.EmptyChunk) return false;
        Block before = (flags & 1) != 0 ? chunk.getBlock(x & 15, y, z & 15) : null;
        boolean changed = chunk.func_150807_a(x & 15, y, z & 15, block, meta);
        world.updateAllLightTypes(x, y, z);
        if (!changed) return false;
        world.markAndNotifyBlock(x, y, z, chunk, before, block, flags);
        return true;
    }

    public static boolean setMetadata(World world, int x, int y, int z, int meta, int flags) {
        if (outside(x, y, z)) return false;
        Chunk chunk = chunk(world, x, z);
        if (chunk instanceof legacyconnector.v1_7_10.net.minecraft.world.chunk.EmptyChunk) return false;
        if (chunk.getBlockMetadata(x & 15, y, z & 15) == meta || !chunk.setBlockMetadata(x & 15, y, z & 15, meta)) return false;
        Block block = chunk.getBlock(x & 15, y, z & 15);
        tell(world, chunk, x, y, z, block, block, flags);
        return true;
    }

    /** What 1.7.10's setBlockMetadataWithNotify did after it: the world's own methods, which a mod's class may answer. */
    private static void tell(World world, Chunk chunk, int x, int y, int z, Block before, Block now, int flags) {
        if ((flags & 2) != 0 && (!world.isRemote || (flags & 4) == 0) && chunk.func_150802_k()) world.markBlockForUpdate(x, y, z);
        if (world.isRemote || (flags & 1) == 0) return;
        world.notifyBlockChange(x, y, z, before);
        if (now != null && now.hasComparatorInputOverride()) world.func_147453_f(x, y, z, now);
    }

    private static final int[][] BESIDE = {{-1, 0, 0, 4}, {1, 0, 0, 5}, {0, -1, 0, 0}, {0, 1, 0, 1}, {0, 0, -1, 2}, {0, 0, 1, 3}};

    /** The six blocks beside, but the one on {@code skip} (-1: all). */
    public static void tellNeighbours(World world, int x, int y, int z, Block changed, int skip) {
        for (int[] to : BESIDE) if (to[3] != skip) world.notifyBlockOfNeighborChange(x + to[0], y + to[1], z + to[2], changed);
    }

    public static void neighbourChanged(World world, int x, int y, int z, Block changed) {
        if (world.isRemote) return;
        Block block = world.getBlock(x, y, z);
        if (block.mcc$vanilla == null) {
            block.onNeighborBlockChange(world, x, y, z, changed);
            return;
        }
        try {
            block.onNeighborBlockChange(world, x, y, z, changed);
        } catch (NullPointerException e) {
            // a block of the game asks its modern self, which wants a level: it stays as it is
        }
    }

    public static TileEntity tile(World world, int x, int y, int z) {
        return y < 0 || y >= 256 ? null : chunk(world, x, z).func_150806_e(x & 15, y, z & 15);
    }

    public static void removeTile(World world, int x, int y, int z) {
        chunk(world, x, z).removeTileEntity(x & 15, y, z & 15);
        world.func_147453_f(x, y, z, world.getBlock(x, y, z));
    }

    public static void setTile(World world, int x, int y, int z, TileEntity tile) {
        if (tile == null || tile.isInvalid()) return;
        if (tile.canUpdate()) World.mcc$get$loadedTileEntityList(world).add(tile);
        chunk(world, x, z).setBlockTileEntityInChunk(x & 15, y, z & 15, tile);
        world.func_147453_f(x, y, z, world.getBlock(x, y, z));
    }
}
