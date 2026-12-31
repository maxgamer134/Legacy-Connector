package org.kylebeep.legacyconnector.core.worldgen;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.lang.invoke.VarHandle;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import org.kylebeep.legacyconnector.mixin.ChunkStructuresAccess;

/**
 * Puts a structure start or a reference into a chunk whose own structure steps are long done. The game never does that, and reads the starts of the
 * chunks up to eight away while it notes a chunk's references. Where chunks are made in parallel that happens on another thread at the same moment, and a
 * plain map that changes under its reader throws or loses an entry. So the map is never changed: a copy with the new entry takes its place, and a reader
 * keeps the one it has.
 */
final class StructureMarks {
    private StructureMarks() {}

    static void start(ChunkAccess chunk, Structure structure, StructureStart start) {
        if (!(chunk instanceof ImposterProtoChunk)) putStart((ChunkStructuresAccess) chunk, structure, start);
        chunk.setStartForStructure(structure, start); // finds the entry there: marks the chunk as changed, and what else the chunk's class does
    }

    static void reference(ChunkAccess chunk, Structure structure, long reference) {
        if (!(chunk instanceof ImposterProtoChunk)) putReference((ChunkStructuresAccess) chunk, structure, reference);
        chunk.addReferenceForStructure(structure, reference);
    }

    static void putStart(ChunkStructuresAccess chunk, Structure structure, StructureStart start) {
        synchronized (chunk) {
            Map<Structure, StructureStart> starts = new HashMap<>(chunk.legacyconnector$starts());
            starts.put(structure, start);
            VarHandle.releaseFence(); // whoever sees the new map sees what is in it
            chunk.legacyconnector$setStarts(starts);
        }
    }

    static void putReference(ChunkStructuresAccess chunk, Structure structure, long reference) {
        synchronized (chunk) {
            Map<Structure, LongSet> references = new HashMap<>(chunk.legacyconnector$references());
            LongSet before = references.get(structure);
            LongSet all = before == null ? new LongOpenHashSet() : new LongOpenHashSet(before);
            all.add(reference);
            references.put(structure, all);
            VarHandle.releaseFence();
            chunk.legacyconnector$setReferences(references);
        }
    }
}
