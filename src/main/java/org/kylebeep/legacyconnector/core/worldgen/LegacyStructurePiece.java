package org.kylebeep.legacyconnector.core.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import org.kylebeep.legacyconnector.core.LegacyModLocks;

/**
 * One legacy structure component as a modern piece ({@code legacyconnector:legacy_piece}): its box is the component's box and
 * placing it runs the component's {@code addComponentParts} for the chunk being decorated. A component that returns false is
 * placed in no later chunk (1.7.10 removed it from its start). Saved with the component's own legacy NBT when the mod registered
 * it with MapGenStructureIO; otherwise the start is laid out again from the seed and the piece found by its index.
 */
public final class LegacyStructurePiece extends StructurePiece {
    public static StructurePieceType TYPE;

    private final String generator;
    private final int startX;
    private final int startZ;
    private final int index;
    /** The legacy component (or start), once laid out or read back. */
    private volatile Object handle;
    /** The legacy NBT the piece had when nobody was building it: read from a save, then taken before every chunk. A finished tag is only ever replaced. */
    private volatile CompoundTag saved;
    /**
     * Held while the component builds. The old game built and saved on one thread; here two workers may have neighbouring chunks of one component, and
     * the mod's own lock is passed by when the server thread keeps it. Taken inside the mod's lock only.
     */
    private final java.util.concurrent.locks.ReentrantLock building = new java.util.concurrent.locks.ReentrantLock();
    private volatile boolean off;

    LegacyStructurePiece(String generator, int startX, int startZ, int index, Object handle, BoundingBox box, int depth) {
        super(TYPE, depth, box);
        this.generator = generator;
        this.startX = startX;
        this.startZ = startZ;
        this.index = index;
        this.handle = handle;
    }

    public LegacyStructurePiece(CompoundTag tag) {
        super(TYPE, tag);
        this.generator = tag.getStringOr("Src", "");
        this.startX = tag.getIntOr("SX", 0);
        this.startZ = tag.getIntOr("SZ", 0);
        this.index = tag.getIntOr("I", 0);
        this.off = tag.getBooleanOr("Off", false);
        this.saved = org.kylebeep.legacyconnector.core.OldNbt.contains(tag, "L", 10) ? tag.getCompoundOrEmpty("L") : null;
    }

    String generator() {
        return generator;
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putString("Src", generator);
        tag.putInt("SX", startX);
        tag.putInt("SZ", startZ);
        tag.putInt("I", index);
        if (off) tag.putBoolean("Off", true);
        CompoundTag legacy = data();
        if (legacy != null) tag.put("L", legacy);
    }

    /** The component's own data for a save. Never waits for a worker: a piece that is being built is saved as it was before this chunk, which marks its start changed. */
    private CompoundTag data() {
        LegacyStructureSource source = LegacyStructureRegistry.source(generator);
        if (building.tryLock()) {
            try {
                CompoundTag now = read(source);
                return now != null ? now : saved;
            } finally {
                building.unlock();
            }
        }
        CompoundTag before = saved;
        if (before != null) return before;
        CompoundTag now = read(source);
        before = saved; // there before the component changes: null means that nothing was built while it was read
        return before != null ? before : now;
    }

    /** The data the component has now, or null: not registered by its mod (laid out again from the seed), or not to be read. */
    private CompoundTag read(LegacyStructureSource source) {
        Object h = handle;
        if (h == null || source == null) return null;
        try {
            return source.save(h, startX, startZ);
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator, RandomSource random, BoundingBox box,
            ChunkPos chunkPos, BlockPos pos) {
        org.kylebeep.legacyconnector.core.ServerWork.enter(); // server work on a generation worker (see ServerWork)
        try {
            if (off) return;
            LegacyStructureRegistry.place(this, level, box, random.nextLong());
        } finally {
            org.kylebeep.legacyconnector.core.ServerWork.exit();
        }
    }

    /** Places the piece now (the mod asked for its structures in this chunk). */
    void placeNow(WorldGenLevel level, BoundingBox box, long seed) {
        if (off) return;
        LegacyStructureSource source = LegacyStructureRegistry.source(generator);
        if (source == null) return;
        Object h = resolve(source, level);
        if (h == null) {
            off = true;
            return;
        }
        boolean keep;
        // placed from inside a legacy generator's run (the mod's call): its blocks belong to this structure, not to the generator's
        var observed = LegacyGeneratorStructures.suspend();
        var scope = LegacyDimensionStructures.suspend();
        var file = LegacyStructureFiles.begin(level, source.id());
        try {
            // checked against the other modern structures like an in-place legacy generator (undone in this chunk when it builds into one)
            keep = InPlaceStructureGuard.guarded(level, generator, () -> build(source, h, level, box, seed));
        } catch (StoppedRun stop) {
            throw stop; // of the generator whose call placed this piece: no failure of the piece
        } catch (RuntimeException | Error e) {
            LegacyStructureRegistry.failed(generator, "placing a piece", LegacyStructureRegistry.contained(e));
            keep = false;
        } finally {
            LegacyStructureFiles.end(file);
            LegacyDimensionStructures.resume(scope);
            LegacyGeneratorStructures.resume(observed);
        }
        LegacyStructureFiles.keep(file, source.id(), level.getLevel().dimension().identifier() + " " + startX + " " + startZ);
        if (!keep) off = true;
        VillageBuildingMemory.changed(level, new ChunkPos(startX, startZ)); // what the component remembers is saved with its start
    }

    /** Builds one chunk's part, one chunk at a time. */
    private boolean build(LegacyStructureSource source, Object h, WorldGenLevel level, BoundingBox box, long seed) {
        boolean[] keep = new boolean[1];
        LegacyModLocks.generation(source.lock(), () -> {
            boolean mine = false;
            try {
                // whoever has it may want a lock of ours: a chunk built beside it is better than a world that stands still
                mine = building.tryLock(5, java.util.concurrent.TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            try {
                if (off) return; // given up in the chunk this one waited for
                CompoundTag now = mine ? read(source) : null;
                if (now != null) saved = now;
                keep[0] = source.place(h, level, box, seed);
                if (!keep[0]) off = true; // before the next chunk begins
            } finally {
                if (mine) building.unlock();
            }
        });
        return keep[0];
    }

    private Object resolve(LegacyStructureSource source, WorldGenLevel level) {
        if (handle != null) return handle;
        // the mod's lock first, as in build(): laying a start out again takes it, and the mod's own generator comes here with it in hand
        LegacyModLocks.generation(source.lock(), () -> readBack(source, level));
        return handle;
    }

    private void readBack(LegacyStructureSource source, WorldGenLevel level) {
        synchronized (this) {
            if (handle != null) return;
            Object h = null;
            CompoundTag legacy = saved;
            if (legacy != null) {
                try {
                    h = source.load(level, legacy);
                } catch (RuntimeException | LinkageError e) {
                    h = null;
                }
            }
            if (h == null) {
                h = LegacyStructureRegistry.relayout(source, level, startX, startZ, index);
                if (h != null) saved = null; // begun again
            }
            if (h != null) handle = h;
        }
    }
}
