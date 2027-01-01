package org.kylebeep.legacyconnector.core;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.FluidState;

/**
 * The view legacy code reads when the game asks a hosted block for its light (or light opacity) at a position: by the light engine's worker
 * threads, and by a chunk searching itself for light sources. Both versions' block adapters use it.
 */
public final class LightViews {
    private LightViews() {}

    /** The view for a question about {@code state} at {@code pos}; null when the legacy code cannot be asked safely. */
    public static BlockGetter forQuery(BlockState state, BlockGetter level, BlockPos pos) {
        if (level == null || pos == null) return null;
        BlockGetter view = level;
        if (level instanceof Level l && !onOwnThread(l)) {
            // the light engine's worker threads: the legacy code reads the chunk being lit, never the level, whose block reads
            // wait for chunks the busy server thread cannot finish (ChromatiCraft's pylon reads its tile entity: the server hung)
            var chunk = l.getChunkSource().getChunkForLighting(pos.getX() >> 4, pos.getZ() >> 4);
            if (!(chunk instanceof BlockGetter)) return null;
            view = new LightingView(l);
        } else if (level instanceof ChunkAccess chunk) {
            view = new OneChunkView(chunk);
        }
        // The light engine asks about a state before (or after) the level holds it there (a block being placed, a state another
        // block leaves behind): the legacy code reads its own metadata back from the world, so it must see the state it is asked
        // about (an ore's light table indexed by whatever block the spot held: index 15 of a 7-entry table).
        if (view.getBlockState(pos) != state) view = new StateAtView(view, pos.immutable(), state);
        return view;
    }

    /**
     * What the game's own rule for a block's opacity may read, which goes by the block's shape: the level itself on its own thread; on the light engine's
     * threads the chunks being lit. A hosted block's shape asks its legacy code, and a block read of the level there waits for the server thread, which
     * waits for that light: a world with such a block at the edge of the lit land never finished loading.
     */
    public static BlockGetter forGame(BlockState state, BlockGetter level, BlockPos pos) {
        if (!(level instanceof Level l) || onOwnThread(l)) return level;
        BlockGetter view = forQuery(state, level, pos);
        return view == null ? net.minecraft.world.level.EmptyBlockGetter.INSTANCE : view;
    }

    /** A chunk-backed light-worker view, including one that overlays the state being queried; not a state-only or empty getter. */
    public static boolean hasLitChunks(BlockGetter view) {
        while (view instanceof StateAtView at) view = at.under;
        return view instanceof LightingView;
    }

    /**
     * The level a view of {@link #forQuery} looks at, when this is the thread that ticks it; else null. A chunk asks for the light of a block before the
     * block's tile entity is there, where the old game made it on the spot: legacy code gets one of its own then, in this level.
     */
    public static Level ownLevel(BlockGetter view) {
        while (view instanceof StateAtView at) view = at.under;
        Level level = view instanceof Level l ? l : view instanceof OneChunkView one && one.chunk instanceof LevelChunk chunk ? chunk.getLevel() : null;
        return level != null && onOwnThread(level) ? level : null;
    }

    private static boolean onOwnThread(Level level) {
        if (level instanceof net.minecraft.server.level.ServerLevel server) return server.getServer().isSameThread();
        return com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread();
    }

    /** A view that is no level. */
    private abstract static class View implements BlockGetter {
        @Override
        public FluidState getFluidState(BlockPos pos) {
            return getBlockState(pos).getFluidState();
        }
    }

    /**
     * The loaded chunks only (never the level), each position from its own chunk. A chunk's own block read wraps a position of a
     * neighbouring chunk back into itself, so a light that follows the power beside it read the wrong block at a chunk border (Xycraft's
     * lights).
     */
    private static final class LightingView extends View {
        private final Level level;

        LightingView(Level level) {
            this.level = level;
        }

        private BlockGetter chunk(BlockPos pos) {
            return level.getChunkSource().getChunkForLighting(pos.getX() >> 4, pos.getZ() >> 4) instanceof BlockGetter c ? c : null;
        }

        @Override
        public BlockEntity getBlockEntity(BlockPos pos) {
            BlockGetter c = chunk(pos);
            return c == null ? null : c.getBlockEntity(pos);
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            BlockGetter c = chunk(pos);
            return c == null ? Blocks.AIR.defaultBlockState() : c.getBlockState(pos);
        }

        @Override
        public int getHeight() {
            return level.getHeight();
        }

        @Override
        public int getMinBuildHeight() {
            return level.getMinBuildHeight();
        }
    }

    /** One chunk, on whatever thread holds it (worldgen): positions of other chunks are air, not the chunk's own block at the wrapped spot. */
    static final class OneChunkView extends View {
        private final ChunkAccess chunk;

        OneChunkView(ChunkAccess chunk) {
            this.chunk = chunk;
        }

        private boolean holds(BlockPos pos) {
            return pos.getX() >> 4 == chunk.getPos().x && pos.getZ() >> 4 == chunk.getPos().z;
        }

        @Override
        public BlockEntity getBlockEntity(BlockPos pos) {
            return holds(pos) ? chunk.getBlockEntity(pos) : null;
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            return holds(pos) ? chunk.getBlockState(pos) : Blocks.AIR.defaultBlockState();
        }

        @Override
        public int getHeight() {
            return chunk.getHeight();
        }

        @Override
        public int getMinBuildHeight() {
            return chunk.getMinBuildHeight();
        }
    }

    /** A view that holds one given state at one position and reads everything else from the view under it. */
    private static final class StateAtView extends View {
        private final BlockGetter under;
        private final BlockPos at;
        private final BlockState state;

        StateAtView(BlockGetter under, BlockPos at, BlockState state) {
            this.under = under;
            this.at = at;
            this.state = state;
        }

        @Override
        public BlockEntity getBlockEntity(BlockPos pos) {
            return under.getBlockEntity(pos);
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            return at.equals(pos) ? state : under.getBlockState(pos);
        }

        @Override
        public int getHeight() {
            return under.getHeight();
        }

        @Override
        public int getMinBuildHeight() {
            return under.getMinBuildHeight();
        }
    }
}
