package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_16_5.migrate.Hooks1165;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Forge 36 and older asked the block about the state ({@code hasTileEntity(state)}) wherever 1.21.1 asks the state for a block entity ({@link Hooks1165.StateTile}). */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class OldTileStateMixin {
    @Shadow
    protected abstract BlockState asState();

    @ModifyReturnValue(method = "hasBlockEntity", at = @At("RETURN"))
    private boolean legacyconnector$ofThisState(boolean has) {
        return has && asState().getBlock() instanceof Hooks1165.StateTile block ? block.hasTileEntity(asState()) : has;
    }
}
