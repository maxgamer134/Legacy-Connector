package org.kylebeep.legacyconnector.mixin.mixinextras;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.Map;
import java.util.function.BiConsumer;
import net.minecraft.client.resources.model.BlockStateModelLoader;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import org.kylebeep.legacyconnector.v1_16_5.client.StaticDefinitions1165;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 1.16-1.18's {@code ModelBakery.STATIC_DEFINITIONS} as mods filled it ({@link StaticDefinitions1165}): after 1.21.1 loads its own static
 * definitions ({@code STATIC_DEFINITIONS.forEach(this::loadBlockStateDefinitions)}), the same loader method loads the mods' ones.
 */
@Mixin(BlockStateModelLoader.class)
public abstract class StaticDefinitions1165Mixin {
    @WrapOperation(method = "loadAllBlockStates", at = @At(value = "INVOKE", target = "Ljava/util/Map;forEach(Ljava/util/function/BiConsumer;)V"), require = 0)
    private void legacyconnector$modStaticDefinitions(Map<Identifier, StateDefinition<Block, BlockState>> game,
            BiConsumer<Identifier, StateDefinition<Block, BlockState>> load, Operation<Void> original) {
        original.call(game, load);
        StaticDefinitions1165.loadModDefinitions(game, load);
    }
}
