package org.kylebeep.legacyconnector.mixin;

import java.util.function.Consumer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.v1_20_1.migrate.BreakConsumer1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** The break callback an item's {@code damageItem} is given: a mod's override of Forge's method tells it the entity ({@link BreakConsumer1201}). */
@Mixin(ItemStack.class)
public abstract class ItemStackBreakConsumer1201Mixin {
    @ModifyArg(method = "hurtAndBreak(ILnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;Ljava/util/function/Consumer;)V", index = 3, require = 0,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/Item;damageItem(Lnet/minecraft/world/item/ItemStack;ILnet/minecraft/world/entity/LivingEntity;Ljava/util/function/Consumer;)I"))
    private Consumer<Item> legacyconnector$breakConsumer(Consumer<Item> onBreak) {
        return BreakConsumer1201.of((ItemStack) (Object) this, onBreak);
    }
}
