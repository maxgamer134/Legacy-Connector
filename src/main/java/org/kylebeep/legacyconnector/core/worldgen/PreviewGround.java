package org.kylebeep.legacyconnector.core.worldgen;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntFunction;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.ticks.ProtoChunkTicks;

/**
 * The chunks of one flat piece of throwaway land ({@link StructurePreviews}): made when a structure asks for them, and kept for the next one when it left
 * them as they were. A chunk anything was ever placed in is never used again, also when the block was taken away.
 */
final class PreviewGround {
    private final LevelHeightAccessor height;
    private final IntFunction<BlockState> fill;
    private final Holder<Biome> biome;
    private final Registry<Biome> biomes;
    private final Map<ChunkPos, ProtoChunk> unused = new ConcurrentHashMap<>();

    /** {@code fill}: the block of a whole section, by the section's lowest y. */
    PreviewGround(LevelHeightAccessor height, IntFunction<BlockState> fill, Holder<Biome> biome, Registry<Biome> biomes) {
        this.height = height;
        this.fill = fill;
        this.biome = biome;
        this.biomes = biomes;
    }

    /** The block at that height, everywhere. */
    BlockState at(int y) {
        return fill.apply(y & ~15);
    }

    /** An untouched chunk, the caller's until {@link #giveBack}. */
    ProtoChunk take(ChunkPos pos) {
        ProtoChunk chunk = unused.remove(pos);
        return chunk != null ? chunk : make(pos);
    }

    void giveBack(ProtoChunk chunk) {
        if (!untouched(chunk)) return;
        // what a mod keeps by the legacy object of this picture's chunk is not the next one's
        if (chunk instanceof org.kylebeep.legacyconnector.core.ChunkViewAnchor anchor)
            for (int i = 0; i < org.kylebeep.legacyconnector.core.ChunkViewAnchor.VERSIONS; i++) anchor.mcc$anchorView(i, null);
        unused.put(chunk.getPos(), chunk);
    }

    private ProtoChunk make(ChunkPos pos) {
        LevelChunkSection[] sections = new LevelChunkSection[height.getSectionsCount()];
        for (int i = 0; i < sections.length; i++) {
            sections[i] = new LevelChunkSection(new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, fill(i), PalettedContainer.Strategy.SECTION_STATES),
                    new PalettedContainer<>(biomes.asHolderIdMap(), biome, PalettedContainer.Strategy.SECTION_BIOMES));
        }
        ProtoChunk chunk = new ProtoChunk(pos, UpgradeData.EMPTY, sections, new ProtoChunkTicks<>(), new ProtoChunkTicks<>(), height, biomes, null);
        chunk.setPersistedStatus(ChunkStatus.CARVERS);
        return chunk;
    }

    private BlockState fill(int section) {
        return fill.apply(height.getSectionYFromSectionIndex(section) << 4);
    }

    /** Whether a chunk is as {@link #make} made it. A section's list of blocks keeps every block that was ever set in it. */
    private boolean untouched(ProtoChunk chunk) {
        if (!chunk.getBlockEntities().isEmpty() || !chunk.getBlockEntityNbts().isEmpty() || !chunk.getEntities().isEmpty() || chunk.hasAttachments()
                || !chunk.getAllStarts().isEmpty() || !chunk.getAllReferences().isEmpty() || chunk.getBlockTicks().count() > 0 || chunk.getFluidTicks().count() > 0
                || chunk.getPersistedStatus() != ChunkStatus.CARVERS) return false;
        for (var marked : chunk.getPostProcessing()) if (marked != null) return false;
        LevelChunkSection[] sections = chunk.getSections();
        for (int i = 0; i < sections.length; i++) {
            BlockState block = fill(i);
            if (sections[i].maybeHas(s -> s != block) || sections[i].getBiomes().maybeHas(b -> b != biome)) return false;
        }
        return true;
    }

    @Override
    public String toString() {
        return fill.apply(StructurePreviews.SURFACE - 1 & ~15).toString();
    }
}
