package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.entity.player.BonemealEvent;
import org.kylebeep.legacyconnector.util.LegacyCallers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * NeoForge's bone meal event asks the block whether it takes bone meal while it is made, and the game asks again after the event. Up to 1.20.1 a block was
 * asked once, after the event, and not at all when a listener had decided. For a block of a translated mod the event asks only when a listener wants to know.
 */
@Mixin(BonemealEvent.class)
public abstract class BonemealEventAsksLater1201Mixin {
    @Unique
    private BonemealableBlock legacyconnector$unasked;

    @WrapOperation(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/BonemealableBlock;"
            + "isValidBonemealTarget(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"),
            require = 0)
    private boolean legacyconnector$later(BonemealableBlock block, LevelReader level, BlockPos pos, BlockState state, Operation<Boolean> original) {
        if (!LegacyCallers.fromTranslatedJar(block.getClass())) return original.call(block, level, pos, state);
        legacyconnector$unasked = block;
        return false;
    }

    @ModifyReturnValue(method = "isValidBonemealTarget", at = @At("RETURN"), require = 0)
    private boolean legacyconnector$now(boolean valid) {
        if (legacyconnector$unasked == null) return valid;
        BonemealEvent self = (BonemealEvent) (Object) this;
        return legacyconnector$unasked.isValidBonemealTarget(self.getLevel(), self.getPos(), self.getState());
    }
}
