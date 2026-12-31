package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyAttributeModifier1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Up to 1.20.1 an attribute saved each modifier through its {@code save()}, which a mod's own modifier class overrides to keep data of its own; 1.21.1's
 * modifier is a final record. A modifier made from such a class is saved with what the class writes as well.
 */
@Mixin(AttributeInstance.class)
public abstract class AttributeInstanceSaveMixin {
    @WrapOperation(method = "save", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ai/attributes/AttributeModifier;save()Lnet/minecraft/nbt/CompoundTag;"))
    private CompoundTag legacyconnector$ownData(AttributeModifier modifier, Operation<CompoundTag> original) {
        return LegacyAttributeModifier1201.withOwnData(modifier, original.call(modifier));
    }
}
