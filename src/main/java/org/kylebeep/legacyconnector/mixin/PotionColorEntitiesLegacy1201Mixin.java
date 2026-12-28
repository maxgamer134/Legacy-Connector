package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.alchemy.PotionContents;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyPotionUtils;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Tipped arrows and effect clouds take the colour mods' hooks of 1.20.1's {@code PotionUtils.getColor(Collection)} answer. */
@Mixin({Arrow.class, AreaEffectCloud.class})
public abstract class PotionColorEntitiesLegacy1201Mixin {
    @WrapOperation(method = "updateColor", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/alchemy/PotionContents;getColor()I"), require = 0)
    private int legacyconnector$effectColor(PotionContents contents, Operation<Integer> original) {
        return LegacyPotionUtils.legacyColor(contents, original.call(contents));
    }
}
