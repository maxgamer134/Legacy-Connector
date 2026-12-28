package org.kylebeep.legacyconnector.v1_16_5.world;

import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.UpgradeData;

/**
 * A mod's own chunk class of 1.16, which implemented the chunk interface {@code IChunk}; 1.17 made the chunk ({@code ChunkAccess}) an abstract
 * class. The loader ({@code StageInterfaces.adopt}, the {@code mc-uninterfaces.txt} row) makes such a class extend this one: what 1.16 mods wrote this way are wrappers of another chunk
 * (a view that changes a few answers and forwards the rest), so every method of the chunk forwards to the chunk the mod's constructor was given, its
 * first chunk parameter, and the mod's own methods override them as before. The sections are the wrapped chunk's own. A class that wraps no chunk
 * keeps the chunk's own state for what it does not override itself.
 *
 * <p>Generated from 1.21.1's {@code ChunkAccess}: every public method that is not static or final.
 */
@SuppressWarnings("removal")
public abstract class ChunkDelegate1165 extends ChunkAccess {
    private static final LevelHeightAccessor NONE = LevelHeightAccessor.create(0, 0);

    /** The chunk the mod's class wraps, or null. */
    private final ChunkAccess delegate;

    protected ChunkDelegate1165(ChunkAccess wrapped) {
        super(wrapped == null ? ChunkPos.ZERO : wrapped.getPos(), wrapped == null ? UpgradeData.EMPTY : wrapped.getUpgradeData(),
                wrapped == null ? NONE : wrapped, null, wrapped == null ? 0 : wrapped.getInhabitedTime(),
                wrapped == null ? null : wrapped.getSections(), wrapped == null ? null : wrapped.getBlendingData());
        this.delegate = wrapped;
    }

    /** For a class that wraps no chunk (its constructor takes none). */
    protected ChunkDelegate1165() {
        this(null);
    }

    /** The chunk this one wraps, or null. */
    public final ChunkAccess legacyDelegate() {
        return delegate;
    }

    @Override
    public net.minecraft.world.level.gameevent.GameEventListenerRegistry getListenerRegistry(int a0) {
        if (delegate == null) return super.getListenerRegistry(a0);
        return delegate.getListenerRegistry(a0);
    }

    @Override
    public net.minecraft.world.level.block.state.BlockState setBlockState(net.minecraft.core.BlockPos a0, net.minecraft.world.level.block.state.BlockState a1, boolean a2) {
        if (delegate == null) throw new UnsupportedOperationException("setBlockState of a chunk that wraps none");
        return delegate.setBlockState(a0, a1, a2 ? 64 : 0);
    }

    @Override
    public void setBlockEntity(net.minecraft.world.level.block.entity.BlockEntity a0) {
        if (delegate == null) throw new UnsupportedOperationException("setBlockEntity of a chunk that wraps none");
        delegate.setBlockEntity(a0);
    }

    @Override
    public void addEntity(net.minecraft.world.entity.Entity a0) {
        if (delegate == null) throw new UnsupportedOperationException("addEntity of a chunk that wraps none");
        delegate.addEntity(a0);
    }

    @Override
    public int getHighestFilledSectionIndex() {
        if (delegate == null) return super.getHighestFilledSectionIndex();
        return delegate.getHighestFilledSectionIndex();
    }

    @Override
    public int getHighestSectionPosition() {
        if (delegate == null) return super.getHighestSectionPosition();
        return delegate.getHighestSectionPosition();
    }

    @Override
    public java.util.Set<net.minecraft.core.BlockPos> getBlockEntitiesPos() {
        if (delegate == null) return super.getBlockEntitiesPos();
        return delegate.getBlockEntitiesPos();
    }

    @Override
    public net.minecraft.world.level.chunk.LevelChunkSection[] getSections() {
        if (delegate == null) return super.getSections();
        return delegate.getSections();
    }

    @Override
    public net.minecraft.world.level.chunk.LevelChunkSection getSection(int a0) {
        if (delegate == null) return super.getSection(a0);
        return delegate.getSection(a0);
    }

