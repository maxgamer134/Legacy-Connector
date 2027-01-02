package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantedItemInUse;
import org.kylebeep.legacyconnector.v1_20_1.EnchantmentQueries1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 1.20.1 asked {@code EnchantmentHelper.getRandomItemWith(MENDING, player, damaged)} for the item an orb mends; asked again when a mod hooks it. An
 * empty answer leaves the item to 1.21.1, whose other enchantments that repair with experience 1.20.1 did not have.
 */
@Mixin(ExperienceOrb.class)
public abstract class ExperienceOrbMendingLegacy1201Mixin {
    @WrapOperation(method = "repairPlayerItems", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;getRandomItemWith(Lnet/minecraft/core/component/DataComponentType;Lnet/minecraft/world/entity/LivingEntity;Ljava/util/function/Predicate;)Ljava/util/Optional;"), require = 0)
    private Optional<EnchantedItemInUse> legacyconnector$hookedMending(DataComponentType<?> effect, LivingEntity entity, Predicate<ItemStack> filter,
            Operation<Optional<EnchantedItemInUse>> original) {
        org.kylebeep.legacyconnector.v1_20_1.migrate.MixinTargetCompat.orbMends(entity);
        Optional<EnchantedItemInUse> hooked = EnchantmentQueries1201.mending(entity, filter);
        return hooked == null || hooked.isEmpty() ? original.call(effect, entity, filter) : hooked;
    }
}
