package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LiquidBlock;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Coremod hook site (generic, {@code CoremodSitesEdits.LIQUID_MIX}): the head of 1.7.10's {@code BlockLiquid.func_149805_n}, which hardens lava beside water when
 * the fluid is placed and when a neighbour changes. A fluid a hook keeps flows on, as it did there.
 * Applied only when a coremod hooks that method ({@code LegacyMixinPlugin.ONLY_WITH_HOOK}).
 */
@CoremodHook
@Mixin(LiquidBlock.class)
public abstract class LiquidMixHook1710Mixin {
    @WrapOperation(method = {"onPlace", "neighborChanged"}, at = @At(value = "INVOKE",
            target = "Lnet/neoforged/neoforge/fluids/FluidInteractionRegistry;canInteract(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)Z"), require = 0)
    private boolean legacyconnector$coremodMix(Level level, BlockPos pos, Operation<Boolean> original) {
        return !CoremodSitesEdits.liquidKept(level, pos) && original.call(level, pos);
    }
}