    @Override
    public java.util.Collection<java.util.Map.Entry<net.minecraft.world.level.levelgen.Heightmap.Types, net.minecraft.world.level.levelgen.Heightmap>> getHeightmaps() {
        if (delegate == null) return super.getHeightmaps();
        return delegate.getHeightmaps();
    }

    @Override
    public void setHeightmap(net.minecraft.world.level.levelgen.Heightmap.Types a0, long[] a1) {
        if (delegate == null) { super.setHeightmap(a0, a1); return; }
        delegate.setHeightmap(a0, a1);
    }

    @Override
    public net.minecraft.world.level.levelgen.Heightmap getOrCreateHeightmapUnprimed(net.minecraft.world.level.levelgen.Heightmap.Types a0) {
        if (delegate == null) return super.getOrCreateHeightmapUnprimed(a0);
        return delegate.getOrCreateHeightmapUnprimed(a0);
    }

    @Override
    public boolean hasPrimedHeightmap(net.minecraft.world.level.levelgen.Heightmap.Types a0) {
        if (delegate == null) return super.hasPrimedHeightmap(a0);
        return delegate.hasPrimedHeightmap(a0);
    }

    @Override
    public int getHeight(net.minecraft.world.level.levelgen.Heightmap.Types a0, int a1, int a2) {
        if (delegate == null) return super.getHeight(a0, a1, a2);
        return delegate.getHeight(a0, a1, a2);
    }

    @Override
    public net.minecraft.world.level.ChunkPos getPos() {
        if (delegate == null) return super.getPos();
        return delegate.getPos();
    }

    @Override
    public net.minecraft.world.level.levelgen.structure.StructureStart getStartForStructure(net.minecraft.world.level.levelgen.structure.Structure a0) {
        if (delegate == null) return super.getStartForStructure(a0);
        return delegate.getStartForStructure(a0);
    }

    @Override
    public void setStartForStructure(net.minecraft.world.level.levelgen.structure.Structure a0, net.minecraft.world.level.levelgen.structure.StructureStart a1) {
        if (delegate == null) { super.setStartForStructure(a0, a1); return; }
        delegate.setStartForStructure(a0, a1);
    }

    @Override
    public java.util.Map<net.minecraft.world.level.levelgen.structure.Structure, net.minecraft.world.level.levelgen.structure.StructureStart> getAllStarts() {
        if (delegate == null) return super.getAllStarts();
        return delegate.getAllStarts();
    }

    @Override
    public void setAllStarts(java.util.Map<net.minecraft.world.level.levelgen.structure.Structure, net.minecraft.world.level.levelgen.structure.StructureStart> a0) {
        if (delegate == null) { super.setAllStarts(a0); return; }
        delegate.setAllStarts(a0);
    }

    @Override
    public it.unimi.dsi.fastutil.longs.LongSet getReferencesForStructure(net.minecraft.world.level.levelgen.structure.Structure a0) {
        if (delegate == null) return super.getReferencesForStructure(a0);
        return delegate.getReferencesForStructure(a0);
    }

    @Override
    public void addReferenceForStructure(net.minecraft.world.level.levelgen.structure.Structure a0, long a1) {
        if (delegate == null) { super.addReferenceForStructure(a0, a1); return; }
        delegate.addReferenceForStructure(a0, a1);
    }

    @Override
    public java.util.Map<net.minecraft.world.level.levelgen.structure.Structure, it.unimi.dsi.fastutil.longs.LongSet> getAllReferences() {
        if (delegate == null) return super.getAllReferences();
        return delegate.getAllReferences();
    }

    @Override
    public void setAllReferences(java.util.Map<net.minecraft.world.level.levelgen.structure.Structure, it.unimi.dsi.fastutil.longs.LongSet> a0) {
        if (delegate == null) { super.setAllReferences(a0); return; }
        delegate.setAllReferences(a0);
    }

