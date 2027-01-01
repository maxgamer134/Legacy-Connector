package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import org.kylebeep.legacyconnector.core.ModBaseValues;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A player who comes back has no base values of old mods ({@link ModBaseValues}). */
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerModBaseMixin {
    @WrapOperation(method = "restoreFrom", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/ai/attributes/AttributeMap;assignBaseValues(Lnet/minecraft/world/entity/ai/attributes/AttributeMap;)V"))
    private void legacyconnector$carryOver(AttributeMap fresh, AttributeMap gone, Operation<Void> original) {
        ModBaseValues.carryOver(fresh, gone, () -> original.call(fresh, gone));
    }
}
