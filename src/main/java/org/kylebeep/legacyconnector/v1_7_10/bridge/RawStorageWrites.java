package org.kylebeep.legacyconnector.v1_7_10.bridge;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.lighting.LightEngine;
import org.kylebeep.legacyconnector.core.DoorHalves;
import org.kylebeep.legacyconnector.core.LateWrites;

/**
 * Writes a legacy mod makes straight into chunk storage ({@code ExtendedBlockStorage.func_150818_a} / {@code setExtBlockMetadata}): 1.7.10 changed the
 * section array and nothing else (no neighbour updates, no block added callback, no packet, no relight, no snapshot capture), and mods used it for bulk
 * placement (huge trees, filled areas), relighting and resending the chunk themselves afterwards. The modern equivalent writes the section and does only
 * the bookkeeping the modern game needs to stay consistent, all of it cheap or batched: heightmaps, the section's empty flag for the light engine, one
 * queued light check where the light properties changed, and the block change for clients (collected per chunk and sent once a tick).
 * <p>
 * Returns false (the caller takes the ordinary block change path) off the server thread, for a chunk that is not loaded, and for blocks the shortcut
 * cannot keep consistent: block entities, fluids and points of interest.
 */
public final class RawStorageWrites {
    private RawStorageWrites() {}

    /** Positions whose light properties changed this tick, per level; checked once at the end of the tick ({@link #flushLight}). */
    private static final java.util.Map<ServerLevel, it.unimi.dsi.fastutil.longs.LongOpenHashSet> LIGHT = new java.util.IdentityHashMap<>();
    private static boolean listening;

    /** Raw writes per chunk this tick; past {@link #PER_BLOCK_UPDATES} the chunk is sent whole at the end of the tick. */
    private static final java.util.Map<LevelChunk, int[]> CHANGES = new java.util.IdentityHashMap<>();
    private static final int PER_BLOCK_UPDATES = 512;
    /** Chunks whose sky light sources are rebuilt whole before this tick's light checks (past {@link #PER_BLOCK_SKY} light-changing writes). */
    private static final java.util.Set<LevelChunk> SKY = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    private static final int PER_BLOCK_SKY = 64;

    static {
        // a write after the last tick (while the server stops) must not wait for the first tick of the next world
        org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(RawStorageWrites::forget);
    }

    private static void forget() {
        LIGHT.clear();
        CHANGES.clear();
        SKY.clear();
        BLOCK_ENTITIES.clear();
    }