    @Override
    public boolean isYSpaceEmpty(int a0, int a1) {
        if (delegate == null) return super.isYSpaceEmpty(a0, a1);
        return delegate.isYSpaceEmpty(a0, a1);
    }

    @Override
    public boolean isSectionEmpty(int a0) {
        if (delegate == null) return super.isSectionEmpty(a0);
        return delegate.isSectionEmpty(a0);
    }

    @Override
    public void setUnsaved(boolean a0) {
        if (delegate == null) { super.setUnsaved(a0); return; }
        delegate.setUnsaved(a0);
    }

    @Override
    public boolean isUnsaved() {
        if (delegate == null) return super.isUnsaved();
        return delegate.isUnsaved();
    }

    @Override
    public net.minecraft.world.level.chunk.status.ChunkStatus getPersistedStatus() {
        if (delegate == null) throw new UnsupportedOperationException("getPersistedStatus of a chunk that wraps none");
        return delegate.getPersistedStatus();
    }

    @Override
    public net.minecraft.world.level.chunk.status.ChunkStatus getHighestGeneratedStatus() {
        if (delegate == null) return super.getHighestGeneratedStatus();
        return delegate.getHighestGeneratedStatus();
    }

    @Override
    public void removeBlockEntity(net.minecraft.core.BlockPos a0) {
        if (delegate == null) throw new UnsupportedOperationException("removeBlockEntity of a chunk that wraps none");
        delegate.removeBlockEntity(a0);
    }

    @Override
    public void markPosForPostprocessing(net.minecraft.core.BlockPos a0) {
        if (delegate == null) { super.markPosForPostprocessing(a0); return; }
        delegate.markPosForPostprocessing(a0);
    }

    @Override
    public it.unimi.dsi.fastutil.shorts.ShortList[] getPostProcessing() {
        if (delegate == null) return super.getPostProcessing();
        return delegate.getPostProcessing();
    }

    @Override
    public void addPackedPostProcess(short a0, int a1) {
        if (delegate == null) { super.addPackedPostProcess(a0, a1); return; }
        delegate.addPackedPostProcess(a0, a1);
    }

    @Override
    public void setBlockEntityNbt(net.minecraft.nbt.CompoundTag a0) {
        if (delegate == null) { super.setBlockEntityNbt(a0); return; }
        delegate.setBlockEntityNbt(a0);
    }

    @Override
    public net.minecraft.nbt.CompoundTag getBlockEntityNbt(net.minecraft.core.BlockPos a0) {
        if (delegate == null) return super.getBlockEntityNbt(a0);
        return delegate.getBlockEntityNbt(a0);
    }

    @Override
    public net.minecraft.nbt.CompoundTag getBlockEntityNbtForSaving(net.minecraft.core.BlockPos a0, net.minecraft.core.HolderLookup.Provider a1) {
        if (delegate == null) throw new UnsupportedOperationException("getBlockEntityNbtForSaving of a chunk that wraps none");
        return delegate.getBlockEntityNbtForSaving(a0, a1);
    }

    @Override
    public void findBlocks(java.util.function.Predicate<net.minecraft.world.level.block.state.BlockState> a0, java.util.function.BiConsumer<net.minecraft.core.BlockPos, net.minecraft.world.level.block.state.BlockState> a1) {
        if (delegate == null) { super.findBlocks(a0, a1); return; }
        delegate.findBlocks(a0, a1);
    }

    @Override
    public void findBlocks(java.util.function.BiPredicate<net.minecraft.world.level.block.state.BlockState, net.minecraft.core.BlockPos> a0, java.util.function.BiConsumer<net.minecraft.core.BlockPos, net.minecraft.world.level.block.state.BlockState> a1) {
        if (delegate == null) { super.findBlocks(a0, a1); return; }
        delegate.findBlocks(a0, a1);
    }

