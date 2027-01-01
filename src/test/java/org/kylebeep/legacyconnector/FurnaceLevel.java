package org.kylebeep.legacyconnector;

import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.block.Block;

/** The little of a level a furnace asks for when its input changes: recipes (none), and to be told that it changed. Made without its constructor. */
public final class FurnaceLevel extends ServerLevel {
    private RecipeManager recipes;

    private FurnaceLevel() {
        super(null, null, null, null, null, null, null, false, 0, null, false, null);
    }

    public static FurnaceLevel create() {
        try {
            var level = Allocated.of(FurnaceLevel.class);
            level.chunks = Allocated.of(Ready.class);
            level.chunks.chunk = Allocated.of(net.minecraft.world.level.chunk.LevelChunk.class);
            var server = Allocated.of(net.minecraft.server.dedicated.DedicatedServer.class);
            Allocated.set(server, net.minecraft.server.MinecraftServer.class, "serverThread", Thread.currentThread());
            Allocated.set(level, net.minecraft.server.level.ServerLevel.class, "server", server);
            return level;
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /** Its chunk is ready. */
    private static final class Ready extends net.minecraft.server.level.ServerChunkCache {
        private net.minecraft.world.level.chunk.LevelChunk chunk;

        private Ready() {
            super(null, null, null, null, null, null, 0, 0, false, null, null, null);
        }

        @Override
        public net.minecraft.server.level.ChunkHolder getVisibleChunkIfPresent(long at) {
            return null;
        }

        @Override
        public net.minecraft.world.level.chunk.LevelChunk getChunkNow(int x, int z) {
            return chunk;
        }
    }

    private Ready chunks;

    @Override
    public net.minecraft.server.level.ServerChunkCache getChunkSource() {
        return chunks;
    }

    @Override
    public RecipeManager getRecipeManager() {
        if (recipes == null) recipes = new RecipeManager(RegistryAccess.EMPTY);
        return recipes;
    }

    @Override
    public net.minecraft.world.level.block.state.BlockState getBlockState(BlockPos pos) {
        return net.minecraft.world.level.block.Blocks.FURNACE.defaultBlockState();
    }

    @Override
    public boolean setBlock(BlockPos pos, net.minecraft.world.level.block.state.BlockState state, int flags) {
        return true;
    }

    @Override
    public void blockEntityChanged(BlockPos pos) {}

    @Override
    public void updateNeighbourForOutputSignal(BlockPos pos, Block block) {}
}
