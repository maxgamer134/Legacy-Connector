package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk;

/**
 * Blocks of a world a mod made itself (to draw a building, to measure one): 1.12.2's {@code World} methods over the chunks of the provider the world's
 * class answers in {@code createChunkProvider} or puts into {@code chunkProvider}.
 */
public final class OwnWorlds1122 {
    private OwnWorlds1122() {}

    private static boolean outside(BlockPos pos) {
        return pos.getX() < -30000000 || pos.getZ() < -30000000 || pos.getX() >= 30000000 || pos.getZ() >= 30000000 || pos.getY() < 0 || pos.getY() >= 256;
    }

    public static IBlockState state(World world, BlockPos pos) {
        IBlockState state = outside(pos) ? null : world.getChunk(pos).getBlockState(pos);
        return state == null ? Vanilla1122.airState() : state;
    }

    public static boolean setState(World world, BlockPos pos, IBlockState state, int flags) {
        if (outside(pos) || state == null) return false;
        Chunk chunk = world.getChunk(pos);
        BlockPos at = pos.toImmutable();
        IBlockState there = world.getBlockState(at);
        int shone = there.getLightValue(world, at), dimmed = there.getLightOpacity(world, at);
        IBlockState before = chunk.setBlockState(at, state);
        if (before == null) return false;
        if (state.getLightOpacity(world, at) != dimmed || state.getLightValue(world, at) != shone) world.checkLight(at);
        world.markAndNotifyBlock(at, chunk, before, state, flags);
        return true;
    }

    private static final EnumFacing[] BESIDE = {EnumFacing.WEST, EnumFacing.EAST, EnumFacing.DOWN, EnumFacing.UP, EnumFacing.NORTH, EnumFacing.SOUTH};

    /** The six blocks beside, but the one on {@code skip} (null: all). False when a handler of the event forbids it. */
    public static boolean tellNeighbours(World world, BlockPos pos, Block changed, EnumFacing skip, boolean observers) {
        var sides = java.util.EnumSet.allOf(EnumFacing.class);
        if (skip != null) sides.remove(skip);
        if (legacyconnector.v1_12_2.net.minecraftforge.event.ForgeEventFactory.onNeighborNotify(world, pos, world.getBlockState(pos), sides, observers).isCanceled()) return false;
        for (EnumFacing side : BESIDE) if (side != skip) world.neighborChanged(pos.offset(side), changed, pos);
        return true;
    }

    public static void neighbourChanged(World world, BlockPos pos, Block changed, BlockPos from) {
        if (world.isRemote) return;
        IBlockState state = world.getBlockState(pos);
        if (state.getBlock().mcc$vanilla == null) {
            state.neighborChanged(world, pos, changed, from);
            return;
        }
        try {
            state.neighborChanged(world, pos, changed, from);
        } catch (NullPointerException e) {
            // a block of the game asks its modern self, which wants a level: it stays as it is
        }
    }

    public static TileEntity tile(World world, BlockPos pos) {
        return outside(pos) ? null : world.getChunk(pos).getTileEntity(pos, Chunk.EnumCreateEntityType.IMMEDIATE);
    }

    public static void setTile(World world, BlockPos pos, TileEntity tile) {
        if (tile == null || tile.isInvalid() || outside(pos)) return;
        world.getChunk(pos).addTileEntity(pos.toImmutable(), tile);
        world.addTileEntity(tile);
    }

    /** The world's lists take the tile entity in; also of a world whose class answers the blocks itself. */
    public static boolean addTile(World world, TileEntity tile) {
        if (tile.getWorld() != world) tile.setWorld(world);
        boolean added = World.mcc$get$loadedTileEntityList(world).add(tile);
        tile.onLoad();
        if (world.isRemote) {
            IBlockState state = world.getBlockState(tile.getPos());
            world.notifyBlockUpdate(tile.getPos(), state, state, 2);
        }
        return added;
    }

    public static void removeTile(World world, BlockPos pos) {
        TileEntity tile = world.getTileEntity(pos);
        if (tile != null) {
            List<TileEntity> loaded = World.mcc$get$loadedTileEntityList(world);
            loaded.remove(tile);
        }
        world.getChunk(pos).removeTileEntity(pos);
        world.updateComparatorOutputLevel(pos, world.getBlockState(pos).getBlock());
    }
}
