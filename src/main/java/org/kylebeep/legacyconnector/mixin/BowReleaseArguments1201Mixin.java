package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MixinShapes1201;
import org.spongepowered.asm.mixin.Mixin;

/** The shot is made in {@code shootProjectile} now, which is not told the bow: old hooks of it that take the arguments of {@code releaseUsing} get those. */
@Mixin(BowItem.class)
public abstract class BowReleaseArguments1201Mixin {
    @WrapMethod(method = "releaseUsing")
    private void legacyconnector$arguments(ItemStack bow, Level level, LivingEntity shooter, int timeLeft, Operation<Void> original) {
        MixinShapes1201.releasing(bow, shooter, timeLeft, () -> original.call(bow, level, shooter, timeLeft));
    }
}