    @Override
    public void findBlocks(java.util.function.Predicate<net.minecraft.world.level.block.state.BlockState> a0, java.util.function.BiPredicate<net.minecraft.world.level.block.state.BlockState, net.minecraft.core.BlockPos> a1, java.util.function.BiConsumer<net.minecraft.core.BlockPos, net.minecraft.world.level.block.state.BlockState> a2) {
        if (delegate == null) { super.findBlocks(a0, a1, a2); return; }
        delegate.findBlocks(a0, a1, a2);
    }

    @Override
    public net.minecraft.world.ticks.TickContainerAccess<net.minecraft.world.level.block.Block> getBlockTicks() {
        if (delegate == null) throw new UnsupportedOperationException("getBlockTicks of a chunk that wraps none");
        return delegate.getBlockTicks();
    }

    @Override
    public net.minecraft.world.ticks.TickContainerAccess<net.minecraft.world.level.material.Fluid> getFluidTicks() {
        if (delegate == null) throw new UnsupportedOperationException("getFluidTicks of a chunk that wraps none");
        return delegate.getFluidTicks();
    }

    @Override
    public net.minecraft.world.level.chunk.ChunkAccess.TicksToSave getTicksForSerialization() {
        if (delegate == null) throw new UnsupportedOperationException("getTicksForSerialization of a chunk that wraps none");
        return delegate.getTicksForSerialization();
    }

    @Override
    public net.minecraft.world.level.chunk.UpgradeData getUpgradeData() {
        if (delegate == null) return super.getUpgradeData();
        return delegate.getUpgradeData();
    }

    @Override
    public boolean isOldNoiseGeneration() {
        if (delegate == null) return super.isOldNoiseGeneration();
        return delegate.isOldNoiseGeneration();
    }

    @Override
    public net.minecraft.world.level.levelgen.blending.BlendingData getBlendingData() {
        if (delegate == null) return super.getBlendingData();
        return delegate.getBlendingData();
    }

    @Override
    public void setBlendingData(net.minecraft.world.level.levelgen.blending.BlendingData a0) {
        if (delegate == null) { super.setBlendingData(a0); return; }
        delegate.setBlendingData(a0);
    }

    @Override
    public long getInhabitedTime() {
        if (delegate == null) return super.getInhabitedTime();
        return delegate.getInhabitedTime();
    }

    @Override
    public void incrementInhabitedTime(long a0) {
        if (delegate == null) { super.incrementInhabitedTime(a0); return; }
        delegate.incrementInhabitedTime(a0);
    }

    @Override
    public void setInhabitedTime(long a0) {
        if (delegate == null) { super.setInhabitedTime(a0); return; }
        delegate.setInhabitedTime(a0);
    }

    @Override
    public boolean isLightCorrect() {
        if (delegate == null) return super.isLightCorrect();
        return delegate.isLightCorrect();
    }

    @Override
    public void setLightCorrect(boolean a0) {
        if (delegate == null) { super.setLightCorrect(a0); return; }
        delegate.setLightCorrect(a0);
    }

    @Override
    public int getMinY() {
        if (delegate == null) return super.getMinY();
        return delegate.getMinY();
    }

    @Override
    public int getHeight() {
        if (delegate == null) return super.getHeight();
        return delegate.getHeight();
    }

    @Override
    public net.minecraft.world.level.levelgen.NoiseChunk getOrCreateNoiseChunk(java.util.function.Function<net.minecraft.world.level.chunk.ChunkAccess, net.minecraft.world.level.levelgen.NoiseChunk> a0) {
        if (delegate == null) return super.getOrCreateNoiseChunk(a0);
        return delegate.getOrCreateNoiseChunk(a0);
    }

    @Override
    public net.minecraft.world.level.biome.BiomeGenerationSettings carverBiome(java.util.function.Supplier<net.minecraft.world.level.biome.BiomeGenerationSettings> a0) {
        if (delegate == null) return super.carverBiome(a0);
        return delegate.carverBiome(a0);
    }

    @Override
    public net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> getNoiseBiome(int a0, int a1, int a2) {
        if (delegate == null) return super.getNoiseBiome(a0, a1, a2);
        return delegate.getNoiseBiome(a0, a1, a2);
    }

