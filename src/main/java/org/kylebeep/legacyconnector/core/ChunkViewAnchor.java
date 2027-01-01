package org.kylebeep.legacyconnector.core;

import java.util.function.Function;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;

/**
 * Implemented by every chunk of the game (mixin {@code ChunkViewAnchorMixin}): holds the legacy {@code Chunk} of the chunk for as long as the chunk lives, one for
 * each old version. 1.7.10 and 1.12.2 had one Chunk object for a chunk, from its generator or its file to its unload event and the save after it, and mods keep
 * maps by that object: what a generator left for a chunk, written at the save and taken out at the unload, or lists of the blocks that reach into another chunk. With
 * an object made anew for each question nothing was found again: the data was not saved, and the map kept every chunk ever generated.
 *
 * <p>The game makes a new chunk out of a generated one ({@code LevelChunk(level, proto, ...)}); the legacy object goes over to it ({@link #promoted}).
 *
 * <p>Who holds what: the chunk holds its legacy object and that one its chunk, nothing else of the layer holds either past the unload. So both go together as soon as the
 * game and the mods let go. The generated chunk also leads to the loaded one, never the other way.
 */
public interface ChunkViewAnchor {
    int V1_7_10 = 0, V1_12_2 = 1, VERSIONS = 2;

    /** What a legacy {@code Chunk} hears of the chunk it stands for. */
    interface View {
        /** The generated chunk is a loaded one now, and this is its object. Runs under the generated chunk's lock: it takes no other but its own and calls no mod. */
        void mcc$promoted(ChunkAccess loaded);
    }

    /** The legacy chunk of a version, or null while nobody has asked for it. */
    View mcc$anchoredView(int version);

    void mcc$anchorView(int version, View view);

    /** The loaded chunk that was made out of this generated one, or null. */
    ChunkAccess mcc$loadedAs();

    void mcc$loadedAs(ChunkAccess loaded);

    /**
     * The chunk itself: a loaded one is handed to the generators of its neighbours in a wrapping, and one of them may still hold the generated chunk it was made
     * out of.
     */
    static ChunkAccess chunkOf(ChunkAccess access) {
        ChunkAccess chunk = access instanceof ImposterProtoChunk wrapping ? wrapping.getWrapped() : access;
        ChunkAccess loaded = chunk instanceof ChunkViewAnchor anchor ? anchor.mcc$loadedAs() : null;
        return loaded == null ? chunk : loaded;
    }

    /** The one legacy chunk of {@code chunk} ({@link #chunkOf}), made on first use. */
    static View view(ChunkAccess chunk, int version, Function<ChunkAccess, ? extends View> make) {
        if (!(chunk instanceof ChunkViewAnchor anchor)) return make.apply(chunk);
        View known = anchor.mcc$anchoredView(version);
        if (known != null) return known;
        ChunkAccess loaded;
        synchronized (chunk) { // generation workers and the server thread may ask at once; making one asks nothing
            known = anchor.mcc$anchoredView(version);
            if (known != null) return known;
            loaded = anchor.mcc$loadedAs();
            if (loaded == null) {
                anchor.mcc$anchorView(version, known = make.apply(chunk));
                return known;
            }
        }
        return view(loaded, version, make); // it became a loaded chunk since the caller looked, and nobody had asked for its object yet
    }

    /** {@code loaded} was made out of {@code generated}. */
    static void promoted(ChunkAccess generated, ChunkAccess loaded) {
        if (!(generated instanceof ChunkViewAnchor from) || !(loaded instanceof ChunkViewAnchor to)) return;
        synchronized (generated) {
            for (int i = 0; i < VERSIONS; i++) {
                View view = from.mcc$anchoredView(i);
                if (view == null) continue;
                view.mcc$promoted(loaded);
                to.mcc$anchorView(i, view);
            }
            from.mcc$loadedAs(loaded);
        }
    }
}
