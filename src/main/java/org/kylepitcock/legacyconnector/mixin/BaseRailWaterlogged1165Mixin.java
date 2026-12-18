package org.kylepitcock.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Rails of Forge 36 mods: 1.17 made {@code BaseRailBlock} waterloggable, and its own code reads and sets {@code WATERLOGGED}, but a 1.16 rail's
 * {@code createBlockStateDefinition} never added it, so the first fluid lookup (registry bake) threw. A state without the property reads as not
 * waterlogged and is left unchanged when the rail would set it, which is how such a rail behaved on 1.16. Vanilla rails all have the property.
 */
@Mixin(BaseRailBlock.class)
public abstract class BaseRailWaterlogged1165Mixin {
    @WrapOperation(method = {"getFluidState", "updateShape"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;getValue(Lnet/minecraft/world/level/block/state/properties/Property;)Ljava/lang/Comparable;"),
            require = 0)
    private Comparable<?> legacyconnector$absentWaterlogged(BlockState state, Property<?> property, Operation<Comparable<?>> original) {
        if (!state.hasProperty(property) && property == BaseRailBlock.WATERLOGGED) return Boolean.FALSE;
        return original.call(state, property);
    }

    @WrapOperation(method = "getStateForPlacement", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;setValue(Lnet/minecraft/world/level/block/state/properties/Property;Ljava/lang/Comparable;)Ljava/lang/Object;"),
            require = 0)
    private Object legacyconnector$skipAbsentWaterlogged(BlockState state, Property<?> property, Comparable<?> value, Operation<Object> original) {
        if (!state.hasProperty(property) && property == BaseRailBlock.WATERLOGGED) return state;
        return original.call(state, property, value);
    }
}
