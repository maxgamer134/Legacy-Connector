package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Crumbs of an empty stack: up to 1.20.1 a mod could make them (the last one of a stack was just used up) and the game showed them without a picture; since 1.20.5
 * the constructor throws, in the middle of the mod's own tick. The bytes of a stack are the same with either codec, one of them refuses an empty one.
 */
@Mixin(ItemParticleOption.class)
public abstract class ItemParticleEmptyStack1201Mixin {
    @ModifyExpressionValue(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;isEmpty()Z"))
    private boolean legacyconnector$emptyToo(boolean empty) {
        return false;
    }

    @ModifyExpressionValue(method = "streamCodec", at = @At(value = "FIELD", target = "Lnet/minecraft/world/item/ItemStack;STREAM_CODEC:Lnet/minecraft/network/codec/StreamCodec;"))
    private static StreamCodec<RegistryFriendlyByteBuf, ItemStack> legacyconnector$sentToo(StreamCodec<RegistryFriendlyByteBuf, ItemStack> codec) {
        return ItemStack.OPTIONAL_STREAM_CODEC;
    }
}
