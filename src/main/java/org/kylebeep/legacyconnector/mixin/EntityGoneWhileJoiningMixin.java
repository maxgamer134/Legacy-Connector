package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import org.kylebeep.legacyconnector.core.entity.GoneWhileJoining;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** An entity a mod removed in its join event does not lie in the world ({@link GoneWhileJoining}). */
@Mixin(PersistentEntitySectionManager.class)
public abstract class EntityGoneWhileJoiningMixin {
    @WrapOperation(method = "addEntity(Lnet/minecraft/world/level/entity/EntityAccess;Z)Z", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/entity/PersistentEntitySectionManager;addEntityWithoutEvent(Lnet/minecraft/world/level/entity/EntityAccess;Z)Z"))
    private boolean legacyconnector$goneWhileJoining(PersistentEntitySectionManager<?> manager, EntityAccess entity, boolean worldGen, Operation<Boolean> original) {
        return GoneWhileJoining.test(entity) || original.call(manager, entity, worldGen);
    }
}
