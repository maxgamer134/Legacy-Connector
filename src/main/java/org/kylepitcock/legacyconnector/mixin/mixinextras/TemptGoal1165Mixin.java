package org.kylepitcock.legacyconnector.mixin.mixinextras;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.function.Predicate;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.item.ItemStack;
import org.kylepitcock.legacyconnector.v1_16_5.migrate.Hooks1165;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 1.16's {@code TemptGoal.shouldFollowItem(stack)} decided which held items tempt the mob; mods' goals override it. 1.17 tests the goal's item
 * predicate directly in {@code shouldFollow}: a goal of a 1.16 mod that overrides the old method ({@link Hooks1165.TemptFollow}, marked by the loader)
 * is asked instead.
 */
@Mixin(TemptGoal.class)
public abstract class TemptGoal1165Mixin {
    @WrapOperation(method = "shouldFollow", at = @At(value = "INVOKE", target = "Ljava/util/function/Predicate;test(Ljava/lang/Object;)Z"), require = 0)
    private boolean legacyconnector$legacyShouldFollowItem(Predicate<Object> items, Object stack, Operation<Boolean> original) {
        if ((Object) this instanceof Hooks1165.TemptFollow follow && stack instanceof ItemStack s) return follow.shouldFollowItem(s);
        return original.call(items, stack);
    }
}
