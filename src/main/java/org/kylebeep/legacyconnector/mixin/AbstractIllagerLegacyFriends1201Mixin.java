package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.illager.AbstractIllager;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyMobType;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MobTypes1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Illagers and the legacy mobs that answer illager to {@code getMobType()} are allies, as up to 1.20.1; 1.21.1 asks the tag {@code illager_friends}. */
@Mixin(AbstractIllager.class)
public abstract class AbstractIllagerLegacyFriends1201Mixin {
    @WrapOperation(method = "isAlliedTo", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/EntityType;is(Lnet/minecraft/tags/TagKey;)Z"))
    private boolean legacyconnector$legacyFriend(EntityType<?> type, TagKey<EntityType<?>> tag, Operation<Boolean> original, @Local(argsOnly = true) Entity entity) {
        return original.call(type, tag) || MobTypes1201.is(entity, LegacyMobType.ILLAGER);
    }
}
