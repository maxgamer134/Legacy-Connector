package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.v1_20_1.migrate.OldAnswers1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** A legacy mod's repair ratio already holds the two points Mending doubles to since 1.21 ({@link OldAnswers1201#oldRepairRatio}). */
@Mixin(ExperienceOrb.class)
public abstract class ExperienceOrbRepair1201Mixin {
    @WrapOperation(method = "repairPlayerItems", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;modifyDurabilityToRepairFromXp(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;I)I"))
    private int legacyconnector$notDoubled(ServerLevel level, ItemStack stack, int repaired, Operation<Integer> original) {
        int points = original.call(level, stack, repaired);
        return OldAnswers1201.oldRepairRatio(stack) ? points / 2 : points;
    }

    /** What is left of the orb: the fourth number of the method, after its value, the points on offer and the points used. */
    @ModifyVariable(method = "repairPlayerItems", at = @At("STORE"), ordinal = 3, require = 0)
    private int legacyconnector$paidByThePoint(int left, ServerPlayer player, int value, @Local ItemStack stack, @Local(ordinal = 2) int repaired) {
        return OldAnswers1201.xpLeft(stack, value, repaired, left);
    }
}
