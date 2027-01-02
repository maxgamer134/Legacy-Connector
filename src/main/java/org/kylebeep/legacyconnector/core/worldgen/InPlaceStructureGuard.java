package org.kylebeep.legacyconnector.core.worldgen;

import org.kylebeep.legacyconnector.core.flags.Flags;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Keeps legacy generators that build in place (huts, shrines, towers, dungeons written block by block from an {@code IWorldGenerator})
 * out of modern structures, without knowing which generator is a "structure" generator.
 *
 * <p>Only in a chunk where a modern structure's piece reaches into the decorated area (the region's centre chunk and its neighbours)
 * is anything done; elsewhere a generator runs untouched, with its own per-chunk chance. There, each legacy generator call is
 * journaled: every write keeps the block it replaced. A write into a modern structure piece's box is refused, unless it only turns
 * natural ground (stone, dirt, sand, gravel...) into another non-air block (ores in the rock under a house) or stands on open natural ground: the box
 * of a village piece takes in the grass around the house, where a generator built in 1.7.10 too once its own look at the site was content. A place the
 * call itself wrote to is judged by what stood there before the call: a marker block it takes away again gives the ground back. After the call:
 * <ul>
 * <li>when the call built something ({@value #BUILD_MIN} or more "build" writes: a block into air, water or a replaceable plant, a
 * block removed, or a block entity) and at least {@value #REFUSED_MIN} of them were refused, it was a structure crossing a modern
 * one: the whole call is undone (blocks, block entities, entities it added, writes it deferred to unloaded chunks), as if the
 * generator had skipped this chunk. Its blocks with a tile entity are told first that they are broken ({@link TakenBack}): a mod that noted down what
 * it built takes the note back, as when a player breaks the block. A single generator's call is stopped at the write that settles this
 * ({@link StoppedRun}), before it notes down more;</li>
 * <li>otherwise the call stays, minus the few refused blocks (a flower or some leaves inside a house's box).</li>
 * </ul>
 * Pieces of legacy structures made modern ({@link LegacyStructurePiece}) do not count as modern structures here (legacy generators
 * overlapped each other in 1.7.10 too), but their placement runs through the same check against the other structures.
 * Turned off with {@code -Dlegacyconnector.inPlaceGuard=false}.
 */
public final class InPlaceStructureGuard {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Structures");
    static final int BUILD_MIN = Flags.IN_PLACE_GUARD_BUILD_MIN.getInt(24);
    static final int REFUSED_MIN = Flags.IN_PLACE_GUARD_REFUSED_MIN.getInt(4);
    private static final boolean ENABLED = !"false".equalsIgnoreCase(Flags.IN_PLACE_GUARD.get("true"));
    private static final AtomicInteger UNDONE = new AtomicInteger();

    private InPlaceStructureGuard() {}

    private record Old(BlockState state, CompoundTag blockEntity) {}

    private static final class Journal {
        final WorldGenRegion region;
        final List<BoundingBox> boxes;
        final Map<BlockPos, Old> old = new LinkedHashMap<>();
        /** Writes refused in this call, by position: what the generator believes it placed there. */
        final Map<BlockPos, BlockState> refused = new LinkedHashMap<>();
        /** The tile entities the generator got for refused blocks: one each, it sets one up and hands it on. */
        final Map<BlockPos, BlockEntity> detached = new LinkedHashMap<>();
        /** By column: the first free height over natural ground as the call found it, {@code Integer.MAX_VALUE} for no such ground. */
        final Map<Long, Integer> openAbove = new java.util.HashMap<>();
        /** Whether the game's structures of the decorated chunks stand already, so that open ground stays open. */
        final boolean afterStructures;
        final List<Runnable> deferred = new ArrayList<>();
        final int[] entities = new int[9];
        /** Where the call's buildings start in those of the populate it is part of ({@link LegacyDimensionStructures}). */
        final int buildings = LegacyDimensionStructures.mark();
        /** Where the call's writes past the region start in the run's held ones. */
        int heldMark;
        int builds;
        int refusedBuilds;
        /** Only while the mod's own call runs ({@link #generating}): what the layer does around it is never cut short. */
        boolean stoppable;
        /** A stop the mod caught itself is not tried again. */
        boolean stopped;

        Journal(WorldGenRegion region, List<BoundingBox> boxes, boolean afterStructures) {
            this.region = region;
            this.afterStructures = afterStructures;
            this.boxes = boxes;
        }
    }

    private static final ThreadLocal<Journal> JOURNAL = new ThreadLocal<>();

    /** The boxes of the modern structure pieces in the decorated area of the region this thread works on (computed once per region). */
    private static final ThreadLocal<Object[]> BOXES = new ThreadLocal<>();

    /**
     * Runs one legacy generator call for the chunk being decorated under the guard; {@code owner} names it in the log. Never throws
     * more than the body does.
     */
    public static void run(WorldGenLevel level, Object owner, Runnable body) {
        // a generator runs after the game's structures; the events (named by a string) may come before them
        RegionChunks.previewing(level, () -> guarded(level, owner, !(owner instanceof String), () -> {
            body.run();
            return true;
        }));
    }

    /**
     * The mod's own call inside {@link #run}, the only part of it that may be stopped ({@link StoppedRun#generating}: call this under the mod's lock).
     */
    public static void generating(Object generator, Runnable call) {
        if (RegionChunks.inPreview() && PICTURE.get() == null) {
            if (REMEMBERS.get(OwnedGenerator.classOf(generator))) return;
            Object run = new Object();
            PICTURE.set(run);
            try {
                StoppedRun.generating(generator, () -> generating(generator, call));
            } catch (StoppedRun stop) {
                if (!stop.ends(run)) throw stop;
            } finally {
                PICTURE.remove();
            }
            return;
        }
        Journal j = JOURNAL.get();
        if (j == null || !j.afterStructures) {
            call.run();
            return;
        }
        boolean before = j.stoppable;
        j.stoppable = true;
        try {
            StoppedRun.generating(generator, call);
        } finally {
            j.stoppable = before;
        }
    }

    /**
     * What the layer places itself once the mod's code is through ({@code World.mcc$building}: walls it had held back), inside {@link #generating}. It
     * counts like the mod's writes and may settle that the call is undone, but nothing is stopped by it: the mod's run came to its end, and its fields
     * are as it left them.
     */
    public static void settling(Runnable writes) {
        Journal j = JOURNAL.get();
        Object picture = PICTURE.get();
        boolean stoppable = j != null && j.stoppable;
        if (j != null) j.stoppable = false;
        if (picture != null) PICTURE.remove();
        try {
            writes.run();
        } finally {
            if (j != null) j.stoppable = stoppable;
            if (picture != null) PICTURE.set(picture);
        }
    }

    /**
     * The mod's call this thread runs for a picture of far land ({@link RegionChunks#preview}). It ends at the first block with a tile entity: a mod that
     * notes down what it builds does so once that block is set up, and its list would name a building the world does not have (ChromatiCraft's pylon
     * compass). What the call built up to there stays in the picture.
     */
    private static final ThreadLocal<Object> PICTURE = new ThreadLocal<>();

    /**
     * Whether a generator's class has a list or map of its own. Such a generator may note chunks or places in it as it runs and go by them later: Witchery
     * builds nothing near a building it has listed, ChromatiCraft's dungeons skip a chunk noted as failed. Run for a picture, it would leave buildings out
     * of the world itself, so it is left out of the picture.
     */
    private static final ClassValue<Boolean> REMEMBERS = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            try {
                for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
                    for (var f : c.getDeclaredFields()) {
                        if (Map.class.isAssignableFrom(f.getType()) || java.util.Collection.class.isAssignableFrom(f.getType())) return true;
                    }
                }
                return false;
            } catch (RuntimeException | LinkageError e) {
                return true; // its fields cannot be listed: the world comes before the picture
            }
        }
    };

    private static void stopPicture(BlockState next) {
        Object run = PICTURE.get();
        if (run != null && next != null && next.hasBlockEntity()) throw new StoppedRun(run);
    }

    /** As {@link #run}, for a body with a result (false when the call was undone). */
    public static boolean guarded(WorldGenLevel level, Object owner, BooleanSupplier body) {
        return guarded(level, owner, false, body);
    }

    private static boolean guarded(WorldGenLevel level, Object owner, boolean afterStructures, BooleanSupplier body) {
        String previous = SOURCE.get();
        SOURCE.set(owner == null ? null : owner instanceof String str ? str : owner.getClass().getName());
        try {
            return guarded0(level, owner, afterStructures, body);
        } finally {
            if (previous == null) SOURCE.remove();
            else SOURCE.set(previous);
        }
    }

    /** The legacy generator (class name) whose call this thread is running under the guard, or null: who a deferred write belongs to. */
    private static final ThreadLocal<String> SOURCE = new ThreadLocal<>();

    public static String currentSource() {
        return SOURCE.get();
    }

    private static boolean guarded0(WorldGenLevel level, Object owner, boolean afterStructures, BooleanSupplier body) {
        if (!ENABLED || !(level instanceof WorldGenRegion region)) return body.getAsBoolean();
        List<BoundingBox> boxes = boxes(region);
        Journal outer = JOURNAL.get();
        if (boxes.isEmpty()) {
            if (outer == null) return body.getAsBoolean();
            // nested call (a modern legacy piece placed from inside a guarded generator): not part of the outer call
            JOURNAL.remove();
            try {
                return body.getAsBoolean();
            } finally {
                JOURNAL.set(outer);
            }
        }
        Journal j = new Journal(region, boxes, afterStructures);
        countEntities(j, false);
        // one run around the call and its verdict: an undone call drops what it placed past the region before it is queued
        j.heldMark = org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.beginRun();
        JOURNAL.set(j);
        boolean result;
        try {
            result = body.getAsBoolean();
        } catch (RuntimeException | Error e) {
            // the stop of a run around this one passes on like any failure: this call is finished first
            if (!(e instanceof StoppedRun stop && stop.ends(j))) {
                if (outer == null) JOURNAL.remove();
                else JOURNAL.set(outer);
                try {
                    finish(j, owner);
                } finally {
                    org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.endRun();
                }
                throw e;
            }
            result = false;
        }
        if (outer == null) JOURNAL.remove();
        else JOURNAL.set(outer);
        try {
            return finish(j, owner) && result;
        } finally {
            org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.endRun();
        }
    }

    /** Runs code (a legacy structure piece the game places) outside any journal of the thread. */
    public static boolean unguarded(BooleanSupplier body) {
        Journal outer = JOURNAL.get();
        if (outer == null) return body.getAsBoolean();
        JOURNAL.remove();
        try {
            return body.getAsBoolean();
        } finally {
            JOURNAL.set(outer);
        }
    }

    /** Called by the legacy world before it writes a block: false refuses the write. */
    public static boolean allowWrite(LevelAccessor level, BlockPos pos, BlockState next) {
        stopPicture(next);
        Journal j = JOURNAL.get();
        boolean journaled = j != null && j.region == level && next != null;
        if (!journaled) {
            // not near a modern structure: the write goes ahead; a generator run being observed (LegacyGeneratorStructures) still sees it
            if (next != null && (LegacyGeneratorStructures.observing(level) || LegacyStructureFiles.noting(level))) {
                try {
                    BlockState prev = level.getBlockState(pos);
                    LegacyGeneratorStructures.observeWrite(level, pos, prev, next);
                    LegacyStructureFiles.wrote(level, pos, prev, next);
                } catch (RuntimeException e) {
                    // a position the region cannot read: not observed
                }
            }
            return true;
        }
        try {
            BlockState prev = j.region.getBlockState(pos);
            boolean build = isBuild(prev, next);
            int open = openAbove(j, pos);
            // a place the call wrote to already is judged by what stood there before it: its own block is no part of the other structure
            Old own = j.old.get(pos);
            BlockState stood = own == null ? prev : own.state();
            if (inside(j.boxes, pos) && !(isGround(stood) && !next.isAir()) && !(pos.getY() >= open && isOpen(stood))) {
                if (own != null && prev != stood) giveBack(j, pos, prev, stood);
                j.refused.put(pos.immutable(), next);
                if (build) {
                    j.builds++;
                    j.refusedBuilds++;
                }
                stopIfSettled(j);
                return false;
            }
            if (build) j.builds++;
            stopIfSettled(j);
            LegacyGeneratorStructures.observeWrite(level, pos, prev, next);
            LegacyStructureFiles.wrote(level, pos, prev, next);
            if (!j.old.containsKey(pos)) {
                CompoundTag be = null;
                if (prev.hasBlockEntity()) {
                    try {
                        be = j.region.getChunk(pos).getBlockEntityNbtForSaving(pos, j.region.registryAccess());
                    } catch (RuntimeException e) {
                        be = null;
                    }
                }
                j.old.put(pos.immutable(), new Old(prev, be));
            }
        } catch (RuntimeException e) {
            // a position the region cannot read: let the write decide
        }
        return true;
    }

    /**
     * The block a generator running here tried to place at {@code pos} and was refused, or null. A generator that places a block and then
     * configures its tile entity (ChromatiCraft's pylons) gets a detached one for it, as if the write had gone ahead; the call is undone or
     * keeps its other writes as usual.
     */
    public static BlockState refusedAt(LevelAccessor level, BlockPos pos) {
        Journal j = JOURNAL.get();
        return j == null || j.region != level ? null : j.refused.get(pos);
    }

    /** The tile entity of the block refused at {@code pos}, made once with {@code make}; null when none was refused there. */
    public static BlockEntity refusedTile(LevelAccessor level, BlockPos pos, Function<BlockState, BlockEntity> make) {
        BlockState refused = refusedAt(level, pos);
        if (refused == null) return null;
        Map<BlockPos, BlockEntity> detached = JOURNAL.get().detached;
        BlockEntity known = detached.get(pos);
        if (known != null && known.getBlockState() == refused) return known;
        BlockEntity made = make.apply(refused);
        if (made != null) detached.put(pos.immutable(), made);
        return made;
    }

    /**
     * The call takes a block of its own away again (a marker that started a cave or a house, then goes) where it may not dig: the ground that stood there
     * comes back. Without it the marker would stay in the rock for good, which the old game never left there.
     */
    private static void giveBack(Journal j, BlockPos pos, BlockState own, BlockState stood) {
        BlockPos at = pos.immutable();
        LegacyGeneratorStructures.observeWrite(j.region, at, own, stood);
        LegacyStructureFiles.wrote(j.region, at, own, stood);
        if (own.hasBlockEntity() && own.getBlock() instanceof TakenBack block) replaced(j.region, at, stood, () -> block.mcc$takenBack(j.region, at, own));
        else j.region.setBlock(at, stood, 2 | 16);
    }

    /** What a generator may build into on open ground: air, plants and leaves. */
    private static boolean isOpen(BlockState s) {
        return s.isAir() || s.canBeReplaced() && s.getFluidState().isEmpty() || s.is(BlockTags.FLOWERS) || s.is(BlockTags.SAPLINGS) || s.is(BlockTags.LEAVES);
    }

    /** From which height the column of {@code pos} was open over natural ground when the call first wrote there. */
    private static int openAbove(Journal j, BlockPos pos) {
        if (!j.afterStructures) return Integer.MAX_VALUE;
        long column = ChunkPos.asLong(pos.getX(), pos.getZ());
        Integer known = j.openAbove.get(column);
        if (known == null) j.openAbove.put(column, known = findOpen(j.region, pos.getX(), pos.getZ()));
        return known;
    }

    private static int findOpen(WorldGenRegion region, int x, int z) {
        ChunkPos centre = region.getCenter();
        int cx = x >> 4, cz = z >> 4;
        // a neighbour not decorated yet has its share of the houses still to come
        if ((cx != centre.x || cz != centre.z) && !LatePopulation.decorated(region.getChunk(cx, cz))) return Integer.MAX_VALUE;
        int top = region.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        BlockPos ground = new BlockPos(x, top - 1, z);
        return isOpenGround(region, ground, region.getBlockState(ground)) ? top : Integer.MAX_VALUE;
    }

    /**
     * Whether a block with nothing above it is land. Sandstone is not: a desert has sand on top, and what stands bare is a pyramid or a house's roof.
     * Terracotta is in the badlands only, elsewhere it is a pyramid's pattern.
     */
    private static boolean isOpenGround(net.minecraft.world.level.LevelReader region, BlockPos pos, BlockState s) {
        if (s.is(Blocks.SANDSTONE)) return false;
        if (s.is(BlockTags.TERRACOTTA)) return region.getBiome(pos).is(net.neoforged.neoforge.common.Tags.Biomes.IS_BADLANDS);
        return isGround(s);
    }

    /** Tells the mods that the blocks with a tile entity they placed (in an undone call), or were given one for (refused), are gone. */
    private static void takeBack(Journal j, boolean undo) {
        Map<BlockPos, BlockState> gone = new LinkedHashMap<>();
        if (undo) {
            for (var e : j.old.entrySet()) {
                BlockState now = j.region.getBlockState(e.getKey());
                if (now.hasBlockEntity() && !now.is(e.getValue().state().getBlock())) gone.put(e.getKey(), now);
            }
        }
        for (BlockPos pos : j.detached.keySet()) gone.putIfAbsent(pos, j.refused.get(pos));
        if (gone.isEmpty()) return;
        // what such a block drops (a chest its loot) goes with it: an undone call loses its entities anyway, for a kept one count here
        if (!undo) countEntities(j, false);
        Journal outer = JOURNAL.get();
        JOURNAL.set(j); // what the callback asks for and writes belongs to the call
        try {
            gone.forEach((pos, state) -> {
                if (!(state.getBlock() instanceof TakenBack block)) return;
                Old old = undo ? j.old.get(pos) : null;
                if (old != null) replaced(j.region, pos, old.state(), () -> block.mcc$takenBack(j.region, pos, state));
                else block.mcc$takenBack(j.region, pos, state); // refused: another block stands there
            });
        } finally {
            if (outer == null) JOURNAL.remove();
            else JOURNAL.set(outer);
            if (!undo) countEntities(j, true);
        }
    }

    /**
     * Runs {@code told} as the old {@code Chunk} called {@code breakBlock}: what comes back stands there already, the tile entity of the block that goes is
     * still to be had, and it is gone afterwards. (A block that looks at its place, or at its neighbours of one kind, counted itself.)
     */
    private static void replaced(WorldGenRegion region, BlockPos pos, BlockState now, Runnable told) {
        ChunkAccess chunk = region.getChunk(pos);
        // made on the first request, from the block that still stands there
        BlockEntity tile = chunk.getBlockEntity(pos);
        if (tile == null && chunk.getBlockEntityNbt(pos) != null) tile = region.getBlockEntity(pos);
        region.setBlock(pos, now, 2 | 16);
        if (tile != null) chunk.setBlockEntity(tile);
        try {
            told.run();
        } finally {
            chunk.removeBlockEntity(pos);
        }
    }

    /** A host of a legacy block that hears of its removal during generation, where the game calls nothing on the block. Never throws. */
    public interface TakenBack {
        void mcc$takenBack(WorldGenRegion region, BlockPos pos, BlockState state);

        /** Has the old block a tile entity in this state? A class with tile entities also serves for blocks that say no (Immersive Engineering's ores). */
        default boolean mcc$holdsTileEntity(BlockState state) {
            return true;
        }
    }

    /** {@link BlockState#hasBlockEntity} knows only the class of the host; an old block says per state whether it has a tile entity. */
    static boolean holdsBlockEntity(BlockState state) {
        return state.hasBlockEntity() && (!(state.getBlock() instanceof TakenBack host) || host.mcc$holdsTileEntity(state));
    }

    /** A write past the region (placed when that chunk generates): held until the guarded call is kept. False: run it now. */
    public static boolean holdDeferred(LevelAccessor level, Runnable write) {
        Journal j = JOURNAL.get();
        if (j == null || j.region != level) return false;
        j.deferred.add(write);
        return true;
    }

    static boolean isBuild(BlockState prev, BlockState next) {
        if (holdsBlockEntity(next)) return true;
        if (next.isAir()) return !prev.isAir();
        return prev.isAir() || prev.canBeReplaced() || !prev.getFluidState().isEmpty();
    }

    /** Natural ground (writes that keep it solid are ores and the like). Block tags are bound while chunks generate. */
    private static boolean isGround(BlockState s) {
        return s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.BASE_STONE_NETHER) || s.is(BlockTags.DIRT) || s.is(BlockTags.SAND)
                || s.is(Blocks.GRAVEL) || s.is(Blocks.END_STONE) || s.is(BlockTags.TERRACOTTA) || s.is(Blocks.SANDSTONE) || s.is(Blocks.CLAY);
    }

    private static boolean inside(List<BoundingBox> boxes, BlockPos pos) {
        for (BoundingBox b : boxes) if (b.isInside(pos)) return true;
        return false;
    }

    /** Both counts only grow: once they are reached the call is undone whatever it does next. */
    private static boolean undone(Journal j) {
        return j.refusedBuilds >= REFUSED_MIN && j.builds >= BUILD_MIN;
    }

    private static void stopIfSettled(Journal j) {
        if (!j.stoppable || j.stopped || !undone(j)) return;
        j.stopped = true;
        throw new StoppedRun(j);
    }

    /** Keeps or undoes a finished call; true when kept. */
    private static boolean finish(Journal j, Object owner) {
        boolean undo = undone(j);
        takeBack(j, undo);
        if (!undo) {
            for (Runnable r : j.deferred) {
                try {
                    r.run();
                } catch (RuntimeException e) {
                    // a deferred write that cannot be queued is lost, as it would have been
                }
            }
            return true;
        }
        org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.discardSince(j.heldMark);
        List<Map.Entry<BlockPos, Old>> entries = new ArrayList<>(j.old.entrySet());
        LOG.info("Trial undone call, center {}", j.region.getCenter());
        Collections.reverse(entries);
        for (var e : entries) {
            try {
                BlockPos p = e.getKey();
                Old o = e.getValue();
                j.region.setBlock(p, o.state(), 2 | 16);
                if (o.blockEntity() != null) j.region.getChunk(p).setBlockEntityNbt(o.blockEntity());
            } catch (RuntimeException ex) {
                // keep undoing the rest
            }
        }
        countEntities(j, true);
        LegacyDimensionStructures.undone(j.region, j.buildings);
        LegacyGeneratorStructures.undone(j.region); // nothing of the call stays: not a locatable structure either
        int n = UNDONE.incrementAndGet();
        if (n <= 10 || n % 200 == 0) {
            ChunkPos c = j.region.getCenter();
            LOG.info("Legacy generation by {} in chunk {},{} built into a modern structure ({} blocks, {} refused): left out ({} so far)",
                    owner instanceof String named ? named : owner instanceof Class<?> k ? k.getName() : owner == null ? "?" : owner.getClass().getName(), c.x, c.z, j.builds, j.refusedBuilds, n);
        }
        return false;
    }

    /** Before a call: the entity count of the 3x3 chunks; on undo: drops the entities the call added. */
    private static void countEntities(Journal j, boolean undo) {
        ChunkPos c = j.region.getCenter();
        int i = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++, i++) {
                if (!RegionChunks.writable(j.region, c.x + dx, c.z + dz)) continue; // takes no blocks and no entities
                try {
                    ChunkAccess chunk = j.region.getChunk(c.x + dx, c.z + dz);
                    if (!(chunk instanceof ProtoChunk proto)) continue;
                    List<CompoundTag> list = proto.getEntities();
                    if (!undo) j.entities[i] = list.size();
                    else while (list.size() > j.entities[i]) list.remove(list.size() - 1);
                } catch (RuntimeException e) {
                    // not reachable: nothing to count
                }
            }
        }
    }

    /** For each chunk generated with a modern structure in it, the pieces' boxes there: a write that waited for the chunk is asked against them. */
    private static final Map<net.minecraft.server.level.ServerLevel, Map<Long, List<BoundingBox>>> MODERN =
            Collections.synchronizedMap(new java.util.WeakHashMap<>());

    private static void remember(WorldGenRegion region, List<BoundingBox> boxes) {
        if (boxes.isEmpty()) return;
        ChunkPos c = region.getCenter();
        for (int x = c.x - 1; x <= c.x + 1; x++) {
            for (int z = c.z - 1; z <= c.z + 1; z++) {
                List<BoundingBox> here = new ArrayList<>(2);
                for (BoundingBox b : boxes) if (b.intersects(x << 4, z << 4, (x << 4) + 15, (z << 4) + 15)) here.add(b);
                if (!here.isEmpty()) MODERN.computeIfAbsent(region.getLevel(), l -> new java.util.concurrent.ConcurrentHashMap<>()).put(ChunkPos.asLong(x, z), here);
            }
        }
    }

    /**
     * Whether a generator's write that waited for its chunk is refused now: the rule of {@link #allowWrite}, which such a write passed by (it left the
     * generation region before anything was asked). It is placed after the chunk's structures, where 1.7.10 either had it in the chunk before the
     * village was populated over it, or the guard would have refused it; a late one cleared and replaced blocks of the buildings, tile entities with them.
     */
    public static boolean refusesHeld(net.minecraft.server.level.ServerLevel level, net.minecraft.world.level.LevelReader there, BlockPos pos, BlockState next) {
        if (!ENABLED) return false;
        Map<Long, List<BoundingBox>> chunks = MODERN.get(level);
        List<BoundingBox> boxes = chunks == null ? null : chunks.get(ChunkPos.asLong(pos));
        if (boxes == null || !inside(boxes, pos)) return false;
        BlockState prev = there.getBlockState(pos);
        if (isGround(prev) && !next.isAir()) return false;
        if (!isOpen(prev)) return true;
        int top = there.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ());
        BlockPos ground = new BlockPos(pos.getX(), top - 1, pos.getZ());
        return !(pos.getY() >= top && isOpenGround(there, ground, there.getBlockState(ground)));
    }

    /** The modern (non-legacy) structure piece boxes reaching into the region's centre chunk and its neighbours. */
    private static List<BoundingBox> boxes(WorldGenRegion region) {
        Object[] cached = BOXES.get();
        if (cached != null && ((WeakReference<?>) cached[0]).get() == region) {
            @SuppressWarnings("unchecked")
            List<BoundingBox> list = (List<BoundingBox>) cached[1];
            return list;
        }
        List<BoundingBox> out = new ArrayList<>();
        try {
            ChunkPos c = region.getCenter();
            BoundingBox area = new BoundingBox((c.x - 1) << 4, region.getMinBuildHeight(), (c.z - 1) << 4, ((c.x + 1) << 4) + 15,
                    region.getMaxBuildHeight(), ((c.z + 1) << 4) + 15);
            Set<StructureStart> seen = Collections.newSetFromMap(new IdentityHashMap<>());
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (!RegionChunks.writable(region, c.x + dx, c.z + dz)) continue;
                    ChunkAccess chunk = region.getChunk(c.x + dx, c.z + dz);
                    for (var ref : chunk.getAllReferences().entrySet()) {
                        for (long packed : ref.getValue()) {
                            int sx = ChunkPos.getX(packed), sz = ChunkPos.getZ(packed);
                            if (!org.kylebeep.legacyconnector.core.worldgen.RegionChunks.readable(region, sx, sz)) continue;
                            ChunkAccess startChunk = region.getChunk(sx, sz, ChunkStatus.STRUCTURE_STARTS, false);
                            if (startChunk == null) continue;
                            StructureStart start = startChunk.getStartForStructure(ref.getKey());
                            if (start == null || !start.isValid() || !seen.add(start)) continue;
                            for (StructurePiece piece : start.getPieces()) {
                                // legacy structures (made modern, or recorded where a legacy generator built) are no modern structures here
                                if (piece instanceof LegacyStructurePiece || piece instanceof LegacyMarkerPiece) continue;
                                if (piece.getBoundingBox().intersects(area)) out.add(piece.getBoundingBox());
                            }
                        }
                    }
                }
            }
        } catch (RuntimeException e) {
            // a region that cannot be inspected: no guard
        }
        BOXES.set(new Object[] {new WeakReference<>(region), out});
        remember(region, out);
        return out;
    }
}
