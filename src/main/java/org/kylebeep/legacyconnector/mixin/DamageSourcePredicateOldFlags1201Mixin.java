package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.advancements.critereon.DamageSourcePredicate;
import net.minecraft.advancements.critereon.TagPredicate;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.v1_20_1.migrate.DamageRules1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The protection enchantments and damage predicates ask a legacy mod's damage for its own flags ({@link DamageRules1201#matches}). */
@Mixin(DamageSourcePredicate.class)
public abstract class DamageSourcePredicateOldFlags1201Mixin {
    @WrapOperation(method = "matches(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/damagesource/DamageSource;)Z",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/advancements/critereon/TagPredicate;matches(Lnet/minecraft/core/Holder;)Z"))
    private boolean legacyconnector$ownFlags(TagPredicate<DamageType> test, Holder<DamageType> type, Operation<Boolean> original, ServerLevel level, Vec3 position,
            DamageSource source) {
        return DamageRules1201.matches(test, source, original.call(test, type));
    }
}