    @Override
    public void fillBiomesFromNoise(net.minecraft.world.level.biome.BiomeResolver a0, net.minecraft.world.level.biome.Climate.Sampler a1) {
        if (delegate == null) { super.fillBiomesFromNoise(a0, a1); return; }
        delegate.fillBiomesFromNoise(a0, a1);
    }

    @Override
    public boolean hasAnyStructureReferences() {
        if (delegate == null) return super.hasAnyStructureReferences();
        return delegate.hasAnyStructureReferences();
    }

    @Override
    public net.minecraft.world.level.levelgen.BelowZeroRetrogen getBelowZeroRetrogen() {
        if (delegate == null) return super.getBelowZeroRetrogen();
        return delegate.getBelowZeroRetrogen();
    }

    @Override
    public boolean isUpgrading() {
        if (delegate == null) return super.isUpgrading();
        return delegate.isUpgrading();
    }

    @Override
    public net.minecraft.world.level.LevelHeightAccessor getHeightAccessorForGeneration() {
        if (delegate == null) return super.getHeightAccessorForGeneration();
        return delegate.getHeightAccessorForGeneration();
    }

    @Override
    public void initializeLightSources() {
        if (delegate == null) { super.initializeLightSources(); return; }
        delegate.initializeLightSources();
    }

    @Override
    public net.minecraft.world.level.lighting.ChunkSkyLightSources getSkyLightSources() {
        if (delegate == null) return super.getSkyLightSources();
        return delegate.getSkyLightSources();
    }

    @Override
    public boolean hasAttachments() {
        if (delegate == null) return super.hasAttachments();
        return delegate.hasAttachments();
    }

    @Override
    public boolean hasData(net.neoforged.neoforge.attachment.AttachmentType<?> a0) {
        if (delegate == null) return super.hasData(a0);
        return delegate.hasData(a0);
    }

    @Override
    public <T> T getData(net.neoforged.neoforge.attachment.AttachmentType<T> a0) {
        if (delegate == null) return super.getData(a0);
        return delegate.getData(a0);
    }

    @Override
    public <T> T getExistingDataOrNull(net.neoforged.neoforge.attachment.AttachmentType<T> a0) {
        if (delegate == null) return super.getExistingDataOrNull(a0);
        return delegate.getExistingDataOrNull(a0);
    }

    @Override
    public <T> T setData(net.neoforged.neoforge.attachment.AttachmentType<T> a0, T a1) {
        if (delegate == null) return super.setData(a0, a1);
        return delegate.setData(a0, a1);
    }

    @Override
    public <T> T removeData(net.neoforged.neoforge.attachment.AttachmentType<T> a0) {
        if (delegate == null) return super.removeData(a0);
        return delegate.removeData(a0);
    }

    @Override
    public net.neoforged.neoforge.attachment.AttachmentHolder.AsField getAttachmentHolder() {
        if (delegate == null) return super.getAttachmentHolder();
        return delegate.getAttachmentHolder();
    }

    @Override
    public net.minecraft.world.level.Level getLevel() {
        if (delegate == null) return super.getLevel();
        return delegate.getLevel();
    }

    @Override
    public net.minecraft.world.level.block.entity.BlockEntity getBlockEntity(net.minecraft.core.BlockPos a0) {
        if (delegate == null) throw new UnsupportedOperationException("getBlockEntity of a chunk that wraps none");
        return delegate.getBlockEntity(a0);
    }

    @Override
    public net.minecraft.world.level.block.state.BlockState getBlockState(net.minecraft.core.BlockPos a0) {
        if (delegate == null) throw new UnsupportedOperationException("getBlockState of a chunk that wraps none");
        return delegate.getBlockState(a0);
    }

    @Override
    public net.minecraft.world.level.material.FluidState getFluidState(net.minecraft.core.BlockPos a0) {
        if (delegate == null) throw new UnsupportedOperationException("getFluidState of a chunk that wraps none");
        return delegate.getFluidState(a0);
    }
}
