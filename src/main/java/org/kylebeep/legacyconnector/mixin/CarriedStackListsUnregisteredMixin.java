package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.serialization.Codec;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ChargedProjectiles;
import org.kylebeep.legacyconnector.core.UnregisteredItems;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** What a bundle holds and a crossbow is loaded with, as {@link ItemContainerContentsUnregisteredMixin}. */
@Mixin({BundleContents.class, ChargedProjectiles.class})
public abstract class CarriedStackListsUnregisteredMixin {
    @ModifyExpressionValue(method = "<clinit>", at = @At(value = "INVOKE", target = "Lcom/mojang/serialization/Codec;listOf()Lcom/mojang/serialization/Codec;"), require = 0)
    private static Codec<List<ItemStack>> legacyconnector$withoutThem(Codec<List<ItemStack>> codec) {
        return UnregisteredItems.withoutThem(codec);
    }

    /** What a player is sent of them. */
    @ModifyExpressionValue(method = "<clinit>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/codec/StreamCodec;apply(Lnet/minecraft/network/codec/StreamCodec$CodecOperation;)Lnet/minecraft/network/codec/StreamCodec;"), require = 0)
    private static StreamCodec<RegistryFriendlyByteBuf, List<ItemStack>> legacyconnector$sentWithoutThem(StreamCodec<RegistryFriendlyByteBuf, List<ItemStack>> codec) {
        return UnregisteredItems.withoutThem(codec);
    }
}
