package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.serialization.Codec;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.core.UnregisteredItems;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** An item named in a message (a death by its blow): the message reaches every player, also when the item was never registered ({@link UnregisteredItems}). */
@Mixin(HoverEvent.ItemStackInfo.class)
public abstract class HoverItemUnregisteredMixin {
    @ModifyExpressionValue(method = "<clinit>", at = @At(value = "FIELD", target = "Lnet/minecraft/world/item/ItemStack;CODEC:Lcom/mojang/serialization/Codec;"), require = 0)
    private static Codec<ItemStack> legacyconnector$shown(Codec<ItemStack> codec) {
        return codec.xmap(read -> read, UnregisteredItems::shown);
    }
}
