package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.serialization.Codec;
import java.util.Optional;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.core.UnregisteredItems;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A stack of an item an old mod never registered costs its own slot, not the chest, entity or player's file it lies in ({@link UnregisteredItems}). */
@Mixin(ItemStack.class)
public abstract class ItemStackUnregisteredMixin {
    @Inject(method = "save(Lnet/minecraft/core/HolderLookup$Provider;Lnet/minecraft/nbt/Tag;)Lnet/minecraft/nbt/Tag;", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$airBesideTheSlot(HolderLookup.Provider provider, Tag tag, CallbackInfoReturnable<Tag> cir) {
        ItemStack stack = (ItemStack) (Object) this;
        if (UnregisteredItems.lost(stack)) cir.setReturnValue(UnregisteredItems.air(stack, tag));
    }

    @Inject(method = "save(Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/nbt/Tag;", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$air(HolderLookup.Provider provider, CallbackInfoReturnable<Tag> cir) {
        ItemStack stack = (ItemStack) (Object) this;
        if (UnregisteredItems.lost(stack)) cir.setReturnValue(UnregisteredItems.air(stack, new CompoundTag()));
    }

    /** {@code OPTIONAL_CODEC}, which has a form for no item. */
    @ModifyExpressionValue(method = "<clinit>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/ExtraCodecs;optionalEmptyMap(Lcom/mojang/serialization/Codec;)Lcom/mojang/serialization/Codec;"), require = 0)
    private static Codec<Optional<ItemStack>> legacyconnector$noItem(Codec<Optional<ItemStack>> codec) {
        return codec.xmap(read -> read, written -> written.filter(stack -> !UnregisteredItems.lost(stack)));
    }
}
