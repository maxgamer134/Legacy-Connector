package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.ticks.TickPriority;
import org.kylebeep.legacyconnector.core.worldgen.PackedChunkWrites;
import org.kylebeep.legacyconnector.core.worldgen.WaitingBlockReach;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Blocks a legacy populator places beyond the chunks its generation region covers. 1.7.10 generated or loaded any chunk a
 * populator wrote to; a modern region only holds the chunk being decorated and its neighbours, and the writes were dropped.
 * Witchery's Torment dimension builds its six 63-block mazes while populating chunk (0, 0), so the far half of every level was
 * missing and the Lord of Torment, spawned at z 36, fell into the void. The writes are kept per chunk and placed once that chunk
 * is loaded as a full chunk (at once, if it already is).
 *
 * <p>A position waits once, with the last block written there ({@link PackedChunkWrites}); how much may wait is limited by memory, and what finds no
 * room is dropped with a warning that says how many blocks.
 */
public final class DeferredGenWrites {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/WorldGen");
    /**
     * What all waiting writes may take together, and those of one generator (a runaway generator must not exhaust the heap, nor use up the room
     * of every other one: a mod that builds a huge island from a populator). By memory, not by number: see {@link PackedChunkWrites}.
     */
    private static final long MAX_BYTES = 64L << 20;
    private static final int PER_SOURCE = (int) ((MAX_BYTES / 2) / 28); // PackedChunkWritesTest: a write takes 28 bytes at most in a well filled chunk
    /** Beta's writes keep a saved, ordered record each and are limited by number, on their own. */
    private static final int MAX_INTERCEPTED = 1_000_000;

    /**
     * A write that is not a plain block: a block entity to fill, a redstone update, a Beta interception write (which has a saved record of its own), or
     * a block over such a one. Plain blocks and metadata changes are packed in {@link Waiting#blocks}.
     */
    private record Write(BlockPos pos, BlockState state, int meta, Consumer<BlockEntity> attach, boolean intercepted, long durable, Tick tick, Spawn spawn) {
        Write(BlockPos pos, BlockState state, int meta, Consumer<BlockEntity> attach, boolean intercepted, long durable, Tick tick) {
            this(pos, state, meta, attach, intercepted, durable, tick, null);
        }

        Write(BlockPos pos, BlockState state, int meta, Consumer<BlockEntity> attach, boolean intercepted, long durable) {
            this(pos, state, meta, attach, intercepted, durable, null, null);
        }

        Write(BlockPos pos, BlockState state, int meta) {
            this(pos, state, meta, null, false, 0, null, null);
        }
    }

    /** An entity a generator spawned, as the chunk saves it; {@code bytes} is what it takes of the queue. */
    private record Spawn(net.minecraft.nbt.CompoundTag tag, int bytes) {}

    /** {@link Write#meta} of a waiting entity: it places nothing. */
    private static final int SPAWNED_ENTITY = -5;
    private static final int MAX_ENTITY_BYTES = 256 << 10;
    /** Chunks that are loaded while their entities are not yet: looked at once a tick, never by a task that queues itself again. */
    private static final Map<ServerLevel, java.util.Set<Long>> ENTITIES_LATE = new ConcurrentHashMap<>();

    /** A tick a generator asked for, of a block or a fluid. */
    private record Tick(Object type, int delay, TickPriority priority) {
        void schedule(net.minecraft.world.level.LevelAccessor level, BlockPos pos) {
            if (type instanceof net.minecraft.world.level.material.Fluid fluid) level.scheduleTick(pos, fluid, delay, priority);
            else level.scheduleTick(pos, (net.minecraft.world.level.block.Block) type, delay, priority);
        }

        net.minecraft.nbt.CompoundTag save(BlockPos pos) {
            var tag = new net.minecraft.nbt.CompoundTag();
            tag.putLong("pos", pos.asLong());
            if (type instanceof net.minecraft.world.level.material.Fluid fluid) tag.putString("fluid", BuiltInRegistries.FLUID.getKey(fluid).toString());
            else tag.putString("block", BuiltInRegistries.BLOCK.getKey((net.minecraft.world.level.block.Block) type).toString());
            tag.putInt("delay", delay);
            tag.putInt("priority", priority.getValue());
            return tag;
        }

        /** Null when the block or fluid is gone. */
        static Tick load(net.minecraft.nbt.CompoundTag tag) {
            var id = net.minecraft.resources.ResourceLocation.tryParse(tag.getString(tag.contains("fluid") ? "fluid" : "block"));
            if (id == null) return null;
            java.util.Optional<?> type = tag.contains("fluid") ? BuiltInRegistries.FLUID.getOptional(id) : BuiltInRegistries.BLOCK.getOptional(id);
            return type.map(t -> new Tick(t, tag.getInt("delay"), TickPriority.byValue(tag.getInt("priority")))).orElse(null);
        }
    }

    /** One block (its packed position) that is told of a write beside it, or that looks for its support. */
    record Telling(long pos, boolean look) {
        static Telling of(long pos, BlockState source) {
            return new Telling(pos, org.kylebeep.legacyconnector.core.NeighbourUpdates.isLook(source));
        }
    }

    /**
     * What waits for one chunk. The packed blocks (a block state id, or {@code -1 - metadata} for a metadata change of the block found there) are placed
     * first, each position's last one only, then the others in order. Guarded by itself.
     */
    private static final class Waiting {
        final PackedChunkWrites blocks = new PackedChunkWrites();
        final java.util.ArrayList<Write> others = new java.util.ArrayList<>(0);
        /**
         * The blocks to be told of a write beside them ({@link #updateWhenLoaded}) and the block that was written, in the order given; a block's look for
         * its support is a telling of its own. Null without any.
         */
        java.util.LinkedHashMap<Telling, BlockState> told;
        /** What {@link #BYTES} holds for it. */
        int charged;
        /** All of it was looked at in a loaded chunk and waits for land beside it: only the next new write asks for a look of its own. */
        boolean lookedAt;
        /** Since when ({@code System.nanoTime}) something of this loaded chunk waits for land beside it; 0 = nothing was held back. */
        long heldSince;

        /** Each position once, with the last block written beside it, and once for its look. */
        void tell(long pos, BlockState source) {
            if (told == null) told = new java.util.LinkedHashMap<>();
            told.put(Telling.of(pos, source), source);
        }

        /** What was told of already, held back again: what came meanwhile is newer. */
        void tellAgain(long pos, BlockState source) {
            if (told == null) told = new java.util.LinkedHashMap<>();
            told.putIfAbsent(Telling.of(pos, source), source);
        }

        void eachTelling(java.util.function.BiConsumer<Long, BlockState> to) {
            if (told != null) told.forEach((t, source) -> to.accept(t.pos, source));
        }

        int size() {
            return blocks.size() + others.size() + (told == null ? 0 : told.size());
        }

        int bytes() {
            int entities = 0;
            for (Write o : others) if (o.spawn != null) entities += o.spawn.bytes();
            return 160 + blocks.bytes() + others.size() * 72 + entities + (told == null ? 0 : 64 + told.size() * 80);
        }

        boolean isEmpty() {
            return size() == 0;
        }
    }

    /**
     * What fills the block entity of a waiting block, and the same as a tag of that block entity's own (as {@code saveCustomOnly} gives it; null when
     * there is nothing to keep), for a server that stops before the block is placed. With {@code carried} the tile entity of the block that stands there goes on in
     * the waiting one ({@link #tileWhenLoadedAgain}).
     */
    private record Fill(Consumer<BlockEntity> attach, Function<BlockState, net.minecraft.nbt.CompoundTag> contents, Carried carried) implements Consumer<BlockEntity> {
        @Override
        public void accept(BlockEntity be) {
            attach.accept(be);
        }
    }

    /** What the tile entity of a swapped block holds: up to the chunk's next load it waits here, from then on the tile entity that stands there has it. */
    private static final class Carried {
        net.minecraft.nbt.CompoundTag contents;
        boolean handedOver;
        /** The one that has it, as found at the last load of the chunk. */
        java.lang.ref.WeakReference<BlockEntity> old;
        /** The block that is to be swapped: the swap is off once another one stands there. Null when that is not known. */
        final BlockState from;

        Carried(BlockState from, net.minecraft.nbt.CompoundTag contents, boolean handedOver) {
            this.from = from;
            this.contents = contents;
            this.handedOver = handedOver;
        }

        /** A mod may have put another machine or a chest there since: that one keeps its place and what it holds. */
        boolean isFor(BlockState now) {
            return from != null && sameBlock(from, now);
        }
    }

    /** The blocks of Beta interception writes, per position (what a populator that reads the block back sees). */
    private static final Map<ServerLevel, Map<BlockPos, BlockState>> STATES = new ConcurrentHashMap<>();
    /** Stand-ins for the tile entities of deferred blocks, per position. */
    private static final Map<ServerLevel, Map<BlockPos, Object>> TILES = new ConcurrentHashMap<>();

    /** The attach write that still counts, per position: one queued for a block that was replaced since is skipped. */
    private static final Map<ServerLevel, Map<BlockPos, Consumer<BlockEntity>>> ATTACHES = new ConcurrentHashMap<>();

    private static final Map<ServerLevel, Map<Long, Waiting>> PENDING = new ConcurrentHashMap<>();
    /** Chunks with writes on their border that wait for a neighbouring chunk, by that neighbour. */
    private static final Map<ServerLevel, Map<Long, java.util.Set<Long>>> NEIGHBOURS = new ConcurrentHashMap<>();
    /** Beta interception writes waiting. */
    private static final AtomicInteger COUNT = new AtomicInteger();
    /** Heap taken by {@link #PENDING}, and the packed blocks in it. */
    private static final java.util.concurrent.atomic.AtomicLong BYTES = new java.util.concurrent.atomic.AtomicLong();
    private static final AtomicInteger BLOCKS = new AtomicInteger();
    private static volatile boolean listening;

    /** Generators by number (0 = unknown, and every one past the last number), the blocks each has waiting and lost, and the loss it is reported at next. */
    private static final Map<String, Integer> SOURCES = new ConcurrentHashMap<>();
    private static final AtomicInteger NEXT_SOURCE = new AtomicInteger(1);
    private static final java.util.concurrent.atomic.AtomicIntegerArray OWN = new java.util.concurrent.atomic.AtomicIntegerArray(PackedChunkWrites.MAX_SOURCE + 1);
    private static final Map<String, long[]> DROPPED = new ConcurrentHashMap<>();
    /** Sources whose first deferred write was logged (once each). */
    private static final java.util.Set<String> loggedSources = ConcurrentHashMap.newKeySet();

    private static int source(String name) {
        if (name == null) return 0;
        Integer known = SOURCES.get(name);
        if (known != null) return known;
        return SOURCES.computeIfAbsent(name, k -> {
            int n = NEXT_SOURCE.getAndIncrement();
            return n <= PackedChunkWrites.MAX_SOURCE ? n : 0;
        });
    }

    /** Counts blocks that found no room, and says how many: at the first loss of a generator, then whenever its total has doubled. */
    private static void dropped(String name, int blocks) {
        if (blocks <= 0) return;
        String who = name == null ? "(unknown)" : name;
        long total;
        long[] t = DROPPED.computeIfAbsent(who, k -> new long[] {0, 1});
        synchronized (t) {
            total = t[0] += blocks;
            if (total < t[1]) return;
            t[1] = total * 2;
        }
        LOG.warn("{} block(s) placed by {} past its chunks were dropped, {} so far: too many wait for chunks that do not exist yet ({} of its own, at most {}; {} KiB in all, at most {})",
                blocks, who, total, OWN.get(source(name)), PER_SOURCE, BYTES.get() >> 10, MAX_BYTES >> 10);
    }

    /** Brings {@link #BYTES} up to date with a chunk's writes; {@code gone}: they have left the queue. */
    private static void charge(Waiting w, boolean gone) {
        int now = gone ? 0 : w.bytes();
        BYTES.addAndGet(now - w.charged);
        w.charged = now;
    }

    /** Takes the writes waiting for a chunk out of the queue, or null. */
    private static Waiting take(ServerLevel level, long key) {
        Map<Long, Waiting> byChunk = PENDING.get(level);
        Waiting w = byChunk == null ? null : byChunk.remove(key);
        if (w != null) release(w);
        return w;
    }

    /** A copy of the plain blocks waiting for a chunk, for a preview of it: they go on waiting for the chunk itself. Null without any. */
    private static Waiting blocksFor(ServerLevel level, long key) {
        Map<Long, Waiting> byChunk = PENDING.get(level);
        Waiting w = byChunk == null ? null : byChunk.get(key);
        if (w == null) return null;
        Waiting copy = new Waiting();
        synchronized (w) {
            w.blocks.forEach((x, y, z, value, source) -> copy.blocks.put(x, y, z, value, source, false));
        }
        return copy;
    }

    private static void release(Waiting w) {
        synchronized (w) {
            charge(w, true);
            BLOCKS.addAndGet(-w.blocks.size());
            w.blocks.forEach((x, y, z, value, source) -> OWN.decrementAndGet(source));
        }
    }

    private DeferredGenWrites() {
    }

    private static final AtomicInteger QUEUED_TOTAL = new AtomicInteger(), APPLIED_GEN = new AtomicInteger(), APPLIED_LOADED = new AtomicInteger();

    /** Counters for diagnostics: writes queued, placed during their chunk's generation, placed in loaded chunks, and still waiting. */
    public static String stats() {
        int waitingChunks = 0;
        for (var m : PENDING.values()) waitingChunks += m.size();
        return "queued=" + QUEUED_TOTAL.get() + " placedDuringGeneration=" + APPLIED_GEN.get() + " placedInLoadedChunks=" + APPLIED_LOADED.get()
                + " waiting=" + (BLOCKS.get() + COUNT.get()) + " bytes=" + BYTES.get() + " inChunks=" + waitingChunks + held(PENDING.values());
    }

