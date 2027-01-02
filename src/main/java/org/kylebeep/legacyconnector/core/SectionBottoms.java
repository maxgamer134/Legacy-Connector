package org.kylebeep.legacyconnector.core;

import net.minecraft.world.level.chunk.LevelChunkSection;

/**
 * The bottom block y of a chunk section. Legacy sections knew it ({@code bottomBlockY()}, removed in 1.20); a 1.21.1 section does not, only the chunk's
 * index of it. A chunk records it on each of its sections when it is made (mixin {@code ChunkAccessSectionBottomMixin}): a chunk keeps the same section
 * objects for its life (1.21.1 {@code ChunkAccess.sections} is final, and the full chunk takes over the proto chunk's array), so the value stays right.
 */
public final class SectionBottoms {
    private SectionBottoms() {}

    /** Answers {@link Integer#MIN_VALUE} for a section no chunk owns. Implemented by every {@link LevelChunkSection} (mixin). */
    public interface Holder {
        int legacyconnector$bottomBlockY();

        void legacyconnector$setBottomBlockY(int y);

        /** How many blocks of the section are not air (its own count). */
        int legacyconnector$filledBlocks();
    }

    public static void set(LevelChunkSection section, int bottomY) {
        if (section instanceof Holder h) h.legacyconnector$setBottomBlockY(bottomY);
    }

    /** The section's bottom block y, or {@link Integer#MIN_VALUE} when no chunk or legacy constructor gave it one. */
    public static int get(LevelChunkSection section) {
        return section instanceof Holder h ? h.legacyconnector$bottomBlockY() : Integer.MIN_VALUE;
    }
}
