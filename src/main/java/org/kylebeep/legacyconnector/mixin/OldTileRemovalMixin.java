package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_16_5.migrate.Hooks1165;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Forge 36's {@code onRemove} also takes the block entity away when the same block changes to a state without one ({@link Hooks1165.StateTile}). */
@Mixin(BlockBehaviour.class)
public abstract class OldTileRemovalMixin {
    @ModifyExpressionValue(method = "onRemove",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;is(Lnet/minecraft/world/level/block/Block;)Z"))
    private boolean legacyconnector$sameWithTile(boolean same, @Local(argsOnly = true, ordinal = 1) BlockState now) {
        return same && !Hooks1165.StateTile.lost(now);
    }
}