    /** What waits in chunks that were loaded, for land beside them: writes, chunks and the seconds the oldest of these chunks waits. */
    private static String held(java.util.Collection<Map<Long, Waiting>> levels) {
        int writes = 0, chunks = 0;
        long oldest = 0, now = System.nanoTime();
        for (var byChunk : levels) for (Waiting w : byChunk.values()) synchronized (w) {
            if (w.heldSince == 0) continue;
            writes += w.size();
            chunks++;
            oldest = Math.max(oldest, now - w.heldSince);
        }
        return " held=" + writes + " heldInChunks=" + chunks + " heldLongest=" + oldest / 1_000_000_000L + "s";
    }

    /** Chunks of a level that still have writes waiting (diagnostics): packed chunk positions. */
    public static long[] pendingChunks(ServerLevel level) {
        Map<Long, Waiting> m = PENDING.get(level);
        if (m == null) return new long[0];
        return m.keySet().stream().mapToLong(Long::longValue).toArray();
    }

    /**
     * Set in a packed block state id whose direction comes from the walls (1.7.10 and older: LegacyFrontFacing, LegacyTorchSupport), which can be read only when
     * the block is placed. A metadata write to the waiting block clears it, and so does saving to disk.
     */
    static final int FROM_WALLS = 1 << 30;
    /**
     * Set in a packed block state id that a generator gave a block which already stood there for it: a metadata write, or (1.12) another state of the same
     * block. The old game ran the block's {@code onBlockAdded} at the first write only, so what it changes in the block itself is undone again.
     */
    static final int SET_AGAIN = 1 << 29;
    /**
     * Set in a packed block state id of an ore that replaced natural rock as the terrain was predicted ({@code GenerationFarReads}: without the surface
     * rules, the caves and a mod's own shaping of the terrain). The old game had made the chunk and the generator looked at the real block, so the ore is
     * placed only where rock is when its chunk is there; else it hung in the air.
     */
    static final int INTO_ROCK = 1 << 28;
    /** The same for an unpacked block write: its {@code meta} (not {@link #REDSTONE_UPDATE}, which places nothing). */
    static final int META_FROM_WALLS = -3;

    /** The packed value of a waiting block after a metadata write: the block with that metadata, and a direction of its own from then on. */
    static int withMetadata(int waiting, int meta) {
        return net.minecraft.world.level.block.Block.getId(BlockBridge.withMeta(stateOf(waiting), meta)) | SET_AGAIN | waiting & INTO_ROCK;
    }

    static BlockState stateOf(int value) {
        return net.minecraft.world.level.block.Block.stateById(value & ~(FROM_WALLS | SET_AGAIN | INTO_ROCK));
    }

