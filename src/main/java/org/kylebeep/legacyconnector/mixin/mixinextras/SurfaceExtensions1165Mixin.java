package org.kylebeep.legacyconnector.mixin.mixinextras;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.minecraft.world.level.levelgen.SurfaceSystem;
import org.kylebeep.legacyconnector.v1_16_5.world.SurfaceExtensions1165;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 1.16's eroded badlands and frozen ocean surface builders raised terracotta pillars and packed ice icebergs in any biome that used them; 1.18 kept
 * that code as {@code SurfaceSystem}'s eroded badlands and frozen ocean extensions but runs them only for the vanilla biome keys. A biome in the
 * layer's tags for those 1.16 builders ({@link SurfaceExtensions1165}) gets them too. One tag lookup per column for biomes that are not vanilla's.
 * The game's own eroded badlands in a 1.16 dimension get their pillars from 1.16's builder instead.
 * Only applied with a mod from before 1.18 ({@code LegacyMixinPlugin.ONLY_WITH_SOURCE}): nothing else has such a surface builder.
 */
@Mixin(SurfaceSystem.class)
public abstract class SurfaceExtensions1165Mixin {
    @WrapOperation(method = "buildSurface", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/Holder;is(Lnet/minecraft/resources/ResourceKey;)Z"),
            require = 0)
    private boolean legacyconnector$legacySurfaceExtension(Holder<?> biome, ResourceKey<?> key, Operation<Boolean> original,
            @Local(argsOnly = true) SurfaceRules.RuleSource rules) {
        if (original.call(biome, key)) return key != Biomes.ERODED_BADLANDS || !SurfaceExtensions1165.pillarsOfTheBuilder(rules);
        return SurfaceExtensions1165.extends116(biome, key);
    }
}
