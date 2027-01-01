package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.v1_20_1.migrate.InventoryTicks1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A hosted Forge item with an {@code onInventoryTick} of its own is asked that instead of being ticked, as Forge's inventory did; worn pieces get their armour tick here
 * ({@link InventoryTicks1201#ownTick}, {@link InventoryTicks1201#afterTick}). */
@Mixin(Inventory.class)
public abstract class InventoryOwnTick1201Mixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;inventoryTick(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;IZ)V"))
    private void legacyconnector$ownTick(ItemStack stack, Level level, Entity entity, int slot, boolean held, Operation<Void> original) {
        if (!InventoryTicks1201.ownTick((Inventory) (Object) this, stack, level, slot)) original.call(stack, level, entity, slot, held);
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void legacyconnector$wornTicks(CallbackInfo ci) {
        InventoryTicks1201.afterTick((Inventory) (Object) this);
    }
}