    /** Natural rock, what ore generators replace: stone and its kinds, netherrack and its kinds. */
    public static boolean naturalRock(BlockState state) {
        return state.is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD) || state.is(net.minecraft.tags.BlockTags.BASE_STONE_NETHER);
    }

    /** Whether a packed write finds what it was made for at its position (see {@link #INTO_ROCK}). */
    static boolean fits(int value, Supplier<BlockState> there) {
        return value < 0 || (value & INTO_ROCK) == 0 || naturalRock(there.get());
    }

    /**
     * An ore written past the generation region. {@code there}: the block its generator found ({@code GenerationFarReads.state}); rock that itself waits here
     * (an island the generator just built) is certain, any other rock is asked again when the ore is placed.
     */
    public static void ore(ServerLevel level, BlockPos pos, BlockState state, BlockState there) {
        write(level, pos, state, false, naturalRock(there) && pendingState(level, pos) == null);
    }

    public static void block(ServerLevel level, BlockPos pos, BlockState state) {
        block(level, pos, state, false);
    }

    /** @param fromWalls whether 1.7.10 took the block's direction from the walls: any furnace, dispenser or chest, and a torch with metadata 0 */
    public static void block(ServerLevel level, BlockPos pos, BlockState state, boolean fromWalls) {
        write(level, pos, state, fromWalls, false);
    }

    private static void write(ServerLevel level, BlockPos pos, BlockState state, boolean fromWalls, boolean intoRock) {
        if (level.isOutsideBuildHeight(pos)) return;
        BlockState old = pendingState(level, pos);
        // writing the block that is already waiting there changes nothing (cave carvers line their walls again at every step)
        if (old == state) return;
        if (old != null) endTile(level, pos, old, state);
        if (overIntercepted(level, pos, state, fromWalls ? META_FROM_WALLS : -1)) return;
        int id = net.minecraft.world.level.block.Block.getId(state);
        plain(level, pos, (fromWalls ? id | FROM_WALLS : id) | (intoRock ? INTO_ROCK : 0));
    }

    /**
     * A block that a tile entity set in its own chunk while that was unloaded ({@link org.kylebeep.legacyconnector.core.UnloadingChunk#keeps}): it is placed
     * when the chunk is loaded again.
     */
    public static void whenLoadedAgain(ServerLevel level, BlockPos pos, BlockState state) {
        whenLoadedAgain(level, pos, state, 0);
    }

    /** A metadata write, or the same state again, to a block of {@link #whenLoadedAgain}: what the block's {@code onBlockAdded} makes of itself gives way to it. */
    public static void metadataWhenLoadedAgain(ServerLevel level, BlockPos pos, BlockState state) {
        whenLoadedAgain(level, pos, state, SET_AGAIN);
    }

    private static void whenLoadedAgain(ServerLevel level, BlockPos pos, BlockState state, int mark) {
        BlockState old = pendingState(level, pos);
        if (old != null) endTile(level, pos, old, state);
        if (overIntercepted(level, pos, state, -1)) return;
        int id = net.minecraft.world.level.block.Block.getId(state) | mark, source = source("a chunk that was unloaded");
        queue(level, key(pos), w -> merge(w, pos.getX(), pos.getY(), pos.getZ(), id, source, true, true));
    }

    /** Whether a block waits at the position. */
    public static boolean waits(ServerLevel level, BlockPos pos) {
        return pendingState(level, pos) != null;
    }

    /**
     * What the tile entity on a block of {@link #whenLoadedAgain} holds: the block gets it when it is placed, and the one it replaces, {@code from}, does not
     * drop it.
     */
    public static void tileWhenLoadedAgain(ServerLevel level, BlockPos pos, BlockState from, net.minecraft.nbt.CompoundTag contents) {
        fill(level, pos.immutable(), contents, level.registryAccess(), new Carried(from, contents, false));
    }

    private static void fill(ServerLevel level, BlockPos pos, net.minecraft.nbt.CompoundTag contents, net.minecraft.core.HolderLookup.Provider registries, Carried carried) {
        var fill = new Fill(be -> be.loadCustomOnly(carried == null ? contents : carried.contents, registries),
                state -> carried == null ? contents : carried.contents, carried);
        ATTACHES.computeIfAbsent(level, l -> new ConcurrentHashMap<>()).put(pos, fill);
        add(level, new Write(pos, null, -1, fill, false, 0));
    }

    /** Whether the tile entity that stands at the position goes on in the block that waits there. */
    private static boolean swaps(ServerLevel level, BlockPos pos) {
        Map<BlockPos, Consumer<BlockEntity>> attaches = ATTACHES.get(level);
        return attaches != null && attaches.get(pos) instanceof Fill fill && fill.carried != null;
    }

    /** A chunk is there again: the tile entity of a block that is to be swapped gets what it was left with, before anything uses it. */
    static void handOver(ServerLevel level, LevelChunk chunk) {
        Map<Long, Waiting> byChunk = PENDING.get(level);
        Map<BlockPos, Consumer<BlockEntity>> attaches = ATTACHES.get(level);
        Waiting w = byChunk == null ? null : byChunk.get(chunk.getPos().toLong());
        if (w == null || attaches == null) return;
        var swapped = new java.util.ArrayList<Write>(0);
        synchronized (w) {
            for (Write o : w.others) if (o.attach instanceof Fill fill && fill.carried != null && attaches.get(o.pos) == fill) swapped.add(o);
        }
        for (Write o : swapped) {
            Carried carried = ((Fill) o.attach).carried;
            try {
                if (!carried.isFor(chunk.getBlockState(o.pos))) {
                    drop(level, o.pos, false);
                    continue;
                }
                BlockEntity old = chunk.getBlockEntity(o.pos);
                carried.old = old == null ? null : new java.lang.ref.WeakReference<>(old);
                if (old == null || carried.handedOver) continue;
                old.loadCustomOnly(carried.contents, level.registryAccess());
                carried.handedOver = true;
                chunk.setUnsaved(true);
                VERSION.incrementAndGet(); // else save() skips the file and a restart hands over again
            } catch (RuntimeException e) {
                LOG.warn("The contents of the block at {} could not be handed back at the chunk's load", o.pos, e);
            }
        }
    }

    /** What the tile entity holds now goes into the new block; false when it is gone (broken or replaced since), and the swap with it. */
    private static boolean takeOver(ServerLevel level, BlockPos pos) {
        Map<BlockPos, Consumer<BlockEntity>> attaches = ATTACHES.get(level);
        Carried carried = ((Fill) attaches.get(pos)).carried;
        boolean stands = carried.isFor(level.getBlockState(pos));
        if (stands && !carried.handedOver) return true;
        BlockEntity old = stands ? level.getBlockEntity(pos) : null;
        if (old == null || carried.old == null || carried.old.get() != old) {
            attaches.remove(pos); // the attach write that still waits finds itself replaced
            return false;
        }
        carried.contents = old.saveCustomOnly(level.registryAccess());
        return true;
    }

    private static void endTile(ServerLevel level, BlockPos pos, BlockState old, BlockState state) {
        // another block ends the tile entity: a generator that builds over its own work (Advanced Lightsabers' Sith tomb clears and places
        // its chests twice) gets a new stand-in, copied after the new block; reusing the old one left the second chest empty, and
        // The Betweenlands' dungeon, which puts urns, rune doors and alcoves on one spot in turn, got the earlier block's tile entity
        if (!sameBlock(old, state)) {
            if (swaps(level, pos)) ATTACHES.get(level).remove(pos);
            Map<BlockPos, Object> tiles = TILES.get(level);
            if (tiles != null && tiles.remove(pos) != null) {
                Map<BlockPos, Consumer<BlockEntity>> attaches = ATTACHES.get(level);
                if (attaches != null) attaches.remove(pos);
            }
        }
    }

    /** A write over a waiting Beta one keeps its turn after it; false when there is none. */
    private static boolean overIntercepted(ServerLevel level, BlockPos pos, BlockState state, int meta) {
        Map<BlockPos, BlockState> states = STATES.get(level);
        if (states == null || states.isEmpty()) return false;
        BlockPos key = pos.immutable();
        if (states.computeIfPresent(key, (p, was) -> state != null ? state : BlockBridge.withMeta(was, meta)) == null) return false;
        add(level, new Write(key, state, meta));
        return true;
    }

    /** Records a packed write: with the generator run of this thread, else in the queue. */
    private static void plain(ServerLevel level, BlockPos pos, int value) {
        String name = org.kylebeep.legacyconnector.core.worldgen.InPlaceStructureGuard.currentSource();
        int source = source(name);
        Run run = RUN.get();
        if (run == null) {
            if (name == null && !loggedSources.contains("?")) name = modCaller();
            if (loggedSources.add(name == null ? "?" : name)) logFirst(level, name, pos);
            if (!queue(level, key(pos), w -> merge(w, pos.getX(), pos.getY(), pos.getZ(), value, source, true, false))) dropped(name, 1);
            return;
        }
        if (run.name == null) {
            // a biome's decorator or a structure piece runs under no guard that names it: the mod's class that is writing, asked once a run
            if (name == null && !run.asked) {
                run.asked = true;
                name = modCaller();
            }
            run.name = name;
        }
        Waiting w = run.top().at(level, key(pos));
        // the run is held no larger than the queue would let it grow
        int before = w.blocks.size();
        if (run.blocks >= PER_SOURCE && w.blocks.get(pos.getX(), pos.getY(), pos.getZ()) == PackedChunkWrites.NONE) {
            run.dropped++;
            return;
        }
        merge(w, pos.getX(), pos.getY(), pos.getZ(), value, source, false, false);
        run.blocks += w.blocks.size() - before;
    }

    /** The nearest class of a mod on this thread's stack, or null: who to name in a log line. */
    private static String modCaller() {
        return StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).walk(frames -> frames
                .filter(f -> org.kylebeep.legacyconnector.core.degraded.DegradedOwners.ofMod(f.getDeclaringClass()) != null)
                .findFirst().map(StackWalker.StackFrame::getClassName).orElse(null));
    }

    private static void logFirst(ServerLevel level, String name, BlockPos pos) {
        LOG.info("Legacy generator {} writes past its generation region (first at {} in {}); those blocks are placed when their chunk loads",
                name == null ? "(unknown)" : name, pos, level.dimension().location());
    }

    /** The block of an unpacked write is about to stand: it waits no more. */
    private static void forget(ServerLevel level, Write w) {
        Map<BlockPos, BlockState> states = STATES.get(level);
        if (states == null) return;
        if (w.state != null) states.remove(w.pos, w.state);
        else states.remove(w.pos);
    }

    /**
     * Puts one packed write into a chunk's: a write to a waiting position replaces the one there, a metadata change of a waiting block becomes that
     * block's. {@code counted}: the chunk is in the queue, whose limits hold unless {@code always}. False when there was no room.
     */
    private static boolean merge(Waiting w, int x, int y, int z, int value, int source, boolean counted, boolean always) {
        int had = w.blocks.get(x, y, z);
        boolean inPlace = false;
        if (had == PackedChunkWrites.NONE) {
            if (counted && !always && (BYTES.get() >= MAX_BYTES || source != 0 && OWN.get(source) >= PER_SOURCE)) return false;
        } else if (had >= 0) {
            BlockState was = stateOf(had);
            if (value < 0) {
                value = withMetadata(had, -1 - value);
                inPlace = true;
            } else {
                inPlace = sameBlock(was, stateOf(value)); // its tile entity stays, so does its turn
                // 1.7.10 ran onBlockAdded for another metadata of the same block too, 1.12 only for another block
                if (inPlace && stateOf(value).getBlock() instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block) value |= SET_AGAIN;
            }
        }
        if (counted) {
            if (had != PackedChunkWrites.NONE) OWN.decrementAndGet(w.blocks.sourceOf(x, y, z));
            else BLOCKS.incrementAndGet();
            OWN.incrementAndGet(source);
        }
        w.blocks.put(x, y, z, value, source, inPlace);
        return true;
    }

    /**
     * Whether two states are the same block to legacy code: the members of one flattened legacy block (its metadata) are, so a metadata change keeps the
     * tile entity, as 1.7.10/1.12 {@code TileEntity.shouldRefresh} did.
     */
    private static boolean sameBlock(BlockState a, BlockState b) {
        if (a.is(b.getBlock())) return true;
        if (a.getBlock() instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter x
                && b.getBlock() instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter y) return x.baseBlock() == y.baseBlock();
        if (a.getBlock() instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block) return false;
        return a.getBlock().getClass() == b.getBlock().getClass(); // a vanilla block's colours and kinds were one block
    }

    /** A Beta generation callback already handled this write before it entered the deferred queue. */
    public static void interceptedBlock(ServerLevel level, BlockPos pos, BlockState state) {
        interceptedBlock(level, pos, state, false);
    }

    /** @param fromWalls whether the facing came from the walls known so far; it is judged again when the block is placed */
    public static void interceptedBlock(ServerLevel level, BlockPos pos, BlockState state, boolean fromWalls) {
        if(!reserveIntercepted()){dropped("Beta 1.7.3 generation",1);return;}
        BlockPos key=pos.immutable();
        // what the same population builds over takes the place of the earlier write
        if(org.kylebeep.legacyconnector.vb1_7_3.BetaDeferredGenData.of(level).replace(key,state,fromWalls)){
            COUNT.decrementAndGet();
            STATES.computeIfAbsent(level,l->new ConcurrentHashMap<>()).put(key,state);
            return;
        }
        long durable;
        try{durable=org.kylebeep.legacyconnector.vb1_7_3.BetaDeferredGenData.of(level).recordBlock(key,state,fromWalls);}
        catch(RuntimeException|Error error){COUNT.decrementAndGet();throw error;}
        STATES.computeIfAbsent(level,l->new ConcurrentHashMap<>()).put(key,state);
        add(level,new Write(key,state,-1,null,true,durable));
    }

    public static void restoreIntercepted(ServerLevel level,long durable,BlockPos pos,BlockState state,boolean attachment,net.minecraft.nbt.CompoundTag tile){
        if(!reserveIntercepted())throw new IllegalStateException("Saved Beta generation exceeds the deferred write admission limit; saved records were retained");
        try{
        if(attachment){
            STATES.computeIfAbsent(level,l->new ConcurrentHashMap<>()).putIfAbsent(pos,state);
            if(tile!=null){
                Object view=org.kylebeep.legacyconnector.vb1_7_3.WorldGenWritesB173.restoreTile(level,pos,tile);
                if(view!=null)TILES.computeIfAbsent(level,l->new ConcurrentHashMap<>()).put(pos,view);
            }
            add(level,new Write(pos,null,-1,nativeEntity->org.kylebeep.legacyconnector.vb1_7_3.WorldGenWritesB173.attachRestored(level,pos,nativeEntity),true,durable));
        }else{
            STATES.computeIfAbsent(level,l->new ConcurrentHashMap<>()).put(pos,state);
            add(level,new Write(pos,state,-1,null,true,durable));
        }
        }catch(RuntimeException|Error error){COUNT.decrementAndGet();throw error;}
    }

    /** Called after the original populator has finished filling its retained stand-ins. */
    public static void snapshotInterceptedTiles(ServerLevel level){
        var data=org.kylebeep.legacyconnector.vb1_7_3.BetaDeferredGenData.cached(level);var tiles=TILES.get(level);
        if(data==null)return;
        var current=data.populationPositions();
        var snapshots=new java.util.LinkedHashMap<BlockPos,net.minecraft.nbt.CompoundTag>();
        if(tiles!=null)for(var position:current){Object tile=tiles.get(position);
            if(data.contains(position)&&tile instanceof legacyconnector.vb1_7_3.net.minecraft.block.entity.BlockEntity original){
                var tag=new legacyconnector.vb1_7_3.net.minecraft.nbt.NbtCompound();original.writeNbt(tag);
                snapshots.put(position,org.kylebeep.legacyconnector.vb1_7_3.NbtB173.toModern(tag));
            }
        }
        var positions=data.completedPopulation(snapshots);
        if(!positions.isEmpty())later(level,()->{
            var byChunk=PENDING.get(level);if(byChunk==null)return;
            for(long key:new java.util.ArrayList<>(byChunk.keySet()))
                if(level.getChunkSource().getChunkNow(ChunkPos.getX(key),ChunkPos.getZ(key))!=null)apply(level,key);
        });
    }

    /** The stand-in tile entity of a deferred block, or null. */
    public static Object standIn(ServerLevel level, BlockPos pos) {
        Map<BlockPos, Object> m = TILES.get(level);
        return m == null ? null : m.get(pos);
    }

    /** The populator set a tile entity itself: it replaces the stand-in (when a block is waiting there). */
    public static boolean replaceStandIn(ServerLevel level, BlockPos pos, Object tile) {
        Map<BlockPos, Object> m = TILES.get(level);
        if (m == null || !m.containsKey(pos)) return false;
        m.put(pos.immutable(), tile);
        return true;
    }

    /** The block still waiting to be placed at the position (by the generator run of this thread, or in the queue), or null. */
    public static BlockState pendingState(ServerLevel level, BlockPos pos) {
        Map<BlockPos, BlockState> m = STATES.get(level);
        BlockState intercepted = m == null ? null : m.get(pos);
        if (intercepted != null) return intercepted;
        if (level.isOutsideBuildHeight(pos)) return null;
        long key = key(pos);
        Run run = RUN.get();
        if (run != null) {
            for (int i = run.layers.size() - 1; i >= 0; i--) {
                BlockState held = stateIn(run.layers.get(i).get(level, key), pos);
                if (held != null) return held;
            }
        }
        Map<Long, Waiting> byChunk = PENDING.get(level);
        return byChunk == null || byChunk.isEmpty() ? null : stateIn(byChunk.get(key), pos);
    }

    /**
     * The block of an earlier run that waits for a chunk the generator can write itself (a neighbour of the one it decorates, not decorated yet), or
     * null. The old game had it in the chunk already, so the generator must see it, and what it writes there replaces it ({@link #overwritten}).
     */
    public static BlockState waitingInReach(ServerLevel level, BlockPos pos) {
        Map<Long, Waiting> byChunk = PENDING.get(level);
        if (byChunk == null || byChunk.isEmpty()) return null;
        Waiting w = byChunk.get(key(pos));
        return w == null || level.isOutsideBuildHeight(pos) ? null : stateIn(w, pos);
    }

    /** Changes with every block that starts to wait in the queue (and with some that leave it). */
    public static int version() {
        return VERSION.get();
    }

    /** Whether anything waits in the queue for the chunk; without it {@link #waitingInReach} answers null for all its positions. */
    public static boolean waitsFor(ServerLevel level, int cx, int cz) {
        Map<Long, Waiting> byChunk = PENDING.get(level);
        return byChunk != null && !byChunk.isEmpty() && byChunk.containsKey(net.minecraft.world.level.ChunkPos.asLong(cx, cz));
    }

    /** A generator writes a block straight into a chunk: an older one that still waits for this position must not be placed over it later. */
    public static void overwritten(ServerLevel level, BlockPos pos) {
        drop(level, pos, true);
    }

    /** Takes out what waits for the position; {@code undone}: a generator run that is given up brings it back. */
    private static void drop(ServerLevel level, BlockPos pos, boolean undone) {
        Map<Long, Waiting> byChunk = PENDING.get(level);
        if (byChunk == null || byChunk.isEmpty()) return;
        long key = key(pos);
        if (!byChunk.containsKey(key)) return;
        boolean[] gone = {false};
        int[] was = {PackedChunkWrites.NONE, 0};
        var others = new java.util.ArrayList<Write>(0);
        byChunk.computeIfPresent(key, (k, w) -> {
            synchronized (w) {
                int source = w.blocks.sourceOf(pos.getX(), pos.getY(), pos.getZ());
                was[0] = w.blocks.get(pos.getX(), pos.getY(), pos.getZ());
                was[1] = source;
                if (w.blocks.remove(pos.getX(), pos.getY(), pos.getZ())) {
                    gone[0] = true;
                    BLOCKS.decrementAndGet();
                    OWN.decrementAndGet(source);
                }
                gone[0] |= w.others.removeIf(o -> o.spawn == null && o.tick == null && o.durable == 0 && !o.intercepted && o.pos.equals(pos) && others.add(o));
                if (gone[0]) charge(w, w.isEmpty());
                return w.isEmpty() ? null : w;
            }
        });
        if (!gone[0]) return;
        VERSION.incrementAndGet();
        Map<BlockPos, Object> tiles = TILES.get(level);
        Object tile = tiles == null ? null : tiles.remove(pos);
        Map<BlockPos, Consumer<BlockEntity>> attaches = ATTACHES.get(level);
        Consumer<BlockEntity> attach = attaches == null ? null : attaches.remove(pos);
        Run run = RUN.get();
        if (undone && run != null) run.top().cleared.add(new Cleared(level, pos.immutable(), was[0], was[1], others, tile, attach));
    }

    /**
     * A generator changes the metadata of a block of an earlier run that waits for a chunk it can write itself ({@link #waitingInReach}): the waiting
     * block takes it on, and keeps its tile entity. False when no block waits there.
     */
    public static boolean metaInReach(ServerLevel level, BlockPos pos, int meta) {
        if (waitingInReach(level, pos) == null) return false;
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        int source = source(org.kylebeep.legacyconnector.core.worldgen.InPlaceStructureGuard.currentSource());
        Run run = RUN.get();
        queue(level, key(pos), w -> {
            if (run != null) run.top().cleared.add(new Cleared(level, pos.immutable(), w.blocks.get(x, y, z), w.blocks.sourceOf(x, y, z), java.util.List.of(), null, null));
            return merge(w, x, y, z, -1 - meta, source, true, true);
        }, false);
        return true;
    }

    /** What a generator run replaced of the waiting writes of earlier ones: back in the queue when the run is undone. */
    private record Cleared(ServerLevel level, BlockPos pos, int value, int source, java.util.List<Write> others, Object tile, Consumer<BlockEntity> attach) {
        void restore() {
            long key = key(pos);
            if (value != PackedChunkWrites.NONE) putBack(level, key, pos.getX(), pos.getY(), pos.getZ(), value, source);
            if (!others.isEmpty()) queue(level, key, w -> w.others.addAll(others), false);
            if (tile != null) TILES.computeIfAbsent(level, l -> new ConcurrentHashMap<>()).put(pos, tile);
            if (attach != null) ATTACHES.computeIfAbsent(level, l -> new ConcurrentHashMap<>()).put(pos, attach);
        }
    }

    private static BlockState stateIn(Waiting w, BlockPos pos) {
        if (w == null) return null;
        int value;
        synchronized (w) {
            value = w.blocks.get(pos.getX(), pos.getY(), pos.getZ());
        }
        return value < 0 ? null : stateOf(value); // a metadata change alone names no block
    }

    /**
     * The stand-in tile entity of the deferred block at the position: made by {@code factory} (given the pending state) on first
     * request, and handed to {@code attach} when the block is placed, so what the populator stored in it (chest loot) is not lost.
     * Null when no block is waiting there or the factory made none.
     */
    public static Object tile(ServerLevel level, BlockPos pos, Function<BlockState, Object> factory, Consumer<BlockEntity> attach) {
        return tile(level,pos,factory,attach,false);
    }
    /** @param contents what the stand-in holds now, as a tag of the block entity the given block makes; null for nothing. Saved with the waiting blocks. */
    public static Object tile(ServerLevel level, BlockPos pos, Function<BlockState, Object> factory, Consumer<BlockEntity> attach,
            Function<BlockState, net.minecraft.nbt.CompoundTag> contents) {
        return tile(level, pos, factory, new Fill(attach, contents, null), false);
    }
    public static Object interceptedTile(ServerLevel level,BlockPos pos,Function<BlockState,Object> factory,Consumer<BlockEntity> attach){
        return tile(level,pos,factory,attach,true);
    }
    private static Object tile(ServerLevel level, BlockPos pos, Function<BlockState, Object> factory, Consumer<BlockEntity> attach,boolean intercepted) {
        BlockState state = pendingState(level, pos);
        if (state == null) return null;
        BlockPos key = pos.immutable();
        Map<BlockPos, Object> tiles = TILES.computeIfAbsent(level, l -> new ConcurrentHashMap<>());
        Object existing = tiles.get(key);
        if (existing != null) return existing;
        if(intercepted&&!reserveIntercepted())return null;
        boolean reserved=intercepted;
        try{
        Object made = factory.apply(state);
        if (made == null){if(reserved)COUNT.decrementAndGet();return null;}
        LOG.info("Stand-in tile entity {} made for the deferred block {} at {}", made.getClass().getName(), state.getBlock(), key);
        long durable=intercepted?org.kylebeep.legacyconnector.vb1_7_3.BetaDeferredGenData.of(level).record(key,state,true):0;
        Object raced = tiles.putIfAbsent(key, made);
        if (raced != null){if(reserved){org.kylebeep.legacyconnector.vb1_7_3.BetaDeferredGenData.of(level).accepted(durable);COUNT.decrementAndGet();}return raced;}
        if (!intercepted) ATTACHES.computeIfAbsent(level, l -> new ConcurrentHashMap<>()).put(key, attach);
        add(level, new Write(key, null, -1, attach,intercepted,durable));
        return made;
        }catch(RuntimeException|Error error){if(reserved)COUNT.decrementAndGet();throw error;}
    }

    /** {@link Write#meta} of a write that places nothing: the redstone block there is told to look at its power. */
    static final int REDSTONE_UPDATE = -2;

    /** {@link Write#meta} of a waiting tick ({@link Write#tick}): it places nothing. */
    private static final int SCHEDULED_TICK = -4;

    /**
     * A generator asks for a tick of a block or fluid in a chunk it cannot reach: it waits behind the block there. Put into the chunk itself it
     * would be lost when that chunk is finished already (the game hands generation a stand-in then, whose tick lists take nothing).
     */
    public static void tick(ServerLevel level, BlockPos pos, Object blockOrFluid, int delay, TickPriority priority) {
        if (level.isOutsideBuildHeight(pos)) return;
        add(level, new Write(pos.immutable(), null, SCHEDULED_TICK, null, false, 0, new Tick(blockOrFluid, delay, priority)));
    }

    /** Whether an entity spawned here must wait: the region may not write its chunk, which may be finished and then drops it. */
    public static boolean beyond(net.minecraft.world.level.LevelAccessor target, net.minecraft.world.entity.Entity entity) {
        return target instanceof net.minecraft.server.level.WorldGenRegion region && !org.kylebeep.legacyconnector.core.worldgen.RegionChunks.preview(region)
                && !org.kylebeep.legacyconnector.core.worldgen.RegionChunks.writable(region, entity.getBlockX() >> 4, entity.getBlockZ() >> 4);
    }

    /** Takes over an entity {@link #beyond} the region; answers as the region's {@code addFreshEntity}. */
    public static boolean entity(net.minecraft.server.level.WorldGenRegion region, net.minecraft.world.entity.Entity entity) {
        if (entity instanceof net.minecraft.world.entity.Mob mob && mob.isSpawnCancelled()) return false;
        if (org.kylebeep.legacyconnector.core.worldgen.RegionChunks.oldLand(region, entity.blockPosition())) return true; // goes with its blocks
        Run run = RUN.get();
        if (run != null) run.top().spawns.add(new Spawning(region.getLevel(), entity));
        else snapshot(region.getLevel(), entity, new java.util.HashSet<>());
        return true;
    }

    private record Spawning(ServerLevel level, net.minecraft.world.entity.Entity entity) {}

    private static final java.util.Set<Class<?>> ENTITY_LOST = ConcurrentHashMap.newKeySet();

    /** @param riders gets the ids of those that are kept with it, as its riders */
    private static void snapshot(ServerLevel level, net.minecraft.world.entity.Entity entity, java.util.Set<java.util.UUID> riders) {
        try {
            if (entity.isRemoved() || entity.isPassenger()) return; // a rider is saved inside its vehicle
            if (entity.getSelfAndPassengers().anyMatch(e -> !e.getType().canSerialize())) {
                // it or a rider is of a class its mod never registered, which is never saved: nothing of that one could wait. The level takes them as they
                // are, wherever their chunk is
                level.getServer().execute(() -> {
                    if (entity.isRemoved() || level.getEntity(entity.getUUID()) != null) return;
                    entity.getSelfAndPassengers().forEach(e -> {
                        var legacy = org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.existing(e);
                        if (legacy != null) legacy.mcc$leavesRegion();
                    });
                    level.addFreshEntityWithPassengers(entity);
                });
                entity.getIndirectPassengers().forEach(e -> riders.add(e.getUUID()));
                return;
            }
            var tag = new net.minecraft.nbt.CompoundTag();
            if (entity.save(tag) && entity(level, tag)) ridersOf(tag, riders);
            else if (ENTITY_LOST.add(told(entity))) LOG.warn("A generated entity past its chunks could not be kept (told once for its class): {}", entity);
        } catch (RuntimeException e) {
            if (ENTITY_LOST.add(told(entity))) LOG.warn("A generated entity past its chunks could not be saved (told once for its class): {}", entity.getClass().getName(), e);
        }
    }

    /** The mod's own class: its entities share the layer's hosts. */
    private static Class<?> told(net.minecraft.world.entity.Entity entity) {
        Object own = switch (entity) {
            case org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHost host -> host.mcc$legacy();
            case org.kylebeep.legacyconnector.v1_12_2.entity.Host1122 host -> host.mcc$legacy();
            default -> null;
        };
        return own == null ? entity.getClass() : own.getClass();
    }

    static boolean entity(ServerLevel level, net.minecraft.nbt.CompoundTag tag) {
        var at = tag.getList("Pos", 6);
        if (at.size() != 3) return false;
        int bytes = tag.sizeInBytes();
        if (bytes > MAX_ENTITY_BYTES || BYTES.get() + bytes > MAX_BYTES) return false;
        add(level, new Write(BlockPos.containing(at.getDouble(0), at.getDouble(1), at.getDouble(2)), null, SPAWNED_ENTITY, null, false, 0, null, new Spawn(tag, bytes)));
        return true;
    }

    /** Whether an entity waits for the position (tests). */
    public static boolean entityWaits(ServerLevel level, BlockPos pos) {
        Run run = RUN.get();
        var all = new java.util.ArrayList<Waiting>();
        if (run != null) for (Layer layer : run.layers) {
            for (Spawning s : layer.spawns) if (s.level() == level && s.entity().blockPosition().equals(pos)) return true;
            all.add(layer.get(level, key(pos)));
        }
        Map<Long, Waiting> byChunk = PENDING.get(level);
        if (byChunk != null) all.add(byChunk.get(key(pos)));
        for (Waiting w : all) {
            if (w == null) continue;
            synchronized (w) {
                for (Write o : w.others) if (o.spawn != null && o.pos.equals(pos)) return true;
            }
        }
        return false;
    }

    static net.minecraft.nbt.ListTag entityList(ServerLevel level) {
        var out = new net.minecraft.nbt.ListTag();
        Map<Long, Waiting> byChunk = PENDING.get(level);
        if (byChunk != null) byChunk.forEach((key, w) -> {
            synchronized (w) {
                for (Write o : w.others) if (o.spawn != null) out.add(o.spawn.tag().copy());
            }
        });
        return out;
    }

    static int restoreEntities(ServerLevel level, net.minecraft.nbt.ListTag list) {
        int n = 0;
        for (int i = 0; i < list.size(); i++) if (entity(level, list.getCompound(i))) n++;
        return n;
    }

    /** A mod asks its world for a tick: in a generation step one for a chunk the step may not write waits for that chunk, as a block there does. */
    public static void schedule(net.minecraft.world.level.LevelAccessor target, BlockPos pos, net.minecraft.world.level.block.Block block, int delay, TickPriority priority) {
        if (target instanceof net.minecraft.server.level.WorldGenRegion region && !org.kylebeep.legacyconnector.core.worldgen.RegionChunks.preview(region)
                && !org.kylebeep.legacyconnector.core.worldgen.RegionChunks.writable(region, pos.getX() >> 4, pos.getZ() >> 4)) {
            if (!org.kylebeep.legacyconnector.core.worldgen.RegionChunks.oldLand(region, pos)) tick(region.getLevel(), pos, block, delay, priority);
            return;
        }
        if (priority == TickPriority.NORMAL) target.scheduleTick(pos, block, delay);
        else target.scheduleTick(pos, block, delay, priority);
    }

    /** Whether a tick waits for the position (tests). */
    public static boolean tickWaits(ServerLevel level, BlockPos pos) {
        var all = new java.util.ArrayList<Waiting>();
        Run run = RUN.get();
        if (run != null) for (Layer layer : run.layers) all.add(layer.get(level, key(pos)));
        Map<Long, Waiting> byChunk = PENDING.get(level);
        if (byChunk != null) all.add(byChunk.get(key(pos)));
        for (Waiting w : all) {
            if (w == null) continue;
            synchronized (w) {
                for (Write o : w.others) if (o.tick != null && o.pos.equals(pos)) return true;
            }
        }
        return false;
    }

    private static net.minecraft.nbt.ListTag tickList(ServerLevel level) {
        var out = new net.minecraft.nbt.ListTag();
        Map<Long, Waiting> byChunk = PENDING.get(level);
        if (byChunk != null) byChunk.forEach((key, w) -> {
            synchronized (w) {
                for (Write o : w.others) if (o.tick != null) out.add(o.tick.save(o.pos));
            }
        });
        return out;
    }

    private static int restoreTicks(ServerLevel level, net.minecraft.nbt.ListTag ticks) {
        int n = 0;
        for (int i = 0; i < ticks.size(); i++) {
            var tag = ticks.getCompound(i);
            Tick tick = Tick.load(tag);
            if (tick == null) continue;
            tick(level, BlockPos.of(tag.getLong("pos")), tick.type, tick.delay, tick.priority);
            n++;
        }
        return n;
    }

    /**
     * 1.7.10's pistons, redstone torches, wire, repeaters and lamps worked out their state as generation placed them ({@code onBlockAdded});
     * a generation region runs nothing, so a structure's piston door stood open until something changed beside it (Advanced Lightsabers'
     * Sith tomb). They get a neighbour update once their chunk is loaded.
     */
    public static void updateRedstoneWhenLoaded(ServerLevel level, BlockPos pos, BlockState state) {
        var block = state.getBlock();
        if (block instanceof net.minecraft.world.level.block.piston.PistonBaseBlock || block instanceof net.minecraft.world.level.block.RedstoneTorchBlock
                || block instanceof net.minecraft.world.level.block.RedStoneWireBlock || block instanceof net.minecraft.world.level.block.DiodeBlock
                || block instanceof net.minecraft.world.level.block.RedstoneLampBlock) {
            add(level, new Write(pos.immutable(), null, REDSTONE_UPDATE));
        }
    }

    /** The block at {@code pos} gets the neighbour update of {@code source} beside it when its chunk is loaded ({@link org.kylebeep.legacyconnector.core.NeighbourUpdates}); asked for again, once, with the last source. */
    public static void updateWhenLoaded(ServerLevel level, BlockPos pos, BlockState source) {
        long at = pos.asLong();
        queue(level, key(pos), w -> {
            w.tell(at, source);
            return true;
        });
    }

    public static void meta(ServerLevel level, BlockPos pos, int meta) {
        if (level.isOutsideBuildHeight(pos) || overIntercepted(level, pos, null, meta)) return;
        // a generator that reads the block back sees the new metadata: a waiting block takes it on
        BlockState waiting = pendingState(level, pos);
        if (waiting != null) block(level, pos, BlockBridge.withMeta(waiting, meta));
        else plain(level, pos, -1 - meta);
    }

    /**
     * The writes of one generator run on this thread, not yet queued. A generator fills what it placed after placing it (Roguelike Dungeons
     * puts the loot into all its chests when the whole dungeon stands); queued at once, the server thread or the worker decorating that
     * chunk placed the block and copied the still empty stand-in tile entity while the generator was running (#124).
     */
    private static final class Run {
        /** One per nested {@link #beginRun}: what an undone call wrote is its own layer and goes without touching the rest. */
        final java.util.ArrayList<Layer> layers = new java.util.ArrayList<>();
        /** Entities the run added to a generation region: the region's proto chunk saved them at once, before the generator was done with them. */
        final java.util.List<Object[]> entities = new java.util.ArrayList<>();
        /** The generator that wrote first, the packed blocks held (over all layers) and those that found no room. */
        String name;
        /** Whether the stack was asked for a name already. */
        boolean asked;
        int blocks;
        int dropped;

        Layer top() {
            return layers.get(layers.size() - 1);
        }
    }

    private static final class Layer {
        final Map<ServerLevel, Map<Long, Waiting>> chunks = new java.util.LinkedHashMap<>();
        final java.util.ArrayList<Cleared> cleared = new java.util.ArrayList<>(0);
        final java.util.ArrayList<Spawning> spawns = new java.util.ArrayList<>(0);

        Waiting get(ServerLevel level, long key) {
            Map<Long, Waiting> byChunk = chunks.get(level);
            return byChunk == null ? null : byChunk.get(key);
        }

        Waiting at(ServerLevel level, long key) {
            return chunks.computeIfAbsent(level, l -> new java.util.LinkedHashMap<>()).computeIfAbsent(key, k -> new Waiting());
        }
    }

    private static final ThreadLocal<Run> RUN = new ThreadLocal<>();

    /** Starts (or nests into) a generator run; the result is the mark {@link #discardSince} takes. */
    public static int beginRun() {
        Run run = RUN.get();
        if (run == null) RUN.set(run = new Run());
        run.layers.add(new Layer());
        return run.layers.size() - 1;
    }

    /** Ends a run started by {@link #beginRun}; when it is the outermost one its writes are queued. */
    public static void endRun() {
        Run run = RUN.get();
        if (run == null) return;
        Layer done = run.layers.remove(run.layers.size() - 1);
        if (!run.layers.isEmpty()) {
            Layer outer = run.top();
            outer.cleared.addAll(done.cleared);
            outer.spawns.addAll(done.spawns);
            done.chunks.forEach((level, byChunk) -> byChunk.forEach((key, w) -> {
                Waiting into = outer.get(level, key);
                if (into == null) {
                    outer.chunks.computeIfAbsent(level, l -> new java.util.LinkedHashMap<>()).put(key, w);
                    return;
                }
                run.blocks -= w.blocks.size() + into.blocks.size();
                mergeAll(into, w, key, false);
                run.blocks += into.blocks.size();
            }));
            return;
        }
        RUN.remove();
        done.chunks.forEach((level, byChunk) -> byChunk.forEach((key, w) -> {
            if (w.isEmpty()) return;
            if (w.blocks.size() > 0 && loggedSources.add(run.name == null ? "?" : run.name)) logFirst(level, run.name, new ChunkPos(key).getWorldPosition());
            queue(level, key, into -> {
                run.dropped += mergeAll(into, w, key, true);
                return true;
            });
        }));
        var riders = new java.util.HashSet<java.util.UUID>();
        done.spawns.forEach(s -> snapshot(s.level(), s.entity(), riders)); // as they are now that the generator is done with them
        dropped(run.name, run.dropped);
        resaveEntities(run, riders);
    }

    /** Runs a generation step whose writes past its region are read back by it as usual, and go when it ends (a preview, {@code RegionChunks.preview}). */
    public static void dropped(Runnable step) {
        int mark = beginRun();
        try {
            step.run();
        } finally {
            discardSince(mark);
            endRun();
        }
    }

    /** Adds a chunk's writes to those of another holder of the same chunk; the number that found no room. */
    private static int mergeAll(Waiting into, Waiting from, long key, boolean counted) {
        int[] lost = {0};
        from.blocks.forEach((x, y, z, value, source) -> {
            if (!merge(into, x, y, z, value, source, counted, false)) lost[0]++;
        });
        into.others.addAll(from.others);
        from.eachTelling(into::tell);
        return lost[0];
    }

    /**
     * Remembers an entity a generator added through its region (1.7.10: {@code spawnEntityInWorld} during populate, 1.12.2: {@code spawnEntity}); a proto
     * chunk saves an entity the moment it is added, so what the generator does with it afterwards (a guard mode, a name, the mob it is seated on) would be
     * lost. Outside a run it does nothing.
     */
    public static void entityAdded(net.minecraft.world.level.WorldGenLevel region, net.minecraft.world.entity.Entity entity) {
        Run run = RUN.get();
        if (run != null && run.entities.size() < 4096) run.entities.add(new Object[] {region, entity, entity.blockPosition()});
    }

    /**
     * Saves the entities of the finished run again into their proto chunks (replacing the tag saved at the spawn). One that rides another is saved with
     * that one, so its own tag goes. Never throws.
     *
     * @param riders those saved with an entity that waits for its chunk
     */
    private static void resaveEntities(Run run, java.util.Set<java.util.UUID> riders) {
        for (Object[] r : run.entities) {
            var e = (net.minecraft.world.entity.Entity) r[1];
            if (e.isRemoved() || e.isPassenger()) continue;
            onSaved(r, (list, i) -> {
                var fresh = new net.minecraft.nbt.CompoundTag();
                if (!e.save(fresh)) return;
                list.set(i, fresh);
                ridersOf(fresh, riders);
            });
        }
        for (Object[] r : run.entities) {
            var e = (net.minecraft.world.entity.Entity) r[1];
            if (e.isPassenger() && riders.contains(e.getUUID())) onSaved(r, (list, i) -> list.remove((int) i));
        }
    }

    /** Finds what the chunk an entity was spawned into saved of it (it may have moved since); nothing when that chunk is gone or it cannot be saved. */
    private static void onSaved(Object[] spawned, java.util.function.BiConsumer<java.util.List<net.minecraft.nbt.CompoundTag>, Integer> then) {
        try {
            if (!(((net.minecraft.world.level.WorldGenLevel) spawned[0]).getChunk((BlockPos) spawned[2]) instanceof net.minecraft.world.level.chunk.ProtoChunk proto)) return;
            var list = proto.getEntities();
            java.util.UUID id = ((net.minecraft.world.entity.Entity) spawned[1]).getUUID();
            for (int i = 0; i < list.size(); i++) {
                var tag = list.get(i);
                if (!tag.hasUUID("UUID") || !tag.getUUID("UUID").equals(id)) continue;
                then.accept(list, i);
                return;
            }
        } catch (RuntimeException ex) {
            // the chunk is gone or the entity cannot be saved: keep what the spawn saved
        }
    }

    /** The ids of the riders saved in an entity's tag, and of theirs. */
    private static void ridersOf(net.minecraft.nbt.CompoundTag tag, java.util.Set<java.util.UUID> into) {
        var list = tag.getList("Passengers", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            var rider = list.getCompound(i);
            if (rider.hasUUID("UUID")) into.add(rider.getUUID("UUID"));
            ridersOf(rider, into);
        }
    }

    /** Drops the writes the current run made since the mark (a generator call that is undone). */
    public static void discardSince(int mark) {
        Run run = RUN.get();
        if (run == null) return;
        for (int i = Math.max(mark, 0); i < run.layers.size(); i++) {
            Layer layer = run.layers.get(i);
            layer.chunks.forEach((level, byChunk) -> byChunk.values().forEach(w -> {
                run.blocks -= w.blocks.size();
                for (Write other : w.others) {
                    if (other.attach == null) continue;
                    Map<BlockPos, Object> tiles = TILES.get(level);
                    if (tiles != null) tiles.remove(other.pos);
                }
            }));
            layer.chunks.clear();
            layer.spawns.clear();
        }
        for (int i = run.layers.size() - 1; i >= Math.max(mark, 0); i--) {
            var cleared = run.layers.get(i).cleared;
            for (int k = cleared.size() - 1; k >= 0; k--) cleared.get(k).restore();
            cleared.clear();
        }
    }

    private static long key(BlockPos pos) {
        return ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4);
    }

    /** Runs on a later server tick: from the thread itself execute() would run it at once, inside the chunk's own load. */
    private static void later(ServerLevel level, Runnable task) {
        var server = level.getServer();
        server.tell(new net.minecraft.server.TickTask(server.getTickCount(), task));
    }

    /** The key of an unloaded chunk within {@code reach} blocks of this place (diagonals included), else Long.MIN_VALUE. */
    private static long missingNeighbour(ServerLevel level, BlockPos pos, int reach) {
        int cx = pos.getX() >> 4, cz = pos.getZ() >> 4;
        int dx0 = (pos.getX() - reach >> 4) - cx, dx1 = (pos.getX() + reach >> 4) - cx, dz0 = (pos.getZ() - reach >> 4) - cz, dz1 = (pos.getZ() + reach >> 4) - cz;
        for (int dx = dx0; dx <= dx1; dx++) {
            for (int dz = dz0; dz <= dz1; dz++) {
                if ((dx | dz) != 0 && level.getChunkSource().getChunkNow(cx + dx, cz + dz) == null) return ChunkPos.asLong(cx + dx, cz + dz);
            }
        }
        return Long.MIN_VALUE;
    }

    private static void add(ServerLevel level, Write write) {
        Run run = RUN.get();
        if (run != null && write.durable == 0) {
            run.top().at(level, key(write.pos)).others.add(write);
            return;
        }
        queue(level, write, key(write.pos));
    }

    private static void queue(ServerLevel level, Write write, long key) {
        queue(level, key, w -> w.others.add(write));
    }

    /** Changes what waits for a chunk; {@code change} answers whether it could. */
    private static boolean queue(ServerLevel level, long key, java.util.function.Predicate<Waiting> change) {
        return queue(level, key, change, true);
    }

    /**
     * @param look whether to look at once if the chunk is loaded already. Not for writes that were just looked at and wait for a chunk beside theirs
     * ({@link #waitsForNeighbour}): their own chunk is loaded, so the next look put them back and asked for another one, without end. The server
     * thread runs its tasks before the levels' chunk tasks, so no chunk was finished any more, the one they waited for included.
     */
    private static boolean queue(ServerLevel level, long key, java.util.function.Predicate<Waiting> change, boolean look) {
        listen();
        boolean[] is = {false, false};
        PENDING.computeIfAbsent(level, l -> new ConcurrentHashMap<>()).compute(key, (k, w) -> {
            is[0] = w == null;
            if (w == null) w = new Waiting();
            synchronized (w) {
                int before = w.size();
                is[1] = change.test(w);
                QUEUED_TOTAL.addAndGet(w.size() - before);
                if (is[0]) w.lookedAt = !look;
                else if (look && w.lookedAt) {
                    w.lookedAt = false;
                    is[0] = true;
                }
                if (w.isEmpty()) {
                    is[0] = false;
                    return null;
                }
                charge(w, false);
            }
            return w;
        });
        VERSION.incrementAndGet();
        // the chunk may be loaded already (generated earlier): place the blocks on the server thread, once the populator is done
        if (is[0] && look) {
            later(level, () -> {
                if (level.getChunkSource().getChunkNow(ChunkPos.getX(key), ChunkPos.getZ(key)) != null) apply(level, key);
            });
        }
        return is[1];
    }

    /** A durable permit stays reserved while a write is queued, processing, or waiting for another chunk. */
    private static boolean reserveIntercepted(){
        for(;;){int count=COUNT.get();if(count>=MAX_INTERCEPTED)return false;
            if(COUNT.compareAndSet(count,count+1))return true;}
    }


    // ---- persistence: writes still waiting for their chunk survive a restart ----

    private static final AtomicInteger VERSION = new AtomicInteger();
    private static final Map<ServerLevel, Integer> SAVED = new ConcurrentHashMap<>();
    private static final java.util.Set<ServerLevel> RESTORED = ConcurrentHashMap.newKeySet();
    /** Levels whose file could neither be read nor copied: it stays as it is. */
    private static final java.util.Set<ServerLevel> LEFT = ConcurrentHashMap.newKeySet();
    private static volatile boolean installed;

    /**
     * Keeps the pending writes of each level in a file of its own ({@code data/legacyconnector_deferred.nbt} in the dimension's folder):
     * saved with the level, restored when it loads. Without it a tree or a building that reached into a chunk nobody had generated yet was
     * cut off for good once the server restarted before that chunk came. Kept are the blocks, metadata changes, redstone updates and
     * what a generator filled into a waiting block entity (chest loot). Beta interception writes keep their own store.
     */
    public static synchronized void install() {
        if (installed) return;
        installed = true;
        var bus = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
        bus.addListener((net.neoforged.neoforge.event.level.LevelEvent.Load e) -> {
            if (e.getLevel() instanceof ServerLevel level) restore(level);
        });
        bus.addListener((net.neoforged.neoforge.event.level.LevelEvent.Save e) -> {
            if (e.getLevel() instanceof ServerLevel level) save(level);
        });
        bus.addListener((net.neoforged.neoforge.event.level.LevelEvent.Unload e) -> {
            if (e.getLevel() instanceof ServerLevel level) unloaded(level);
        });
    }

    /** The game saves all levels before it unloads the first: nothing here is needed any more, and the level must not be kept in memory. */
    static void unloaded(ServerLevel level) {
        SAVED.remove(level);
        RESTORED.remove(level);
        LEFT.remove(level);
    }

    private static java.nio.file.Path file(ServerLevel level) {
        var root = level.getServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT);
        return net.minecraft.world.level.dimension.DimensionType.getStorageFolder(level.dimension(), root).resolve("data").resolve("legacyconnector_deferred.nbt");
    }

    static void save(ServerLevel level) {
        try {
            Map<Long, Waiting> byChunk = PENDING.get(level);
            Integer last = SAVED.get(level);
            int version = VERSION.get();
            if (last != null && last == version || LEFT.contains(level)) return;
            var f = file(level);
            var palette = new java.util.LinkedHashMap<BlockState, Integer>();
            var data = new it.unimi.dsi.fastutil.ints.IntArrayList();
            var again = new it.unimi.dsi.fastutil.ints.IntArrayList(); // the writes with SET_AGAIN, by number
            var rock = new it.unimi.dsi.fastutil.ints.IntArrayList(); // those with INTO_ROCK
            var told = new it.unimi.dsi.fastutil.ints.IntArrayList();
            if (byChunk != null) {
                byChunk.forEach((key, w) -> {
                    int baseX = ChunkPos.getX(key) << 4, baseZ = ChunkPos.getZ(key) << 4;
                    synchronized (w) {
                        w.blocks.forEach((x, y, z, value, source) -> {
                            if (value >= 0 && (value & SET_AGAIN) != 0) again.add(data.size() / 4);
                            if (value >= 0 && (value & INTO_ROCK) != 0) rock.add(data.size() / 4);
                            data.add(baseX + x);
                            data.add(y);
                            data.add(baseZ + z);
                            data.add(value < 0 ? value : (int) palette.computeIfAbsent(stateOf(value), k -> palette.size()));
                        });
                        for (Write o : w.others) {
                            if (o.attach != null || o.durable != 0 || o.intercepted || o.meta == REDSTONE_UPDATE || (o.state == null && o.meta < 0)) continue;
                            data.add(o.pos.getX());
                            data.add(o.pos.getY());
                            data.add(o.pos.getZ());
                            data.add(o.state != null ? (int) palette.computeIfAbsent(o.state, k -> palette.size()) : -1 - o.meta);
                        }
                        if (w.told != null) saveTold(w.told, palette, told);
                    }
                });
            }
            blocksOfTiles(level).forEach((pos, state) -> { // behind the plain ones
                data.add(pos.getX());
                data.add(pos.getY());
                data.add(pos.getZ());
                data.add((int) palette.computeIfAbsent(state, k -> palette.size()));
            });
            var tiles = tileContents(level);
            var redstone = redstoneUpdates(level);
            var ticks = tickList(level);
            var entities = entityList(level);
            if (data.isEmpty() && told.isEmpty() && tiles.isEmpty() && redstone.length == 0 && ticks.isEmpty() && entities.isEmpty()) {
                // a level nothing was restored or saved for (one that is unloaded already) knows nothing about the file: it stays
                if (last != null || RESTORED.contains(level)) java.nio.file.Files.deleteIfExists(f);
                SAVED.put(level, version);
                return;
            }
            var tag = new net.minecraft.nbt.CompoundTag();
            var list = new net.minecraft.nbt.ListTag();
            for (BlockState st : palette.keySet()) list.add(net.minecraft.nbt.NbtUtils.writeBlockState(st));
            tag.put("palette", list);
            tag.putIntArray("writes", data.toIntArray());
            if (!again.isEmpty()) tag.putIntArray("again", again.toIntArray());
            if (!rock.isEmpty()) tag.putIntArray("rock", rock.toIntArray());
            if (!tiles.isEmpty()) tag.put("tiles", tiles);
            if (redstone.length > 0) tag.putLongArray("redstone", redstone);
            if (!ticks.isEmpty()) tag.put("ticks", ticks);
            if (!entities.isEmpty()) tag.put("entities", entities);
            if (!told.isEmpty()) tag.putIntArray("told", told.toIntArray());
            java.nio.file.Files.createDirectories(f.getParent());
            var part = f.resolveSibling(f.getFileName() + ".part"); // a stop while it is written leaves the old file whole
            net.minecraft.nbt.NbtIo.writeCompressed(tag, part);
            java.nio.file.Files.move(part, f, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            SAVED.put(level, version);
        } catch (java.io.IOException | RuntimeException e) {
            LOG.warn("Could not save the pending generation writes of {}", level.dimension().location(), e);
        }
    }

    private static void restore(ServerLevel level) {
        try {
            var f = file(level);
            if (!java.nio.file.Files.exists(f)) return;
            var tag = net.minecraft.nbt.NbtIo.readCompressed(f, net.minecraft.nbt.NbtAccounter.unlimitedHeap());
            var lookup = level.holderLookup(net.minecraft.core.registries.Registries.BLOCK);
            var list = tag.getList("palette", 10);
            BlockState[] palette = new BlockState[list.size()];
            for (int i = 0; i < palette.length; i++) palette[i] = net.minecraft.nbt.NbtUtils.readBlockState(lookup, list.getCompound(i));
            int[] flat = tag.getIntArray("writes");
            var again = new it.unimi.dsi.fastutil.ints.IntOpenHashSet(tag.getIntArray("again"));
            var rock = new it.unimi.dsi.fastutil.ints.IntOpenHashSet(tag.getIntArray("rock"));
            RESTORED.add(level);
            int source = source("restored");
            int n = 0;
            for (int i = 0; i + 3 < flat.length; i += 4) {
                var pos = new BlockPos(flat[i], flat[i + 1], flat[i + 2]);
                int v = flat[i + 3];
                if (v >= palette.length || level.isOutsideBuildHeight(pos)) continue;
                int value = v >= 0 ? net.minecraft.world.level.block.Block.getId(palette[v]) | (again.contains(i / 4) ? SET_AGAIN : 0) | (rock.contains(i / 4) ? INTO_ROCK : 0) : v;
                // they had room when they were saved
                queue(level, key(pos), w -> merge(w, pos.getX(), pos.getY(), pos.getZ(), value, source, true, true));
                n++;
            }
            n += restoreTiles(level, tag.getList("tiles", 10), level.registryAccess());
            for (long at : tag.getLongArray("redstone")) {
                add(level, new Write(BlockPos.of(at), null, REDSTONE_UPDATE));
                n++;
            }
            n += restoreTicks(level, tag.getList("ticks", 10));
            n += restoreEntities(level, tag.getList("entities", 10));
            n += eachTold(tag.getIntArray("told"), palette, (pos, from) -> updateWhenLoaded(level, pos, from));
            SAVED.put(level, VERSION.get());
            LOG.info("Restored {} pending legacy generation writes of {}", n, level.dimension().location());
        } catch (java.io.IOException | RuntimeException e) {
            LOG.warn("Could not restore the pending generation writes of {}", level.dimension().location(), e);
            if (!org.kylebeep.legacyconnector.core.SavedDataFiles.keepCopy(file(level))) LEFT.add(level);
        }
    }

    /** The updates of a chunk's blocks for the save: x, y, z and the source block's number in the palette. */
    static void saveTold(java.util.Map<Telling, BlockState> from, Map<BlockState, Integer> palette, it.unimi.dsi.fastutil.ints.IntArrayList into) {
        from.forEach((t, source) -> {
            into.add(BlockPos.getX(t.pos));
            into.add(BlockPos.getY(t.pos));
            into.add(BlockPos.getZ(t.pos));
            into.add((int) palette.computeIfAbsent(source, k -> palette.size()));
        });
    }

    /** Reads {@link #saveTold} back; returns how many. */
    static int eachTold(int[] saved, BlockState[] palette, java.util.function.BiConsumer<BlockPos, BlockState> to) {
        int n = 0;
        for (int i = 0; i + 3 < saved.length; i += 4) {
            if (saved[i + 3] < 0 || saved[i + 3] >= palette.length) continue;
            to.accept(new BlockPos(saved[i], saved[i + 1], saved[i + 2]), palette[saved[i + 3]]);
            n++;
        }
        return n;
    }

    /**
     * The block at {@code pos} becomes the one its waiting tile names, where it is placed: the block entity of a chunk that is still made knows no level,
     * and the level itself does not have that chunk yet. Its block entity, null for a block without one (a pot, a note block).
     */
    private static BlockEntity told(ServerLevel level, net.minecraft.world.level.LevelAccessor to, BlockPos pos) {
        return standIn(level, pos) instanceof org.kylebeep.legacyconnector.core.flatten.ToldByTile.OfBlock says
                ? org.kylebeep.legacyconnector.core.flatten.ToldByTile.place(to, pos, says) : to.getBlockEntity(pos);
    }

    /** The waiting blocks that are another one by what their tile says (a head's kind, a bed's colour, a pot's plant, a note), as they will be placed. */
    static Map<BlockPos, BlockState> blocksOfTiles(ServerLevel level) {
        var out = new java.util.LinkedHashMap<BlockPos, BlockState>();
        Map<BlockPos, Object> tiles = TILES.get(level);
        Map<Long, Waiting> byChunk = PENDING.get(level);
        if (tiles == null || byChunk == null) return out;
        tiles.forEach((pos, tile) -> {
            BlockState now = tile instanceof org.kylebeep.legacyconnector.core.flatten.ToldByTile.OfBlock ? stateIn(byChunk.get(key(pos)), pos) : null;
            if (now == null) return;
            try {
                BlockState then = ((org.kylebeep.legacyconnector.core.flatten.ToldByTile.OfBlock) tile).mcc$told(now);
                if (then != now) out.put(pos, then);
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("Which block the waiting tile entity {} at {} names is not saved", tile.getClass().getName(), pos, e);
            }
        });
        return out;
    }

    /** What the waiting block entities hold, for the save: position and tag. One that cannot be written is left out. */
    static net.minecraft.nbt.ListTag tileContents(ServerLevel level) {
        var out = new net.minecraft.nbt.ListTag();
        Map<BlockPos, Consumer<BlockEntity>> attaches = ATTACHES.get(level);
        Map<Long, Waiting> byChunk = PENDING.get(level);
        if (attaches == null || byChunk == null) return out;
        attaches.forEach((pos, attach) -> {
            Waiting w = attach instanceof Fill ? byChunk.get(key(pos)) : null;
            // a generator run that has not ended holds its writes itself: its blocks are not saved either
            BlockState state = stateIn(w, pos);
            if (state == null) return;
            var contents = org.kylebeep.legacyconnector.core.NbtSaveGuard.attempt(() -> ((Fill) attach).contents.apply(state), attach,
                    net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()), pos.toShortString());
            if (contents == null || contents.isEmpty()) return;
            var entry = new net.minecraft.nbt.CompoundTag();
            entry.putLong("pos", pos.asLong());
            entry.put("contents", contents.copy());
            Carried carried = ((Fill) attach).carried;
            if (carried != null) {
                entry.putBoolean("swap", true);
                if (carried.handedOver) entry.putBoolean("handedOver", true);
                if (carried.from != null) entry.put("from", net.minecraft.nbt.NbtUtils.writeBlockState(carried.from));
            }
            out.add(entry);
        });
        return out;
    }

    /** Puts saved contents back in the queue behind their blocks; returns how many. */
    static int restoreTiles(ServerLevel level, net.minecraft.nbt.ListTag tiles, net.minecraft.core.HolderLookup.Provider registries) {
        for (int i = 0; i < tiles.size(); i++) {
            var pos = BlockPos.of(tiles.getCompound(i).getLong("pos"));
            var entry = tiles.getCompound(i);
            var contents = entry.getCompound("contents");
            BlockState from = entry.contains("from") ? net.minecraft.nbt.NbtUtils.readBlockState(net.minecraft.core.registries.BuiltInRegistries.BLOCK.asLookup(), entry.getCompound("from")) : null;
            fill(level, pos, contents, registries, entry.getBoolean("swap") ? new Carried(from, contents, entry.getBoolean("handedOver")) : null);
        }
        return tiles.size();
    }

    private static long[] redstoneUpdates(ServerLevel level) {
        var out = new it.unimi.dsi.fastutil.longs.LongArrayList();
        Map<Long, Waiting> byChunk = PENDING.get(level);
        if (byChunk != null) byChunk.forEach((key, w) -> {
            synchronized (w) {
                for (Write o : w.others) if (o.meta == REDSTONE_UPDATE && o.durable == 0) out.add(o.pos.asLong());
            }
        });
        return out.toLongArray();
    }

    /** Whether a chunk with these ticket levels can be used as a loaded chunk from now on (it is one if it was finished before). */
    static boolean comesIntoReach(int oldTicketLevel, int newTicketLevel) {
        var full = net.minecraft.server.level.FullChunkStatus.FULL;
        return net.minecraft.server.level.ChunkLevel.fullStatus(newTicketLevel).isOrAfter(full) && !net.minecraft.server.level.ChunkLevel.fullStatus(oldTicketLevel).isOrAfter(full);
    }

    /** A chunk is loaded, or may be: on a later tick places what waits for it, and what waits beside it for its sake. If it is not there then, it arrives again. */
    private static void arrived(ServerLevel level, long key) {
        Map<Long, Waiting> byChunk = PENDING.get(level);
        Map<Long, java.util.Set<Long>> neighbours = NEIGHBOURS.get(level);
        if ((byChunk == null || !byChunk.containsKey(key)) && (neighbours == null || !neighbours.containsKey(key))) return;
        later(level, () -> {
            if (level.getChunkSource().getChunkNow(ChunkPos.getX(key), ChunkPos.getZ(key)) == null) return;
            apply(level, key);
            Map<Long, java.util.Set<Long>> beside = NEIGHBOURS.get(level);
            java.util.Set<Long> waiting = beside == null ? null : beside.remove(key);
            if (waiting == null) return;
            // one that is not loaded now arrives itself
            for (long k : waiting) if (level.getChunkSource().getChunkNow(ChunkPos.getX(k), ChunkPos.getZ(k)) != null) apply(level, k);
        });
    }

    private static void lateEntities(ServerLevel level) {
        var keys = ENTITIES_LATE.get(level);
        if (keys == null || keys.isEmpty()) return;
        for (long key : java.util.List.copyOf(keys)) {
            if (level.getChunkSource().getChunkNow(ChunkPos.getX(key), ChunkPos.getZ(key)) == null) keys.remove(key); // its load brings it back
            else if (level.areEntitiesLoaded(key)) {
                keys.remove(key);
                apply(level, key);
            }
        }
    }

    private static synchronized void listen() {
        if (listening) return;
        listening = true;
        // writes for chunks that are still to be generated are placed during their own generation
        org.kylebeep.legacyconnector.core.worldgen.LegacyWorldGenFeature.addDecorator(
                (region, chunkX, chunkZ, seed) -> applyDuringGeneration(region, chunkX, chunkZ));
        // before the old mods hear of the load
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, (net.neoforged.neoforge.event.level.ChunkEvent.Load e) -> {
            if (!(e.getLevel() instanceof ServerLevel level) || !(e.getChunk() instanceof LevelChunk chunk)) return;
            handOver(level, chunk);
            arrived(level, chunk.getPos().toLong());
        });
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.tick.LevelTickEvent.Post e) -> {
            if (e.getLevel() instanceof ServerLevel level) lateEntities(level);
        });
        // a chunk that went out of reach and came back before it was unloaded is loaded without a load event: the game keeps it finished
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.ChunkTicketLevelUpdatedEvent e) -> {
            if (comesIntoReach(e.getOldTicketLevel(), e.getNewTicketLevel())) arrived(e.getLevel(), e.getChunkPos());
        });
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.LevelEvent.Unload e) -> {
            if (e.getLevel() instanceof ServerLevel level) {
                STATES.remove(level);
                TILES.remove(level);
                ATTACHES.remove(level);
                NEIGHBOURS.remove(level);
                ENTITIES_LATE.remove(level);
                Map<Long, Waiting> dropped = PENDING.remove(level);
                if (dropped == null) return;
                if (!dropped.isEmpty()) LOG.info("Generated writes of {} that still wait for their chunk: inChunks={}{} (held: their chunk was loaded, land beside it was not)",
                        level.dimension().location(), dropped.size(), held(java.util.List.of(dropped)));
                dropped.values().forEach(DeferredGenWrites::release);
            }
        });
    }

    /**
     * Send to clients, but no shape updates: those read the neighbouring blocks, and a write on a chunk border waits forever on
     * the neighbouring chunk when it is still being generated (the server thread hung entering a Thaumcraft dimension).
     */
    private static final int WRITE_FLAGS = 2 | 16 | 32;

    /**
     * Places the writes waiting for a chunk that is being generated, straight into it through the generation region (called from
     * the legacy decoration feature of that chunk). Most writes target chunks that do not exist yet; placed here they are plain
     * world-generation writes: no neighbour or shape updates, no block-change hooks (Sable's per-block hook made the main-thread
     * path below 3% of the server tick in ATM10), nothing sent to clients. Writes to chunks that are already loaded keep using it.
     */
    public static void applyDuringGeneration(net.minecraft.world.level.WorldGenLevel region, int chunkX, int chunkZ) {
        ServerLevel level = region.getLevel();
        long key = ChunkPos.asLong(chunkX, chunkZ);
        boolean preview = org.kylebeep.legacyconnector.core.worldgen.RegionChunks.preview(region);
        Waiting waiting = preview ? blocksFor(level, key) : take(level, key);
        if (waiting == null) return;
        if (!preview) APPLIED_GEN.addAndGet(waiting.blocks.size() + waiting.others.size());
        VERSION.incrementAndGet();
        var fluids = new java.util.ArrayList<BlockPos>(0);
        eachBlock(waiting.blocks, DeferredGenWrites::addsItself, (x, y, z, value, source) -> {
            BlockPos pos = new BlockPos((chunkX << 4) + x, y, (chunkZ << 4) + z);
            try {
                if (!fits(value, () -> region.getBlockState(pos))) return;
                if (value >= 0) {
                    BlockState next = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$deepslateOre(region, stateOf(value), pos, true);
                    if (intoStructure(level, region, pos, next, source)) return;
                    placeInRegion(region, pos, next, (value & FROM_WALLS) != 0, (value & SET_AGAIN) != 0);
                    if (next.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock) fluids.add(pos);
                } else {
                    BlockState current = region.getBlockState(pos);
                    BlockState next = BlockBridge.withMeta(current, -1 - value);
                    if (next != current && region.setBlock(pos, next, 2)) refreshShapes(region, pos);
                }
            } catch (RuntimeException e) {
                LOG.debug("Deferred legacy generation write at {} failed", pos, e);
            }
        });
        if (waiting.told != null) { // the chunk is not full yet: they wait for its load
            queue(level, key, w -> {
                waiting.eachTelling(w::tell);
                return true;
            });
        }
        for (Write w : waiting.others) {
            if (w.meta == REDSTONE_UPDATE) {
                // the chunk is not full yet: waits for its load
                queue(level, w, key);
                continue;
            }
            if (w.tick != null) {
                w.tick.schedule(region, w.pos);
                continue;
            }
            if (w.spawn != null) {
                if (region.getChunk(chunkX, chunkZ) instanceof net.minecraft.world.level.chunk.ProtoChunk proto
                        && !(proto instanceof net.minecraft.world.level.chunk.ImposterProtoChunk)) proto.addEntity(w.spawn.tag().copy());
                else queue(level, w, key);
                continue;
            }
            if(w.durable!=0){if(!applyIntercepted(level,region,w))retain(level,w,key);continue;}
            try {
                if (w.attach != null) {
                    if (replaced(level, w)) continue;
                    BlockEntity be = w.attach instanceof Fill ? told(level, region, w.pos) : region.getBlockEntity(w.pos);
                    if (be != null) w.attach.accept(be);
                    Map<BlockPos, Object> tiles = TILES.get(level);
                    if (tiles != null) tiles.remove(w.pos);
                    continue;
                }
                BlockState next = w.state != null ? legacyconnector.v1_7_10.net.minecraft.world.World.mcc$deepslateOre(region, w.state, w.pos, true)
                        : BlockBridge.withMeta(region.getBlockState(w.pos), w.meta);
                forget(level, w);
                if (w.state != null) {
                    placeInRegion(region, w.pos, next, w.meta == META_FROM_WALLS, false);
                    if (next.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock) fluids.add(w.pos);
                } else if (region.setBlock(w.pos, next, 2)) refreshShapes(region, w.pos);
            } catch (RuntimeException e) {
                LOG.debug("Deferred legacy generation write at {} failed", w.pos, e);
            }
        }
        // the first flow of vanilla water and lava, as for a write inside its region; asked when everything around them stands. A loaded chunk needs
        // none of this: the block's onPlace runs there
        if (region instanceof net.minecraft.server.level.WorldGenRegion r) {
            for (BlockPos pos : fluids) {
                try {
                    legacyconnector.v1_7_10.net.minecraft.world.World.mcc$tickGeneratedFluid(r, pos, r.getBlockState(pos));
                } catch (RuntimeException e) {
                    LOG.debug("First flow of the deferred fluid at {} failed", pos, e);
                }
            }
        }
    }

    private static volatile boolean keptOut;

    /** A named generator's write only: what a tile entity left for its own unloaded chunk has no source, and is placed. */
    private static boolean intoStructure(ServerLevel level, net.minecraft.world.level.LevelReader there, BlockPos pos, BlockState next, int source) {
        if (source == 0 || !org.kylebeep.legacyconnector.core.worldgen.InPlaceStructureGuard.refusesHeld(level, there, pos, next)) return false;
        if (!keptOut) {
            keptOut = true;
            LOG.info("A legacy generator's late write into a modern structure is left out (first: {} at {})", next.getBlock(), pos);
        }
        return true;
    }

    /**
     * The waiting blocks in the order they wait in, those that {@code addsItself} (an {@code onBlockAdded} of their own) last: it may write the blocks
     * around (a 3x3 door places its other eight parts), and what the generator had put there before would be placed over them.
     */
    static void eachBlock(PackedChunkWrites blocks, java.util.function.Predicate<BlockState> addsItself, PackedChunkWrites.Visitor place) {
        var last = new java.util.ArrayList<Runnable>(0);
        blocks.forEach((x, y, z, value, source) -> {
            if (value >= 0 && addsItself.test(stateOf(value))) last.add(() -> place.write(x, y, z, value, source));
            else place.write(x, y, z, value, source);
        });
        last.forEach(Runnable::run);
    }

    /** Whether placing the block runs a mod's own {@code onBlockAdded}. */
    private static boolean addsItself(BlockState state) {
        if (state.getBlock() instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block b) {
            var block = b.legacy();
            return block != null && legacyconnector.v1_12_2.net.minecraft.world.World.mcc$addedInGeneration(block,
                    org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toLegacy(state));
        }
        return state.getBlock() instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter a
                && a.legacy() instanceof legacyconnector.v1_7_10.net.minecraft.block.Block block
                && legacyconnector.v1_7_10.net.minecraft.world.World.mcc$ownBlockAdded(block);
    }

    /**
     * 1.7.10 and 1.12.2 ran {@code onBlockAdded} inside the write, during generation too, whenever the block changed; a region calls nothing. The
     * worlds run it for a write inside their region, this does for one that waited: a door of 3x3 blocks places its other parts there and
     * takes itself away when some are missing. What it writes past this region waits in turn, no chunk is loaded.
     */
    private static void added(net.minecraft.world.level.WorldGenLevel level, BlockPos pos, BlockState placed) {
        if (!(level instanceof net.minecraft.server.level.WorldGenRegion region) || !addsItself(placed)) return;
        if (placed.getBlock() instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block) {
            legacyconnector.v1_12_2.net.minecraft.world.World.mcc$deferredAdded(region, pos, placed);
        } else if (placed.getBlock() instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter a) {
            legacyconnector.v1_7_10.net.minecraft.world.World.mcc$deferredAdded(region, pos, (legacyconnector.v1_7_10.net.minecraft.block.Block) a.legacy());
        }
    }

    private static void placeInRegion(net.minecraft.world.level.WorldGenLevel region, BlockPos pos, BlockState state, boolean fromWalls, boolean setAgain) {
        BlockState before = region.getBlockState(pos);
        BlockState placed = settle(region, pos, state, fromWalls);
        // 1.7.10 ran it for another metadata of the same block too, 1.12 only for another block
        boolean changed = before != placed && (!(placed.getBlock() instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block) || !before.is(placed.getBlock()));
        if (!region.setBlock(pos, placed, 2)) return;
        if (org.kylebeep.legacyconnector.core.PlacedSpawner.made(before, placed)) org.kylebeep.legacyconnector.core.PlacedSpawner.pig(region.getChunk(pos), pos);
        refreshShapes(region, pos);
        if (region instanceof net.minecraft.server.level.WorldGenRegion r) org.kylebeep.legacyconnector.core.worldgen.LegacyRailShapes.connect(r, pos, placed);
        BlockState written = region.getBlockState(pos);
        boolean turned = fromWalls && legacyconnector.v1_7_10.net.minecraft.world.World.mcc$deferredFrontAdded(region, pos, placed);
        if (changed) legacyconnector.v1_7_10.net.minecraft.world.World.mcc$tickGeneratedFall(region, pos, placed);
        if (changed && !turned) added(region, pos, placed);
        if (setAgain) keepSetAgain(region, pos, written, 2);
    }

    /** What a block's {@code onBlockAdded} made of itself gives way to the state its generator set afterwards; another block it put there stays. */
    private static void keepSetAgain(net.minecraft.world.level.LevelAccessor level, BlockPos pos, BlockState written, int flags) {
        BlockState now = level.getBlockState(pos);
        if (now != written && sameBlock(now, written)) level.setBlock(pos, written, flags);
    }

    /** Torches, fronts and double chests take their direction from the blocks around them, which can be read only now. */
    private static BlockState settle(net.minecraft.world.level.LevelAccessor level, BlockPos pos, BlockState state, boolean fromWalls) {
        state = org.kylebeep.legacyconnector.core.LegacyTorchSupport.settle(level, pos, state, fromWalls);
        state = org.kylebeep.legacyconnector.core.LegacyFrontFacing.settle(level, pos, state, fromWalls);
        if (!(state.getBlock() instanceof net.minecraft.world.level.block.ChestBlock)) return state;
        var joined = org.kylebeep.legacyconnector.core.LegacyChestJoin.join(pos, state, at -> level.hasChunkAt(at) ? level.getBlockState(at) : null,
                at -> org.kylebeep.legacyconnector.core.LegacyFrontFacing.solidAt(level, at));
        if (joined == null) return state;
        level.setBlock(joined.partnerPos(), joined.partner(), WRITE_FLAGS);
        return joined.self();
    }

    /** Whether the block this attach write was made for has been replaced by another one since; else it is used up now. */
    private static boolean replaced(ServerLevel level, Write w) {
        Map<BlockPos, Consumer<BlockEntity>> attaches = ATTACHES.get(level);
        return attaches == null || !attaches.remove(w.pos, w.attach);
    }

    /** A block that has to wait for a chunk beside its own goes back to what waits for its chunk, until that one loads. */
    static void putBack(ServerLevel level, long key, int x, int y, int z, int value, int source) {
        queue(level, key, w -> merge(w, x, y, z, value, source, true, true), false);
    }

    /** The same for a write that was just taken out: what a generator wrote to its position in the meantime is newer and stays. */
    private static void waitAgain(ServerLevel level, long key, int x, int y, int z, int value, int source) {
        queue(level, key, w -> {
            int newer = w.blocks.get(x, y, z);
            if (newer >= 0) return true;
            int by = w.blocks.sourceOf(x, y, z);
            merge(w, x, y, z, value, source, true, true);
            if (newer != PackedChunkWrites.NONE) merge(w, x, y, z, newer, by, true, true);
            return true;
        }, false);
    }

    /** Whether a packed write waits at the position. */
    private static boolean packedWaits(ServerLevel level, long key, BlockPos pos) {
        Map<Long, Waiting> byChunk = PENDING.get(level);
        Waiting w = byChunk == null ? null : byChunk.get(key);
        if (w == null) return false;
        synchronized (w) {
            return w.blocks.get(pos.getX(), pos.getY(), pos.getZ()) != PackedChunkWrites.NONE;
        }
    }

    private record InWork(ServerLevel level, long key) {}

    /** The chunks whose waiting writes are being placed right now, and whether another look was asked for meanwhile. */
    private static final Map<InWork, Boolean> IN_WORK = new ConcurrentHashMap<>();

    /**
     * Places what waits for a loaded chunk. A block's own code may wait for a chunk, and the server thread runs other tasks then: one that comes to the same
     * chunk again would place a block that was just put back without the tile data that is still to follow it, so it looks again afterwards.
     */
    private static void apply(ServerLevel level, long key) {
        var at = new InWork(level, key);
        if (IN_WORK.putIfAbsent(at, false) != null) {
            IN_WORK.put(at, true);
            return;
        }
        try {
            long since = place(level, key);
            Map<Long, Waiting> byChunk = PENDING.get(level);
            Waiting left = byChunk == null ? null : byChunk.get(key);
            if (left != null) synchronized (left) {
                left.heldSince = since;
            }
        } finally {
            if (IN_WORK.remove(at)) later(level, () -> {
                if (level.getChunkSource().getChunkNow(ChunkPos.getX(key), ChunkPos.getZ(key)) != null) apply(level, key);
            });
        }
    }

    /**
     * Whatever belongs to a position (the contents of its tile entity, a metadata change, a Beta record) goes with the block of that position: while the block waits
     * it waits too, in the old order; once the block stands it needs no more than the land right beside it, even if placing the block just showed that it looks further.
     *
     * @return since when something of this chunk is held back, if anything is
     */
    private static long place(ServerLevel level, long key) {
        Waiting waiting = take(level, key);
        if (waiting == null) return 0;
        APPLIED_LOADED.addAndGet(waiting.size());
        VERSION.incrementAndGet();
        int baseX = ChunkPos.getX(key) << 4, baseZ = ChunkPos.getZ(key) << 4;
        // blocks with an onBlockAdded of their own look for each other: behind one that waits the others wait too, so none misses one that was to stand before it
        boolean[] held = {false};
        eachBlock(waiting.blocks, DeferredGenWrites::addsItself, (x, y, z, value, source) -> {
            BlockPos pos = new BlockPos(baseX + x, y, baseZ + z);
            try {
                // a block on a chunk border whose neighbouring chunk is not loaded (onPlace of hoppers, rails, redstone reads the
                // neighbours, and waits on the main thread for that chunk): wait for the neighbour's load instead
                boolean own = value >= 0 && addsItself(stateOf(value));
                if (own && held[0] || waitsForNeighbour(level, pos, key, WaitingBlockReach.of((value >= 0 ? stateOf(value) : level.getBlockState(pos)).getBlock()))) {
                    held[0] |= own;
                    waitAgain(level, key, x, y, z, value, source);
                    return;
                }
                if (!fits(value, () -> level.getBlockState(pos))) return;
                BlockState current = value < 0 ? level.getBlockState(pos) : null;
                BlockState next = value >= 0 ? settle(level, pos, legacyconnector.v1_7_10.net.minecraft.world.World.mcc$deepslateOre(level, stateOf(value), pos, true), (value & FROM_WALLS) != 0)
                        : BlockBridge.withMeta(current, -1 - value);
                if (next == current || value >= 0 && intoStructure(level, level, pos, next, source)) return;
                boolean swap = swaps(level, pos);
                if (swap && !takeOver(level, pos)) return;
                if (source != 0 && value >= 0 && next.hasBlockEntity()) org.kylebeep.legacyconnector.core.FirstTickHold.mark(level, pos);
                WaitingBlockReach.placing(level, next.getBlock(), pos.getX(), pos.getZ(), () -> {
                    boolean spawner = value >= 0 && next.is(net.minecraft.world.level.block.Blocks.SPAWNER) && org.kylebeep.legacyconnector.core.PlacedSpawner.made(level.getBlockState(pos), next);
                    boolean set = swap ? org.kylebeep.legacyconnector.core.UnloadingChunk.swapping(pos, () -> level.setBlock(pos, next, WRITE_FLAGS))
                            : level.setBlock(pos, next, WRITE_FLAGS);
                    if (set || value >= 0) refreshShapes(level, pos);
                    if (spawner) org.kylebeep.legacyconnector.core.PlacedSpawner.pig(level, pos);
                    if (value >= 0 && (value & SET_AGAIN) != 0) keepSetAgain(level, pos, next, WRITE_FLAGS);
                });
            } catch (RuntimeException e) {
                LOG.debug("Deferred legacy generation write at {} failed", pos, e);
            }
        });
        var again = new java.util.ArrayList<Write>(0);
        var waits = new java.util.HashSet<BlockPos>(0); // positions of which more than an update waits again
        try {
            placeOthers(level, key, waiting.others, again, waits);
        } finally {
            // before what was written meanwhile
            if (!again.isEmpty()) queue(level, key, there -> there.others.addAll(0, again), false);
        }
        waiting.eachTelling((at, source) -> {
            BlockPos pos = BlockPos.of(at);
            try {
                if (waits.contains(pos) || packedWaits(level, key, pos)
                        || waitsForNeighbour(level, pos, key, WaitingBlockReach.of(level.getBlockState(pos).getBlock()))) {
                    queue(level, key, there -> {
                        there.tellAgain(at, source);
                        return true;
                    }, false);
                    return;
                }
                if (org.kylebeep.legacyconnector.core.NeighbourUpdates.lookedNow(level, pos, source)) return;
                BlockState there = level.getBlockState(pos);
                WaitingBlockReach.placing(level, there.getBlock(), pos.getX(), pos.getZ(), () -> {
                    there.handleNeighborChanged(level, pos, source.getBlock(), pos, false);
                    org.kylebeep.legacyconnector.core.NeighbourUpdates.changedBeside(level, pos, source);
                    refreshShapes(level, pos); // a fence connects to the one beside it
                });
            } catch (RuntimeException x) {
                LOG.debug("Deferred neighbour update at {} failed", pos, x);
            }
        });
        return waiting.heldSince != 0 ? waiting.heldSince : System.nanoTime();
    }

    private static void placeOthers(ServerLevel level, long key, java.util.List<Write> others, java.util.List<Write> again, java.util.Set<BlockPos> waits) {
        for (Write w : others) {
            try {
                boolean update = w.meta == REDSTONE_UPDATE && w.durable == 0;
                // an update reads around the block that stands there, and nothing else depends on it
                int reach = w.state != null ? WaitingBlockReach.of(w.state.getBlock())
                        : update ? WaitingBlockReach.of(level.getBlockState(w.pos).getBlock()) : WaitingBlockReach.LEAST;
                if (waits.contains(w.pos) || packedWaits(level, key, w.pos) || w.spawn != null && packedWaits(level, key, w.pos.below())
                        || waitsForNeighbour(level, w.pos, key, reach)) {
                    again.add(w);
                    if (!update && w.tick == null && w.spawn == null) waits.add(w.pos);
                    continue;
                }
                if (w.spawn != null) {
                    if (!level.areEntitiesLoaded(key)) {
                        again.add(w);
                        ENTITIES_LATE.computeIfAbsent(level, l -> ConcurrentHashMap.newKeySet()).add(key);
                        continue;
                    }
                    var made = net.minecraft.world.entity.EntityType.loadEntityRecursive(w.spawn.tag(), level, Function.identity());
                    if (made != null) level.tryAddFreshEntityWithPassengers(made);
                    else LOG.warn("A generated entity at {} could not be made again", w.pos);
                    continue;
                }
                if (w.tick != null) {
                    w.tick.schedule(level, w.pos);
                    continue;
                }
                if(w.durable!=0){if(!applyIntercepted(level,level,w)){again.add(w);if(w.attach==null)waits.add(w.pos);}continue;}
                if (update) {
                    BlockState there = level.getBlockState(w.pos);
                    WaitingBlockReach.placing(level, there.getBlock(), w.pos.getX(), w.pos.getZ(),
                            () -> there.handleNeighborChanged(level, w.pos, there.getBlock(), w.pos, false));
                    continue;
                }
                if (w.attach != null) {
                    if (replaced(level, w)) continue;
                    BlockEntity be = w.attach instanceof Fill ? told(level, level, w.pos) : level.getBlockEntity(w.pos);
                    if (be != null) w.attach.accept(be);
                    Map<BlockPos, Object> tiles = TILES.get(level);
                    if (tiles != null) tiles.remove(w.pos);
                    continue;
                }
                BlockState next = w.state != null ? settle(level, w.pos, legacyconnector.v1_7_10.net.minecraft.world.World.mcc$deepslateOre(level, w.state, w.pos, true), w.meta == META_FROM_WALLS)
                        : BlockBridge.withMeta(level.getBlockState(w.pos), w.meta);
                forget(level, w);
                WaitingBlockReach.placing(level, next.getBlock(), w.pos.getX(), w.pos.getZ(), () -> {
                    boolean spawner = next.is(net.minecraft.world.level.block.Blocks.SPAWNER) && org.kylebeep.legacyconnector.core.PlacedSpawner.made(level.getBlockState(w.pos), next);
                    level.setBlock(w.pos, next, WRITE_FLAGS);
                    if (spawner) org.kylebeep.legacyconnector.core.PlacedSpawner.pig(level, w.pos);
                    refreshShapes(level, w.pos);
                });
            } catch (RuntimeException e) {
                if(w.durable!=0){again.add(w);if(w.attach==null)waits.add(w.pos);}
                LOG.debug("Deferred legacy generation write at {} failed", w.pos, e);
            }
        }
    }

    /** Whether a write must wait for a chunk beside its own, whose load then looks at this chunk again. */
    private static boolean waitsForNeighbour(ServerLevel level, BlockPos pos, long key, int reach) {
        long missing = missingNeighbour(level, pos, reach);
        if (missing == Long.MIN_VALUE) return false;
        NEIGHBOURS.computeIfAbsent(level, l -> new ConcurrentHashMap<>()).computeIfAbsent(missing, k -> ConcurrentHashMap.newKeySet()).add(key);
        return true;
    }

    /**
     * Shape-dependent state (fence, pane and wall connections, the snowy flag of grass under a removed snow layer, stair shapes) follows the
     * neighbours in the native game; a legacy write without shape updates (generation, a deferred write, a builder's edit mode) left it stale. The
     * block at the position and its six neighbours take the state their neighbours give them now. Only a block's own properties change: a shape
     * update that would replace the block (an unsupported torch, a door without its partner) is not applied.
     */
    public static void refreshShapes(net.minecraft.world.level.LevelAccessor access,BlockPos pos){
        refresh(access,pos);
        for(var side:net.minecraft.core.Direction.values())refresh(access,pos.relative(side));
    }
    private static void refresh(net.minecraft.world.level.LevelAccessor access,BlockPos at){
        if(!access.hasChunkAt(at))return;
        BlockState current=access.getBlockState(at);
        // two-block halves (doors, tall plants) are written half by half and repaired by the builder itself
        if(current.getProperties().isEmpty()||current.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.DOUBLE_BLOCK_HALF))return;
        BlockState updated=current;
        for(var side:net.minecraft.core.Direction.values()){
            var neighbour=at.relative(side);
            if(!access.hasChunkAt(neighbour))continue;
            var next=updated.updateShape(side,access.getBlockState(neighbour),access,at,neighbour);
            if(next.getBlock()!=current.getBlock())return;
            updated=next;
        }
        if(updated!=current)access.setBlock(at,updated,net.minecraft.world.level.block.Block.UPDATE_CLIENTS|net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE);
    }

    private static void retain(ServerLevel level,Write write,long key){
        PENDING.computeIfAbsent(level,l->new ConcurrentHashMap<>()).compute(key,(k,w)->{
            if(w==null)w=new Waiting();
            synchronized(w){w.others.add(write);charge(w,false);}
            return w;
        });
    }
    /** Beta's waiting torches and fronts against the terrain they are placed into: only what had no direction of its own is turned. */
    static BlockState settleIntercepted(net.minecraft.world.level.LevelReader level,BlockPos pos,BlockState state,boolean fromWalls){
        state=org.kylebeep.legacyconnector.core.LegacyTorchSupport.settle(level,pos,state);
        return fromWalls?org.kylebeep.legacyconnector.core.LegacyFrontFacing.settle(level,pos,state,true):state;
    }
    /** False when the write has to wait on. */
    private static boolean applyIntercepted(ServerLevel level,net.minecraft.world.level.LevelAccessor access,Write write){
        try{
            var data=org.kylebeep.legacyconnector.vb1_7_3.BetaDeferredGenData.of(level);
            if(!data.canApply(write.durable))return false;
            BlockState addedNow=null;
            BlockState state=data.state(write.durable); // the last one its population put there
            if(write.attach!=null){
                var entity=access.getBlockEntity(write.pos);
                if(entity==null)return false;
                write.attach.accept(entity);
                var tiles=TILES.get(level);if(tiles!=null)tiles.remove(write.pos);
            }else{
                BlockState placed=settleIntercepted(access,write.pos,state,data.fromWalls(write.durable));
                boolean changed=!access.getBlockState(write.pos).is(placed.getBlock());
                boolean accepted=access instanceof ServerLevel
                        ? WaitingBlockReach.placing(level, placed.getBlock(), write.pos.getX(), write.pos.getZ(), () -> {
                            boolean written = org.kylebeep.legacyconnector.vb1_7_3.BlockInterceptionB173.writeReplacement(level, write.pos, placed, WRITE_FLAGS, 512);
                            if (written || access.getBlockState(write.pos) == placed) refreshShapes(access, write.pos);
                            return written;
                        })
                        :access.setBlock(write.pos,placed,2);
                if(!accepted&&access.getBlockState(write.pos)!=placed)return false;
                if (!(access instanceof ServerLevel)) refreshShapes(access,write.pos);
                if(changed&&access instanceof net.minecraft.server.level.WorldGenRegion)addedNow=placed;
                var states=STATES.get(level);if(states!=null)states.remove(write.pos,state);
            }
            data.accepted(write.durable);
            COUNT.decrementAndGet();
            if(!data.contains(write.pos)){var states=STATES.get(level);if(states!=null)states.remove(write.pos);}
            // a loaded chunk runs the block's onPlace; a generation region calls nothing
            if(addedNow!=null)legacyconnector.vb1_7_3.net.minecraft.world.World.mcc$deferredAdded((net.minecraft.server.level.WorldGenRegion)access,write.pos,addedNow);
            return true;
        }catch(RuntimeException error){LOG.warn("Pending Beta generation write retained at {} after failed replay",write.pos,error);return false;}
    }
}
