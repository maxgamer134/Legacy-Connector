package org.kylepitcock.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.PatchedDataComponentMap;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Forge 1.12's share tag on the network form of a stack ({@code ItemStack.OPTIONAL_STREAM_CODEC}, the anonymous {@code ItemStack$1}):
 * a hosted 1.12 item that overrides getNBTShareTag / getShareTag sends that tag, and one that overrides readNBTShareTag keeps what it
 * makes of a received one ({@link org.kylepitcock.legacyconnector.v1_12_2.bridge.ShareTags1122}). Every other stack is untouched.
 */
@Mixin(targets = "net.minecraft.world.item.ItemStack$1")
public abstract class ItemStackShareTag1122Mixin {
    @WrapOperation(method = "encode(Lnet/minecraft/network/RegistryFriendlyByteBuf;Lnet/minecraft/world/item/ItemStack;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/core/component/PatchedDataComponentMap;asPatch()Lnet/minecraft/core/component/DataComponentPatch;"))
    private DataComponentPatch legacyconnector$shareTag(PatchedDataComponentMap components, Operation<DataComponentPatch> original,
            RegistryFriendlyByteBuf buffer, ItemStack stack) {
        return org.kylepitcock.legacyconnector.v1_12_2.bridge.ShareTags1122.outgoing(stack, original.call(components));
    }

    @ModifyReturnValue(method = "decode(Lnet/minecraft/network/RegistryFriendlyByteBuf;)Lnet/minecraft/world/item/ItemStack;", at = @At("RETURN"))
    private ItemStack legacyconnector$readShareTag(ItemStack stack) {
        return org.kylepitcock.legacyconnector.v1_12_2.bridge.ShareTags1122.incoming(stack);
    }
}
