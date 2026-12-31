package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.v1_20_1.migrate.OldAnswers1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A legacy mod's repair ratio already holds the two points Mending doubles to since 1.21 ({@link OldAnswers1201#oldRepairRatio}). */
@Mixin(ExperienceOrb.class)
public abstract class ExperienceOrbRepair1201Mixin {
    @WrapOperation(method = "repairPlayerItems", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;modifyDurabilityToRepairFromXp(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;I)I"))
    private int legacyconnector$notDoubled(ServerLevel level, ItemStack stack, int repaired, Operation<Integer> original) {
        int points = original.call(level, stack, repaired);
        return OldAnswers1201.oldRepairRatio(stack) ? points / 2 : points;
    }
}
