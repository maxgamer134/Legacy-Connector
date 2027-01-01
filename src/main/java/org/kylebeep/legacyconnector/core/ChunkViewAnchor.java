package org.kylebeep.legacyconnector.core;

/**
 * Implemented by every {@code LevelChunk} (mixin {@code LevelChunkViewAnchorMixin}): holds the legacy {@code Chunk} view of the chunk for as long as the
 * chunk lives. 1.7.10 had one Chunk object per loaded chunk and mods keep weak maps keyed by it (MalisisCore's lists of blocks reaching into other
 * chunks' cells); a view built anew per call was collected and took its entry with it.
 */
public interface ChunkViewAnchor {
    Object mcc$anchoredView();

    void mcc$anchorView(Object view);

    /** 1.12.2's view of a server's chunk. A client's lies with the chunk's capabilities. */
    Object mcc$anchoredView1122();

    void mcc$anchorView1122(Object view);
}
