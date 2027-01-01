package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.enchantment.Enchantment;
import org.kylebeep.legacyconnector.v1_20_1.migrate.WearRandom1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Enchantments that change a stack's wear draw from the random source an old mod gave ({@link WearRandom1201}). */
@Mixin(Enchantment.class)
public abstract class EnchantmentWearRandom1201Mixin {
    @ModifyExpressionValue(method = "lambda$modifyItemFilteredCount$5", require = 0,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;getRandom()Lnet/minecraft/util/RandomSource;"))
    private static RandomSource legacyconnector$givenRandom(RandomSource levels) {
        return WearRandom1201.insteadOf(levels);
    }
}
