package org.kylebeep.legacyconnector.mixin.mixinextras;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.core.UnreadHosted;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A saved entity of a hosted mod whose class does not link fails alone, as one that throws an exception ({@link UnreadHosted#linking}). */
@Mixin(EntityType.class)
abstract class EntityLinkage1201Mixin {
    @WrapOperation(method = "loadStaticEntity", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/EntityType;create(Lnet/minecraft/nbt/CompoundTag;Lnet/minecraft/world/level/Level;)Ljava/util/Optional;"))
    private static Optional<Entity> legacyconnector$failAlone(CompoundTag tag, Level level, Operation<Optional<Entity>> create) {
        return UnreadHosted.linking(tag, () -> create.call(tag, level));
    }
}