    private static void listen() {
        if (listening) return;
        listening = true;
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.tick.ServerTickEvent.Post e) -> {
            flushLight();
            flushBlockEntities(); // before the chunks: a chunk's packet carries the data of its block entities
            flushChunks();
        });
    }

    /** Chunks that took more raw writes this tick than are sent block by block go to their watchers whole (blocks; light follows by itself). */
    private static void flushChunks() {
        if (CHANGES.isEmpty()) return;
        var batch = new java.util.ArrayList<>(CHANGES.entrySet());
        CHANGES.clear();
        for (var e : batch) {
            if (e.getValue()[0] <= PER_BLOCK_UPDATES) continue;
            LevelChunk chunk = e.getKey();
            if (!(chunk.getLevel() instanceof ServerLevel sl)) continue;
            var players = sl.getChunkSource().chunkMap.getPlayers(chunk.getPos(), false);
            if (players.isEmpty()) continue;
            var packet = new net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket(chunk, sl.getLightEngine(), null, null);
            for (var p : players) p.connection.send(packet);
        }
    }

    private static void queueLight(ServerLevel level, BlockPos pos) {
        listen();
        LIGHT.computeIfAbsent(level, k -> new it.unimi.dsi.fastutil.longs.LongOpenHashSet(4096)).add(pos.asLong());
    }

    /**
     * A bulk placement (a huge tree: hundreds of thousands of blocks) asked the light engine for one check per block, more than it (or a replacement
     * engine such as ScalableLux) can take in one go. Only the changed positions on the surface of the changed set (one of their six neighbours
     * unchanged) are checked: the engine propagates from a checked position into its neighbours with their new blocks, so the changes inside are
     * reached from the surface, as for any other block change. A small change is all surface and is checked whole.
     */
    public static void flushLight() {
        if (!SKY.isEmpty()) {
            // one rebuild per chunk instead of a column walk per block: the sources must be right before the engine checks the changed blocks
            for (LevelChunk c : SKY) c.getSkyLightSources().fillFrom(c);
            SKY.clear();
        }
        if (LIGHT.isEmpty()) return;
        var batches = new java.util.ArrayList<>(LIGHT.entrySet());
        LIGHT.clear();
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (var batch : batches) {
            ServerLevel level = batch.getKey();
            var changed = batch.getValue();
            var light = level.getChunkSource().getLightEngine();
            var it = changed.iterator();
            while (it.hasNext()) {
                long p = it.nextLong();
                at.set(p);
                boolean surface = false;
                for (var d : net.minecraft.core.Direction.values()) {
                    if (!changed.contains(BlockPos.offset(p, d))) {
                        surface = true;
                        break;
                    }
                }
                if (surface) light.checkBlock(at.immutable());
            }
        }
    }

    public static boolean write(Level level, BlockPos pos, BlockState state) {
        if (!(level instanceof ServerLevel sl) || !sl.getServer().isSameThread() || level.isOutsideBuildHeight(pos)) return false;
        LevelChunk chunk = sl.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null) return false;
        return write(sl, chunk, pos, chunk.getBlockState(pos), state);
    }

    /**
     * {@link #write(Level, BlockPos, BlockState)} for a caller that already holds the loaded chunk and the block's current state (a legacy chunk
     * view writing into its own storage: a bulk placement of a million blocks paid a chunk lookup and a block read per write). Server thread only.
     */
    public static boolean write(ServerLevel sl, LevelChunk chunk, BlockPos pos, BlockState old, BlockState state) {
        if (old == state) return true;
        if (sl.isOutsideBuildHeight(pos)) return false;
        if (late(sl, chunk, pos, state)) return true;
        if (old.hasBlockEntity() || state.hasBlockEntity() || !old.getFluidState().isEmpty() || !state.getFluidState().isEmpty()) return false;
        if (old.getBlock() != state.getBlock() && (net.minecraft.world.entity.ai.village.poi.PoiTypes.forState(old).isPresent()
                || net.minecraft.world.entity.ai.village.poi.PoiTypes.forState(state).isPresent())) return false;
        put(sl, chunk, chunk.getSection(chunk.getSectionIndex(pos.getY())), pos, old, state);
        return true;
    }

    /** Whether the chunk is only read from the disk, and a mod's tick writes to it: the mark for saving and the light wait then ({@link LateWrites}). */
    private static boolean late(ServerLevel sl, LevelChunk chunk, BlockPos pos, BlockState state) {
        if (chunk.loaded || LateWrites.chunk(sl, pos, state) != chunk) return false;
        LateWrites.put(sl, chunk, pos, state);
        return true;
    }

    /** Positions of whole sections written by {@link #writeSection} whose block entity belongs to the old or the new block; put right once a tick. */
    private static final java.util.Map<LevelChunk, it.unimi.dsi.fastutil.longs.LongOpenHashSet> BLOCK_ENTITIES = new java.util.IdentityHashMap<>();

    /**
     * A mod replaced a whole section of a loaded chunk by one of its own. As in the old game no block is asked and nothing drops: the block entities
     * stay until the end of the tick, since such a mod calls {@code breakBlock} for the old blocks itself afterwards, which empties their inventories.
     * {@code states} answers the new state for y << 8 | z << 4 | x. Server thread only.
     */
    public static void writeSection(ServerLevel sl, LevelChunk chunk, int bottom, java.util.function.IntFunction<BlockState> states) {
        if (sl.isOutsideBuildHeight(bottom)) return;
        LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(bottom));
        int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
        for (int i = 0; i < 4096; i++) {
            BlockState old = section.getBlockState(i & 15, i >> 8, i >> 4 & 15), state = states.apply(i);
            if (old == state) continue;
            writeState(sl, chunk, new BlockPos(x0 + (i & 15), bottom + (i >> 8), z0 + (i >> 4 & 15)), old, state);
        }
    }

    /**
     * One block of a loaded chunk written as old code wrote it into a section ({@code ExtendedBlockStorage.set} of 1.12.2): no block is asked or told, block
     * entities and fluids are no exception ({@link #writeSection}). {@code old} is what stands there. Server thread, inside the build height.
     */
    public static void writeState(ServerLevel sl, LevelChunk chunk, BlockPos pos, BlockState old, BlockState state) {
        if (old == state || late(sl, chunk, pos, state)) return;
        put(sl, chunk, chunk.getSection(chunk.getSectionIndex(pos.getY())), pos, old, state);
        sl.onBlockStateChange(pos, old, state); // points of interest
        if (old.hasBlockEntity() || state.hasBlockEntity()) {
            var be = chunk.getBlockEntities().get(pos);
            // the host of the block before keeps that block: the end of the tick tells by it that the host does not belong here
            if (be != null && be.getType().isValid(state) && !org.kylebeep.legacyconnector.core.LeftHost.left(be, state)) be.setBlockState(chunk.getBlockState(pos));
            listen();
            BLOCK_ENTITIES.computeIfAbsent(chunk, k -> new it.unimi.dsi.fastutil.longs.LongOpenHashSet()).add(pos.asLong());
        }
    }

    /** A block entity whose block is gone goes too; a block that has one gets it. */
    private static void flushBlockEntities() {
        if (BLOCK_ENTITIES.isEmpty()) return;
        var batch = new java.util.ArrayList<>(BLOCK_ENTITIES.entrySet());
        BLOCK_ENTITIES.clear();
        for (var e : batch) {
            for (long at : e.getValue()) {
                BlockPos pos = BlockPos.of(at);
                BlockState state = e.getKey().getBlockState(pos);
                var be = e.getKey().getBlockEntities().get(pos);
                if (be != null && (!be.getType().isValid(state) || org.kylebeep.legacyconnector.core.LeftHost.left(be, state)) || be == null && !state.hasBlockEntity() && e.getKey().getBlockEntityNbt(pos) != null) e.getKey().removeBlockEntity(pos);
                if (state.hasBlockEntity()) e.getKey().getBlockEntity(pos, LevelChunk.EntityCreationType.IMMEDIATE);
                if (state.is(net.minecraft.world.level.block.Blocks.SPAWNER)) org.kylebeep.legacyconnector.core.PlacedSpawner.pig(e.getKey(), pos);
            }
        }
    }

    /** Writes the block, and puts the two halves of a door or a double plant together ({@link DoorHalves#paired}). */
    private static void put(ServerLevel sl, LevelChunk chunk, LevelChunkSection section, BlockPos pos, BlockState old, BlockState state) {
        store(sl, chunk, section, pos, old, state);
        if (!DoorHalves.halved(state)) return;
        BlockState made = DoorHalves.paired(pos, state, q -> sl.isOutsideBuildHeight(q) ? null : chunk.getBlockState(q),
                (q, half) -> store(sl, chunk, chunk.getSection(chunk.getSectionIndex(q.getY())), q, chunk.getBlockState(q), half));
        if (made != state) store(sl, chunk, section, pos, state, made);
    }

    private static void store(ServerLevel sl, LevelChunk chunk, LevelChunkSection section, BlockPos pos, BlockState old, BlockState state) {
        listen();
        boolean wasEmpty = section.hasOnlyAir();
        section.setBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, state, false);
        boolean empty = section.hasOnlyAir();
        if (wasEmpty != empty) sl.getChunkSource().getLightEngine().updateSectionStatus(pos, empty);
        for (var e : chunk.getHeightmaps()) e.getValue().update(pos.getX() & 15, pos.getY(), pos.getZ() & 15, state);
        chunk.setUnsaved(true);
        if (LightEngine.hasDifferentLightProperties(chunk, pos, old, state)) {
            // as LevelChunk.setBlockState: the sky light engine reads the chunk's lowest open-sky height per column, so a tree written without it cast no shadow
            int[] n = CHANGES.get(chunk);
            if (n == null || n[0] < PER_BLOCK_SKY) chunk.getSkyLightSources().update(chunk, pos.getX() & 15, pos.getY(), pos.getZ() & 15);
            else SKY.add(chunk);
            queueLight(sl, pos);
        }
        // a bulk placement resends its chunk once at the end of the tick (as 1.7.10's mods did after writing storage) instead of a block update each
        if (CHANGES.computeIfAbsent(chunk, k -> new int[1])[0]++ < PER_BLOCK_UPDATES) sl.getChunkSource().blockChanged(pos);
    }
}
