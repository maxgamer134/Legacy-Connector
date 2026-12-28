package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.util.TriState;
import org.kylebeep.legacyconnector.v1_20_1.migrate.PlantSoil1201;
import org.spongepowered.asm.mixin.Mixin;

/**
 * What a plant asks of the block under it. The block answers first, as NeoForge's inherited method does; one without an answer is asked Forge's old question
 * when a translated mixin hooks it ({@link PlantSoil1201}).
 */
@Mixin(value = BlockState.class, priority = 100)
public abstract class BlockStateSoilLegacy1201Mixin {
    public TriState canSustainPlant(BlockGetter level, BlockPos pos, Direction facing, BlockState plant) {
        BlockState state = (BlockState) (Object) this;
        TriState answer = state.getBlock().canSustainPlant(state, level, pos, facing, plant);
        if (!answer.isDefault()) return answer;
        return !PlantSoil1201.hooked() ? answer : PlantSoil1201.ask((PlantSoil1201.Old) state.getBlock(), state, level, pos, facing, plant);
    }
}
