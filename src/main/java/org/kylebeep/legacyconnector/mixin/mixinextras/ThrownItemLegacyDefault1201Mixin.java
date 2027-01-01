package org.kylebeep.legacyconnector.mixin.mixinextras;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MiddleCompat;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ThrownItems1201;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A translated mod's thrown item starts without a stack and asks for its default item when it is needed, as up to 1.20.1 ({@link ThrownItems1201}). */
@Mixin(ThrowableItemProjectile.class)
public abstract class ThrownItemLegacyDefault1201Mixin implements ThrownItems1201.Holder {
    @Shadow
    @Final
    private static EntityDataAccessor<ItemStack> DATA_ITEM_STACK;

    @Shadow
    protected abstract Item getDefaultItem();

    @Override
    public ItemStack legacyconnector$storedItem() {
        return ((ThrowableItemProjectile) (Object) this).getEntityData().get(DATA_ITEM_STACK);
    }

    @Override
    public Item legacyconnector$defaultItem() {
        return getDefaultItem();
    }

    /** A plain stack of the default item is not stored, so a default that changes with the entity's data still shows. (1.20.1 left another stack stored before in place.) */
    @Inject(method = "setItem", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$defaultIsNotStored(ItemStack stack, CallbackInfo ci) {
        if (ThrownItems1201.legacy(this) && ThrownItems1201.isDefault(stack, getDefaultItem())) {
            ((ThrowableItemProjectile) (Object) this).getEntityData().set(DATA_ITEM_STACK, ItemStack.EMPTY);
            ci.cancel();
        }
    }

    /** An empty stack in the data; also for a saved entity without one. */
    @WrapOperation(method = {"defineSynchedData", "readAdditionalSaveData"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/projectile/ThrowableItemProjectile;getDefaultItem()Lnet/minecraft/world/item/Item;"))
    private Item legacyconnector$noDefaultYet(ThrowableItemProjectile self, Operation<Item> original) {
        return ThrownItems1201.legacy(this) ? Items.AIR : original.call(self);
    }

    /** A saved stack that cannot be read is an empty one. */
    @WrapOperation(method = "readAdditionalSaveData", at = @At(value = "INVOKE", target = "Ljava/util/Optional;orElseGet(Ljava/util/function/Supplier;)Ljava/lang/Object;"))
    private Object legacyconnector$unreadable(Optional<ItemStack> saved, Supplier<ItemStack> other, Operation<Object> original) {
        return ThrownItems1201.legacy(this) ? saved.orElse(ItemStack.EMPTY) : original.call(saved, other);
    }

    @ModifyReturnValue(method = "getItem", at = @At("RETURN"))
    private ItemStack legacyconnector$defaultWhenEmpty(ItemStack stack) {
        return stack.isEmpty() && ThrownItems1201.legacy(this) ? MiddleCompat.newStack(getDefaultItem()) : stack;
    }

    @WrapOperation(method = "addAdditionalSaveData",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/projectile/ThrowableItemProjectile;getItem()Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack legacyconnector$savedStack(ThrowableItemProjectile self, Operation<ItemStack> original) {
        return ThrownItems1201.legacy(this) ? legacyconnector$storedItem() : original.call(self);
    }

    /** An empty stack is not saved (1.21.1 refuses to encode one). */
    @WrapOperation(method = "addAdditionalSaveData",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;save(Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/nbt/Tag;"))
    private Tag legacyconnector$noEmptyStack(ItemStack stack, HolderLookup.Provider registries, Operation<Tag> original) {
        return stack.isEmpty() && ThrownItems1201.legacy(this) ? null : original.call(stack, registries);
    }

    @WrapOperation(method = "addAdditionalSaveData",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/nbt/CompoundTag;put(Ljava/lang/String;Lnet/minecraft/nbt/Tag;)Lnet/minecraft/nbt/Tag;"))
    private Tag legacyconnector$leftOut(CompoundTag tag, String key, Tag value, Operation<Tag> original) {
        return value == null ? null : original.call(tag, key, value);
    }
}
