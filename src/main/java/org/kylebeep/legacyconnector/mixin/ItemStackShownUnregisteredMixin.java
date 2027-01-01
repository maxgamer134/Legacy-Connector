package org.kylebeep.legacyconnector.mixin;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.core.UnregisteredItems;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** {@code ItemStack.STREAM_CODEC}, whose reader refuses no item (a recipe's result, a trade): a barrier is shown for one never registered ({@link UnregisteredItems}). */
@Mixin(targets = "net.minecraft.world.item.ItemStack$2")
public abstract class ItemStackShownUnregisteredMixin {
    @ModifyVariable(method = "encode(Lnet/minecraft/network/RegistryFriendlyByteBuf;Lnet/minecraft/world/item/ItemStack;)V", at = @At("HEAD"), argsOnly = true, require = 0)
    private ItemStack legacyconnector$shown(ItemStack stack) {
        return UnregisteredItems.shown(stack);
    }
}
