package org.kylebeep.legacyconnector;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.kylebeep.legacyconnector.core.ChunkViewAnchor;

/** Chunks that hold their legacy objects, as the game's do with the mixin {@code ChunkViewAnchorMixin}, which is not applied in a unit test. */
public final class AnchoredChunks {
    private AnchoredChunks() {}

    /** A chunk of the level in the middle of its generation, at 3, -2. */
    public static Generated generated(ServerLevel level, ChunkStatus status) throws ReflectiveOperationException {
        var chunk = Allocated.of(Generated.class);
        Allocated.set(chunk, ChunkAccess.class, "chunkPos", new ChunkPos(3, -2));
        Allocated.set(chunk, ChunkAccess.class, "levelHeightAccessor", level);
        Allocated.set(chunk, ProtoChunk.class, "status", status);
        return chunk;
    }

    /** A chunk in the world, at 3, -2. */
    public static Loaded loaded(ServerLevel level) throws ReflectiveOperationException {
        var chunk = Allocated.of(Loaded.class);
        Allocated.set(chunk, ChunkAccess.class, "chunkPos", new ChunkPos(3, -2));
        Allocated.set(chunk, ChunkAccess.class, "levelHeightAccessor", level);
        Allocated.set(chunk, LevelChunk.class, "level", level);
        chunk.loaded = true;
        return chunk;
    }

    public static final class Generated extends ProtoChunk implements ChunkViewAnchor {
        private volatile View old, newer;
        private volatile ChunkAccess loadedAs;

        private Generated() {
            super(null, null, null, null, null);
        }

        @Override
        public View mcc$anchoredView(int version) {
            return version == V1_7_10 ? old : newer;
        }

        @Override
        public void mcc$anchorView(int version, View view) {
            if (version == V1_7_10) old = view;
            else newer = view;
        }

        @Override
        public ChunkAccess mcc$loadedAs() {
            return loadedAs;
        }

        @Override
        public void mcc$loadedAs(ChunkAccess loaded) {
            loadedAs = loaded;
        }
    }

    public static final class Loaded extends LevelChunk implements ChunkViewAnchor {
        private volatile View old, newer;

        private Loaded() {
            super(null, null);
        }

        @Override
        public View mcc$anchoredView(int version) {
            return version == V1_7_10 ? old : newer;
        }

        @Override
        public void mcc$anchorView(int version, View view) {
            if (version == V1_7_10) old = view;
            else newer = view;
        }

        @Override
        public ChunkAccess mcc$loadedAs() {
            return null;
        }

        @Override
        public void mcc$loadedAs(ChunkAccess loaded) {
            throw new AssertionError("a loaded chunk becomes no other");
        }
    }
}
