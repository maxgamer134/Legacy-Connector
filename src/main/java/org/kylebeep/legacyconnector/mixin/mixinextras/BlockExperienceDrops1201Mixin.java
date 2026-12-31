package org.kylebeep.legacyconnector.mixin.mixinextras;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import org.kylebeep.legacyconnector.v1_20_1.migrate.BlockExperience1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The experience among the drops of a translated mod's block, as Forge came by it ({@link BlockExperience1201}). */
@Mixin(value = BlockDropsEvent.class, remap = false)
public abstract class BlockExperienceDrops1201Mixin {
    @WrapOperation(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;getExpDrop(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)I"),
            require = 0)
    private int legacyconnector$experience(BlockState state, LevelAccessor level, BlockPos pos, BlockEntity blockEntity, Entity breaker, ItemStack tool,
            Operation<Integer> original) {
        return BlockExperience1201.ofDrops(state, level, pos, blockEntity, breaker, tool, () -> original.call(state, level, pos, blockEntity, breaker, tool));
    }
}
