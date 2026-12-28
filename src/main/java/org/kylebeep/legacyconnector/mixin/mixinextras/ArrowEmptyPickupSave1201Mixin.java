package org.kylebeep.legacyconnector.mixin.mixinextras;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * An arrow whose pickup item is empty (a 1.20.1 arrow whose {@code getPickupItem()} answered {@code ItemStack.EMPTY}: conjured or magic arrows that
 * drop nothing) saves without the {@code item} key, as 1.20.1 saved it; 1.21.1 encodes the stack unconditionally and the empty one throws, so the arrow
 * failed to save ("Saving entity NBT") and was lost with its chunk. Loading such an arrow takes its default pickup item, as before.
 */
@Mixin(AbstractArrow.class)
public abstract class ArrowEmptyPickupSave1201Mixin {
    @WrapOperation(method = "addAdditionalSaveData", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;save(Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/nbt/Tag;"), require = 0)
    private Tag legacyconnector$skipEmptyPickup(ItemStack stack, HolderLookup.Provider registries, Operation<Tag> original) {
        return stack.isEmpty() ? null : original.call(stack, registries);
    }

    @WrapOperation(method = "addAdditionalSaveData", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/nbt/CompoundTag;put(Ljava/lang/String;Lnet/minecraft/nbt/Tag;)Lnet/minecraft/nbt/Tag;"), require = 0)
    private Tag legacyconnector$putOnlyAStack(CompoundTag tag, String key, Tag value, Operation<Tag> original) {
        return value == null ? null : original.call(tag, key, value);
    }
}
