package org.kylebeep.legacyconnector.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.block.state.StateHolder;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.WallSide;
import org.kylebeep.legacyconnector.v1_15_2.migrate.WallStates1152;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A mod's wall in a structure file from before 1.16 (the game's own data fixer knows the vanilla walls only; {@link WallStates1152}). */
@Mixin(NbtUtils.class)
public abstract class OldWallNbt1152Mixin {
    @SuppressWarnings({"unchecked", "rawtypes"})
    @Inject(method = "setValueHelper", at = @At("HEAD"), cancellable = true, require = 0)
    private static void legacyconnector$oldWallSide(StateHolder state, Property property, String name, CompoundTag properties, CompoundTag whole,
            CallbackInfoReturnable cir) {
        if (property.getValueClass() != WallSide.class) return;
        WallSide side = WallStates1152.saved(property, properties.getStringOr(name, ""));
        if (side != null) cir.setReturnValue(state.setValue(property, side));
    }
}
