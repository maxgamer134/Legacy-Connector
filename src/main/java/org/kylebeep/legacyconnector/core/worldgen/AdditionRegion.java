package org.kylebeep.legacyconnector.core.worldgen;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.ticks.BlackholeTickAccess;
import net.minecraft.world.ticks.LevelTickAccess;
import net.minecraft.world.ticks.WorldGenTickAccess;

/**
 * The generation region {@link NetherAdditions} work in: only its centre takes blocks. One set beside it stays in the region's own memory, so a feature finds what it
 * has built itself, and goes with the next feature; the chunk there gets it when its own additions are made. Ore veins ask {@link #ensureCanWrite} and leave it out.
 */
final class AdditionRegion extends WorldGenRegion {
    private final Holder<Biome> nether;
    private final Map<BlockPos, BlockState> beside = new HashMap<>();
    private final LevelTickAccess<Block> blockTicks;
    private final LevelTickAccess<Fluid> fluidTicks;

    AdditionRegion(WorldGenRegion held, ChunkAccess centre, Holder<Biome> nether) {
        super(held.getLevel(), held.cache, PopulationOrder.stepAround(held, centre), centre);
        this.nether = nether;
        blockTicks = new WorldGenTickAccess<>(pos -> inside(pos) ? centre.getBlockTicks() : BlackholeTickAccess.emptyContainer());
        fluidTicks = new WorldGenTickAccess<>(pos -> inside(pos) ? centre.getFluidTicks() : BlackholeTickAccess.emptyContainer());
    }

    /** The next feature or structure starts; {@code what} names it should it crash. */
    void next(Supplier<String> what) {
        beside.clear();
        setCurrentlyGenerating(what);
    }

    private boolean inside(BlockPos pos) {
        return pos.getX() >> 4 == getCenter().x && pos.getZ() >> 4 == getCenter().z;
    }

    @Override
    public BlockState getBlockState(BlockPos pos) {
        if (!beside.isEmpty()) {
            BlockState own = beside.get(pos);
            if (own != null) return own;
        }
        return super.getBlockState(pos);
    }

    @Override
    public FluidState getFluidState(BlockPos pos) {
        return getBlockState(pos).getFluidState();
    }

    @Override
    public BlockEntity getBlockEntity(BlockPos pos) {
        return inside(pos) || !beside.containsKey(pos) ? super.getBlockEntity(pos) : null;
    }

    @Override
    public boolean ensureCanWrite(BlockPos pos) {
        return inside(pos) && super.ensureCanWrite(pos);
    }

    @Override
    public boolean setBlock(BlockPos pos, BlockState state, int flags, int limit) {
        if (inside(pos)) return super.setBlock(pos, state, flags, limit);
        if (getCenter().getChessboardDistance(pos.getX() >> 4, pos.getZ() >> 4) > 1 || isOutsideBuildHeight(pos)) return false;
        beside.put(pos.immutable(), state);
        return true;
    }

    @Override
    public boolean addFreshEntity(Entity entity) {
        return inside(entity.blockPosition()) && super.addFreshEntity(entity);
    }

    @Override
    public LevelTickAccess<Block> getBlockTicks() {
        return blockTicks;
    }

    @Override
    public LevelTickAccess<Fluid> getFluidTicks() {
        return fluidTicks;
    }

    /** Two chunks off no biome needs to stand yet, where the region would throw: a feature that starts beside the centre may ask that far. */
    @Override
    public Holder<Biome> getNoiseBiome(int quartX, int quartY, int quartZ) {
        boolean near = getCenter().getChessboardDistance(QuartPos.toSection(quartX), QuartPos.toSection(quartZ)) <= 1;
        return near ? super.getNoiseBiome(quartX, quartY, quartZ) : nether;
    }
}
