package org.kylebeep.legacyconnector.core;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.lighting.LightEngine;

/**
 * Blocks an old mod's tick sets in a chunk that is read from the disk and not in the world yet ({@link ReadyChunks#told}). Mods that bring their ores into
 * old land note such a chunk when its data come, make the ores in a following tick and save "done" with the chunk. The old games had the chunk in the
 * world by then. The blocks go into the chunk itself, so it enters the world and is saved with both the ores and the note: a chunk that is
 * let go before is saved all the same ({@link #toSave}). Nothing waits for a chunk. An entity needs none of this: the game keeps and saves one in a chunk that is not loaded.
 *
 * <p>Other threads know the chunk by then. Land made beside it reads its blocks, as it reads those of a chunk in the world while the server thread writes to
 * them. Its light steps fill the table of what the sky reaches from its blocks, so that table and the light are left alone until the chunk enters the world,
 * when they are done ({@link #entered}). C2ME saves on another thread, a chunk that is marked: the mark waits until the mod's callback is over ({@link #over}),
 * so what is saved has all of its blocks, and the write does not claim the section, which the game answers with a crash when the saving thread has it.
 */
public final class LateWrites {
    private LateWrites() {}

    /** CONTROL ONLY: what a mod puts into the save of such a chunk is taken out again, its blocks stay. */
    private static final Set<LevelChunk> WITHOUT_NOTE = java.util.Collections.synchronizedSet(java.util.Collections.newSetFromMap(new WeakHashMap<>()));
    static {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (net.neoforged.neoforge.event.level.ChunkDataEvent.Save e) -> {
            if (WITHOUT_NOTE.remove(e.getChunk())) e.getData().remove("RFToolsGen");
        });
    }

    private static final List<Heightmap.Types> KEPT_HEIGHTS = List.of(Heightmap.Types.MOTION_BLOCKING, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
            Heightmap.Types.OCEAN_FLOOR, Heightmap.Types.WORLD_SURFACE);

    /** What to do when the chunk enters the world: the places whose light changed, and those that made a section of nothing one of blocks or the
     * reverse. With them the places whose block entity is one of these writes', not one the disk has. */
    private record Owed(List<BlockPos> light, List<BlockPos> sections, Set<BlockPos> tiles) {}

    /** Both the server thread's own. */
    private static final Map<LevelChunk, Owed> OWED = new WeakHashMap<>();
    private static final List<LevelChunk> WRITTEN = new ArrayList<>();
    /** Written to and not in the world since. It outlives the ticks of the mods: a server that stops lets go of its chunks after them. */
    private static final Set<LevelChunk> UNSAVED = java.util.Collections.newSetFromMap(new WeakHashMap<>());

    private static Owed owed(LevelChunk chunk) {
        return OWED.computeIfAbsent(chunk, c -> new Owed(new ArrayList<>(), new ArrayList<>(), new HashSet<>()));
    }

    /** The mod's tick callback has ended, whichever way: the chunks it wrote to are to be saved. */
    static void over() {
        if (WRITTEN.isEmpty()) return;
        var written = List.copyOf(WRITTEN);
        WRITTEN.clear();
        for (LevelChunk chunk : written) {
            Owed owed = OWED.get(chunk);
            // saved without having been in the world, it is lit anew when it is read again. (This marks the chunk as well, so not before.)
            if (owed != null && !owed.light.isEmpty()) chunk.setLightCorrect(false);
            chunk.setUnsaved(true);
            if (!chunk.loaded) UNSAVED.add(chunk);
        }
    }

    /**
     * The chunk the game saves in place of {@code asked}. It never writes one that was only read, also not when it lets go of it: up to 1.12.2 that chunk was in the
     * world and was saved with what the mod had made, and the mod may keep its note that the work is done somewhere else. So the finished chunk itself is
     * saved: the block entities the disk has are made first, as when it enters the world, and it is lit anew when it is read again. On the server thread.
     */
    public static ChunkAccess toSave(ChunkAccess asked) {
        LevelChunk chunk = finished(asked);
        if (chunk == null || !UNSAVED.remove(chunk)) return asked;
        try {
            chunk.runPostLoad();
        } catch (RuntimeException | LinkageError e) {
            // saved now it would lose the block entities of the disk
            LOG.error("Chunk {} is not saved with what a mod's tick put there: its block entities could not be read", chunk.getPos(), e);
            chunk.setUnsaved(false);
            return asked;
        }
        WITHOUT_NOTE.add(chunk);
        chunk.setLightCorrect(false);
        chunk.setUnsaved(true);
        return chunk;
    }

    /** Whether the chunk was written to and never came into the world, so that somebody has to save it. C2ME passes such a chunk over without asking {@link #toSave}. */
    public static boolean unsaved(ChunkAccess chunk) {
        return UNSAVED.contains(finished(chunk));
    }

    private static LevelChunk finished(ChunkAccess chunk) {
        return chunk instanceof ImposterProtoChunk read ? read.getWrapped() : chunk instanceof LevelChunk whole ? whole : null;
    }

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Worldgen");

    /** The chunk is in the world: its light follows the blocks it was given before, as after any change of a block. On the server thread. */
    public static void entered(ServerLevel level, LevelChunk chunk) {
        UNSAVED.remove(chunk); // the game saves it from here on
        if (WRITTEN.contains(chunk)) chunk.setUnsaved(true); // still in the callback: from here on it can be saved, and its blocks are set as in any other
        if (OWED.isEmpty()) return;
        Owed owed = OWED.remove(chunk);
        if (owed == null) return;
        var engine = level.getChunkSource().getLightEngine();
        for (BlockPos pos : owed.sections) engine.updateSectionStatus(pos, chunk.getSection(chunk.getSectionIndex(pos.getY())).hasOnlyAir());
        if (!owed.light.isEmpty()) {
            chunk.initializeLightSources();
            chunk.setLightCorrect(true);
            for (BlockPos pos : owed.light) engine.checkBlock(pos);
        }
    }

    /** The block entity of a block that was set in such a chunk, else null; those the disk has for the chunk are not made yet. */
    public static BlockEntity tile(LevelAccessor level, BlockPos pos) {
        if (!LegacyTickTurns.running() || !(level instanceof ServerLevel server)) return null;
        LevelChunk chunk = told(server, pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null) return null;
        BlockEntity there = chunk.getBlockEntities().get(pos);
        if (there == null && ours(chunk, pos)) { // taken away: the old games made a new one for whoever asked
            make(chunk, pos.immutable(), chunk.getBlockState(pos));
            there = chunk.getBlockEntities().get(pos);
        }
        return there;
    }

    private static boolean ours(LevelChunk chunk, BlockPos pos) {
        Owed owed = OWED.get(chunk);
        return owed != null && owed.tiles.contains(pos);
    }

    /** Whether the disk has a block entity for the block there: its data wait to be read over whatever stands there when the chunk enters the world. */
    private static boolean unread(LevelChunk chunk, BlockPos pos) {
        return chunk.getBlockState(pos).hasBlockEntity() && !chunk.getBlockEntities().containsKey(pos) && !ours(chunk, pos);
    }

    /** Whether all is known about the block entity of a place in such a chunk, also that there is none: nobody has to load it for that. */
    public static boolean known(LevelAccessor level, BlockPos pos) {
        if (!LegacyTickTurns.running() || !(level instanceof ServerLevel server)) return false;
        LevelChunk chunk = told(server, pos.getX() >> 4, pos.getZ() >> 4);
        return chunk != null && !unread(chunk, pos);
    }

    /** A block entity in such a chunk has changed: the chunk is marked with the rest. False for any other chunk. */
    static boolean changed(LevelAccessor level, BlockPos pos) {
        return marked(level, pos.getX() >> 4, pos.getZ() >> 4);
    }

    /**
     * An old mod says of such a chunk that it is to be saved ({@code markDirty}, {@code setChunkModified}): a late generator that found no place for its ore
     * marks the chunk all the same, so that its note reaches the disk and the work is not done again. False for any other chunk.
     */
    public static boolean marked(LevelAccessor level, int cx, int cz) {
        if (!LegacyTickTurns.running() || !(level instanceof ServerLevel server)) return false;
        LevelChunk chunk = told(server, cx, cz);
        if (chunk == null) return false;
        if (!WRITTEN.contains(chunk)) WRITTEN.add(chunk);
        return true;
    }

    /**
     * Whether a place near a changed block entity is passed over by the game's search for comparators: it is in such a chunk, and the game would load the
     * chunk for it and wait. The old games told the comparator at once. It is told when the chunk is in the world and what it looks at is there; so is one
     * behind a solid block ({@code from} is the block entity's place). Any other chunk is asked for as before (1.7.10 loaded it).
     */
    public static boolean waits(LevelAccessor level, BlockPos pos, BlockPos from, BlockState source) {
        if (!LegacyTickTurns.running() || !(level instanceof ServerLevel server)) return false;
        LevelChunk chunk = told(server, pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null) return false;
        var land = org.kylebeep.legacyconnector.core.worldgen.KeptLand.at(level, pos);
        BlockState there = chunk.getBlockState(pos);
        if (there.getWeakChanges(land, pos) || there.getBlock() instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockHostBase
                || there.getBlock() instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockHostBase) later(server, pos, source);
        else if (pos.distManhattan(from) == 1 && there.isRedstoneConductor(land, pos)) {
            BlockPos behind = pos.offset(pos.subtract(from));
            int cx = behind.getX() >> 4, cz = behind.getZ() >> 4;
            LevelChunk next = ReadyChunks.now(server, cx, cz);
            if (next == null) next = told(server, cx, cz);
            if (next == null || next.getBlockState(behind).getWeakChanges(land, behind)) later(server, behind, source); // not there yet: whatever it is, it is told
        }
        return true;
    }

    private static void later(ServerLevel level, BlockPos pos, BlockState source) {
        org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.updateWhenLoaded(level, pos, source);
    }

    /** Takes the block entity in such a chunk away; false where the level has to do it. */
    public static boolean removeTile(LevelAccessor level, BlockPos pos) {
        if (!known(level, pos)) return false;
        LevelChunk chunk = told((ServerLevel) level, pos.getX() >> 4, pos.getZ() >> 4);
        BlockEntity there = chunk.getBlockEntities().remove(pos);
        if (there != null) {
            there.setRemoved();
            if (!WRITTEN.contains(chunk)) WRITTEN.add(chunk);
        }
        return true;
    }

    /** Sets a block as {@link #put} in such a chunk, else as the level does: for what a tile entity says about its own block. */
    public static boolean set(LevelAccessor level, BlockPos pos, BlockState state, int flags) {
        LevelChunk chunk = level instanceof ServerLevel server ? chunk(server, pos, state) : null;
        return chunk != null ? put((ServerLevel) level, chunk, pos, state) : level.setBlock(pos, state, flags);
    }

    private static LevelChunk told(ServerLevel level, int cx, int cz) {
        return ReadyChunks.now(level, cx, cz) != null ? null : ReadyChunks.told(level, cx, cz);
    }

    /** The server is stopping. */
    public static void drop() {
        OWED.clear();
        WRITTEN.clear();
    }

    /** The chunk such a write goes into, or null: the write takes its usual way. That is so where a block of the disk has a block entity. */
    public static LevelChunk chunk(ServerLevel level, BlockPos pos, BlockState state) {
        if (!LegacyTickTurns.running()) return null;
        LevelChunk chunk = told(level, pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null || chunk.isOutsideBuildHeight(pos)) return null;
        return unread(chunk, pos) ? null : chunk;
    }

    /** As the game's chunk does with a change of a block. It hands the block entity to the world, which ticks it, when it enters it. */
    private static void tile(LevelChunk chunk, BlockPos pos, BlockState before, BlockState state) {
        BlockEntity there = chunk.getBlockEntities().get(pos);
        if (there != null && (!before.is(state.getBlock()) || !state.hasBlockEntity())) {
            chunk.getBlockEntities().remove(pos);
            there.setRemoved();
            there = null;
        }
        if (there != null) there.setBlockState(state);
        else make(chunk, pos, state);
    }

    private static void make(LevelChunk chunk, BlockPos pos, BlockState state) {
        if (!state.hasBlockEntity() || !(state.getBlock() instanceof EntityBlock maker)) return;
        owed(chunk).tiles.add(pos);
        BlockEntity made = maker.newBlockEntity(pos, state);
        if (made != null) chunk.addAndRegisterBlockEntity(made);
    }

    /** Sets the block in a chunk of {@link #chunk}; false when it is there already. No callback of the block runs: they look at the world around it. */
    public static boolean put(ServerLevel level, LevelChunk chunk, BlockPos pos, BlockState state) {
        int x = pos.getX() & 15, y = pos.getY(), z = pos.getZ() & 15;
        int index = chunk.getSectionIndex(y);
        var section = chunk.getSection(index);
        boolean wasEmpty = section.hasOnlyAir();
        BlockState before = section.setBlockState(x, y & 15, z, state, false);
        if (before == state) return false;
        tile(chunk, pos.immutable(), before, state);
        for (Heightmap.Types type : KEPT_HEIGHTS) chunk.getOrCreateHeightmapUnprimed(type).update(x, y, z, state);
        boolean empty = section.hasOnlyAir();
        if (wasEmpty != empty) owed(chunk).sections.add(pos.immutable());
        if (LightEngine.hasDifferentLightProperties(chunk, pos, before, state)) owed(chunk).light.add(pos.immutable());
        // liquids flow, and shapes join, once the chunks around it are there, as for generated blocks
        if (!state.getFluidState().isEmpty() || !state.isAir() && !state.canOcclude()) chunk.addPackedPostProcess(
                net.minecraft.world.level.chunk.ProtoChunk.packOffsetCoordinates(pos), index);
        if (!WRITTEN.contains(chunk)) WRITTEN.add(chunk);
        return true;
    }
}
