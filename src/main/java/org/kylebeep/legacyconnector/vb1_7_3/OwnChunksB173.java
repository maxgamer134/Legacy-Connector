package org.kylebeep.legacyconnector.vb1_7_3;

import java.util.function.Function;
import legacyconnector.vb1_7_3.net.minecraft.block.Block;
import legacyconnector.vb1_7_3.net.minecraft.block.BlockWithEntity;
import legacyconnector.vb1_7_3.net.minecraft.block.entity.BlockEntity;
import legacyconnector.vb1_7_3.net.minecraft.world.World;
import legacyconnector.vb1_7_3.net.minecraft.world.chunk.Chunk;
import legacyconnector.vb1_7_3.net.minecraft.world.chunk.ChunkSource;

/**
 * The blocks of a Beta world a mod makes itself: they are in the chunks of the source its class answers, reached as Beta's world reached them. Setting a
 * block tells the old and the new one and, where asked, the six beside it. Light and scheduled ticks are not kept.
 */
public final class OwnChunksB173 {
    private static final int EDGE = 32000000;
    private final World world;
    private final ChunkSource source;
    /** A chunk without blocks of its own reads the world, which would ask the chunk again. */
    private boolean asking;

    public OwnChunksB173(World world, ChunkSource source) {
        this.world = world;
        this.source = source;
    }

    public ChunkSource source() {
        return source;
    }

    private <T> T ask(int x, int y, int z, T outside, Function<Chunk, T> question) {
        if (asking || x < -EDGE || z < -EDGE || x >= EDGE || z > EDGE || y < 0 || y >= 128) return outside;
        Chunk chunk = source.getChunk(x >> 4, z >> 4);
        if (chunk == null) return outside;
        asking = true;
        try {
            return question.apply(chunk);
        } finally {
            asking = false;
        }
    }

    public int id(int x, int y, int z) {
        return ask(x, y, z, 0, c -> c.getBlockId(x & 15, y, z & 15));
    }

    public int meta(int x, int y, int z) {
        return ask(x, y, z, 0, c -> c.getBlockMeta(x & 15, y, z & 15));
    }

    public boolean loaded(int x, int y, int z) {
        return y >= 0 && y < 128 && source.isChunkLoaded(x >> 4, z >> 4);
    }

    /** The y above the topmost block that takes light. */
    public int top(int x, int z) {
        return loaded(x, 0, z) ? ask(x, 0, z, 0, c -> c.getHeight(x & 15, z & 15)) : 0;
    }

    public boolean suffocates(int x, int y, int z) {
        Block block = Block.BLOCKS[id(x, y, z)];
        return block != null && block.material.suffocates() && block.isFullCube();
    }

    /** @param idOnly Beta's call without metadata: the same block again is no change, whatever its metadata */
    public boolean set(int x, int y, int z, int id, int meta, boolean tell, boolean idOnly) {
        int before = id(x, y, z);
        if (idOnly && before == id) return false;
        if (!ask(x, y, z, false, c -> c.setBlock(x & 15, y, z & 15, id, meta))) return false;
        if (before != 0 && !world.isRemote && Block.BLOCKS[before] != null) Block.BLOCKS[before].onBreak(world, x, y, z);
        if (id != 0 && !(idOnly && world.isRemote) && Block.BLOCKS[id] != null) Block.BLOCKS[id].onPlaced(world, x, y, z);
        if (tell) tellNeighbours(x, y, z, id);
        return true;
    }

    public boolean setMeta(int x, int y, int z, int meta, boolean tell) {
        boolean set = ask(x, y, z, false, c -> {
            c.setBlockMeta(x & 15, y, z & 15, meta);
            return true;
        });
        if (set && tell) tellNeighbours(x, y, z, id(x, y, z));
        return set;
    }

    public void tellNeighbours(int x, int y, int z, int id) {
        tell(x - 1, y, z, id);
        tell(x + 1, y, z, id);
        tell(x, y - 1, z, id);
        tell(x, y + 1, z, id);
        tell(x, y, z - 1, id);
        tell(x, y, z + 1, id);
    }

    private void tell(int x, int y, int z, int id) {
        if (world.pauseTicking || world.isRemote) return;
        Block block = Block.BLOCKS[id(x, y, z)];
        if (block != null) block.neighborUpdate(world, x, y, z, id);
    }

    /** Made when first asked for, if the block has one and none was set. */
    public BlockEntity blockEntity(int x, int y, int z) {
        BlockEntity there = stored(x, y, z);
        if (there == null && Block.BLOCKS[id(x, y, z)] instanceof BlockWithEntity block) {
            block.onPlaced(world, x, y, z);
            there = stored(x, y, z);
        }
        if (there == null || !there.isRemoved()) return there;
        forget(x, y, z);
        return null;
    }

    private BlockEntity stored(int x, int y, int z) {
        return ask(x, y, z, null, c -> c.getBlockEntity(x & 15, y, z & 15));
    }

    private void forget(int x, int y, int z) {
        ask(x, y, z, null, c -> {
            c.removeBlockEntityAt(x & 15, y, z & 15);
            return null;
        });
    }

    public void setBlockEntity(int x, int y, int z, BlockEntity entity) {
        if (entity == null || entity.isRemoved()) return;
        world.blockEntities.add(entity);
        entity.world = world;
        entity.x = x;
        entity.y = y;
        entity.z = z;
        if (!(Block.BLOCKS[id(x, y, z)] instanceof BlockWithEntity)) return; // Beta named the mistake and kept it out of the chunk
        entity.cancelRemoval();
        ask(x, y, z, null, c -> {
            c.setBlockEntity(x & 15, y, z & 15, entity);
            return null;
        });
    }

    public void removeBlockEntity(int x, int y, int z) {
        BlockEntity there = stored(x, y, z);
        if (there == null) return;
        world.blockEntities.remove(there);
        forget(x, y, z);
        there.markRemoved();
    }
}
