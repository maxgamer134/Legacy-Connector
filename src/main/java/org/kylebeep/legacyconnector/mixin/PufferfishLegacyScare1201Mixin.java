package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.fish.Pufferfish;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MobTypes1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A pufferfish does not puff up for a legacy mob that answers water to {@code getMobType()}, as up to 1.20.1 (its {@code SCARY_MOB}); 1.21.1 asks a tag. */
@Mixin(Pufferfish.class)
public abstract class PufferfishLegacyScare1201Mixin {
    @WrapOperation(method = "lambda$static$0", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/EntityType;is(Lnet/minecraft/tags/TagKey;)Z"))
    private static boolean legacyconnector$legacyCalm(EntityType<?> type, TagKey<EntityType<?>> tag, Operation<Boolean> original, @Local(argsOnly = true) LivingEntity entity) {
        return original.call(type, tag) || MobTypes1201.calmsPufferfish(entity);
    }
}
