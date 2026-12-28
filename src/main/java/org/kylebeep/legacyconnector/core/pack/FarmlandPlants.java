package org.kylebeep.legacyconnector.core.pack;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

/**
 * Dry farmland stays farmland under a plant. From 1.7.10 to 1.20.1 Forge's farmland asked the block above whether it is an {@code IPlantable} the
 * farmland sustains; 1.21.1 asks the block tag {@code minecraft:maintains_farmland}, which knows nothing of the plants of older mods. They are asked
 * the old question once, on a field of one farmland block, and join the tag.
 */
public final class FarmlandPlants {
    private FarmlandPlants() {}

    /** A mod's plant on farmland. */
    @FunctionalInterface
    public interface Question {
        /** Whether the farmland at {@code soil} sustains the plant above it. */
        boolean sustained(BlockGetter field, BlockPos soil);
    }

    /** Farmland at the origin, air everywhere else. */
    private static final BlockGetter FIELD = new BlockGetter() {
        @Override
        public BlockEntity getBlockEntity(BlockPos pos) {
            return null;
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            return (pos.equals(BlockPos.ZERO) ? Blocks.FARMLAND : Blocks.AIR).defaultBlockState();
        }

        @Override
        public FluidState getFluidState(BlockPos pos) {
            return getBlockState(pos).getFluidState();
        }

        @Override
        public int getHeight() {
            return 16;
        }

        @Override
        public int getMinY() {
            return 0;
        }
    };

    /** Whether the plant keeps farmland; no when it can only say so in a real world. */
    public static boolean keeps(Question plant) {
        try {
            return plant.sustained(FIELD, BlockPos.ZERO);
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /** Puts the block into the tag. */
    public static void add(Map<String, Set<String>> tags, String id) {
        tags.computeIfAbsent(BlockTags.MAINTAINS_FARMLAND.location().toString(), k -> new LinkedHashSet<>()).add(id);
    }
}
